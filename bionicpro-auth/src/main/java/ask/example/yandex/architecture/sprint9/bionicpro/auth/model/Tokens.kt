package ask.example.yandex.architecture.sprint9.bionicpro.auth.model

import org.springframework.security.oauth2.core.OAuth2AccessToken

data class Tokens(
    val accessToken: OAuth2AccessToken,
    val refreshToken: String
)