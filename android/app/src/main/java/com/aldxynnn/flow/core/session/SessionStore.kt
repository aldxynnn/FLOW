package com.aldxynnn.flow.core.session

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aldxynnn.flow.core.network.LoginResponse
import com.aldxynnn.flow.core.network.Trip
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

private val Context.flowSessionStore by preferencesDataStore("flow_session")
private val Context.flowTripsCacheStore by preferencesDataStore("flow_trips_cache")

@Singleton
class SessionStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val gson = Gson()
    private val cipher: TokenCipher = AndroidKeystoreTokenCipher

    private val tokenKey = stringPreferencesKey("token")
    private val refreshTokenKey = stringPreferencesKey("refresh_token")
    private val expiresAtEpochMsKey = longPreferencesKey("expires_at_epoch_ms")
    private val usernameKey = stringPreferencesKey("username")
    private val roleKey = stringPreferencesKey("role")
    private val lastAccountKey = stringPreferencesKey("last_account_username")
    private val cachedTripsKey = stringPreferencesKey("cached_trips")

    private val cachedSession = AtomicReference<Session?>(null)
    private val initialized = AtomicBoolean(false)

    val session: Flow<Session?> = context.flowSessionStore.data.map { prefs ->
        val rawToken = prefs[tokenKey]
        val decryptedToken = rawToken?.let(cipher::decrypt)
        val parsed = if (decryptedToken.isNullOrBlank()) {
            null
        } else {
            val decryptedRefresh = prefs[refreshTokenKey]?.let(cipher::decrypt).orEmpty()
            Session(
                accessToken = decryptedToken,
                refreshToken = decryptedRefresh,
                expiresAtEpochMs = prefs[expiresAtEpochMsKey] ?: 0L,
                username = prefs[usernameKey].orEmpty(),
                role = prefs[roleKey].orEmpty()
            )
        }
        cachedSession.set(parsed)
        initialized.set(true)
        parsed
    }

    fun currentAccessToken(): String? {
        ensureLoaded()
        return cachedSession.get()?.accessToken
    }

    fun currentRefreshToken(): String? {
        ensureLoaded()
        return cachedSession.get()?.refreshToken?.takeIf { it.isNotBlank() }
    }

    suspend fun lastAuthenticatedUsername(): String? =
        context.flowSessionStore.data.first()[lastAccountKey]?.takeIf { it.isNotBlank() }

    private fun ensureLoaded() {
        if (!initialized.get()) {
            runBlocking { session.first() }
        }
    }

    suspend fun saveLogin(response: LoginResponse) {
        val expiresAt = if (response.expiresIn > 0L) {
            System.currentTimeMillis() + (response.expiresIn * 1000L)
        } else {
            0L
        }
        val next = Session(
            accessToken = response.accessToken,
            refreshToken = response.refreshToken,
            expiresAtEpochMs = expiresAt,
            username = response.username,
            role = response.role
        )
        val encryptedAccess = cipher.encrypt(next.accessToken)
        val encryptedRefresh = cipher.encrypt(next.refreshToken)

        context.flowSessionStore.edit { prefs ->
            prefs[tokenKey] = encryptedAccess
            prefs[refreshTokenKey] = encryptedRefresh
            prefs[expiresAtEpochMsKey] = next.expiresAtEpochMs
            prefs[usernameKey] = next.username
            prefs[roleKey] = next.role
            prefs[lastAccountKey] = next.username
        }
        cachedSession.set(next)
        initialized.set(true)
    }

    fun saveLoginBlocking(response: LoginResponse) {
        runBlocking { saveLogin(response) }
    }

    suspend fun clear() {
        context.flowSessionStore.edit { it.clear() }
        context.flowTripsCacheStore.edit { it.clear() }
        cachedSession.set(null)
        initialized.set(true)
    }

    suspend fun clearAuthentication() {
        context.flowSessionStore.edit { prefs ->
            prefs.remove(tokenKey)
            prefs.remove(refreshTokenKey)
            prefs.remove(expiresAtEpochMsKey)
            prefs.remove(usernameKey)
            prefs.remove(roleKey)
        }
        context.flowTripsCacheStore.edit { it.clear() }
        cachedSession.set(null)
        initialized.set(true)
    }

    fun clearAuthenticationBlocking() {
        runBlocking { clearAuthentication() }
    }

    suspend fun clearCachedTrips() {
        context.flowTripsCacheStore.edit { it.clear() }
    }

    suspend fun saveTrips(trips: List<Trip>) {
        context.flowTripsCacheStore.edit { prefs ->
            prefs[cachedTripsKey] = gson.toJson(trips)
        }
    }

    suspend fun cachedTrips(): List<Trip> {
        val json = context.flowTripsCacheStore.data.first()[cachedTripsKey] ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<Trip>>() {}.type
            gson.fromJson<List<Trip>>(json, type) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    suspend fun updateCachedTrip(updated: Trip) {
        context.flowTripsCacheStore.edit { prefs ->
            val json = prefs[cachedTripsKey]
            val current = if (json != null) {
                runCatching {
                    val type = object : TypeToken<List<Trip>>() {}.type
                    gson.fromJson<List<Trip>>(json, type)?.toMutableList() ?: mutableListOf()
                }.getOrDefault(mutableListOf())
            } else {
                mutableListOf()
            }
            val index = current.indexOfFirst { it.id == updated.id }
            if (index >= 0) current[index] = updated else current.add(0, updated)
            prefs[cachedTripsKey] = gson.toJson(current)
        }
    }
}

data class Session(
    val accessToken: String,
    val refreshToken: String = "",
    val expiresAtEpochMs: Long = 0L,
    val username: String,
    val role: String
)
