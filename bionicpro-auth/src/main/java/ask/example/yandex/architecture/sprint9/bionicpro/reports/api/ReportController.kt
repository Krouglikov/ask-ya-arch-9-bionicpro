package ask.example.yandex.architecture.sprint9.bionicpro.reports.api

import ask.example.yandex.architecture.sprint9.bionicpro.auth.TokenService
import ask.example.yandex.architecture.sprint9.bionicpro.auth.TokenStore
import ask.example.yandex.architecture.sprint9.bionicpro.reports.entity.ReportEntity
import ask.example.yandex.architecture.sprint9.bionicpro.reports.service.EtlMetadataRepository
import ask.example.yandex.architecture.sprint9.bionicpro.reports.service.OlapReportService
import ask.example.yandex.architecture.sprint9.bionicpro.reports.service.ReportRepository
import ask.example.yandex.architecture.sprint9.bionicpro.reports.service.S3Service
import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.beans.factory.annotation.Value
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseCookie
import org.springframework.http.ResponseEntity
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.*

@RestController
@RequestMapping("/api/reports")
class ReportController(
    private val reportRepository: ReportRepository,
    private val etlMetadataRepository: EtlMetadataRepository,
    private val tokenService: TokenService,
    private val s3Service: S3Service,
    private val olapService: OlapReportService,
    private val objectMapper: ObjectMapper,
    @Value("\${auth.session.timeout}") private val sessionTimeout: Duration,
    @Value("\${cdn.base.url}") private val cdnBaseUrl: String // например: http://localhost:8080/reports
) {

    private val log = org.slf4j.LoggerFactory.getLogger(javaClass)

    // Получить все отчёты по клиенту
    @GetMapping()
    fun getReportsByClient(
        request: HttpServletRequest,
        response: HttpServletResponse
    ): ResponseEntity<List<ReportDto>> {
        val responseEntity = getProtectedData(request, response)
        val clientId = getCurrentUserId()
        val reports = reportRepository.findByClientId(clientId)
            .map { it.toDto() }
        return if (reports.isEmpty()) {
            ResponseEntity.notFound().build()
        } else {
            ResponseEntity.ok(reports)
        }
    }

    // Получить отчёт за конкретную дату
    @GetMapping("/date")
    fun getReportByClientAndDate(
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) date: LocalDate
    ): ResponseEntity<out ReportDto?>? {
        val clientId = getCurrentUserId()
        // Проверяем, что дата уже обработана
        val lastProcessed = etlMetadataRepository.findFirstByOrderByIdDesc()
            ?.lastProcessedDate
            ?: return ResponseEntity.badRequest().body(null).also {
                println("ETL metadata not found")
            }
        if (date > lastProcessed) {
            return ResponseEntity.badRequest().body(null).also {
                println("Requested date $date is after last processed: $lastProcessed")
            }
        }
        val report = reportRepository.findByClientIdAndDate(clientId, date)
            .firstOrNull()
            ?.toDto()
        return if (report == null) {
            ResponseEntity.notFound().build()
        } else {
            ResponseEntity.ok(report)
        }
    }

    // Новый эндпоинт: получение ежедневного отчёта через S3 + CDN
    @GetMapping("/daily")
    fun getDailyReport(): ResponseEntity<String> {
        val userId = getCurrentUserId();
        val date = LocalDate.now().toString();
        val reportKey = "reports/$userId/daily_$date.json";
        // 1. Проверяем наличие в S3
        if (s3Service.exists(reportKey)) {
            val cdnUrl = "$cdnBaseUrl/$reportKey";
            return ResponseEntity.ok(cdnUrl);
        } else {
            // 2. Генерируем отчёт (запрос к OLAP)
            val data = olapService.generateDailyReport(userId);
            // 3. Сохраняем в MinIO
            val s3Contents = objectMapper.writeValueAsString(data);
            s3Service.upload(reportKey, s3Contents);
            // 4. Возвращаем ссылку на CDN
            val cdnUrl = "$cdnBaseUrl/$reportKey";
            return ResponseEntity.ok(cdnUrl);
        }
    }


    private fun getCurrentUserId(): Int { //todo context?
        return SecurityContextHolder.getContext().authentication.principal as Int
    }


    /**
     * Защищённый эндпоинт, требующий активной сессии.
     *
     * Проверяет валидность `access_token`. При необходимости обновляет его с помощью `refresh_token`.
     * Реализует ротацию сессии: генерирует новый `JSESSIONID` при каждом обращении.
     *
     * @param request HTTP-запрос, используется для извлечения сессии
     * @param response HTTP-ответ, используется для установки новой cookie
     * @return JSON с новым идентификатором сессии
     * @responseHeader Set-Cookie Устанавливает новый `JSESSIONID` (ротация сессии)
     * @statuscode 200 Успешный ответ с данными
     * @statuscode 401 Если сессия не найдена или токены недействительны
     */
    private fun getProtectedData(
        request: HttpServletRequest,
        response: HttpServletResponse
    ): ResponseEntity<Map<String, Any>> {
        val sessionId = request.session.id
        val sessionTokens = TokenStore.getSession(sessionId)
            ?: return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        val expiryDate = sessionTokens.accessToken.expiresAt
        if (expiryDate != null && expiryDate.isBefore(Instant.now())) {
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
        return ResponseEntity.ok().build()
    }

    private fun getUserInfo(request: HttpServletRequest): Map<String, Any?> {
        val sessionId = request.session.id
        val sessionTokens = TokenStore.getSession(sessionId)
            ?: throw IllegalStateException("Not authenticated")
        val accessToken = sessionTokens.accessToken.tokenValue
        // Простое декодирование JWT (без проверки подписи)
        val parts = accessToken.split(".")
        if (parts.size != 3) {
            throw IllegalArgumentException("Invalid token format")
        }
        val decodedPayload = String(Base64.getUrlDecoder().decode(parts[1]))
        val claims: Map<String, Any?> = objectMapper.readValue(decodedPayload, Map::class.java) as Map<String, Any?>
        // Возвращаем только нужные поля
        val userInfo = mapOf(
            "sub" to claims["sub"],
            "email" to claims["email"],
            "name" to claims["name"],
            "preferred_username" to claims["preferred_username"]
        )
        return userInfo
    }
}


// Extension function to convert entity to DTO
fun ReportEntity.toDto() = ReportDto(
    clientId = this.clientId,
    date = this.date,
    totalUsageSeconds = this.totalUsage,
    averageBattery = this.avgBattery,
    totalSteps = this.stepsTotal,
    errorCount = this.errorCount,
    sessionCount = this.sessionsCount,
    lastFirmware = this.lastFirmware,
    fullName = this.fullName,
    age = this.age,
    gender = this.gender,
    region = this.region,
    registrationDate = this.registrationDate,
    prostheticModel = this.prostheticModel
)