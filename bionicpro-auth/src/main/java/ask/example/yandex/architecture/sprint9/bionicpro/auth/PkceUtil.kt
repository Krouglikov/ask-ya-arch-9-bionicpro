package ask.example.yandex.architecture.sprint9.bionicpro.auth

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.*
import java.util.Base64.getEncoder

object PkceUtil {
    private val secureRandom = SecureRandom()

    fun generateCodeVerifier(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return getEncoder().encodeToString(bytes)
            .replace("+", "-")
            .replace("/", "_")
            .replace("=", "")
            .substring(0, 43)
    }

    fun generateCodeChallenge(codeVerifier: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest(codeVerifier.toByteArray(StandardCharsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }
}