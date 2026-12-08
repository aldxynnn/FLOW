package com.aldxynnn.flowbackend.ops

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.coldchain.ColdChainAlertEvent
import com.aldxynnn.flowbackend.coldchain.ColdChainAlertSeverity
import com.aldxynnn.flowbackend.coldchain.ColdChainAlertType
import com.aldxynnn.flowbackend.coldchain.ColdChainAnomalyService
import com.aldxynnn.flowbackend.geofence.GeofenceEvent
import com.aldxynnn.flowbackend.geofence.GeofenceEventRepository
import com.aldxynnn.flowbackend.geofence.GeofenceEventType
import com.aldxynnn.flowbackend.geofence.GeofenceZoneType
import com.aldxynnn.flowbackend.trip.Trip
import com.aldxynnn.flowbackend.trip.TripLocation
import com.aldxynnn.flowbackend.trip.TripLocationRepository
import com.aldxynnn.flowbackend.trip.TripRepository
import com.aldxynnn.flowbackend.trip.TripStatus
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.any
import org.mockito.Mockito.anyInt
import org.mockito.Mockito.anyList
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.time.Instant

class FleetReplayServiceTest {

    private lateinit var simulatorService: FleetSimulatorService
    private lateinit var tripLocationRepository: TripLocationRepository
    private lateinit var tripRepository: TripRepository
    private lateinit var geofenceEventRepository: GeofenceEventRepository
    private lateinit var coldChainAnomalyService: ColdChainAnomalyService
    private lateinit var replayService: FleetReplayService

    @BeforeEach
    fun setUp() {
        val routingService = OsrmRoutingService(
            objectMapper = com.fasterxml.jackson.databind.ObjectMapper(),
            baseUrl = "http://127.0.0.1:1",
            timeoutMs = 500L,
            externalEnabled = false
        )
        val broadcaster = mock(OpsEventBroadcaster::class.java)
        val auditService = mock(AuditService::class.java)
        tripLocationRepository = mock(TripLocationRepository::class.java)
        tripRepository = mock(TripRepository::class.java)
        geofenceEventRepository = mock(GeofenceEventRepository::class.java)
        coldChainAnomalyService = mock(ColdChainAnomalyService::class.java)

        `when`(tripLocationRepository.findAllByRecordedAtBetweenOrderByRecordedAtAsc(anyInstant(), anyInstant()))
            .thenReturn(emptyList())
        `when`(geofenceEventRepository.findAllByOccurredAtBetweenOrderByOccurredAtAsc(anyInstant(), anyInstant()))
            .thenReturn(emptyList())
        `when`(coldChainAnomalyService.listRecentAlerts(anyInt()))
            .thenReturn(emptyList())

        simulatorService = FleetSimulatorService(
            routingService = routingService,
            broadcaster = broadcaster,
            auditService = auditService,
            tripRepository = tripRepository,
            tripLocationRepository = tripLocationRepository,
            meterRegistry = SimpleMeterRegistry(),
            autoStart = false
        )

        replayService = FleetReplayService(
            simulatorService = simulatorService,
            tripLocationRepository = tripLocationRepository,
            tripRepository = tripRepository,
            geofenceEventRepository = geofenceEventRepository,
            coldChainAnomalyService = coldChainAnomalyService
        )
    }

