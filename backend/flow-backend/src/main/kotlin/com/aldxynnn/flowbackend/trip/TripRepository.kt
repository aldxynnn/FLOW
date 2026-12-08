package com.aldxynnn.flowbackend.trip

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor

interface TripRepository : JpaRepository<Trip, Long>, JpaSpecificationExecutor<Trip> {
    fun findByCode(code: String): Trip?
    fun findByTrackingToken(trackingToken: String): Trip?
    fun findAllByDriverUsernameOrderByIdDesc(driverUsername: String): List<Trip>
    fun findAllByOrderByIdDesc(): List<Trip>
    fun countByStatus(status: TripStatus): Long
    fun existsByVehiclePlateAndStatusIn(vehiclePlate: String, statuses: Collection<TripStatus>): Boolean
}
