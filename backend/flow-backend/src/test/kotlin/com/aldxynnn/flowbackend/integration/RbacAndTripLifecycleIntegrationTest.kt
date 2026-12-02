package com.aldxynnn.flowbackend.integration

import com.aldxynnn.flowbackend.trip.TripIssueCategory
import com.aldxynnn.flowbackend.trip.TripIssueSeverity
import com.aldxynnn.flowbackend.trip.TripIssueStatus
import com.aldxynnn.flowbackend.vehicle.MaintenanceStatus
import com.aldxynnn.flowbackend.vehicle.VehicleStatus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.time.Instant

class RbacAndTripLifecycleIntegrationTest : AbstractPostgresIntegrationTest() {

    private val tinyPngBytes = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    )

    @Test
    fun `rbac matrix enforced across all 4 roles and full trip lifecycle succeeds`() {
        val adminToken = login("admin01")["accessToken"].asText()
        val managerToken = login("manager01")["accessToken"].asText()
        val dispatcherToken = login("dispatcher01")["accessToken"].asText()
        val driver1Token = login("driver01")["accessToken"].asText()
        val driver2Token = login("driver02")["accessToken"].asText()

        // 1. RBAC on /api/users (ADMIN only)
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer $managerToken"))
            .andExpect(status().isForbidden)
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer $adminToken"))
            .andExpect(status().isOk)

        // 2. RBAC on /api/vehicles (create: ADMIN/FLEET_MANAGER; DISPATCHER & DRIVER forbidden)
        val vehiclePayload = objectMapper.writeValueAsString(
            mapOf("plateNumber" to "B 7777 FLOW", "model" to "Isuzu Elf", "type" to "Truck")
        )
        mockMvc.perform(
            post("/api/vehicles")
                .header("Authorization", "Bearer $dispatcherToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(vehiclePayload)
        ).andExpect(status().isForbidden)

        val vehicleRes = mockMvc.perform(
            post("/api/vehicles")
                .header("Authorization", "Bearer $managerToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(vehiclePayload)
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status").value("AVAILABLE"))
            .andReturn()
        val vehicleId = objectMapper.readTree(vehicleRes.response.contentAsString)["id"].asLong()

        // 3. Create Trip (=1+1 origin to also test CSV formula injection sanitization later)
        val tripPayload = objectMapper.writeValueAsString(
            mapOf(
                "origin" to "=1+1",
                "destination" to "Bandung Hub",
                "vehiclePlate" to "B 7777 FLOW",
                "driverUsername" to "driver01",
                "etaMinutes" to 90
            )
        )
        mockMvc.perform(
            post("/api/trips")
                .header("Authorization", "Bearer $dispatcherToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(tripPayload)
        ).andExpect(status().isForbidden)

        val tripRes = mockMvc.perform(
            post("/api/trips")
                .header("Authorization", "Bearer $managerToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(tripPayload)
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status").value("ASSIGNED"))
            .andReturn()
        val tripId = objectMapper.readTree(tripRes.response.contentAsString)["id"].asLong()

        // 4. Vehicle cannot change status to AVAILABLE while assigned to active trip
        mockMvc.perform(
            patch("/api/vehicles/$vehicleId/status")
                .header("Authorization", "Bearer $managerToken")
                .param("status", VehicleStatus.AVAILABLE.name)
        )
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.code").value("CONFLICT"))

        // 5. Dispatcher can reassign ASSIGNED trip
        mockMvc.perform(
            post("/api/trips/$tripId/assign")
                .header("Authorization", "Bearer $dispatcherToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("driverUsername" to "driver02")))
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.driverUsername").value("driver02"))

        // Reassign back to driver01
        mockMvc.perform(
            post("/api/trips/$tripId/assign")
                .header("Authorization", "Bearer $dispatcherToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("driverUsername" to "driver01")))
        ).andExpect(status().isOk)

        // 6. Cross-driver isolation -> driver02 receives 403
        mockMvc.perform(get("/api/trips/$tripId").header("Authorization", "Bearer $driver2Token"))
            .andExpect(status().isForbidden)
        mockMvc.perform(post("/api/trips/$tripId/start").header("Authorization", "Bearer $driver2Token"))
            .andExpect(status().isForbidden)

        // 7. driver01 cannot complete before start -> 400
        mockMvc.perform(post("/api/trips/$tripId/complete").header("Authorization", "Bearer $driver1Token"))
            .andExpect(status().isBadRequest)

        // 8. driver01 starts trip -> IN_PROGRESS; reassign now rejected
        mockMvc.perform(post("/api/trips/$tripId/start").header("Authorization", "Bearer $driver1Token"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status").value("IN_PROGRESS"))

        mockMvc.perform(
            post("/api/trips/$tripId/assign")
                .header("Authorization", "Bearer $dispatcherToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("driverUsername" to "driver02")))
        ).andExpect(status().isBadRequest)

        // 9. GPS tracking + polyline route
        mockMvc.perform(
            post("/api/trips/$tripId/location")
                .header("Authorization", "Bearer $driver1Token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("latitude" to -6.2000, "longitude" to 106.8166)))
        ).andExpect(status().isOk)

        mockMvc.perform(
            post("/api/trips/$tripId/location")
                .header("Authorization", "Bearer $driver1Token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("latitude" to -6.2100, "longitude" to 106.8266)))
        ).andExpect(status().isOk)

        val routeRes = mockMvc.perform(get("/api/trips/$tripId/route").header("Authorization", "Bearer $dispatcherToken"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.pointCount").value(2))
            .andReturn()
        val routeJson = objectMapper.readTree(routeRes.response.contentAsString)
        assertTrue(routeJson["totalDistanceMeters"].asDouble() > 1000.0)

        // 10. Trip issue report + dispatcher resolution
        val issueRes = mockMvc.perform(
            post("/api/trips/$tripId/issues")
                .header("Authorization", "Bearer $driver1Token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        mapOf(
                            "category" to TripIssueCategory.TRAFFIC_DELAY.name,
                            "severity" to TripIssueSeverity.MEDIUM.name,
                            "description" to "Toll gate congestion",
                            "latitude" to -6.21,
                            "longitude" to 106.82
                        )
                    )
                )
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status").value("OPEN"))
            .andReturn()
        val issueId = objectMapper.readTree(issueRes.response.contentAsString)["id"].asLong()

        mockMvc.perform(
            patch("/api/trips/$tripId/issues/$issueId")
                .header("Authorization", "Bearer $dispatcherToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        mapOf("status" to TripIssueStatus.RESOLVED.name, "resolutionNote" to "Rerouted via arterial road")
                    )
                )
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status").value("RESOLVED"))

        // 11. POD multipart upload + photo download (and driver02 forbidden)
        val photoPart = MockMultipartFile("photo", "pod.png", "image/png", tinyPngBytes)
        mockMvc.perform(
            multipart("/api/trips/$tripId/pod")
                .file(photoPart)
                .param("recipientName", "Budi Santoso")
                .param("notes", "Left at warehouse gate 2")
                .param("latitude", "-6.21")
                .param("longitude", "106.8266")
                .header("Authorization", "Bearer $driver1Token")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.recipientName").value("Budi Santoso"))
            .andExpect(jsonPath("$.hasPhoto").value(true))

        mockMvc.perform(get("/api/trips/$tripId/pod/photo").header("Authorization", "Bearer $driver2Token"))
            .andExpect(status().isForbidden)

        mockMvc.perform(get("/api/trips/$tripId/pod/photo").header("Authorization", "Bearer $managerToken"))
            .andExpect(status().isOk)
            .andExpect(content().contentType(MediaType.IMAGE_PNG))
            .andExpect(content().bytes(tinyPngBytes))

        // 12. Complete trip -> frees vehicle to AVAILABLE; cancel completed trip -> 409
        mockMvc.perform(post("/api/trips/$tripId/complete").header("Authorization", "Bearer $driver1Token"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status").value("COMPLETED"))

        mockMvc.perform(
            post("/api/trips/$tripId/cancel")
                .header("Authorization", "Bearer $adminToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}")
        ).andExpect(status().isConflict)

        // 13. Vehicle maintenance schedule lifecycle
        val maintRes = mockMvc.perform(
            post("/api/vehicles/$vehicleId/maintenance")
                .header("Authorization", "Bearer $managerToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        mapOf(
                            "title" to "10,000km oil change",
                            "description" to "Routine service",
                            "scheduledAt" to Instant.now().toString(),
                            "status" to MaintenanceStatus.IN_PROGRESS.name
                        )
                    )
                )
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
            .andReturn()
        val maintId = objectMapper.readTree(maintRes.response.contentAsString)["id"].asLong()

        mockMvc.perform(
            patch("/api/vehicles/$vehicleId/maintenance/$maintId")
                .header("Authorization", "Bearer $managerToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("status" to MaintenanceStatus.COMPLETED.name)))
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status").value("COMPLETED"))

        // 14. CSV Export (neutralizes formula injection) & Dashboard Summary
        val csvRes = mockMvc.perform(
            get("/api/trips/export")
                .header("Authorization", "Bearer $dispatcherToken")
                .param("status", "COMPLETED")
        )
            .andExpect(status().isOk)
            .andReturn()
        val csvBody = csvRes.response.contentAsString
        assertTrue(csvBody.contains("\"'=1+1\""), "Expected formula injection neutralization in CSV: $csvBody")
        assertTrue(csvBody.contains("B 7777 FLOW"))

        mockMvc.perform(get("/api/dashboard/summary").header("Authorization", "Bearer $dispatcherToken"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.completedTrips").value(1))
            .andExpect(jsonPath("$.availableVehicles").value(1))

        // 15. Audit Logs (ADMIN & FLEET_MANAGER allowed; DISPATCHER & DRIVER forbidden)
        mockMvc.perform(get("/api/audit-logs").header("Authorization", "Bearer $dispatcherToken"))
            .andExpect(status().isForbidden)

        val auditRes = mockMvc.perform(
            get("/api/audit-logs")
                .header("Authorization", "Bearer $adminToken")
                .param("page", "0")
                .param("size", "20")
        )
            .andExpect(status().isOk)
            .andReturn()
        val auditJson = objectMapper.readTree(auditRes.response.contentAsString)
        assertTrue(auditJson["totalElements"].asLong() >= 5L)
        assertEquals(0, auditJson["page"].asInt())
    }
}
