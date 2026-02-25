package ask.example.yandex.architecture.sprint9.bionicpro.auth

import ask.example.yandex.architecture.sprint9.bionicpro.auth.model.SessionTokens
import org.slf4j.LoggerFactory
import org.springframework.security.crypto.encrypt.Encryptors
import org.springframework.security.crypto.encrypt.TextEncryptor
import org.springframework.security.oauth2.core.OAuth2AccessToken
import java.util.concurrent.ConcurrentHashMap

/**
 * Потокобезопасное хранилище сессионных токенов с поддержкой шифрования refresh_token.
 *
 * Предоставляет зашифрованное хранение `refresh_token` в оперативной памяти. Используется
 * [ConcurrentHashMap] для потокобезопасности, а шифрование реализовано через [Encryptors].
 *
 * ### Защита данных:
 * - `refresh_token` шифруется перед сохранением и расшифровывается при извлечении.
 * - Шифрование симметричное (AES), на основе пароля и "соль" (salt).
 * - Ключ шифрования должен быть строго конфиденциальным и задаваться через окружение.
 *
 * ⚠️ ВНИМАНИЕ: Для production-среды используйте надёжные источники ключей (например, HashiCorp Vault),
 * переменные окружения или секреты Kubernetes. Не храните ключ прямо в коде!
 */
object TokenStore {
    // Пример: вынести в application.yml или env-переменные
    private const val ENCRYPTION_PASSWORD = "strongEncryptionPassword" // должен быть длинным и случайным
    private const val ENCRYPTION_SALT = "4567890123456789" // 16 символов, статическая соль (лучше использовать random per app start)

    private val textEncryptor: TextEncryptor = Encryptors.text(ENCRYPTION_PASSWORD, ENCRYPTION_SALT)
    private val store = ConcurrentHashMap<String, EncryptedSessionTokens>()
    private val log = LoggerFactory.getLogger(javaClass)

    /**
     * Сохраняет токены сессии, предварительно шифруя refresh_token.
     *
     * @param sessionId уникальный идентификатор сессии
     * @param tokens объект [SessionTokens], содержащий токены
     */
    fun saveSession(sessionId: String, tokens: SessionTokens) {
        val encryptedRefreshToken = textEncryptor.encrypt(tokens.refreshToken)
        store[sessionId] = EncryptedSessionTokens(tokens.accessToken, encryptedRefreshToken)
    }

    /**
     * Возвращает оригинальные [SessionTokens], расшифровывая refresh_token.
     *
     * @param sessionId уникальный идентификатор сессии
     * @return [SessionTokens] при успехе, `null` если сессия не найдена или расшифровка провалена
     */
    fun getSession(sessionId: String): SessionTokens? {
        val encrypted = store[sessionId] ?: return null
        return try {
            val decryptedRefreshToken = textEncryptor.decrypt(encrypted.encryptedRefreshToken)
            SessionTokens(encrypted.accessToken, decryptedRefreshToken)
        } catch (ex: Exception) {
            // Логировать попытку взлома или повреждение данных
            log.warn("Ошибка расшифровки токена для сессии $sessionId: ${ex.message}")
            null
        }
    }

    /**
     * Удаляет сессию по идентификатору.
     *
     * @param sessionId уникальный идентификатор сессии
     */
    fun deleteSession(sessionId: String) {
        store.remove(sessionId)
    }

    /**
     * Внутренняя модель для хранения зашифрованного refresh_token.
     */
    private data class EncryptedSessionTokens(
        val accessToken: OAuth2AccessToken,
        val encryptedRefreshToken: String
    )
}