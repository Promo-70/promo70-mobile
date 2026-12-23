package com.example.promo70.data.repository

import com.example.promo70.data.remote.KarsysRemoteDataSource
import com.example.promo70.data.remote.auth.KarsysAuthApi
import com.example.promo70.data.remote.profile.KarsysProfileApi
import com.example.promo70.data.repository.DefaultKarsysClientRepository.Companion.pendingPartnerKey
import com.example.promo70.model.AccountType
import com.example.promo70.model.AuthSession
import com.example.promo70.model.PendingPartnerDetails
import com.example.promo70.testing.InMemoryPreferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class KarsysClientRepositoryProfileTest {

    private lateinit var server: MockWebServer
    private lateinit var baseUrl: String
    private val json = Json { ignoreUnknownKeys = true }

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
        prefs: InMemoryPreferencesDataStore? = null,
        remote: Boolean = false
    ): DefaultKarsysClientRepository {
        return DefaultKarsysClientRepository(
            sessionRepository = sessionRepository,
            preferencesDataStore = prefs,
            remoteDataSource = if (remote) KarsysRemoteDataSource() else null,
            authApi = KarsysAuthApi(),
            profileApi = KarsysProfileApi()
        ).also { it.setServerBaseUrl(baseUrl) }
    }

    private fun remoteSession() = AuthSession(
        accessToken = "a1",
        refreshToken = "r1",
        userId = "019b-user",
        expiresAtEpochMillis = System.currentTimeMillis() + 3_600_000L,
        email = "ana@example.test",
        partnerId = "42"
    )

    private fun meResponse() = MockResponse(
        code = 200,
        body = """
            {"data":{"me":{"id":"019b-user","username":"ana","email":"ana@example.test",
              "fullName":"Ana Pérez","emailVerified":true,"roles":[],"partnerId":"42"}}}
        """.trimIndent()
    )

    private fun partnerResponse(
        taxId: String? = "V12345678",
        category: String? = "WORKSHOP_MECHANIC",
        phone: String? = "0414-0000000",
        address: String? = "Barquisimeto",
        contactEmail: String? = "taller@example.test"
    ): MockResponse {
        val tax = taxId?.let { "\"$it\"" } ?: "null"
        val cat = category?.let { "\"$it\"" } ?: "null"
        val ph = phone?.let { "\"$it\"" } ?: "null"
        val addr = address?.let { "\"$it\"" } ?: "null"
        val mail = contactEmail?.let { "\"$it\"" } ?: "null"
        return MockResponse(
            code = 200,
            body = """
                {"data":{"myPartner":{"id":"42","publicId":"019b-partner","taxId":$tax,"name":"Taller Ana",
                  "email":$mail,"phone":$ph,"address":$addr,"partnerType":"CUSTOMER","customerCategory":$cat,
                  "acceptsMarketingContact":false}}}
            """.trimIndent()
        )
    }

    private fun permissionsResponse(vararg codes: String): MockResponse {
        val list = codes.joinToString(",") { "\"$it\"" }
        return MockResponse(code = 200, body = """{"data":{"myPermissions":[$list]}}""")
    }

    private fun loginResponse() = MockResponse(
        code = 200,
        body = """
            {"data":{"login":{"accessToken":"a1","expiresIn":3600,"refreshToken":"r1","refreshExpiresIn":2592000,
              "user":{"id":"019b-user","username":"ana","email":"ana@example.test","fullName":"Ana Pérez",
                      "emailVerified":true,"roles":[],"partnerId":"42"}}}}
        """.trimIndent()
    )

    private fun drainBodies(): List<String> {
        val bodies = mutableListOf<String>()
        repeat(server.requestCount) {
            bodies += server.takeRequest().body?.utf8().orEmpty()
        }
        return bodies
    }

    @Test
    fun loadProfile_mapsPartnerFieldsAndPermissions() = runTest {
        val sessionRepository = InMemorySessionRepository(remoteSession())
        val repo = repository(sessionRepository, InMemoryPreferencesDataStore())
        server.enqueue(meResponse())
        server.enqueue(partnerResponse())
        server.enqueue(permissionsResponse("sales.quote.read"))

        val snapshot = repo.loadProfile().getOrThrow()

        assertEquals(AccountType.WORKSHOP, snapshot.profile.accountType)
        assertEquals("0414-0000000", snapshot.profile.phone)
        assertEquals("Barquisimeto", snapshot.profile.address)
        assertEquals("taller@example.test", snapshot.profile.contactEmail)
        assertEquals("ana@example.test", snapshot.profile.email)
        assertEquals("V12345678", snapshot.profile.documentId)
        assertEquals("42", snapshot.profile.partnerId)
        assertTrue(snapshot.permissions.allows("sales.quote.read"))
        assertFalse(snapshot.permissions.allows("sales.quote.create"))
        assertFalse(snapshot.fromCache)
    }

    @Test
    fun nullCategory_mapsToParticular() = runTest {
        val sessionRepository = InMemorySessionRepository(remoteSession())
        val repo = repository(sessionRepository, InMemoryPreferencesDataStore())
        server.enqueue(meResponse())
        server.enqueue(partnerResponse(category = null))
        server.enqueue(permissionsResponse())

        val snapshot = repo.loadProfile().getOrThrow()

        assertEquals(AccountType.PARTICULAR, snapshot.profile.accountType)
    }

    @Test
    fun offline_returnsCachedProfileWithTimestamp() = runTest {
        val sessionRepository = InMemorySessionRepository(remoteSession())
        val prefs = InMemoryPreferencesDataStore()
        val repo = repository(sessionRepository, prefs)
        server.enqueue(meResponse())
        server.enqueue(partnerResponse())
        server.enqueue(permissionsResponse("sales.quote.read"))

        val first = repo.loadProfile().getOrThrow()
        server.close()

        val cached = repo.loadProfile().getOrThrow()

        assertTrue(cached.fromCache)
        assertEquals(first.updatedAtEpochMillis, cached.updatedAtEpochMillis)
        assertEquals(first.profile, cached.profile)
        assertTrue(cached.permissions.allows("sales.quote.read"))
    }

    @Test
    fun pendingTaxId_appliedOnFirstLoad() = runTest {
        val sessionRepository = InMemorySessionRepository(remoteSession())
        val prefs = InMemoryPreferencesDataStore()
        val repo = repository(sessionRepository, prefs)
        prefs.updateData { current ->
            current.toMutablePreferences().apply {
                this[pendingPartnerKey("ana@example.test")] =
                    json.encodeToString(PendingPartnerDetails.serializer(), PendingPartnerDetails("ana@example.test", "V12345678"))
            }
        }
        server.enqueue(meResponse())
        server.enqueue(partnerResponse(taxId = null))
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {"data":{"updateMyPartner":{"id":"42","publicId":"019b-partner","taxId":"V12345678","name":"Taller Ana",
                      "email":"taller@example.test","phone":"0414-0000000","address":"Barquisimeto","partnerType":"CUSTOMER",
                      "customerCategory":"WORKSHOP_MECHANIC","acceptsMarketingContact":false}}}
                """.trimIndent()
            )
        )
        server.enqueue(permissionsResponse())

        val snapshot = repo.loadProfile().getOrThrow()

        val bodies = drainBodies()
        assertTrue(bodies.any { it.contains("UpdateMyPartner") && it.contains("V12345678") })
        assertEquals("V12345678", snapshot.profile.documentId)
        assertNull(prefs.data.first()[pendingPartnerKey("ana@example.test")])
    }

    @Test
    fun pendingTaxId_notAppliedWhenPartnerHasOne() = runTest {
        val sessionRepository = InMemorySessionRepository(remoteSession())
        val prefs = InMemoryPreferencesDataStore()
        val repo = repository(sessionRepository, prefs)
        prefs.updateData { current ->
            current.toMutablePreferences().apply {
                this[pendingPartnerKey("ana@example.test")] =
                    json.encodeToString(PendingPartnerDetails.serializer(), PendingPartnerDetails("ana@example.test", "V99999999"))
            }
        }
        server.enqueue(meResponse())
        server.enqueue(partnerResponse(taxId = "V12345678"))
        server.enqueue(permissionsResponse())

        val snapshot = repo.loadProfile().getOrThrow()

        val bodies = drainBodies()
        assertFalse(bodies.any { it.contains("UpdateMyPartner") })
        assertEquals("V12345678", snapshot.profile.documentId)
        assertNull(prefs.data.first()[pendingPartnerKey("ana@example.test")])
    }

    @Test
    fun noGenericCrudCalls() = runTest {
        val sessionRepository = InMemorySessionRepository()
        val repo = repository(sessionRepository, InMemoryPreferencesDataStore(), remote = true)
        server.enqueue(loginResponse())
        server.enqueue(meResponse())
        server.enqueue(partnerResponse())
        server.enqueue(permissionsResponse())
        server.enqueue(MockResponse(code = 200, body = """{"data":{"clientCars":[]}}"""))

        repo.signInWithCredentials("ana@example.test", "clave-segura-1")

        val bodies = drainBodies()
        assertTrue(bodies.any { it.contains("myPartner") })
        bodies.forEach { body ->
            assertFalse(body.contains("users("))
            assertFalse(body.contains("partners("))
            assertFalse(body.contains("createPartner"))
            assertFalse(body.contains("updateUser"))
        }
    }

    @Test
    fun loadProfile_doesNotRewriteSessionTokens() = runTest {
        val inner = InMemorySessionRepository(
            remoteSession().copy(refreshToken = "r-live", documentId = "")
        )
        val sessionRepository = RecordingSessionRepository(inner)
        val repo = repository(sessionRepository, InMemoryPreferencesDataStore())
        server.enqueue(meResponse())
        server.enqueue(partnerResponse())
        server.enqueue(permissionsResponse())

        repo.loadProfile().getOrThrow()

        assertEquals(0, sessionRepository.saveSessionCalls)
        assertEquals("r-live", inner.sessionFlow.first().refreshToken)
        assertTrue(inner.sessionFlow.first().isAuthenticated)
    }

    @Test
    fun updateProfile_reloadOffline_keepsUpdatedFields() = runTest {
        val sessionRepository = InMemorySessionRepository(remoteSession())
        val repo = repository(sessionRepository, InMemoryPreferencesDataStore())
        server.enqueue(meResponse())
        server.enqueue(partnerResponse(phone = "0414-0000000"))
        server.enqueue(permissionsResponse())
        repo.loadProfile().getOrThrow()

        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {"data":{"updateMyPartner":{"id":"42","publicId":"019b-partner","taxId":"V12345678","name":"Taller Ana",
                      "email":"taller@example.test","phone":"0414-1111111","address":"Barquisimeto","partnerType":"CUSTOMER",
                      "customerCategory":"WORKSHOP_MECHANIC","acceptsMarketingContact":false}}}
                """.trimIndent()
            )
        )

        val snapshot = repo.updateProfile(com.example.promo70.data.remote.profile.MyPartnerUpdate(phone = "0414-1111111")).getOrThrow()

        assertEquals("0414-1111111", snapshot.profile.phone)
        assertFalse(snapshot.fromCache)
    }

    @Test
    fun pendingTaxId_conflict_stillLoadsProfile() = runTest {
        val sessionRepository = InMemorySessionRepository(remoteSession())
        val prefs = InMemoryPreferencesDataStore()
        val repo = repository(sessionRepository, prefs)
        prefs.updateData { current ->
            current.toMutablePreferences().apply {
                this[pendingPartnerKey("ana@example.test")] =
                    json.encodeToString(PendingPartnerDetails.serializer(), PendingPartnerDetails("ana@example.test", "V12345678"))
            }
        }
        server.enqueue(meResponse())
        server.enqueue(partnerResponse(taxId = null, phone = "0414-0000000"))
        server.enqueue(
            MockResponse(
                code = 200,
                body = """{"errors":[{"message":"Ese RIF ya está registrado.","extensions":{"code":"CONFLICT","details":{"field":"taxId"}}}]}"""
            )
        )
        server.enqueue(permissionsResponse("sales.quote.read"))

        val snapshot = repo.loadProfile().getOrThrow()

        assertEquals("0414-0000000", snapshot.profile.phone)
        assertEquals("", snapshot.profile.documentId)
        assertTrue(snapshot.permissions.allows("sales.quote.read"))
        assertEquals("V12345678", repo.readPendingPartnerDetails("ana@example.test")?.taxId)
    }
}

/** Cuenta las escrituras completas de sesión para detectar un `saveSession` que pise tokens. */
private class RecordingSessionRepository(
    private val inner: InMemorySessionRepository
) : SessionRepository by inner {
    var saveSessionCalls: Int = 0
        private set

    override suspend fun saveSession(session: AuthSession) {
        saveSessionCalls += 1
        inner.saveSession(session)
    }
}
