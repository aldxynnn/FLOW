package com.aldxynnn.flowbackend.trip

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface TripRepository : JpaRepository<Trip, Long>, JpaSpecificationExecutor<Trip> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Trip t where t.id = :id")
    fun findForUpdateById(@Param("id") id: Long): Trip?

    fun findByCode(code: String): Trip?
    fun findByTrackingToken(trackingToken: String): Trip?
    fun findAllByDriverUsernameOrderByIdDesc(driverUsername: String): List<Trip>
    fun findAllByOrderByIdDesc(): List<Trip>
    fun countByStatus(status: TripStatus): Long
    fun existsByVehiclePlateAndStatusIn(vehiclePlate: String, statuses: Collection<TripStatus>): Boolean
}
