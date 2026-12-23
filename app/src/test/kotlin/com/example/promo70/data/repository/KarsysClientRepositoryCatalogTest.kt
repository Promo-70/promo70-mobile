package com.example.promo70.data.repository

import com.example.promo70.data.remote.auth.KarsysAuthApi
import com.example.promo70.data.remote.catalog.KarsysCatalogApi
import com.example.promo70.data.remote.catalog.PublicCatalogSource
import com.example.promo70.data.remote.profile.KarsysProfileApi
import com.example.promo70.model.AuthSession
import com.example.promo70.model.SavedVehicle
import com.example.promo70.testing.InMemoryPreferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class KarsysClientRepositoryCatalogTest {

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
        sessionRepository: SessionRepository = InMemorySessionRepository(),
        prefs: InMemoryPreferencesDataStore = InMemoryPreferencesDataStore(),
        catalogEnabled: Boolean = false
    ): DefaultKarsysClientRepository {
        return DefaultKarsysClientRepository(
            sessionRepository = sessionRepository,
            preferencesDataStore = prefs,
            authApi = KarsysAuthApi(),
            profileApi = KarsysProfileApi(),
            catalogApi = KarsysCatalogApi(),
            publicCatalogSource = PublicCatalogSource(enabled = catalogEnabled)
        ).also { it.setServerBaseUrl(baseUrl) }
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

    private fun enqueueBootstrap(rate: String = "947.402800") {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """{"data":{"currentRate":{"rateValue":"$rate","effectiveDate":"2026-12-23T04:00:00.000Z"}}}"""
            )
        )
        server.enqueue(
            MockResponse(
                code = 200,
                body = """{"data":{"vehicleBrands":[{"id":"6","name":"Toyota"}]}}"""
            )
        )
    }

    private fun drainBodies(): List<String> {
        val bodies = mutableListOf<String>()
        repeat(server.requestCount) {
            bodies += server.takeRequest().body?.utf8().orEmpty()
        }
        return bodies
    }

    @Test
    fun bootstrap_catalogDisabled_returnsRateAndBrandsOnly() = runTest {
        val repo = repository()
        enqueueBootstrap()

        val bootstrap = repo.fetchRemoteBootstrap().getOrThrow()

        assertFalse(bootstrap.catalogAvailable)
        assertTrue(bootstrap.parts.isEmpty())
        assertTrue(bootstrap.categories.isEmpty())
        assertEquals(1, bootstrap.vehicleBrands.size)
        assertEquals("Toyota", bootstrap.vehicleBrands.first().name)
        assertEquals("947.402800", bootstrap.rate?.rateValue)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun bootstrap_offline_usesCachedRate() = runTest {
        val prefs = InMemoryPreferencesDataStore()
        val repo = repository(prefs = prefs)
        enqueueBootstrap()
        repo.fetchRemoteBootstrap().getOrThrow()
        drainBodies()

        server.close()

        val offline = repo.fetchRemoteBootstrap()
        assertTrue(offline.isFailure)
        val cached = repo.cachedRate()
        assertNotNull(cached)
        assertEquals("947.402800", cached?.rateValue)
        assertTrue(cached?.fromCache == true)
    }

    @Test
    fun productPrice_withSession_sendsBearer() = runTest {
        val repo = repository(sessionRepository = InMemorySessionRepository(remoteSession()))
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {"data":{"productPrice":{
                      "usd":"38.00","ves":"36001.31","rateValue":"947.402800",
                      "rateDate":"2026-12-23T04:00:00.000Z","quoteRequired":false,"quoteMessage":null
                    }}}
                """.trimIndent()
            )
        )

        val price = repo.fetchProductPrice("01960000-0000-7000-8000-000000000011", 1).getOrThrow()

        assertEquals("38.00", price.usd)
        assertEquals("Bearer a1", server.takeRequest().headers["Authorization"])
    }

    @Test
    fun productPrice_fallsBackToVisitorWhenSessionExpired() = runTest {
        val sessionRepository = InMemorySessionRepository(
            remoteSession(expiresAt = System.currentTimeMillis() - 1_000L)
        )
        val repo = repository(sessionRepository = sessionRepository)
        server.enqueue(
            MockResponse(
                code = 200,
                body = """{"errors":[{"message":"Sesión inválida","extensions":{"code":"UNAUTHENTICATED","reason":"REUSED"}}]}"""
            )
        )
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {"data":{"productPrice":{
                      "usd":"40.00","ves":"37896.11","rateValue":"947.402800",
                      "rateDate":"2026-12-23T04:00:00.000Z","quoteRequired":false,"quoteMessage":null
                    }}}
                """.trimIndent()
            )
        )

        val price = repo.fetchProductPrice("01960000-0000-7000-8000-000000000011", 1).getOrThrow()

        assertEquals("40.00", price.usd)
        val refresh = server.takeRequest()
        assertTrue(refresh.body?.utf8().orEmpty().contains("RefreshToken"))
        val visitor = server.takeRequest()
        assertTrue(visitor.body?.utf8().orEmpty().contains("ProductPrice"))
        assertEquals(null, visitor.headers["Authorization"])
        assertFalse(sessionRepository.sessionFlow.first().isAuthenticated)
    }

    @Test
    fun noForbiddenCrudCalls() = runTest {
        val repo = repository()
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {"data":{"login":{"accessToken":"a1","expiresIn":3600,"refreshToken":"r1","refreshExpiresIn":2592000,
                      "user":{"id":"019b-user","username":"ana","email":"ana@example.test","fullName":"Ana Pérez",
                              "emailVerified":true,"roles":[],"partnerId":"42"}}}}
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {"data":{"me":{"id":"019b-user","username":"ana","email":"ana@example.test",
                      "fullName":"Ana Pérez","emailVerified":true,"roles":[],"partnerId":"42"}}}
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {"data":{"myPartner":{"id":"42","publicId":"019b-partner","taxId":"V12345678","name":"Ana Pérez",
                      "email":null,"phone":null,"address":null,"partnerType":"CUSTOMER","customerCategory":null,
                      "acceptsMarketingContact":false}}}
                """.trimIndent()
            )
        )
        server.enqueue(MockResponse(code = 200, body = """{"data":{"myPermissions":[]}}"""))
        enqueueBootstrap()

        repo.signInWithCredentials("ana@example.test", "clave-segura-1")
        repo.fetchRemoteBootstrap().getOrThrow()

        val bodies = drainBodies()
        assertTrue(bodies.isNotEmpty())
        bodies.forEach { body ->
            assertFalse(body.contains("products("))
            assertFalse(body.contains("productCategories("))
            assertFalse(body.contains("carBrands("))
            assertFalse(body.contains("cars("))
            assertFalse(body.contains("clientCars("))
            assertFalse(body.contains("rates("))
            assertFalse(body.contains("currencies("))
        }
    }

    @Test
    fun savedVehicles_legacyBackendIdStillListed() = runTest {
        val sessionRepository = InMemorySessionRepository(remoteSession())
        val repo = repository(sessionRepository = sessionRepository)
        val legacy = SavedVehicle(
            publicId = "veh-legacy",
            brand = "Toyota",
            model = "Corolla",
            year = 2006,
            backendId = "99"
        )
        repo.persistWorkspace(
            "019b-user",
            PersistedCustomerWorkspace(vehicles = listOf(legacy))
        )
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {"data":{"me":{"id":"019b-user","username":"ana","email":"ana@example.test",
                      "fullName":"Ana Pérez","emailVerified":true,"roles":[],"partnerId":"42"}}}
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {"data":{"myPartner":{"id":"42","publicId":"019b-partner","taxId":"V12345678","name":"Ana Pérez",
                      "email":null,"phone":null,"address":null,"partnerType":"CUSTOMER","customerCategory":null,
                      "acceptsMarketingContact":false}}}
                """.trimIndent()
            )
        )
        server.enqueue(MockResponse(code = 200, body = """{"data":{"myPermissions":[]}}"""))

        val restored = repo.restoreAuthenticatedWorkspace(sessionRepository.sessionFlow.first())

        assertEquals(1, restored?.second?.vehicles?.size)
        assertEquals("99", restored?.second?.vehicles?.first()?.backendId)
        drainBodies().forEach { body ->
            assertFalse(body.contains("clientCars("))
        }
    }
}
