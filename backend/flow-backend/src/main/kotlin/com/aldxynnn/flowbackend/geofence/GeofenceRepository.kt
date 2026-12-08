package com.aldxynnn.flowbackend.geofence

import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant

interface GeofenceRepository : JpaRepository<Geofence, Long> {
    fun findAllByOrderByIdAsc(): List<Geofence>
    fun findAllByActiveTrueOrderByIdAsc(): List<Geofence>
    fun findByNameIgnoreCase(name: String): Geofence?
    fun existsByNameIgnoreCase(name: String): Boolean
}

interface GeofenceEventRepository : JpaRepository<GeofenceEvent, Long> {
    fun findAllByOrderByOccurredAtDesc(pageable: Pageable): List<GeofenceEvent>
    fun findAllByGeofenceIdOrderByOccurredAtDesc(geofenceId: Long, pageable: Pageable): List<GeofenceEvent>
    fun findAllByOccurredAtBetweenOrderByOccurredAtAsc(from: Instant, to: Instant): List<GeofenceEvent>
}
