package com.aldxynnn.flowbackend.geofence

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import com.fasterxml.jackson.databind.ObjectMapper
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.Mockito.any
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import java.time.Instant
import java.util.concurrent.atomic.AtomicLong

@ExtendWith(MockitoExtension::class)
class GeofenceServiceTest {

    @Mock
    lateinit var geofenceRepository: GeofenceRepository

    @Mock
    lateinit var geofenceEventRepository: GeofenceEventRepository

    @Mock
    lateinit var auditService: AuditService

    private val objectMapper = ObjectMapper()
    private val meterRegistry = SimpleMeterRegistry()
    private val broadcastedEvents = mutableListOf<Pair<String, Any>>()

    private val recordingBroadcaster = object : OpsEventBroadcaster(objectMapper) {
        override fun broadcast(type: String, data: Any) {
            broadcastedEvents += type to data
        }
    }

    private val fallbackSpatialEvaluator = object : GeofenceSpatialEvaluator {
        override fun isPostGisEnabled(): Boolean = false
        override fun syncGeometry(geofenceId: Long, closedRing: List<List<Double>>) = Unit
        override fun findContainingActiveGeofenceIds(latitude: Double, longitude: Double): Set<Long>? = null
    }

    private lateinit var service: GeofenceService

    @BeforeEach
    fun setUp() {
        broadcastedEvents.clear()
        service = GeofenceService(
            geofenceRepository = geofenceRepository,
            geofenceEventRepository = geofenceEventRepository,
            spatialEvaluator = fallbackSpatialEvaluator,
            objectMapper = objectMapper,
            broadcaster = recordingBroadcaster,
            auditService = auditService,
            meterRegistry = meterRegistry
        )
    }

    @Test
    fun `evaluateTelemetry broadcasts ENTER then EXIT with accurate dwell seconds and clearSubject resets occupancy`() {
        val jakartaHub = Geofence(
            id = 1L,
            name = "Jakarta Logistics Hub",
            zoneType = GeofenceZoneType.HUB,
            active = true,
            polygonJson = objectMapper.writeValueAsString(
                listOf(
                    listOf(106.855, -6.100),
                    listOf(106.950, -6.100),
                    listOf(106.950, -6.205),
                    listOf(106.855, -6.205),
                    listOf(106.855, -6.100)
                )
            ),
            centerLat = -6.1525,
            centerLng = 106.9025
        )
        `when`(geofenceRepository.findAllByActiveTrueOrderByIdAsc()).thenReturn(listOf(jakartaHub))

        val eventIds = AtomicLong(10L)
        `when`(geofenceEventRepository.save(any(GeofenceEvent::class.java))).thenAnswer { inv ->
            val ev = inv.arguments[0] as GeofenceEvent
            ev.apply { id = eventIds.getAndIncrement() }
        }

        val t0 = Instant.parse("2026-12-08T10:00:00Z")
        val insideZones = service.evaluateTelemetry(
            subjectId = "TRIP-1",
            vehiclePlate = "B 9200 FLW",
            tripCode = "TRP-DEMO-001",
            latitude = -6.150,
            longitude = 106.900,
            now = t0
        )
        assertEquals(1, insideZones.size)
        assertEquals("Jakarta Logistics Hub", insideZones.first().name)

        val enterEvent = broadcastedEvents.first { it.first == "GEOFENCE_ENTER" }.second as GeofenceEventResponse
        assertEquals(GeofenceEventType.ENTER, enterEvent.eventType)
        assertEquals(null, enterEvent.dwellSeconds)

        // Exit 185 seconds later
        val t1 = t0.plusSeconds(185)
        val outsideZones = service.evaluateTelemetry(
            subjectId = "TRIP-1",
            vehiclePlate = "B 9200 FLW",
            tripCode = "TRP-DEMO-001",
            latitude = -6.350,
            longitude = 107.300,
            now = t1
        )
        assertTrue(outsideZones.isEmpty())

        val exitEvent = broadcastedEvents.first { it.first == "GEOFENCE_EXIT" }.second as GeofenceEventResponse
        assertEquals(GeofenceEventType.EXIT, exitEvent.eventType)
        assertEquals(185L, exitEvent.dwellSeconds)

        // Re-entering after clearSubject emits fresh ENTER
        service.clearSubject("TRIP-1")
        service.evaluateTelemetry(
            subjectId = "TRIP-1",
            vehiclePlate = "B 9200 FLW",
            tripCode = "TRP-DEMO-001",
            latitude = -6.150,
            longitude = 106.900,
            now = t1.plusSeconds(30)
        )
        assertEquals(2, broadcastedEvents.count { it.first == "GEOFENCE_ENTER" })
    }

    @Test
    fun `normalizeAndValidatePolygon automatically closes open polygon ring`() {
        val open = listOf(
            listOf(106.8, -6.1),
            listOf(106.9, -6.1),
            listOf(106.9, -6.2)
        )
        val closed = GeofenceService.normalizeAndValidatePolygon(open)
        assertEquals(4, closed.size)
        assertEquals(closed.first(), closed.last())
    }
}
