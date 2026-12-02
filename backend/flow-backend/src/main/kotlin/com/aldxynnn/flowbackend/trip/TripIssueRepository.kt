package com.aldxynnn.flowbackend.trip

import org.springframework.data.jpa.repository.JpaRepository

interface TripIssueRepository : JpaRepository<TripIssue, Long> {
    fun findAllByTripIdOrderByReportedAtDesc(tripId: Long): List<TripIssue>
    fun findAllByTripIdInAndStatusNot(tripIds: Collection<Long>, status: TripIssueStatus): List<TripIssue>
}
