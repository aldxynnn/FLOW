package com.aldxynnn.flowbackend.common

import com.aldxynnn.flowbackend.auth.Role
import org.springframework.security.core.Authentication

fun Authentication.requireRole(): Role {
    val raw = authorities
        .firstOrNull()
        ?.authority
        ?.removePrefix("ROLE_")
        ?.trim()
        ?: throw UnauthorizedException("User authentication authority is missing")

    return runCatching { Role.valueOf(raw) }
        .getOrElse { throw UnauthorizedException("Invalid user authentication authority") }
}
