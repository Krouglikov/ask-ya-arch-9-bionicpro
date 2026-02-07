package ask.example.yandex.architecture.sprint9.bionicpro.auth.config

import ask.example.yandex.architecture.sprint9.bionicpro.auth.SessionRotationFilter
import ask.example.yandex.architecture.sprint9.bionicpro.auth.client.CustomTokenResponseClient
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.CorsConfigurationSource
import org.springframework.web.cors.UrlBasedCorsConfigurationSource

@Configuration
@EnableWebSecurity
open class SecurityConfig(
    @Value("\${auth.server.issuer-url}") private val authServerMetadataUrl: String,
    @Value("\${auth.service.client-id}") private val clientId: String
) {

    @Bean
    open fun corsConfigurationSource(): CorsConfigurationSource {
        val config = CorsConfiguration()
        config.allowedOrigins = listOf("http://localhost:3000", "*")
        config.allowedMethods = listOf("GET", "POST", "OPTIONS")
        config.allowedHeaders = listOf("*")
        config.allowCredentials = true

        val source = UrlBasedCorsConfigurationSource()
        source.registerCorsConfiguration("/**", config)
        return source
    }

    @Bean
    open fun filterChain(http: HttpSecurity): SecurityFilterChain {
        http
            .csrf { it.disable() }
            .cors { it.configurationSource(corsConfigurationSource()) }
            .sessionManagement { session ->
                session
                    .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                    .maximumSessions(1)
                    .expiredUrl("/login")
            }
            .authorizeHttpRequests { authz ->
                authz
                    .requestMatchers("/my-login", "/my-callback", "/logout", "/api/auth/status").permitAll()
                    .anyRequest().authenticated()
            }
            .oauth2Login { oauth2 ->
                oauth2
                    // Настройка точки входа для начала процесса OAuth2 авторизации
                    .authorizationEndpoint { endpoint ->
                        // Базовый URL, по которому клиент (браузер) будет переходить, чтобы начать вход
                        // Например: при переходе на /oauth2/authorize система поймёт, что нужно начать OAuth2
                        endpoint.baseUri("/oauth2/authorize") // по умолчанию в Spring Security
                    }

                    // Настройка точки перенаправления (callback), куда придёт ответ от OAuth-провайдера
                    // Например: после входа через Yandex пользователь попадает на /callback?code=...
                    .redirectionEndpoint { endpoint ->
                        // Spring будет слушать этот путь для получения кода авторизации
                        endpoint.baseUri("/callback")
                        // По умолчанию Spring ожидает /login/oauth2/code/{registrationId}
                        // Но здесь может быть кастомизация — зависит от реализации
                    }

                    // Настройка конечной точки для получения access token
                    // После получения кода, приложение отправляет его на tokenEndpoint, чтобы получить токен
                    .tokenEndpoint { endpoint ->
                        // Используем кастомный клиент для обмена кода на токен
                        // Потому что, например, Yandex может требовать нестандартные заголовки или параметры
                        endpoint.accessTokenResponseClient(customAccessTokenResponseClient())
                        // customAccessTokenResponseClient() — это ваша функция/бин,
                        // которая создаёт специальный WebClient или RestOperations
                        // для корректного общения с провайдером (например, добавляет заголовки)
                    }
            }
            .addFilterBefore(SessionRotationFilter(), UsernamePasswordAuthenticationFilter::class.java)

        return http.build()
    }

    @Bean
    open fun customAccessTokenResponseClient(): OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> {
        return CustomTokenResponseClient()
    }
}