package com.aldxynnn.flowbackend.coldchain

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.geofence.GeofenceResponse
import com.aldxynnn.flowbackend.geofence.GeofenceService
import com.aldxynnn.flowbackend.geofence.GeofenceZoneType
import com.aldxynnn.flowbackend.geofence.NearestGeofenceRecommendation
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import com.fasterxml.jackson.databind.ObjectMapper
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import java.time.Instant

@ExtendWith(MockitoExtension::class)
class ColdChainAnomalyServiceTest {

    @Mock
    lateinit var geofenceService: GeofenceService

    @Mock
    lateinit var auditService: AuditService

    private val broadcastedEvents = mutableListOf<Pair<String, Any>>()
    private val recordingBroadcaster = object : OpsEventBroadcaster(ObjectMapper()) {
        override fun broadcast(type: String, data: Any) {
            broadcastedEvents += type to data
        }
    }

    private val meterRegistry = SimpleMeterRegistry()
    private lateinit var service: ColdChainAnomalyService

    @BeforeEach
    fun setUp() {
        broadcastedEvents.clear()
        service = ColdChainAnomalyService(
            geofenceService = geofenceService,
            broadcaster = recordingBroadcaster,
            auditService = auditService,
            meterRegistry = meterRegistry
        )
    }

    @Test
    fun `triggers THERMAL_EXCURSION above 8C with spoilage ETA and nearest COLD_STORAGE recommendation`() {
        `when`(
            geofenceService.findNearestActiveByType(-6.35, 107.30, GeofenceZoneType.COLD_STORAGE)
        ).thenReturn(
            NearestGeofenceRecommendation(
                geofenceId = 2L,
                name = "Cikarang Cold Storage",
                zoneType = GeofenceZoneType.COLD_STORAGE,
                distanceKm = 16.4,
                centerLat = -6.315,
                centerLng = 107.160
            )
        )

        val alerts = service.evaluateTelemetry(
            subjectId = "SIM-01",
            vehiclePlate = "B 9200 FLW",
            tripCode = "SIM-TRP-001",
            isColdChain = true,
            latitude = -6.35,
            longitude = 107.30,
            cargoTempCelsius = 11.4,
            doorOpen = false,
            fuelPercent = 76.0,
            containingGeofences = emptyList(),
            forceEmit = true,
            now = Instant.parse("2026-12-08T10:15:00Z")
        )

        assertEquals(1, alerts.size)
        val alert = alerts.first()
        assertEquals(ColdChainAlertType.THERMAL_EXCURSION, alert.type)
        assertEquals(ColdChainAlertSeverity.CRITICAL, alert.severity)
        assertNotNull(alert.timeToSpoilageMinutes)
        assertTrue(alert.timeToSpoilageMinutes!! in 8..90)
        assertEquals("Cikarang Cold Storage", alert.recommendedColdStorage?.name)
        assertEquals(1, broadcastedEvents.count { it.first == "THERMAL_EXCURSION" })
    }

    @Test
    fun `triggers pharma freeze THERMAL_EXCURSION below 2C`() {
        val alerts = service.evaluateTelemetry(
            subjectId = "SIM-04",
            vehiclePlate = "D 9203 FLW",
            tripCode = "SIM-TRP-004",
            isColdChain = true,
            latitude = -6.85,
            longitude = 107.50,
            cargoTempCelsius = 0.4,
            doorOpen = false,
            fuelPercent = 84.0,
            containingGeofences = emptyList(),
            forceEmit = true
        )

        assertEquals(1, alerts.size)
        assertEquals(ColdChainAlertType.THERMAL_EXCURSION, alerts.first().type)
        assertEquals(ColdChainAlertSeverity.CRITICAL, alerts.first().severity)
        assertNotNull(alerts.first().timeToSpoilageMinutes)
        assertEquals(1, broadcastedEvents.count { it.first == "THERMAL_EXCURSION" })
    }

    @Test
    fun `triggers CARGO_THEFT_RISK when doorOpen is true outside WAREHOUSE or HUB`() {
        val alerts = service.evaluateTelemetry(
            subjectId = "SIM-02",
            vehiclePlate = "B 9201 FLW",
            tripCode = "SIM-TRP-002",
            isColdChain = false,
            latitude = -6.50,
            longitude = 107.40,
            cargoTempCelsius = null,
            doorOpen = true,
            fuelPercent = 65.0,
            containingGeofences = emptyList(),
            forceEmit = true
        )

        assertEquals(1, alerts.size)
        assertEquals(ColdChainAlertType.CARGO_THEFT_RISK, alerts.first().type)
        assertEquals(ColdChainAlertSeverity.CRITICAL, alerts.first().severity)
        assertEquals(1, broadcastedEvents.count { it.first == "CARGO_THEFT_RISK" })
    }

    @Test
    fun `suppresses CARGO_THEFT_RISK when doorOpen is true inside authorized HUB or WAREHOUSE`() {
        val now = Instant.now()
        val authorizedHub = GeofenceResponse(
            id = 1L,
            name = "Jakarta Logistics Hub",
            zoneType = GeofenceZoneType.HUB,
            active = true,
            polygon = emptyList(),
            centerLat = -6.15,
            centerLng = 106.90,
            createdBy = "demo_admin",
            createdAt = now,
            updatedAt = now
        )

        val alerts = service.evaluateTelemetry(
            subjectId = "SIM-02",
            vehiclePlate = "B 9201 FLW",
            tripCode = "SIM-TRP-002",
            isColdChain = true,
            latitude = -6.15,
            longitude = 106.90,
            cargoTempCelsius = 4.5,
            doorOpen = true,
            fuelPercent = 80.0,
            containingGeofences = listOf(authorizedHub),
            forceEmit = true,
            now = now
        )

        assertTrue(alerts.isEmpty())
        assertTrue(broadcastedEvents.isEmpty())
    }
}
