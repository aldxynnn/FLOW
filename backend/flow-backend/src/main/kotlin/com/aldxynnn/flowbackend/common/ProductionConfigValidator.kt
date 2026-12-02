package com.aldxynnn.flowbackend.common

import jakarta.annotation.PostConstruct
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Profile
import org.springframework.core.env.Environment
import org.springframework.stereotype.Component
import java.nio.charset.StandardCharsets

@Component
@Profile("prod")
class ProductionConfigValidator(
    @Value("\${spring.datasource.url:}") private val dbUrl: String,
    @Value("\${spring.datasource.username:}") private val dbUsername: String,
    @Value("\${spring.datasource.password:}") private val dbPassword: String,
    @Value("\${flow.jwt.secret:}") private val jwtSecret: String,
    @Value("\${flow.cors.allowed-origins:}") private val corsAllowedOrigins: String,
    @Value("\${flow.websocket.allowed-origins:}") private val wsAllowedOrigins: String,
    private val environment: Environment
) {
    @PostConstruct
    fun validate() {
        check(dbUrl.isNotBlank()) { "Production DB_URL must be configured" }
        check(dbUsername.isNotBlank()) { "Production DB_USERNAME must be configured" }

        val trimmedDbPassword = dbPassword.trim()
        check(trimmedDbPassword.isNotEmpty()) { "Production DB_PASSWORD must be configured" }
        check(trimmedDbPassword.lowercase() !in WEAK_PASSWORDS) {
            "Production DB_PASSWORD must not use a default or weak placeholder value"
        }

        val trimmedJwt = jwtSecret.trim()
        check(trimmedJwt.isNotEmpty()) { "Production JWT_SECRET must be configured" }
        check(trimmedJwt.toByteArray(StandardCharsets.UTF_8).size >= 32) {
            "Production JWT_SECRET must be at least 32 bytes"
        }
        val lowerJwt = trimmedJwt.lowercase()
        check(FORBIDDEN_JWT_SUBSTRINGS.none { lowerJwt.contains(it) }) {
            "Production JWT_SECRET must not use a development or placeholder value"
        }

        validateOrigins("FLOW_CORS_ALLOWED_ORIGINS", corsAllowedOrigins)
        validateOrigins("FLOW_WEBSOCKET_ALLOWED_ORIGINS", wsAllowedOrigins)

        val bootstrapUser = environment.getProperty("FLOW_BOOTSTRAP_ADMIN_USERNAME")?.trim().orEmpty()
        val bootstrapPass = environment.getProperty("FLOW_BOOTSTRAP_ADMIN_PASSWORD")?.trim().orEmpty()
        check(bootstrapUser.isEmpty() && bootstrapPass.isEmpty()) {
            "Static bootstrap admin credentials (FLOW_BOOTSTRAP_ADMIN_*) must not be set in the prod profile"
        }
    }

    private fun validateOrigins(name: String, raw: String) {
        val origins = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        check(origins.isNotEmpty()) { "Production $name must be configured" }
        check(origins.none { it == "*" || it.contains('*') }) {
            "Production $name must not contain wildcard '*'"
        }
    }

    companion object {
        private val WEAK_PASSWORDS = setOf(
            "change-me",
            "changeme",
            "password",
            "postgres",
            "admin",
            "123456",
            "secret"
        )

        private val FORBIDDEN_JWT_SUBSTRINGS = listOf(
            "change-me",
            "replace-with",
            "local-dev",
            "dev-secret",
            "example"
        )
    }
}
