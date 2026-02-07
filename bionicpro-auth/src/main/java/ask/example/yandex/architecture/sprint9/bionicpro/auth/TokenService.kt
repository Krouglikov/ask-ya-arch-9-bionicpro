package ask.example.yandex.architecture.sprint9.bionicpro.auth

import ask.example.yandex.architecture.sprint9.bionicpro.auth.model.Tokens
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientId
import org.springframework.security.oauth2.core.OAuth2AccessToken
import org.springframework.stereotype.Service
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.client.RestTemplate
import java.time.Instant

@Service
class TokenService(
    @Value("\${auth.server.token-url}") private val tokenUri : String,
    @Value("\${auth.service.url}") private val authServiceUrl : String,
    @Value("\${auth.service.client-id}") private val clientId: String,
    @Value("\${auth.service.client-secret}") private val clientSecret: String,
) {

    val log = LoggerFactory.getLogger(TokenService::class.java)

    fun exchangeCodeForTokens(code: String, codeVerifier: String): Tokens {
        val params = LinkedMultiValueMap<String, String>().apply {
            add("grant_type", "authorization_code")
            add("client_id", clientId)
            add("client_secret", clientSecret)
            add("code", code)
            // NB! должен совпадать с redirect_uri в запросе на авторизацию, иначе не выйдет авторизоваться
            add("redirect_uri", "$authServiceUrl/my-callback")
            add("code_verifier", codeVerifier)
        }
        return fetchTokens(params)
    }

    fun refreshTokens(refreshToken: String): Tokens {
        val params = LinkedMultiValueMap<String, String>().apply {
            add("grant_type", "refresh_token")
            add("client_id", clientId)
            add("client_secret", clientSecret)
            add("refresh_token", refreshToken)
        }
        return fetchTokens(params)
    }

    private fun fetchTokens(params: LinkedMultiValueMap<String, String>): Tokens {
        val rest = RestTemplate()
        val headers = HttpHeaders().apply {
            contentType = MediaType.APPLICATION_FORM_URLENCODED
        }
        val entity = HttpEntity(params, headers)
        log.debug("Fetching tokens from $tokenUri")
        val response = try {
            rest.postForEntity(tokenUri, entity, Map::class.java)
        } catch (e: Exception) {
            log.warn("Error fetching tokens", e)
            throw e
        }
        val body = response.body ?: throw RuntimeException("Empty token response")
        val accessToken = body["access_token"] as String
        val refreshToken = body["refresh_token"] as String
        val expiresIn = (body["expires_in"] as Number).toInt()
        val token = object : OAuth2AccessToken(
            TokenType.BEARER,
            accessToken,
            Instant.now(),
            Instant.now().plusSeconds(expiresIn.toLong())
        ) {}
        return Tokens(token, refreshToken)
    }
}