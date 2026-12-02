package com.aldxynnn.flowbackend.trip

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.Table
import java.time.Instant

enum class TripIssueCategory {
    VEHICLE_BREAKDOWN,
    TRAFFIC_DELAY,
    ROUTE_BLOCKED,
    CARGO_DAMAGE,
    CUSTOMER_UNAVAILABLE,
    OTHER
}

enum class TripIssueSeverity {
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL
}

enum class TripIssueStatus {
    OPEN,
    ACKNOWLEDGED,
    RESOLVED
}

@Entity
@Table(
    name = "trip_issues",
    indexes = [
        Index(name = "idx_trip_issues_trip_time", columnList = "trip_id,reported_at"),
        Index(name = "idx_trip_issues_status", columnList = "status")
    ]
)
class TripIssue(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,

    @Column(name = "trip_id", nullable = false)
    var tripId: Long,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    var category: TripIssueCategory,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var severity: TripIssueSeverity,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var status: TripIssueStatus = TripIssueStatus.OPEN,

    @Column(nullable = false, columnDefinition = "text")
    var description: String,

    var latitude: Double? = null,
    var longitude: Double? = null,

    @Column(name = "reported_by", nullable = false, length = 80)
    var reportedBy: String,

    @Column(name = "reported_at", nullable = false)
    var reportedAt: Instant = Instant.now(),

    @Column(name = "resolution_note", columnDefinition = "text")
    var resolutionNote: String? = null,

    @Column(name = "resolved_by", length = 80)
    var resolvedBy: String? = null,

    @Column(name = "resolved_at")
    var resolvedAt: Instant? = null
)
