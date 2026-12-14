package com.aldxynnn.flowbackend.integration

import com.aldxynnn.flowbackend.auth.Role
import com.aldxynnn.flowbackend.auth.User
import com.aldxynnn.flowbackend.auth.UserRepository
import com.aldxynnn.flowbackend.common.ratelimit.RateLimitService
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.BeforeEach
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(PostgresTestContainerConfig::class)
@TestPropertySource(
    properties = [
        "flow.jwt.secret=testcontainers-integration-secret-key-at-least-32-bytes-long",
        "flow.storage.pod-dir=\${java.io.tmpdir}/flow-pod-test"
    ]
)
abstract class AbstractPostgresIntegrationTest {

    @Autowired
    protected lateinit var mockMvc: MockMvc

    @Autowired
    protected lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    protected lateinit var userRepository: UserRepository

    @Autowired
    protected lateinit var passwordEncoder: PasswordEncoder

    @Autowired
    protected lateinit var objectMapper: ObjectMapper

    @Autowired
    protected lateinit var rateLimitService: RateLimitService

    @BeforeEach
    fun cleanAndSeedDatabase() {
        rateLimitService.reset()
        jdbcTemplate.execute(
            "TRUNCATE TABLE geofence_events, geofences, telemetry_idempotency_keys, driver_safety_profiles, pod_verifications, audit_logs, trip_issues, trip_pods, trip_locations, trips, vehicle_maintenance_logs, vehicles, refresh_tokens, users RESTART IDENTITY CASCADE"
        )
        seedUser("admin01", Role.ADMIN)
        seedUser("manager01", Role.FLEET_MANAGER)
        seedUser("dispatcher01", Role.DISPATCHER)
        seedUser("driver01", Role.DRIVER)
        seedUser("driver02", Role.DRIVER)
    }

    protected fun seedUser(username: String, role: Role, enabled: Boolean = true): User =
        userRepository.save(
            User(
                username = username,
                passwordHash = requireNotNull(passwordEncoder.encode(DEFAULT_PASSWORD)),
                role = role,
                enabled = enabled
            )
        )

    protected fun login(username: String, password: String = DEFAULT_PASSWORD): JsonNode {
        val body = objectMapper.writeValueAsString(mapOf("username" to username, "password" to password))
        val mvcResult = mockMvc.perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
        )
            .andExpect(status().isOk)
            .andReturn()
        return objectMapper.readTree(mvcResult.response.contentAsString)
    }

    companion object {
        const val DEFAULT_PASSWORD = "Password123!"
    }
}
