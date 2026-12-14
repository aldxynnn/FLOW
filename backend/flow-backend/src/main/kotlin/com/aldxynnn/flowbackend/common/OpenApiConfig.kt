package com.aldxynnn.flowbackend.common

import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.info.Info
import io.swagger.v3.oas.models.security.SecurityRequirement
import io.swagger.v3.oas.models.security.SecurityScheme
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class OpenApiConfig {

    @Bean
    fun flowOpenApi(): OpenAPI = OpenAPI()
        .info(
            Info()
                .title("FLOW — Fleet Dispatch & Driver Operations API")
                .version("2.2.0")
                .description("REST & WebSocket API for offline-first Android driver sync, real-time fleet dispatch, PostGIS geofencing, POD integrity & optional Vision audit, driver safety telematics, SHA-256 hash-chained audit logs, and zero-PII customer tracking links.")
        )
        .components(
            Components().addSecuritySchemes(
                "bearerAuth",
                SecurityScheme()
                    .type(SecurityScheme.Type.HTTP)
                    .scheme("bearer")
                    .bearerFormat("JWT")
            )
        )
        .addSecurityItem(SecurityRequirement().addList("bearerAuth"))
}
