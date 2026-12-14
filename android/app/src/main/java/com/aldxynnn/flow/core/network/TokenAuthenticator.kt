package com.aldxynnn.flow.core.network

import com.aldxynnn.flow.core.session.SessionStore
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TokenAuthenticator @Inject constructor(
    private val authApiService: AuthApiService,
    private val sessionStore: SessionStore
) : Authenticator {

    private val refreshLock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        val path = response.request.url.encodedPath
        if (path.endsWith("/auth/login") ||
            path.endsWith("/auth/refresh") ||
            path.endsWith("/auth/logout")
        ) {
            return null
        }

        if (responseCount(response) >= MAX_AUTH_ATTEMPTS) {
            return null
        }

        val failedToken = response.request.header("Authorization")
            ?.removePrefix("Bearer ")
            ?.trim()

        synchronized(refreshLock) {
            val latestAccessToken = sessionStore.currentAccessToken()
            if (!latestAccessToken.isNullOrBlank() && latestAccessToken != failedToken) {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer $latestAccessToken")
                    .build()
            }

            val refreshToken = sessionStore.currentRefreshToken()
            if (refreshToken.isNullOrBlank()) {
                sessionStore.clearAuthenticationBlocking()
                return null
            }

            val refreshResponse = try {
                authApiService.refreshCall(RefreshTokenRequest(refreshToken)).execute()
            } catch (_: IOException) {
                return null
            } catch (_: RuntimeException) {
                // Protects against non-JSON gateway error pages (e.g., proxy HTML 502) crashing OkHttp threads.
                return null
            }

            if (refreshResponse.isSuccessful) {
                val refreshed = refreshResponse.body() ?: return null
                sessionStore.saveLoginBlocking(refreshed)
                return response.request.newBuilder()
                    .header("Authorization", "Bearer ${refreshed.accessToken}")
                    .build()
            }

            if (refreshResponse.code() in PERMANENT_AUTH_FAILURE_CODES) {
                sessionStore.clearAuthenticationBlocking()
            }
            return null
        }
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }

    companion object {
        private const val MAX_AUTH_ATTEMPTS = 2
        private val PERMANENT_AUTH_FAILURE_CODES = setOf(400, 401, 403)
    }
}
