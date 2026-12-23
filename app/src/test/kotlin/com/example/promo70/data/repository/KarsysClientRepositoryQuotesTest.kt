package com.example.promo70.data.repository

import com.example.promo70.data.remote.KarsysGraphQlClient
import com.example.promo70.data.remote.auth.KarsysAuthApi
import com.example.promo70.data.remote.catalog.KarsysCatalogApi
import com.example.promo70.data.remote.catalog.PublicCatalogSource
import com.example.promo70.data.remote.profile.KarsysProfileApi
import com.example.promo70.data.remote.quotes.KarsysQuotesApi
import com.example.promo70.data.remote.quotes.QuoteLineRequest
import com.example.promo70.domain.UuidV7Generator
import com.example.promo70.model.AuthSession
import com.example.promo70.model.QuoteStatus
import com.example.promo70.testing.InMemoryPreferencesDataStore
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class KarsysClientRepositoryQuotesTest {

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

    private fun remoteSession() = AuthSession(
        accessToken = "a1",
        refreshToken = "r1",
        userId = USER_ID,
        expiresAtEpochMillis = System.currentTimeMillis() + 3_600_000L,
        email = "ana@example.test",
        partnerId = "42"
    )

    private suspend fun repository(
        quotesApi: KarsysQuotesApi = KarsysQuotesApi(),
        prefs: InMemoryPreferencesDataStore = InMemoryPreferencesDataStore()
    ): DefaultKarsysClientRepository {
        return DefaultKarsysClientRepository(
            sessionRepository = InMemorySessionRepository(remoteSession()),
            preferencesDataStore = prefs,
            authApi = KarsysAuthApi(),
            profileApi = KarsysProfileApi(),
            catalogApi = KarsysCatalogApi(),
            publicCatalogSource = PublicCatalogSource(enabled = false),
            quotesApi = quotesApi
        ).also { it.setServerBaseUrl(baseUrl) }
    }

    private fun saleBody(
        operation: String,
        status: String = "QUOTATION",
        publicId: String = QUOTE_ID
    ): String {
        val sale = """
            {
              "publicId": "$publicId",
              "orderNumber": "COT-1001",
              "status": "$status",
              "validUntil": "2026-12-30T16:00:00.000Z",
              "quoteExpired": false,
              "confirmedAt": null,
              "exchangeRateVes": "948.966400",
              "totalUsd": "64.00",
              "totalVes": "60733.85",
              "saleLines": []
            }
        """.trimIndent()
        return if (operation == "myQuotes") {
            """{"data":{"myQuotes":[$sale]}}"""
        } else {
            """{"data":{"$operation":$sale}}"""
        }
    }

    private fun sentPublicId(body: String): String {
        return Json.parseToJsonElement(body)
            .jsonObject["variables"]!!
            .jsonObject["input"]!!
            .jsonObject["publicId"]!!
            .jsonPrimitive
            .content
    }

    @Test
    fun requestQuote_retryReusesPublicId() = runTest {
        val shortClient = OkHttpClient.Builder()
            .connectTimeout(1, TimeUnit.SECONDS)
            .readTimeout(1, TimeUnit.SECONDS)
            .writeTimeout(1, TimeUnit.SECONDS)
            .build()
        val repo = repository(quotesApi = KarsysQuotesApi(KarsysGraphQlClient(shortClient)))
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .headersDelay(3, TimeUnit.SECONDS)
                .body(saleBody("requestQuote"))
                .build()
        )
        server.enqueue(
            MockResponse(code = 200, body = saleBody("requestQuote"))
        )

        val first = repo.requestQuote(QUOTE_ID, listOf(QuoteLineRequest(PRODUCT_ID, 2)))
        assertTrue(first.isFailure)
        val second = repo.requestQuote(QUOTE_ID, listOf(QuoteLineRequest(PRODUCT_ID, 2)))
        assertTrue(second.isSuccess)

        val firstBody = server.takeRequest().body?.utf8().orEmpty()
        val secondBody = server.takeRequest().body?.utf8().orEmpty()
        assertEquals(QUOTE_ID, sentPublicId(firstBody))
        assertEquals(QUOTE_ID, sentPublicId(secondBody))
    }

    @Test
    fun loadMyQuotes_offline_returnsCache() = runTest {
        val prefs = InMemoryPreferencesDataStore()
        val repo = repository(prefs = prefs)
        server.enqueue(MockResponse(code = 200, body = saleBody("myQuotes")))

        val online = repo.loadMyQuotes().getOrThrow()
        assertEquals(1, online.quotes.size)
        assertEquals(false, online.fromCache)

        server.close()

        val offline = repo.loadMyQuotes().getOrThrow()
        assertTrue(offline.fromCache)
        assertEquals(QUOTE_ID, offline.quotes.first().publicId)
        assertEquals(online.updatedAtEpochMillis, offline.updatedAtEpochMillis)
    }

    @Test
    fun convertQuote_updatesCachedStatus() = runTest {
        val prefs = InMemoryPreferencesDataStore()
        val repo = repository(prefs = prefs)
        server.enqueue(MockResponse(code = 200, body = saleBody("myQuotes")))
        repo.loadMyQuotes().getOrThrow()
        server.enqueue(MockResponse(code = 200, body = saleBody("convertQuoteToOrder", status = "CONFIRMED")))

        val converted = repo.convertQuote(QUOTE_ID).getOrThrow()
        assertEquals(QuoteStatus.CONFIRMED, converted.status)

        server.close()

        val cached = repo.loadMyQuotes().getOrThrow()
        assertTrue(cached.fromCache)
        assertEquals(QuoteStatus.CONFIRMED, cached.quotes.first().status)
    }

    @Test
    fun requote_generatesNewUuidV7() = runTest {
        val repo = repository()
        server.enqueue(MockResponse(code = 200, body = saleBody("requote", publicId = "placeholder")))

        repo.requote(QUOTE_ID)

        val vars = Json.parseToJsonElement(server.takeRequest().body?.utf8().orEmpty())
            .jsonObject["variables"]!!
            .jsonObject
        assertEquals(QUOTE_ID, vars["publicId"]!!.jsonPrimitive.content)
        val newPublicId = vars["newPublicId"]!!.jsonPrimitive.content
        assertTrue(UuidV7Generator.isValidUuidV7(newPublicId))
    }

    companion object {
        private const val USER_ID = "019b-user"
        private const val QUOTE_ID = "019b0000-0000-7000-8000-000000000001"
        private const val PRODUCT_ID = "01a249ef-a34a-700f-bce6-a0bae148ebed"
    }
}
