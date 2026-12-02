package com.aldxynnn.flow.core.network

import com.aldxynnn.flow.core.session.SessionStore
import com.google.gson.Gson
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class TokenAuthenticatorTest {

    private lateinit var server: MockWebServer
    private lateinit var authApiService: AuthApiService
    private lateinit var sessionStore: SessionStore
    private lateinit var authenticator: TokenAuthenticator

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()

        authApiService = Retrofit.Builder()
            .baseUrl(server.url("/api/"))
            .addConverterFactory(GsonConverterFactory.create(Gson()))
            .build()
            .create(AuthApiService::class.java)

        sessionStore = mockk(relaxed = true)
        authenticator = TokenAuthenticator(authApiService, sessionStore)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `refreshes token on 401 and retries request with rotated access token`() {
        every { sessionStore.currentAccessToken() } returns "expired-access"
        every { sessionStore.currentRefreshToken() } returns "valid-refresh"

        val loginJson = """
            {
              "accessToken": "fresh-access",
              "refreshToken": "fresh-refresh",
              "tokenType": "Bearer",
              "expiresIn": 900,
              "role": "DRIVER",
              "username": "driver01"
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(loginJson))
        server.enqueue(MockResponse().setResponseCode(200).setBody("[]"))

        val client = OkHttpClient.Builder()
            .authenticator(authenticator)
            .build()

        // First call gets 401 from MockWebServer, triggers refresh, then retries with fresh-access
        server.enqueue(MockResponse().setResponseCode(401))
        // Re-order: 401 first, then 200 refresh, then 200 trips
        val orderedServer = MockWebServer()
        orderedServer.start()
        try {
            val orderedAuthApi = Retrofit.Builder()
                .baseUrl(orderedServer.url("/api/"))
                .addConverterFactory(GsonConverterFactory.create(Gson()))
                .build()
                .create(AuthApiService::class.java)
            val orderedAuth = TokenAuthenticator(orderedAuthApi, sessionStore)

            orderedServer.enqueue(MockResponse().setResponseCode(401))
            orderedServer.enqueue(MockResponse().setResponseCode(200).setBody(loginJson))
            orderedServer.enqueue(MockResponse().setResponseCode(200).setBody("[]"))

            val orderedClient = OkHttpClient.Builder()
                .authenticator(orderedAuth)
                .build()

            val response = orderedClient.newCall(
                Request.Builder()
                    .url(orderedServer.url("/api/trips"))
                    .header("Authorization", "Bearer expired-access")
                    .build()
            ).execute()

            assertEquals(200, response.code)
            verify(exactly = 1) {
                sessionStore.saveLoginBlocking(
                    match { it.accessToken == "fresh-access" && it.refreshToken == "fresh-refresh" }
                )
            }

            // 1st request: /api/trips (expired-access), 2nd: /api/auth/refresh, 3rd: /api/trips (fresh-access)
            orderedServer.takeRequest()
            val refreshReq = orderedServer.takeRequest()
            assertEquals("/api/auth/refresh", refreshReq.path)
            val retriedReq = orderedServer.takeRequest()
            assertEquals("Bearer fresh-access", retriedReq.getHeader("Authorization"))
        } finally {
            orderedServer.shutdown()
            client.dispatcher.executorService.shutdown()
        }
    }

    @Test
    fun `reuses already rotated access token without calling refresh again`() {
        every { sessionStore.currentAccessToken() } returns "already-rotated-token"

        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setResponseCode(200).setBody("[]"))

        val client = OkHttpClient.Builder()
            .authenticator(authenticator)
            .build()

        val response = client.newCall(
            Request.Builder()
                .url(server.url("/api/trips"))
                .header("Authorization", "Bearer old-token")
                .build()
        ).execute()

        assertEquals(200, response.code)
        assertEquals(2, server.requestCount)
        verify(exactly = 0) { sessionStore.saveLoginBlocking(any()) }
    }

    @Test
    fun `clears authentication when refresh endpoint returns 401`() {
        every { sessionStore.currentAccessToken() } returns "expired-access"
        every { sessionStore.currentRefreshToken() } returns "revoked-refresh"

        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setResponseCode(401))

        val client = OkHttpClient.Builder()
            .authenticator(authenticator)
            .build()

        val response = client.newCall(
            Request.Builder()
                .url(server.url("/api/trips"))
                .header("Authorization", "Bearer expired-access")
                .build()
        ).execute()

        assertEquals(401, response.code)
        verify(exactly = 1) { sessionStore.clearAuthenticationBlocking() }
    }

    @Test
    fun `clears authentication when refresh token is missing`() {
        every { sessionStore.currentAccessToken() } returns "expired-access"
        every { sessionStore.currentRefreshToken() } returns null

        server.enqueue(MockResponse().setResponseCode(401))

        val client = OkHttpClient.Builder()
            .authenticator(authenticator)
            .build()

        val response = client.newCall(
            Request.Builder()
                .url(server.url("/api/trips"))
                .header("Authorization", "Bearer expired-access")
                .build()
        ).execute()

        assertEquals(401, response.code)
        verify(exactly = 1) { sessionStore.clearAuthenticationBlocking() }
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `does not attempt refresh on auth login or refresh endpoints`() {
        val rawResponse = okhttp3.Response.Builder()
            .request(Request.Builder().url("https://example.com/api/auth/login").build())
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(401)
            .message("Unauthorized")
            .build()

        val next = authenticator.authenticate(null, rawResponse)
        assertNull(next)
        verify(exactly = 0) { sessionStore.clearAuthenticationBlocking() }
    }
}
