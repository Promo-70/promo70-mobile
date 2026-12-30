package com.example.promo70.data.repository

import com.example.promo70.data.remote.KarsysRemoteDataSource
import com.example.promo70.data.remote.auth.KarsysAuthApi
import com.example.promo70.data.repository.DefaultKarsysClientRepository.Companion.pendingPartnerKey
import com.example.promo70.model.AuthSession
import com.example.promo70.testing.InMemoryPreferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class KarsysClientRepositoryAuthTest {

    private lateinit var server: MockWebServer
    private lateinit var baseUrl: String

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

    private suspend fun repository(
        sessionRepository: SessionRepository,
        prefs: InMemoryPreferencesDataStore? = null
    ): DefaultKarsysClientRepository {
        return DefaultKarsysClientRepository(
            sessionRepository = sessionRepository,
            preferencesDataStore = prefs,
            authApi = KarsysAuthApi()
        ).also { it.setServerBaseUrl(baseUrl) }
    }

    private fun loginResponse() = MockResponse(
        code = 200,
        body = """
            {"data":{"login":{"accessToken":"a1","expiresIn":3600,"refreshToken":"r1","refreshExpiresIn":2592000,
              "user":{"id":"019b-user","username":"ana","email":"ana@example.test","fullName":"Ana Pérez",
                      "emailVerified":true,"roles":[],"partnerId":"42"}}}}
        """.trimIndent()
    )

    @Test
    fun register_doesNotCreateSession_andStoresPendingTaxId() = runTest {
        val sessionRepository = InMemorySessionRepository()
        val prefs = InMemoryPreferencesDataStore()
        val repo = repository(sessionRepository, prefs)
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {"data":{"register":{"verificationSent":true,
                      "user":{"id":"019b-new","username":"ana","email":"ana@example.test","fullName":"Ana Pérez",
                              "emailVerified":false,"roles":[],"partnerId":"42"}}}}
                """.trimIndent()
            )
        )

        val outcome = repo.registerAccount(
            name = "Ana Pérez",
            documentId = "v12345678",
            email = "Ana@Example.test",
            password = "clave-segura-1"
        )

        assertTrue(outcome.verificationSent)
        assertEquals("ana@example.test", outcome.email)
        assertFalse(sessionRepository.sessionFlow.first().isAuthenticated)
        val stored = prefs.data.first()[pendingPartnerKey("ana@example.test")].orEmpty()
        assertTrue(stored.contains("\"taxId\":\"V12345678\""))
        assertEquals("karsys_pending_partner_ana@example.test", pendingPartnerKey("ANA@example.test").name)
        assertEquals("V12345678", repo.readPendingPartnerDetails("ana@example.test")?.taxId)
    }

    @Test
    fun login_persistsRefreshTokenAndPartnerId() = runTest {
        val sessionRepository = InMemorySessionRepository()
        val repo = repository(sessionRepository)
        server.enqueue(loginResponse())

        val (profile, _) = repo.signInWithCredentials("ana@example.test", "clave-segura-1")

        val session = sessionRepository.sessionFlow.first()
        assertEquals("r1", session.refreshToken)
        assertEquals("42", session.partnerId)
        assertEquals("42", profile.partnerId)
        assertTrue(session.hasRemoteTokens)
    }

    @Test
    fun signOut_callsLogoutAndClearsSession() = runTest {
        val sessionRepository = InMemorySessionRepository(remoteSession())
        val repo = repository(sessionRepository)
        server.enqueue(MockResponse(code = 200, body = """{"data":{"logout":true}}"""))

        repo.signOut()

        val body = server.takeRequest().body?.utf8().orEmpty()
        assertTrue(body.contains("Logout"))
        assertTrue(body.contains("\"refreshToken\":\"r1\""))
        assertFalse(sessionRepository.sessionFlow.first().isAuthenticated)
    }

    @Test
    fun signOut_clearsLocalSessionEvenIfLogoutFails() = runTest {
        val sessionRepository = InMemorySessionRepository(remoteSession())
        val repo = repository(sessionRepository)
        server.close()

        repo.signOut()

        assertFalse(sessionRepository.sessionFlow.first().isAuthenticated)
    }

    @Test
    fun signOutEverywhere_callsLogoutAll() = runTest {
        val sessionRepository = InMemorySessionRepository(remoteSession())
        val repo = repository(sessionRepository)
        server.enqueue(MockResponse(code = 200, body = """{"data":{"logoutAll":true}}"""))

        assertTrue(repo.signOutEverywhere().isSuccess)

        val request = server.takeRequest()
        assertTrue(request.body?.utf8().orEmpty().contains("logoutAll"))
        assertEquals("Bearer a1", request.headers["Authorization"])
        assertFalse(sessionRepository.sessionFlow.first().isAuthenticated)
    }

    @Test
    fun demoSignIn_fallsBackToLocalWhenLoginRejected() = runTest {
        val sessionRepository = InMemorySessionRepository()
        val repo = repository(sessionRepository)
        server.enqueue(
            MockResponse(
                code = 200,
                body = """{"errors":[{"message":"Confirma tu correo","extensions":{"code":"EMAIL_NOT_VERIFIED"}}]}"""
            )
        )

        val (profile, workspace) = repo.signInDemoAccount("taller")

        assertEquals(KarsysSyntheticCatalog.workshopSeed.profile.publicId, profile.publicId)
        assertTrue(workspace.vehicles.isNotEmpty())
        assertEquals(1, server.requestCount)
        assertFalse(server.takeRequest().body?.utf8().orEmpty().contains("Register"))
        assertFalse(sessionRepository.sessionFlow.first().hasRemoteTokens)
    }

    private fun refreshResponse(access: String, refresh: String) = MockResponse(
        code = 200,
        body = """
            {"data":{"refreshToken":{"accessToken":"$access","expiresIn":3600,"refreshToken":"$refresh","refreshExpiresIn":2592000,
              "user":{"id":"019b-user","username":"ana","email":"ana@example.test","fullName":"Ana Pérez",
                      "emailVerified":true,"roles":[],"partnerId":"42"}}}}
        """.trimIndent()
    )

    private fun remoteRepository(sessionRepository: SessionRepository) = DefaultKarsysClientRepository(
        sessionRepository = sessionRepository,
        remoteDataSource = KarsysRemoteDataSource(),
        authApi = KarsysAuthApi()
    )

    @Test
    fun signOut_withExpiredAccessToken_refreshesThenLogsOutWithNewRefreshToken() = runTest {
        val sessionRepository = InMemorySessionRepository(
            remoteSession().copy(expiresAtEpochMillis = System.currentTimeMillis() - 1_000L)
        )
        val repo = repository(sessionRepository)
        server.enqueue(refreshResponse(access = "a2", refresh = "r2"))
        server.enqueue(MockResponse(code = 200, body = """{"data":{"logout":true}}"""))

        repo.signOut()

        assertTrue(server.takeRequest().body?.utf8().orEmpty().contains("RefreshToken"))
        val logout = server.takeRequest()
        assertEquals("Bearer a2", logout.headers["Authorization"])
        assertTrue(logout.body?.utf8().orEmpty().contains("\"refreshToken\":\"r2\""))
        assertFalse(sessionRepository.sessionFlow.first().isAuthenticated)
    }

    @Test
    fun login_loadsRemoteVehiclesWithNewToken() = runTest {
        val sessionRepository = InMemorySessionRepository()
        val repo = remoteRepository(sessionRepository).also { it.setServerBaseUrl(baseUrl) }
        server.enqueue(loginResponse())

        val (_, workspace) = repo.signInWithCredentials("ana@example.test", "clave-segura-1")

        assertTrue(workspace.vehicles.isEmpty())
        assertEquals(1, server.requestCount)
        assertFalse(server.takeRequest().body?.utf8().orEmpty().contains("clientCars("))
    }

    @Test
    fun restore_refreshRejected_returnsNull() = runTest {
        val sessionRepository = InMemorySessionRepository(
            remoteSession().copy(partnerId = "42", expiresAtEpochMillis = System.currentTimeMillis() - 1_000L)
        )
        val repo = remoteRepository(sessionRepository).also { it.setServerBaseUrl(baseUrl) }
        server.enqueue(
            MockResponse(
                code = 200,
                body = """{"errors":[{"message":"Sesión inválida","extensions":{"code":"UNAUTHENTICATED","reason":"REUSED"}}]}"""
            )
        )

        val restored = repo.restoreAuthenticatedWorkspace(sessionRepository.sessionFlow.first())

        assertEquals(null, restored)
        assertFalse(sessionRepository.sessionFlow.first().isAuthenticated)
    }

    @Test
    fun restore_expiredRefreshToken_clearsWithoutNetwork() = runTest {
        val sessionRepository = InMemorySessionRepository(
            remoteSession().copy(refreshExpiresAtEpochMillis = System.currentTimeMillis() - 1_000L)
        )
        val repo = remoteRepository(sessionRepository).also { it.setServerBaseUrl(baseUrl) }

        val restored = repo.restoreAuthenticatedWorkspace(sessionRepository.sessionFlow.first())

        assertEquals(null, restored)
        assertEquals(0, server.requestCount)
        assertFalse(sessionRepository.sessionFlow.first().isAuthenticated)
    }

    @Test
    fun restore_legacyRemoteSessionWithoutRefreshToken_clears() = runTest {
        val sessionRepository = InMemorySessionRepository(remoteSession().copy(refreshToken = null))
        val repo = remoteRepository(sessionRepository).also { it.setServerBaseUrl(baseUrl) }

        val restored = repo.restoreAuthenticatedWorkspace(sessionRepository.sessionFlow.first())

        assertEquals(null, restored)
        assertFalse(sessionRepository.sessionFlow.first().isAuthenticated)
    }

    private fun remoteSession() = AuthSession(
        accessToken = "a1",
        refreshToken = "r1",
        userId = "019b-user",
        expiresAtEpochMillis = System.currentTimeMillis() + 3_600_000L
    )
}
