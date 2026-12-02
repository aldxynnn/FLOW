package com.aldxynnn.flowbackend.auth

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class LoginRequest(
    @field:NotBlank @field:Size(max = 80) val username: String,
    @field:NotBlank @field:Size(min = 8, max = 120) val password: String
)

data class LoginResponse(
    val accessToken: String,
    val refreshToken: String,
    val tokenType: String = "Bearer",
    val expiresIn: Long,
    val role: Role,
    val username: String
)

data class RefreshTokenRequest(
    @field:NotBlank @field:Size(max = 256) val refreshToken: String
)

data class LogoutRequest(
    @field:Size(max = 256) val refreshToken: String? = null,
    val allDevices: Boolean? = null
)

data class WsTicketResponse(
    val ticket: String,
    val expiresIn: Long
)

data class MeResponse(
    val username: String,
    val role: Role
)
