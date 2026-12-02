package com.aldxynnn.flowbackend.auth

import com.aldxynnn.flowbackend.audit.AuditService
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.Authentication
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/users")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Users")
class UserController(
    private val users: UserRepository,
    private val encoder: PasswordEncoder,
    private val authService: AuthService,
    private val auditService: AuditService
) {
    @GetMapping
    fun list(): List<UserResponse> = users.findAllByOrderByUsernameAsc().map(UserResponse::from)

    @PostMapping
    @Transactional
    fun create(@Valid @RequestBody request: CreateUserRequest): UserResponse {
        val username: String = request.username.trim()
        val password: String = request.password
        require(users.findByUsername(username) == null) { "Username already exists" }
        require(request.role != Role.ADMIN || users.countByRoleAndEnabled(Role.ADMIN, true) == 0L) {
            "An enabled admin account already exists"
        }
        val saved = users.save(
            User(
                username = username,
                passwordHash = encoder.encode(password)
                    ?: throw IllegalStateException("Password encoder returned null"),
                role = request.role,
                enabled = request.enabled ?: true
            )
        )
        auditService.record(
            action = "USER_CREATED",
            entityType = "USER",
            entityId = saved.id?.toString(),
            details = "Created user ${saved.username} with role ${saved.role} (enabled=${saved.enabled})"
        )
        return UserResponse.from(saved)
    }

    @PatchMapping("/{id}/enabled")
    @Transactional
    fun setEnabled(
        @PathVariable id: Long,
        @RequestBody request: SetUserEnabledRequest,
        authentication: Authentication
    ): UserResponse {
        val user = users.findById(id).orElseThrow { NoSuchElementException("User not found") }
        if (!request.enabled) {
            require(user.username != authentication.name) { "You cannot disable your own account" }
            if (user.role == Role.ADMIN && user.enabled) {
                require(users.countByRoleAndEnabled(Role.ADMIN, true) > 1L) {
                    "Cannot disable the last active admin"
                }
            }
        } else if (user.role == Role.ADMIN && !user.enabled) {
            require(users.countByRoleAndEnabled(Role.ADMIN, true) == 0L) {
                "An enabled admin account already exists"
            }
        }
        user.enabled = request.enabled
        val saved = users.save(user)
        if (!saved.enabled) {
            authService.revokeAllSessionsForUser(requireNotNull(saved.id), saved.username)
        }
        auditService.record(
            action = "USER_STATUS_CHANGED",
            entityType = "USER",
            entityId = saved.id?.toString(),
            details = "Set enabled=${saved.enabled} for ${saved.username}"
        )
        return UserResponse.from(saved)
    }
}
