package com.aldxynnn.flowbackend.auth

import com.aldxynnn.flowbackend.common.ApiError
import com.aldxynnn.flowbackend.common.ratelimit.RateLimitFilter
import com.aldxynnn.flowbackend.common.ratelimit.RateLimitService
import com.fasterxml.jackson.databind.ObjectMapper
import io.micrometer.core.instrument.MeterRegistry
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.core.userdetails.User
import org.springframework.security.core.userdetails.UserDetailsService
import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.CorsConfigurationSource
import org.springframework.web.cors.UrlBasedCorsConfigurationSource
import java.time.Instant

@Configuration
@EnableMethodSecurity
class SecurityConfig(
    private val jwtAuthFilter: JwtAuthFilter,
    private val objectMapper: ObjectMapper,
    private val rateLimitService: RateLimitService,
    private val meterRegistry: MeterRegistry,
    @Value("\${flow.cors.allowed-origins}") private val corsAllowedOrigins: String
) {

    @Bean
    fun passwordEncoder(): PasswordEncoder =
        BCryptPasswordEncoder()

    @Bean
    fun userDetailsService(userRepository: UserRepository): UserDetailsService =
        UserDetailsService { username ->
            val user = userRepository.findByUsername(username)
                ?: throw UsernameNotFoundException("User not found: $username")

            User.withUsername(user.username)
                .password(user.passwordHash)
                .roles(user.role.name)
                .disabled(!user.enabled)
                .build()
        }

    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain =
        http
            .csrf { it.disable() }
            .cors { }
            .headers { headers ->
                headers.referrerPolicy { it.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER) }
                headers.frameOptions { it.deny() }
            }
            .sessionManagement {
                it.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            }
            .exceptionHandling { ex ->
                ex.authenticationEntryPoint { request, response, _ ->
                    writeSecurityError(
                        request = request,
                        response = response,
                        status = HttpStatus.UNAUTHORIZED,
                        code = "UNAUTHORIZED",
                        message = "Authentication is required to access this resource"
                    )
                }
                ex.accessDeniedHandler { request, response, _ ->
                    writeSecurityError(
                        request = request,
                        response = response,
                        status = HttpStatus.FORBIDDEN,
                        code = "FORBIDDEN",
                        message = "You do not have permission to access this resource"
                    )
                }
            }
            .authorizeHttpRequests { auth ->
                auth
                    .requestMatchers(
                        "/api/auth/login",
                        "/api/auth/refresh",
                        "/api/auth/logout",
                        "/api/health",
                        "/api/public/track/**",
                        // Ephemeral Phone-as-a-Truck bridge endpoints validate HMAC-signed 30m pairing tokens.
                        "/api/driver-bridge/live/**",
                        "/actuator/health",
                        "/actuator/health/**",
                        "/v3/api-docs/**",
                        "/swagger-ui.html",
                        "/swagger-ui/**",
                        "/error",
                        // WebSocket handshakes authenticate via single-use tickets in OpsWebSocketConfig.
                        "/ws/**"
                    )
                    .permitAll()
                    .requestMatchers(HttpMethod.OPTIONS, "/**")
                    .permitAll()
                    // Detailed operational telemetry is restricted to administrators only.
                    .requestMatchers("/actuator/**")
                    .hasRole("ADMIN")
                    .anyRequest()
                    .authenticated()
            }
            .addFilterBefore(
                RateLimitFilter(rateLimitService, objectMapper, meterRegistry),
                UsernamePasswordAuthenticationFilter::class.java
            )
            .addFilterBefore(
                jwtAuthFilter,
                UsernamePasswordAuthenticationFilter::class.java
            )
            .build()

    private fun writeSecurityError(
        request: HttpServletRequest,
        response: HttpServletResponse,
        status: HttpStatus,
        code: String,
        message: String
    ) {
        response.status = status.value()
        response.contentType = MediaType.APPLICATION_JSON_VALUE
        val body = ApiError(
            timestamp = Instant.now(),
            status = status.value(),
            error = status.reasonPhrase,
            code = code,
            message = message,
            path = request.requestURI
        )
        response.writer.write(objectMapper.writeValueAsString(body))
    }

    @Bean
    fun corsConfigurationSource(): CorsConfigurationSource {
        val origins = corsAllowedOrigins
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val config = CorsConfiguration().apply {
            allowedOrigins = origins

            allowedMethods = listOf(
                "GET",
                "POST",
                "PUT",
                "PATCH",
                "DELETE",
                "OPTIONS"
            )

            allowedHeaders = listOf(
                "Authorization",
                "Content-Type",
                "Idempotency-Key"
            )

            exposedHeaders = listOf(
                "Retry-After",
                RateLimitFilter.HEADER_LIMIT,
                RateLimitFilter.HEADER_REMAINING,
                "Content-Disposition"
            )

            allowCredentials = true
            maxAge = 3600L
        }

        return UrlBasedCorsConfigurationSource().apply {
            registerCorsConfiguration("/**", config)
        }
    }
}
