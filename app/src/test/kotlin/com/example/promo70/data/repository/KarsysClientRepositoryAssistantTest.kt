package com.example.promo70.data.repository

import com.example.promo70.data.remote.KarsysGraphQlException
import com.example.promo70.data.remote.assistant.KarsysAssistantApi
import com.example.promo70.data.remote.auth.KarsysAuthApi
import com.example.promo70.data.remote.catalog.KarsysCatalogApi
import com.example.promo70.data.remote.catalog.PublicCatalogSource
import com.example.promo70.data.remote.profile.KarsysProfileApi
import com.example.promo70.model.AuthSession
import com.example.promo70.testing.InMemoryPreferencesDataStore
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class KarsysClientRepositoryAssistantTest {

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

    private fun remoteSession(
        expiresAt: Long = System.currentTimeMillis() + 3_600_000L
    ) = AuthSession(
        accessToken = "a1",
        refreshToken = "r1",
        userId = "019b-user",
        expiresAtEpochMillis = expiresAt,
        email = "ana@example.test",
        partnerId = "42"
    )

    private suspend fun repository(
        session: AuthSession = AuthSession()
    ): DefaultKarsysClientRepository {
        return DefaultKarsysClientRepository(
            sessionRepository = InMemorySessionRepository(session),
            preferencesDataStore = InMemoryPreferencesDataStore(),
            authApi = KarsysAuthApi(),
            profileApi = KarsysProfileApi(),
            catalogApi = KarsysCatalogApi(),
            publicCatalogSource = PublicCatalogSource(enabled = false),
            assistantApi = KarsysAssistantApi()
        ).also { it.setServerBaseUrl(baseUrl) }
    }

    @Test
    fun ask_withSession_sendsBearer() = runTest {
        val repo = repository(remoteSession())
        server.enqueue(MockResponse(code = 200, body = FALLBACK_BODY))

        val result = repo.askAssistant("pastillas", carId = "13", vehicleText = null)

        assertTrue(result.isSuccess)
        assertEquals("Bearer a1", server.takeRequest().headers["Authorization"])
    }

    @Test
    fun ask_fallsBackToVisitorWhenSessionExpired() = runTest {
        val repo = repository(
            remoteSession(expiresAt = System.currentTimeMillis() - 1_000L)
        )
        server.enqueue(
            MockResponse(
                code = 200,
                body = """{"errors":[{"message":"Sesión reutilizada.","extensions":{"code":"UNAUTHENTICATED","reason":"REUSED"}}]}"""
            )
        )
        server.enqueue(MockResponse(code = 200, body = FALLBACK_BODY))

        val result = repo.askAssistant("pastillas", carId = null, vehicleText = null)

        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().fallback)
        server.takeRequest()
        assertNull(server.takeRequest().headers["Authorization"])
    }

    @Test
    fun confirm_conflict_returnsFailureWithServerMessage() = runTest {
        val repo = repository(remoteSession())
        server.enqueue(
            MockResponse(
                code = 200,
                body = """{"errors":[{"message":"Ya confirmaste otro candidato.","extensions":{"code":"CONFLICT"}}]}"""
            )
        )

        val result = repo.confirmAssistantCandidate(QUERY_ID, PRODUCT_ID)

        assertTrue(result.isFailure)
        val error = result.exceptionOrNull() as KarsysGraphQlException
        assertEquals("CONFLICT", error.code)
        assertEquals("Ya confirmaste otro candidato.", error.message)
    }

    @Test
    fun confirm_afterAskWithSession_doesNotFallBackToVisitor() = runTest {
        val sessions = InMemorySessionRepository(remoteSession())
        val repo = DefaultKarsysClientRepository(
            sessionRepository = sessions,
            preferencesDataStore = InMemoryPreferencesDataStore(),
            authApi = KarsysAuthApi(),
            profileApi = KarsysProfileApi(),
            catalogApi = KarsysCatalogApi(),
            publicCatalogSource = PublicCatalogSource(enabled = false),
            assistantApi = KarsysAssistantApi()
        ).also { it.setServerBaseUrl(baseUrl) }
        server.enqueue(MockResponse(code = 200, body = FALLBACK_BODY))
        assertTrue(repo.askAssistant("pastillas", carId = null, vehicleText = null).isSuccess)
        server.takeRequest()

        sessions.clearSession()
        val confirm = repo.confirmAssistantCandidate(QUERY_ID, PRODUCT_ID)

        assertTrue(confirm.isFailure)
        assertEquals(1, server.requestCount)
    }

    companion object {
        private const val QUERY_ID = "01a2a34d-d9be-76b3-9417-811631bf1d07"
        private const val PRODUCT_ID = "01a249ef-81ee-70dc-89ab-6e6ca0f2e3fc"
        private const val FALLBACK_BODY =
            """{"data":{"askAssistant":{"queryId":"$QUERY_ID","status":"ABSTAIN","clarification":null,"message":"El asistente no está disponible ahora. Busca por código o por vehículo.","lowConfidence":false,"fallback":true,"fallbackOperations":["searchByCode","searchByVehicle"],"candidates":[]}}}"""
    }
}
