package com.aldxynnn.flowbackend.auth

import com.aldxynnn.flowbackend.audit.AuditService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.Mockito.verify
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.crypto.password.PasswordEncoder
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class UserControllerTest {

    @Mock
    lateinit var users: UserRepository

    @Mock
    lateinit var encoder: PasswordEncoder

    @Mock
    lateinit var authService: AuthService

    @Mock
    lateinit var auditService: AuditService

    @Test
    fun `admin cannot disable own account`() {
        val controller = UserController(users, encoder, authService, auditService)
        val admin = User(id = 1L, username = "admin", passwordHash = "hash", role = Role.ADMIN, enabled = true)
        `when`(users.findById(1L)).thenReturn(Optional.of(admin))
        val auth = UsernamePasswordAuthenticationToken("admin", null)

        assertThrows(IllegalArgumentException::class.java) {
            controller.setEnabled(1L, SetUserEnabledRequest(enabled = false), auth)
        }
    }

    @Test
    fun `admin cannot disable last active admin account`() {
        val controller = UserController(users, encoder, authService, auditService)
        val otherAdmin = User(id = 2L, username = "admin2", passwordHash = "hash", role = Role.ADMIN, enabled = true)
        `when`(users.findById(2L)).thenReturn(Optional.of(otherAdmin))
        `when`(users.countByRoleAndEnabled(Role.ADMIN, true)).thenReturn(1L)
        val auth = UsernamePasswordAuthenticationToken("admin", null)

        assertThrows(IllegalArgumentException::class.java) {
            controller.setEnabled(2L, SetUserEnabledRequest(enabled = false), auth)
        }
    }

    @Test
    fun `admin disabling driver revokes active sessions`() {
        val controller = UserController(users, encoder, authService, auditService)
        val driver = User(id = 3L, username = "driver01", passwordHash = "hash", role = Role.DRIVER, enabled = true)
        `when`(users.findById(3L)).thenReturn(Optional.of(driver))
        `when`(users.save(driver)).thenReturn(driver)
        val auth = UsernamePasswordAuthenticationToken("admin", null)

        val response = controller.setEnabled(3L, SetUserEnabledRequest(enabled = false), auth)
        assertEquals(false, response.enabled)
        verify(authService).revokeAllSessionsForUser(3L, "driver01")
    }
}
