package com.aldxynnn.flowbackend.auth

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant
import java.util.UUID

interface RefreshTokenRepository : JpaRepository<RefreshToken, Long> {
    fun findByTokenHash(tokenHash: String): RefreshToken?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RefreshToken r where r.tokenHash = :tokenHash")
    fun findForUpdateByTokenHash(@Param("tokenHash") tokenHash: String): RefreshToken?

    @Modifying
    @Query("update RefreshToken r set r.revokedAt = :revokedAt where r.userId = :userId and r.revokedAt is null")
    fun revokeAllActiveByUserId(@Param("userId") userId: Long, @Param("revokedAt") revokedAt: Instant): Int

    @Modifying
    @Query("update RefreshToken r set r.revokedAt = :revokedAt where r.tokenFamily = :tokenFamily and r.revokedAt is null")
    fun revokeAllActiveByTokenFamily(@Param("tokenFamily") tokenFamily: UUID, @Param("revokedAt") revokedAt: Instant): Int
}
