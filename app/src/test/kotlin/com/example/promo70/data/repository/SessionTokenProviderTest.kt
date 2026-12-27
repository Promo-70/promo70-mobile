package com.example.promo70.data.repository

import com.example.promo70.data.remote.KarsysGraphQlException
import com.example.promo70.data.remote.KarsysNetworkException
import com.example.promo70.data.remote.auth.KarsysAuthApi
import com.example.promo70.model.AuthSession
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class SessionTokenProviderTest {

    private lateinit var server: MockWebServer
    private lateinit var baseUrl: String
    private var now = 1_000_000L

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        baseUrl = server.url("/").toString().trimEnd('/')
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun session(expiresInMillis: Long) = AuthSession(
        accessToken = "a1",
        refreshToken = "r1",
        userId = "u1",
        expiresAtEpochMillis = now + expiresInMillis,
        refreshExpiresAtEpochMillis = now + 30L * 24 * 3600 * 1000
    )

    private fun provider(repo: SessionRepository) = SessionTokenProvider(
        sessionRepository = repo,
        authApi = KarsysAuthApi(),
        baseUrlProvider = { baseUrl },
        nowMillis = { now }
    )

    private fun enqueueRefreshOk(access: String = "a2", refresh: String = "r2") {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {"data":{"refreshToken":{"accessToken":"$access","expiresIn":3600,
                      "refreshToken":"$refresh","refreshExpiresIn":2592000,
                      "user":{"id":"u1","username":"u","email":"u@example.test","fullName":"U",
                              "emailVerified":true,"roles":[],"partnerId":"42"}}}}
                """.trimIndent()
            )
        )
    }

    private fun enqueueRefreshReused() {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """{"errors":[{"message":"Sesión inválida","extensions":{"code":"UNAUTHENTICATED","reason":"REUSED"}}]}"""
            )
        )
    }

    @Test
    fun freshToken_noRefresh() = runTest {
        val repo = InMemorySessionRepository(session(expiresInMillis = 10 * 60_000L))

        assertEquals("a1", provider(repo).currentAccessToken())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun nearExpiry_refreshesAndPersists() = runTest {
        val repo = InMemorySessionRepository(session(expiresInMillis = 30_000L))
        enqueueRefreshOk()

        assertEquals("a2", provider(repo).currentAccessToken())

        assertEquals(1, server.requestCount)
        val stored = repo.sessionFlow.first()
        assertEquals("a2", stored.accessToken)
        assertEquals("r2", stored.refreshToken)
        assertEquals(now + 3_600_000L, stored.expiresAtEpochMillis)
        assertEquals(now + 2_592_000_000L, stored.refreshExpiresAtEpochMillis)
    }

    @Test
    fun concurrentCalls_triggerSingleRefresh() = runTest {
        val repo = InMemorySessionRepository(session(expiresInMillis = -1L))
        val tokens = provider(repo)
        enqueueRefreshOk()

        val results = listOf(
            async { tokens.currentAccessToken() },
            async { tokens.currentAccessToken() }
        ).awaitAll()

        assertEquals(listOf("a2", "a2"), results)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun unauthenticatedInBlock_refreshesAndRetriesOnce() = runTest {
        val repo = InMemorySessionRepository(session(expiresInMillis = 10 * 60_000L))
        val tokens = provider(repo)
        enqueueRefreshOk()
        val seenTokens = mutableListOf<String?>()

        val result = tokens.withAccessToken { token ->
            seenTokens += token
            if (token == "a1") throw KarsysGraphQlException("Vencido", code = "UNAUTHENTICATED")
            "ok"
        }

        assertEquals("ok", result)
        assertEquals(listOf("a1", "a2"), seenTokens)
    }

    @Test
    fun unauthenticatedTwice_propagatesWithoutThirdAttempt() = runTest {
        val repo = InMemorySessionRepository(session(expiresInMillis = 10 * 60_000L))
        val tokens = provider(repo)
        enqueueRefreshOk()
        var attempts = 0

        try {
            tokens.withAccessToken<String> {
                attempts += 1
                throw KarsysGraphQlException("Vencido", code = "UNAUTHENTICATED")
            }
            fail("Se esperaba KarsysGraphQlException")
        } catch (ex: KarsysGraphQlException) {
            assertEquals("UNAUTHENTICATED", ex.code)
        }
        assertEquals(2, attempts)
    }

    @Test
    fun refreshReused_clearsSessionAndEmitsExpired() = runTest {
        val repo = InMemorySessionRepository(session(expiresInMillis = -1L))
        val tokens = provider(repo)
        enqueueRefreshReused()
        val emissions = mutableListOf<Unit>()
        val collector = launch(UnconfinedTestDispatcher(testScheduler)) {
            tokens.sessionExpired.collect { emissions += it }
        }

        try {
            tokens.currentAccessToken()
            fail("Se esperaba KarsysGraphQlException")
        } catch (ex: KarsysGraphQlException) {
            assertEquals("REUSED", ex.extensionReason)
        }

        assertFalse(repo.sessionFlow.first().isAuthenticated)
        assertEquals(1, emissions.size)
        collector.cancel()
    }

    @Test
    fun refreshServiceUnavailable_keepsSession() = runTest {
        val repo = InMemorySessionRepository(session(expiresInMillis = -1L))
        val tokens = provider(repo)
        server.enqueue(
            MockResponse(
                code = 200,
                body = """{"errors":[{"message":"Servicio no disponible","extensions":{"code":"SERVICE_UNAVAILABLE"}}]}"""
            )
        )

        try {
            tokens.currentAccessToken()
            fail("Se esperaba KarsysGraphQlException")
        } catch (ex: KarsysGraphQlException) {
            assertEquals("SERVICE_UNAVAILABLE", ex.code)
        }

        val stored = repo.sessionFlow.first()
        assertEquals("r1", stored.refreshToken)
        assertTrue(stored.hasRemoteTokens)
    }

    @Test
    fun networkErrorOnRefresh_keepsSession() = runTest {
        val repo = InMemorySessionRepository(session(expiresInMillis = -1L))
        val tokens = provider(repo)
        server.close()

        try {
            tokens.currentAccessToken()
            fail("Se esperaba KarsysNetworkException")
        } catch (_: KarsysNetworkException) {
        }

        val stored = repo.sessionFlow.first()
        assertEquals("a1", stored.accessToken)
        assertTrue(stored.hasRemoteTokens)
    }

    @Test
    fun demoSession_returnsNull() = runTest {
        val repo = InMemorySessionRepository(
            AuthSession(accessToken = "karsys_jwt_demo", refreshToken = "karsys_refresh_demo", userId = "u")
        )

        assertNull(provider(repo).currentAccessToken())
        assertEquals(0, server.requestCount)
    }
}
