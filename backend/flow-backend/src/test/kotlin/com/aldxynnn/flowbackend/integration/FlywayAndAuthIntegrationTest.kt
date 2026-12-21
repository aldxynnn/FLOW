package com.aldxynnn.flowbackend.integration

import com.aldxynnn.flowbackend.auth.WebSocketTicketService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

class FlywayAndAuthIntegrationTest : AbstractPostgresIntegrationTest() {

    @Autowired
    private lateinit var ticketService: WebSocketTicketService

    @Test
    fun `flyway applied V1 through V10 cleanly in postgis postgres`() {
        val versions = jdbcTemplate.queryForList(
            "SELECT version FROM flyway_schema_history WHERE success = true ORDER BY installed_rank",
            String::class.java
        )
        val expected = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "10")
        assertTrue(versions.containsAll(expected), "Expected Flyway versions $expected but got: $versions")
    }

    @Test
    fun `refresh token rotation, reuse detection, logout, and disable-user revocation work end-to-end`() {
        val loginJson = login("driver01")
        val access1 = loginJson["accessToken"].asText()
        val refresh1 = loginJson["refreshToken"].asText()
        assertTrue(loginJson["expiresIn"].asLong() > 0)

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer $access1"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.username").value("driver01"))
            .andExpect(jsonPath("$.role").value("DRIVER"))

        // Rotate refresh token
        val rotateResult = mockMvc.perform(
            post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("refreshToken" to refresh1)))
        )
            .andExpect(status().isOk)
            .andReturn()
        val rotatedJson = objectMapper.readTree(rotateResult.response.contentAsString)
        val refresh2 = rotatedJson["refreshToken"].asText()
        assertNotEquals(refresh1, refresh2)

        // Reuse old refresh1 -> triggers family revocation
        mockMvc.perform(
            post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("refreshToken" to refresh1)))
        )
            .andExpect(status().isUnauthorized)
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))

        // Newer refresh2 in the same family must now also be revoked
        mockMvc.perform(
            post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("refreshToken" to refresh2)))
        )
            .andExpect(status().isUnauthorized)

        val reuseAuditCount = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM audit_logs WHERE action = 'AUTH_REFRESH_REUSE_DETECTED' AND actor_username = 'driver01'",
            Long::class.java
        ) ?: 0L
        assertTrue(reuseAuditCount >= 1L)

        // New login then explicit logout revokes refresh token
        val secondLogin = login("driver01")
        val access2 = secondLogin["accessToken"].asText()
        val refresh3 = secondLogin["refreshToken"].asText()

        mockMvc.perform(
            post("/api/auth/logout")
                .header("Authorization", "Bearer $access2")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("refreshToken" to refresh3)))
        ).andExpect(status().isNoContent)

        mockMvc.perform(
            post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("refreshToken" to refresh3)))
        ).andExpect(status().isUnauthorized)

        // Admin disables driver01 -> immediately revokes refresh token & blocks access token
        val adminToken = login("admin01")["accessToken"].asText()
        val driverLogin = login("driver01")
        val driverAccess = driverLogin["accessToken"].asText()
        val driverRefresh = driverLogin["refreshToken"].asText()
        val driverId = requireNotNull(userRepository.findByUsername("driver01")?.id)

        mockMvc.perform(
            patch("/api/users/$driverId/enabled")
                .header("Authorization", "Bearer $adminToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("enabled" to false)))
        ).andExpect(status().isOk)

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer $driverAccess"))
            .andExpect(status().isUnauthorized)

        mockMvc.perform(
            post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("refreshToken" to driverRefresh)))
        ).andExpect(status().isUnauthorized)
    }

    @Test
    fun `ws ticket is single use, openapi and actuator rbac work, and errors follow standard format`() {
        val adminToken = login("admin01")["accessToken"].asText()
        val driverToken = login("driver01")["accessToken"].asText()

        // Single-use WS ticket
        val ticketRes = mockMvc.perform(
            post("/api/auth/ws-ticket").header("Authorization", "Bearer $driverToken")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.ticket").isNotEmpty)
            .andReturn()
        val ticket = objectMapper.readTree(ticketRes.response.contentAsString)["ticket"].asText()
        assertNotNull(ticketService.consume(ticket))
        assertNull(ticketService.consume(ticket))

        // OpenAPI & Swagger UI are disabled by default unless OPENAPI_ENABLED=true
        mockMvc.perform(get("/v3/api-docs"))
            .andExpect(status().isNotFound)
        mockMvc.perform(get("/swagger-ui.html"))
            .andExpect(status().isNotFound)

        // Actuator health is public, metrics requires ADMIN only
        mockMvc.perform(get("/actuator/health"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status").value("UP"))

        mockMvc.perform(get("/actuator/metrics"))
            .andExpect(status().isUnauthorized)
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
            .andExpect(jsonPath("$.path").value("/actuator/metrics"))

        mockMvc.perform(get("/actuator/metrics").header("Authorization", "Bearer $driverToken"))
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.code").value("FORBIDDEN"))

        mockMvc.perform(get("/actuator/metrics").header("Authorization", "Bearer $adminToken"))
            .andExpect(status().isOk)

        // Standardized 400 validation error with fieldErrors
        mockMvc.perform(
            post("/api/trips")
                .header("Authorization", "Bearer $adminToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("origin" to "", "destination" to "", "vehiclePlate" to "", "driverUsername" to "")))
        )
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
            .andExpect(jsonPath("$.fieldErrors").isArray)
            .andExpect(jsonPath("$.path").value("/api/trips"))

        // Standardized 404 error
        mockMvc.perform(get("/api/trips/999999").header("Authorization", "Bearer $adminToken"))
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.code").value("NOT_FOUND"))
    }
}
