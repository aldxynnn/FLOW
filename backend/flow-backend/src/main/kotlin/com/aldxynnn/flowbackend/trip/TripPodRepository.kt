package com.aldxynnn.flowbackend.trip

import org.springframework.data.jpa.repository.JpaRepository

interface TripPodRepository : JpaRepository<TripPod, Long> {
    fun findByTripId(tripId: Long): TripPod?
    fun findAllByTripIdIn(tripIds: Collection<Long>): List<TripPod>
}
