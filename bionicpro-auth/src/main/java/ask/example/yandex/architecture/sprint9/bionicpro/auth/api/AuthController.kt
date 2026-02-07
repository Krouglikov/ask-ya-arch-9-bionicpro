package ask.example.yandex.architecture.sprint9.bionicpro.auth.api

import ask.example.yandex.architecture.sprint9.bionicpro.auth.PkceUtil
import ask.example.yandex.architecture.sprint9.bionicpro.auth.TokenService
import ask.example.yandex.architecture.sprint9.bionicpro.auth.TokenStore
import ask.example.yandex.architecture.sprint9.bionicpro.auth.model.SessionTokens
import jakarta.annotation.PostConstruct
import org.slf4j.LoggerFactory
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseCookie
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.Duration
import java.time.Instant
import java.util.*

/**
 * Контроллер, отвечающий за аутентификацию через Keycloak и управление сессиями.
 *
 * Реализует поток OAuth 2.0 с использованием PKCE (Proof Key for Code Exchange).
 * Все токены (access и refresh) хранятся на стороне сервера и не передаются фронтенду.
 * Взаимодействие с клиентом происходит через безопасную сессионную cookie.
 */
@RestController
class AuthController(
    private val tokenService: TokenService,
    @Value("\${auth.server.auth-url}") private val authUrl: String,
    @Value("\${auth.service.client-id}") private val clientId: String,
    @Value("\${auth.service.url}") private val serviceUrl: String,
    @Value("\${auth.service.scope}") private val scope: String,
    @Value("\${auth.session.timeout}") private val sessionTimeout: Duration
) {

    private val log = LoggerFactory.getLogger(this::class.java)

    @GetMapping("/api/auth/status")
    fun authStatus(request: HttpServletRequest): ResponseEntity<Map<String, Any>> {
        log.debug("AuthController request")
        val sessionId = request.session.id
        val sessionTokens = TokenStore.getSession(sessionId)
        val tokenExpired = sessionTokens?.accessToken?.expiresAt?.isBefore(Instant.now());
        return if (tokenExpired != null && !tokenExpired) {
            log.debug("Authenticated")
            ResponseEntity.ok(mapOf("authenticated" to true))
        } else {
            log.warn("NOT authenticated")
            ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(mapOf("authenticated" to false))
        }
    }

    /**
     * Инициирует процесс аутентификации.
     *
     * Генерирует `code_verifier` и `code_challenge` для защиты от перехвата кода авторизации (PKCE).
     * Перенаправляет пользователя на страницу входа Keycloak.
     *
     * @param request HTTP-запрос, используется для сохранения `code_verifier` в сессии
     * @return Redirect-ответ на Keycloak с параметрами авторизации
     * @responseHeader Location URL Keycloak для входа
     */
    @GetMapping("/my-login")
    fun login(request: HttpServletRequest): ResponseEntity<Any> {
        log.debug("Login")
        val codeVerifier = PkceUtil.generateCodeVerifier()
        val codeChallenge = PkceUtil.generateCodeChallenge(codeVerifier)
        request.session.setAttribute("code_verifier", codeVerifier)

        // Сохраняем URL возврата, если указан
        val returnUrl = request.getParameter("returnUrl") ?: "/reports"
        request.session.setAttribute("returnUrl", returnUrl)
        log.debug("Return URL: $returnUrl")

        val redirectUrl = String.format(
            """                
            %s
            ?response_type=code
            &client_id=%s
            &scope=%s
            &code_challenge=%s
            &code_challenge_method=S256
            &redirect_uri=%s&state=%s
            """.trimIndent().replace("\n", ""),
            authUrl,
            clientId,
            scope,
            codeChallenge,
            "$serviceUrl/my-callback",
            Base64.getUrlEncoder().encodeToString(returnUrl.toByteArray())
        )
        log.debug("Redirect to $redirectUrl")
        return ResponseEntity.status(HttpStatus.FOUND)
            .header(HttpHeaders.LOCATION, redirectUrl)
            .build()
    }

    /**
     * Обрабатывает callback после успешной аутентификации.
     *
     * Обменивает полученный `authorization_code` на `access_token` и `refresh_token`
     * с использованием ранее сохранённого `code_verifier`.
     * Создаёт серверную сессию и устанавливает защищённую cookie.
     *
     * @param code Authorization code, переданный Keycloak
     * @param state Закодированный URL возврата (OAuth2 state parameter)
     * @param request HTTP-запрос, содержит сессию с `code_verifier`
     * @param response HTTP-ответ, используется для установки cookie
     * @return Redirect на защищённую страницу фронтенда (например, /reports)
     * @throws HttpStatus.BAD_REQUEST если `code_verifier` отсутствует
     * @responseHeader Set-Cookie Устанавливает `JSESSIONID` с флагами HttpOnly и Secure
     * @responseHeader Location Перенаправление на внутреннюю страницу приложения
     */
    @GetMapping("/my-callback")
    fun callback(
        @RequestParam code: String,
        @RequestParam state: String?,
        @RequestParam sessionState: String?,
        request: HttpServletRequest,
        response: HttpServletResponse
    ): ResponseEntity<Any> {
        log.debug("Callback")
        val session = request.session
        val codeVerifier = session.getAttribute("code_verifier") as? String
            ?: return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Missing code verifier")
        log.debug("Fetching tokens for code $code")
        val tokens = tokenService.exchangeCodeForTokens(code, codeVerifier)
        val sessionTokens = SessionTokens(tokens.accessToken, tokens.refreshToken)
        TokenStore.saveSession(session.id, sessionTokens)

        val cookie = ResponseCookie.from("JSESSIONID", session.id)
            .httpOnly(true)
            .secure(true)
            .path("/")
            .maxAge(sessionTimeout)
            .sameSite("Strict")
            .build()

        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString())

        // Декодируем URL возврата из state
        val returnUrl = try {
            String(Base64.getUrlDecoder().decode(state ?: ""))
        } catch (e: Exception) {
            "/reports"
        }

        return ResponseEntity.status(HttpStatus.FOUND)
            .header(HttpHeaders.LOCATION, returnUrl)
            .build()
    }

    /**
     * Защищённый эндпоинт, требующий активной сессии.
     *
     * Проверяет валидность `access_token`. При необходимости обновляет его с помощью `refresh_token`.
     * Реализует ротацию сессии: генерирует новый `JSESSIONID` при каждом обращении.
     *
     * @param request HTTP-запрос, используется для извлечения сессии
     * @param response HTTP-ответ, используется для установки новой cookie
     * @return JSON с данными и новым идентификатором сессии
     * @responseHeader Set-Cookie Устанавливает новый `JSESSIONID` (ротация сессии)
     * @statuscode 200 Успешный ответ с данными
     * @statuscode 401 Если сессия не найдена или токены недействительны
     */
    @GetMapping("/api/reports")
    fun getProtectedData(request: HttpServletRequest, response: HttpServletResponse): ResponseEntity<Map<String, Any>> {
        val sessionId = request.session.id
        val sessionTokens = TokenStore.getSession(sessionId)
            ?: return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()

        val expiryDate = sessionTokens.accessToken.expiresAt
        if (expiryDate!= null && expiryDate.isBefore(Instant.now())) {
            try {
                val refreshed = tokenService.refreshTokens(sessionTokens.refreshToken)
                sessionTokens.updateTokens(refreshed.accessToken, refreshed.refreshToken)
                TokenStore.saveSession(sessionId, sessionTokens)
            } catch (e: Exception) {
                TokenStore.deleteSession(sessionId)
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
            }
        }

        val newSessionId = UUID.randomUUID().toString()
        TokenStore.saveSession(newSessionId, sessionTokens)
        TokenStore.deleteSession(sessionId)

        val newCookie = ResponseCookie.from("JSESSIONID", newSessionId)
            .httpOnly(true)
            .secure(true)
            .path("/")
            .maxAge(sessionTimeout)
            .sameSite("Strict")
            .build()

        response.addHeader(HttpHeaders.SET_COOKIE, newCookie.toString())

        return ResponseEntity.ok(mapOf("data" to "secret", "newSessionId" to newSessionId))
    }

    /**
     * Завершает сессию пользователя.
     *
     * Удаляет сессию с сервера и очищает cookie на клиенте.
     *
     * @param request HTTP-запрос, используется для получения текущего `JSESSIONID`
     * @param response HTTP-ответ, используется для удаления cookie
     * @return Пустой ответ с кодом 200
     * @responseHeader Set-Cookie Очищает `JSESSIONID` (устанавливает пустое значение и max-age=0)
     */
    @PostMapping("/logout")
    fun logout(request: HttpServletRequest, response: HttpServletResponse): ResponseEntity<Unit> {
        val sessionId = request.session.id
        TokenStore.deleteSession(sessionId)

        val clearedCookie = ResponseCookie.from("JSESSIONID", "")
            .httpOnly(true)
            .secure(true)
            .path("/")
            .maxAge(Duration.ZERO)
            .build()

        response.addHeader(HttpHeaders.SET_COOKIE, clearedCookie.toString())

        return ResponseEntity.ok().build()
    }
}