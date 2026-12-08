package com.aldxynnn.flowbackend.trip

import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant

interface TripLocationRepository : JpaRepository<TripLocation, Long> {
    fun findAllByTripIdOrderByRecordedAtAsc(tripId: Long): List<TripLocation>
    fun findAllByRecordedAtBetweenOrderByRecordedAtAsc(from: Instant, to: Instant): List<TripLocation>
    fun existsByIdempotencyKey(idempotencyKey: String): Boolean
}
