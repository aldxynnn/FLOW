package com.aldxynnn.flow.core.network

import com.aldxynnn.flow.core.session.SessionStore
import com.google.gson.Gson
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class TokenAuthenticatorTest {

    private lateinit var server: MockWebServer
    private lateinit var authApiService: AuthApiService
    private lateinit var sessionStore: SessionStore
    private lateinit var authenticator: TokenAuthenticator

    private val rotatedLoginJson = """
        {
          "accessToken": "fresh-access",
          "refreshToken": "fresh-refresh",
          "tokenType": "Bearer",
          "expiresIn": 900,
          "role": "DRIVER",
          "username": "driver01"
        }
    """.trimIndent()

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

        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setResponseCode(200).setBody(rotatedLoginJson))
        server.enqueue(MockResponse().setResponseCode(200).setBody("[]"))

        val client = OkHttpClient.Builder()
            .authenticator(authenticator)
            .build()

        try {
            val response = client.newCall(
                Request.Builder()
                    .url(server.url("/api/trips"))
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
            server.takeRequest()
            val refreshReq = server.takeRequest()
            assertEquals("/api/auth/refresh", refreshReq.path)
            val retriedReq = server.takeRequest()
            assertEquals("Bearer fresh-access", retriedReq.getHeader("Authorization"))
        } finally {
            client.dispatcher.executorService.shutdown()
        }
    }

    @Test
    fun `concurrent 401 responses trigger only a single refresh call`() {
        val currentAccess = AtomicReference("expired-access")
        val currentRefresh = AtomicReference("valid-refresh")
        val refreshHits = AtomicInteger(0)

        every { sessionStore.currentAccessToken() } answers { currentAccess.get() }
        every { sessionStore.currentRefreshToken() } answers { currentRefresh.get() }
        every { sessionStore.saveLoginBlocking(any()) } answers {
            val resp = firstArg<LoginResponse>()
            currentAccess.set(resp.accessToken)
            currentRefresh.set(resp.refreshToken)
        }

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.path) {
                    "/api/auth/refresh" -> {
                        refreshHits.incrementAndGet()
                        Thread.sleep(60)
                        MockResponse().setResponseCode(200).setBody(rotatedLoginJson)
                    }

                    "/api/trips" -> {
                        if (request.getHeader("Authorization") == "Bearer fresh-access") {
                            MockResponse().setResponseCode(200).setBody("[]")
                        } else {
                            MockResponse().setResponseCode(401)
                        }
                    }

                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val client = OkHttpClient.Builder()
            .authenticator(authenticator)
            .build()
        val executor = Executors.newFixedThreadPool(4)
        val startGate = CountDownLatch(1)

        try {
            val futures = (1..4).map {
                executor.submit<Int> {
                    startGate.await(5, TimeUnit.SECONDS)
                    client.newCall(
                        Request.Builder()
                            .url(server.url("/api/trips"))
                            .header("Authorization", "Bearer expired-access")
                            .build()
                    ).execute().use { it.code }
                }
            }
            startGate.countDown()

            val codes = futures.map { it.get(10, TimeUnit.SECONDS) }
            assertEquals(listOf(200, 200, 200, 200), codes)
            assertEquals(1, refreshHits.get())
            verify(exactly = 1) { sessionStore.saveLoginBlocking(any()) }
        } finally {
            executor.shutdownNow()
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

        try {
            val response = client.newCall(
                Request.Builder()
                    .url(server.url("/api/trips"))
                    .header("Authorization", "Bearer old-token")
                    .build()
            ).execute()

            assertEquals(200, response.code)
            assertEquals(2, server.requestCount)
            verify(exactly = 0) { sessionStore.saveLoginBlocking(any()) }
        } finally {
            client.dispatcher.executorService.shutdown()
        }
    }

    @Test
    fun `clears authentication when refresh endpoint returns 401 or 400`() {
        for (status in listOf(401, 400)) {
            val localStore = mockk<SessionStore>(relaxed = true)
            val localAuth = TokenAuthenticator(authApiService, localStore)
            every { localStore.currentAccessToken() } returns "expired-access"
            every { localStore.currentRefreshToken() } returns "revoked-refresh"

            server.enqueue(MockResponse().setResponseCode(401))
            server.enqueue(MockResponse().setResponseCode(status))

            val client = OkHttpClient.Builder()
                .authenticator(localAuth)
                .build()
            try {
                val response = client.newCall(
                    Request.Builder()
                        .url(server.url("/api/trips"))
                        .header("Authorization", "Bearer expired-access")
                        .build()
                ).execute()

                assertEquals(401, response.code)
                verify(exactly = 1) { localStore.clearAuthenticationBlocking() }
            } finally {
                client.dispatcher.executorService.shutdown()
            }
        }
    }

    @Test
    fun `does not crash or clear session when refresh endpoint returns malformed JSON`() {
        every { sessionStore.currentAccessToken() } returns "expired-access"
        every { sessionStore.currentRefreshToken() } returns "valid-refresh"

        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setResponseCode(200).setBody("not-valid-json{{{"))

        val client = OkHttpClient.Builder()
            .authenticator(authenticator)
            .build()

        try {
            val response = client.newCall(
                Request.Builder()
                    .url(server.url("/api/trips"))
                    .header("Authorization", "Bearer expired-access")
                    .build()
            ).execute()

            assertEquals(401, response.code)
            verify(exactly = 0) { sessionStore.clearAuthenticationBlocking() }
        } finally {
            client.dispatcher.executorService.shutdown()
        }
    }

    @Test
    fun `clears authentication when refresh token is missing`() {
        every { sessionStore.currentAccessToken() } returns "expired-access"
        every { sessionStore.currentRefreshToken() } returns null

        server.enqueue(MockResponse().setResponseCode(401))

        val client = OkHttpClient.Builder()
            .authenticator(authenticator)
            .build()

        try {
            val response = client.newCall(
                Request.Builder()
                    .url(server.url("/api/trips"))
                    .header("Authorization", "Bearer expired-access")
                    .build()
            ).execute()

            assertEquals(401, response.code)
            verify(exactly = 1) { sessionStore.clearAuthenticationBlocking() }
            assertEquals(1, server.requestCount)
        } finally {
            client.dispatcher.executorService.shutdown()
        }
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
