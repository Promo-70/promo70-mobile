package com.example.promo70.data.repository

import com.example.promo70.data.remote.auth.KarsysAuthApi
import com.example.promo70.data.remote.catalog.KarsysCatalogApi
import com.example.promo70.data.remote.catalog.PublicCatalogSource
import com.example.promo70.data.remote.orders.KarsysOrdersApi
import com.example.promo70.data.remote.orders.OrderLineInputRequest
import com.example.promo70.data.remote.orders.PlaceOrderRequest
import com.example.promo70.data.remote.profile.KarsysProfileApi
import com.example.promo70.model.AuthSession
import com.example.promo70.model.CustomerOrderStatus
import com.example.promo70.model.DeliveryMode
import com.example.promo70.testing.InMemoryPreferencesDataStore
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class KarsysClientRepositoryOrdersTest {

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
        accessToken = "tok-1",
        refreshToken = "ref-1",
        userId = USER_ID,
        expiresAtEpochMillis = System.currentTimeMillis() + 3_600_000L,
        email = "ana@example.test",
        partnerId = "42"
    )

    private suspend fun repository(
        prefs: InMemoryPreferencesDataStore = InMemoryPreferencesDataStore()
    ): DefaultKarsysClientRepository {
        return DefaultKarsysClientRepository(
            sessionRepository = InMemorySessionRepository(remoteSession()),
            preferencesDataStore = prefs,
            authApi = KarsysAuthApi(),
            profileApi = KarsysProfileApi(),
            catalogApi = KarsysCatalogApi(),
            publicCatalogSource = PublicCatalogSource(enabled = false),
            ordersApi = KarsysOrdersApi()
        ).also { it.setServerBaseUrl(baseUrl) }
    }

    private fun orderJson(status: String = "RECEIVED"): String = """
        {
          "publicId": "$ORDER_ID",
          "orderNumber": "VTA-2026-0001",
          "status": "$status",
          "paymentStatus": "NONE",
          "deliveryType": "PICKUP",
          "deliveryAddress": null,
          "authorizedReceiver": null,
          "exchangeRateVes": "950.000000",
          "taxTotalUsd": "8.00",
          "taxTotalVes": "7600.00",
          "totalUsd": "58.00",
          "totalVes": "55100.00",
          "balanceDueUsd": "58.00",
          "isCreditSale": false,
          "dueDate": null,
          "receivedAt": "2026-12-30T14:00:00.000Z",
          "timeline": [{ "status": "RECEIVED", "at": "2026-12-30T14:00:00.000Z" }],
          "lines": [],
          "payments": []
        }
    """.trimIndent()

    @Test
    fun loadMyOrders_andLoadMyOrder_fallbackToCacheOffline() = runTest {
        val prefs = InMemoryPreferencesDataStore()
        val repo = repository(prefs)
        server.enqueue(MockResponse(code = 200, body = """{"data":{"myOrders":[${orderJson()}]}}"""))

        val online = repo.loadMyOrders().getOrThrow()
        assertFalse(online.fromCache)
        assertEquals(1, online.orders.size)

        server.close()

        val offlineList = repo.loadMyOrders().getOrThrow()
        assertTrue(offlineList.fromCache)
        assertEquals(ORDER_ID, offlineList.orders.first().publicId)

        val offlineDetail = repo.loadMyOrder(ORDER_ID).getOrThrow()
        assertEquals("VTA-2026-0001", offlineDetail.orderNumber)
    }

    @Test
    fun cancelMyOrder_updatesCachedOrdersSnapshot() = runTest {
        val prefs = InMemoryPreferencesDataStore()
        val repo = repository(prefs)
        server.enqueue(MockResponse(code = 200, body = """{"data":{"myOrders":[${orderJson("RECEIVED")}]}}"""))
        repo.loadMyOrders().getOrThrow()

        server.enqueue(MockResponse(code = 200, body = """{"data":{"cancelMyOrder":${orderJson("CANCELLED")}}}"""))
        val cancelled = repo.cancelMyOrder(ORDER_ID).getOrThrow()
        assertEquals(CustomerOrderStatus.CANCELLED, cancelled.status)

        server.close()

        val cached = repo.loadMyOrders().getOrThrow()
        assertTrue(cached.fromCache)
        assertEquals(CustomerOrderStatus.CANCELLED, cached.orders.first().status)
    }

    @Test
    fun loadMyPurchaseHistory_cachesForOfflineAccess() = runTest {
        val prefs = InMemoryPreferencesDataStore()
        val repo = repository(prefs)
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {
                      "data": {
                        "myPurchaseHistory": [
                          {
                            "productId": "101",
                            "internalSku": "BRK-001",
                            "name": "Pastillas de freno",
                            "timesPurchased": 2,
                            "totalQty": "4",
                            "lastQty": "2",
                            "lastPurchasedAt": "2026-12-28T10:00:00.000Z"
                          }
                        ]
                      }
                    }
                """.trimIndent()
            )
        )

        val online = repo.loadMyPurchaseHistory().getOrThrow()
        assertFalse(online.fromCache)
        assertEquals(1, online.items.size)

        server.close()

        val offline = repo.loadMyPurchaseHistory().getOrThrow()
        assertTrue(offline.fromCache)
        assertEquals("BRK-001", offline.items.first().internalSku)
    }

    @Test
    fun loadMyReceipt_andPlaceOrder_returnBackendPayloads() = runTest {
        val repo = repository()
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {
                      "data": {
                        "myReceipt": {
                          "publicId": "inv-1",
                          "documentNumber": "FC-000099",
                          "type": "FC",
                          "issueDate": "2026-12-30T15:00:00.000Z",
                          "rate": "950.000000",
                          "totalUsd": "58.00",
                          "totalVes": "55100.00",
                          "invoiceLines": []
                        }
                      }
                    }
                """.trimIndent()
            )
        )
        val receipt = repo.loadMyReceipt(ORDER_ID).getOrThrow()
        assertEquals("FC-000099", receipt.documentNumber)

        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {
                      "data": {
                        "placeOrder": {
                          "publicId": "$ORDER_ID",
                          "orderNumber": "VTA-2026-0005",
                          "deliveryType": "PICKUP",
                          "exchangeRateVes": "950.000000",
                          "subtotalUsd": "50.00",
                          "taxTotalUsd": "8.00",
                          "taxTotalVes": "7600.00",
                          "totalUsd": "58.00",
                          "totalVes": "55100.00"
                        }
                      }
                    }
                """.trimIndent()
            )
        )
        val placed = repo.placeOrder(
            PlaceOrderRequest(
                publicId = ORDER_ID,
                lines = listOf(OrderLineInputRequest("101", "2")),
                deliveryMode = DeliveryMode.STORE_PICKUP
            )
        ).getOrThrow()
        assertEquals("VTA-2026-0005", placed.orderNumber)
        assertEquals("8.00", placed.taxTotalUsd)
    }

    companion object {
        private const val USER_ID = "019b-user"
        private const val ORDER_ID = "019b0000-0000-7000-8000-000000000301"
    }
}
