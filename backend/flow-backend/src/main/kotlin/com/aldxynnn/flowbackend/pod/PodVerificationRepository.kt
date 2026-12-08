package com.aldxynnn.flowbackend.pod

import org.springframework.data.jpa.repository.JpaRepository

interface PodVerificationRepository : JpaRepository<PodVerification, Long> {
    fun findTopByTripIdOrderByAuditedAtDesc(tripId: Long): PodVerification?
    fun findTopByBridgeSessionIdOrderByAuditedAtDesc(bridgeSessionId: String): PodVerification?
    fun findTop20ByOrderByAuditedAtDesc(): List<PodVerification>
}
