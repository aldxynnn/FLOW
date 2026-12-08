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
                .title("FLOW — Fleet & Spatial Intelligence API")
                .version("2.0.0")
                .description("REST & SSE API for 3D fleet operations, digital twin simulation, Phone-as-a-Truck QR bridge, 3-layer Vision AI POD audit, PostGIS geofencing, cold-chain telemetry, AI dispatcher tool calling, global fleet replay, SHA-256 audit ledger, and Engineering X-Ray observability.")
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