    @Test
    fun `aggregates time-bucketed simulator snapshots and anomaly markers within window`() {
        val t0 = Instant.parse("2026-12-08T10:00:00Z")
        simulatorService.start(20)
        // Drive deterministic ticks chronologically inside [t0, t0 + 60s]
        for (i in 1..3) {
            simulatorService.tick(t0.plusSeconds(i * 10L))
        }
        simulatorService.injectHazard(
            HazardRequest(
                type = HazardType.FLOOD,
                label = "Cikampek KM 48 Flood",
                latitude = -6.3180,
                longitude = 107.1450,
                radiusMeters = 12_000.0
            ),
            now = t0.plusSeconds(35L)
        )
        for (i in 4..5) {
            simulatorService.tick(t0.plusSeconds(i * 10L))
        }
        simulatorService.stop()

        val thermalAlert = ColdChainAlertEvent(
            id = "CC-TEST-1",
            type = ColdChainAlertType.THERMAL_EXCURSION,
            severity = ColdChainAlertSeverity.CRITICAL,
            subjectId = "SIM-02",
            vehiclePlate = "B 2002 FLW",
            tripCode = "TWIN-002",
            latitude = -6.2800,
            longitude = 107.0200,
            cargoTempCelsius = 11.2,
            doorOpen = false,
            fuelPercent = 74.0,
            timeToSpoilageMinutes = 24,
            recommendedColdStorage = null,
            message = "B 2002 FLW cargo temperature exceeded 8.0°C",
            occurredAt = t0.plusSeconds(42L)
        )
        `when`(coldChainAnomalyService.listRecentAlerts(anyInt())).thenReturn(listOf(thermalAlert))

        val gfEvent = GeofenceEvent(
            id = 99L,
            geofenceId = 1L,
            geofenceName = "Jakarta Logistics Hub",
            zoneType = GeofenceZoneType.HUB,
            subjectId = "SIM-01",
            vehiclePlate = "B 2001 FLW",
            tripCode = "TWIN-001",
            eventType = GeofenceEventType.ENTER,
            dwellSeconds = null,
            latitude = -6.1865,
            longitude = 106.9420,
            occurredAt = t0.plusSeconds(20L)
        )
        `when`(geofenceEventRepository.findAllByOccurredAtBetweenOrderByOccurredAtAsc(anyInstant(), anyInstant()))
            .thenReturn(listOf(gfEvent))

        val response = replayService.queryReplay(
            from = t0,
            to = t0.plusSeconds(60L),
            maxBuckets = 12
        )

        assertTrue(response.buckets.isNotEmpty())
        assertTrue(response.totalBuckets <= 12)
        assertTrue(response.totalVehiclesTracked >= 20)
        assertEquals(3, response.totalAnomalies)
        assertTrue(response.anomalies.any { it.type == "HAZARD_REROUTE" })
        assertTrue(response.anomalies.any { it.type == "THERMAL_EXCURSION" })
        assertTrue(response.anomalies.any { it.type == "GEOFENCE_ENTER" })

        val lastBucket = response.buckets.last()
        assertTrue(lastBucket.metrics.activeVehicles >= 20)
        assertTrue(lastBucket.metrics.averageSpeedKmh > 0.0)
        assertNotNull(lastBucket.metrics.averageCargoTempCelsius)
        assertTrue(lastBucket.hazards.isNotEmpty())
    }

    @Test
    fun `includes persisted database trip locations with computed speed and carry-forward`() {
        val t0 = Instant.parse("2026-12-08T08:00:00Z")
        val trip = Trip(
            id = 501L,
            code = "TRP-501",
            origin = "Jakarta",
            destination = "Bandung",
            vehiclePlate = "B 9010 FLW",
            driverUsername = "driver1",
            status = TripStatus.IN_PROGRESS
        )

        val loc1 = TripLocation(
            id = 1L,
            tripId = 501L,
            latitude = -6.2000,
            longitude = 106.8500,
            recordedAt = t0.plusSeconds(5L),
            cargoTempCelsius = 4.4,
            doorOpen = false,
            fuelPercent = 80.0
        )
        val loc2 = TripLocation(
            id = 2L,
            tripId = 501L,
            latitude = -6.2050,
            longitude = 106.8600,
            recordedAt = t0.plusSeconds(65L),
            cargoTempCelsius = 4.6,
            doorOpen = false,
            fuelPercent = 79.5
        )

        `when`(tripLocationRepository.findAllByRecordedAtBetweenOrderByRecordedAtAsc(anyInstant(), anyInstant()))
            .thenReturn(listOf(loc1, loc2))
        `when`(tripRepository.findAllById(anyList())).thenReturn(listOf(trip))

        val response = replayService.queryReplay(
            from = t0,
            to = t0.plusSeconds(120L),
            maxBuckets = 10
        )

        assertEquals(1, response.totalVehiclesTracked)
        assertTrue(response.buckets.isNotEmpty())
        val finalVehicle = response.buckets.last().vehicles.single { it.id == "TRIP-501" }
        assertEquals("DATABASE", finalVehicle.source)
        assertEquals("B 9010 FLW", finalVehicle.vehiclePlate)
        assertEquals(4.6, finalVehicle.cargoTempCelsius)
        assertTrue(finalVehicle.speedKmh > 0.0)
    }

    @Test
    fun `rejects invalid replay time windows`() {
        val now = Instant.parse("2026-12-08T12:00:00Z")

        assertThrows(IllegalArgumentException::class.java) {
            replayService.queryReplay(from = now, to = now, maxBuckets = 30)
        }
        assertThrows(IllegalArgumentException::class.java) {
            replayService.queryReplay(from = now.plusSeconds(10), to = now, maxBuckets = 30)
        }
        assertThrows(IllegalArgumentException::class.java) {
            replayService.queryReplay(from = now.minusSeconds(90_000), to = now, maxBuckets = 30)
        }
    }

    private fun anyInstant(): Instant {
        any(Instant::class.java)
        return Instant.EPOCH
    }
}
