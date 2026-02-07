package ask.example.yandex.architecture.sprint9.bionicpro.auth.model

import org.springframework.security.oauth2.core.OAuth2AccessToken

/**
 * Модель данных для хранения токенов сессии пользователя.
 *
 * Содержит access token и refresh token, используемые для аутентификации и обновления сессии.
 * Класс является изменяемым (mutable), что позволяет обновлять токены без создания нового экземпляра.
 *
 * @property accessToken текущий OAuth2 access token
 * @property refreshToken текущий refresh token в виде строки
 */
data class SessionTokens(
    var accessToken: OAuth2AccessToken,
    var refreshToken: String
) {
    /**
     * Обновляет значения токенов сессии на новые.
     *
     * Метод используется, например, при обновлении access и refresh токенов через OAuth2-провайдер.
     *
     * @param newAccessToken новый access token, полученный от провайдера авторизации
     * @param newRefreshToken новый refresh token (может совпадать или отличаться от предыдущего)
     */
    fun updateTokens(newAccessToken: OAuth2AccessToken, newRefreshToken: String) {
        this.accessToken = newAccessToken
        this.refreshToken = newRefreshToken
    }
}