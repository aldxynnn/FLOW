package com.aldxynnn.flowbackend.vehicle

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface VehicleRepository : JpaRepository<Vehicle, Long> {
    fun countByStatus(status: VehicleStatus): Long
    fun findByPlateNumber(plateNumber: String): Vehicle?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vehicle v where v.id = :id")
    fun findForUpdateById(@Param("id") id: Long): Vehicle?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vehicle v where v.plateNumber = :plateNumber")
    fun findForUpdateByPlateNumber(@Param("plateNumber") plateNumber: String): Vehicle?
}
