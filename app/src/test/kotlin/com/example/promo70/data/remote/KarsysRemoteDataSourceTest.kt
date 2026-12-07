package com.example.promo70.data.remote

import com.example.promo70.BuildConfig
import com.example.promo70.model.CartItem
import com.example.promo70.model.DeliveryMode
import com.example.promo70.model.OrderSyncStatus
import com.example.promo70.model.SalesOrder
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class KarsysRemoteDataSourceTest {

    private lateinit var server: MockWebServer
    private lateinit var dataSource: KarsysRemoteDataSource
    private lateinit var baseUrl: String

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        baseUrl = server.url("/").toString().trimEnd('/')
        dataSource = KarsysRemoteDataSource()
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun checkReadiness_callsReadyEndpointWithLangEsHeader() = runTest {
        server.enqueue(MockResponse(code = 200, body = """{"status":"ok"}"""))

        val ready = dataSource.checkReadiness(baseUrl)
        assertTrue(ready)

        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/ready", request.url.encodedPath)
        assertEquals("es", request.headers["x-lang"])
    }

    @Test
    fun graphQlError_parsesPl04ExtensionsIntoKarsysGraphQlException() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {
                      "errors": [
                        {
                          "message": "Credenciales inválidas",
                          "extensions": {
                            "code": "UNAUTHENTICATED",
                            "traceId": "tr-123",
                            "details": {
                              "field": "password",
                              "reason": "INVALID_PASSWORD"
                            }
                          }
                        }
                      ]
                    }
                """.trimIndent()
            )
        )

        try {
            dataSource.login(baseUrl, "user@karsys.com", "wrongpass")
            fail("Se esperaba KarsysGraphQlException")
        } catch (ex: KarsysGraphQlException) {
            assertEquals("Credenciales inválidas", ex.message)
            assertEquals("UNAUTHENTICATED", ex.code)
            assertEquals("password", ex.field)
            assertEquals("INVALID_PASSWORD", ex.reason)
            assertEquals("tr-123", ex.traceId)
        }
    }

    @Test
    fun fetchActiveBcvRate_picksLatestUsdToVesRateWithDecimalScalar() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {
                      "data": {
                        "currencies": [
                          { "id": "1", "code": "USD", "isBase": true, "symbol": "$" },
                          { "id": "2", "code": "VES", "isBase": false, "symbol": "Bs" }
                        ],
                        "rates": [
                          {
                            "id": "10",
                            "rateValue": "45.500000",
                            "effectiveDate": "2026-04-01T00:00:00.000Z",
                            "fromCurrencyId": "1",
                            "toCurrencyId": "2",
                            "fromCurrency": { "code": "USD" },
                            "toCurrency": { "code": "VES" }
                          },
                          {
                            "id": "11",
                            "rateValue": 48.25,
                            "effectiveDate": "2026-04-10T00:00:00.000Z",
                            "fromCurrencyId": "1",
                            "toCurrencyId": "2",
                            "fromCurrency": { "code": "USD" },
                            "toCurrency": { "code": "VES" }
                          }
                        ]
                      }
                    }
                """.trimIndent()
            )
        )

        val rate = dataSource.fetchActiveBcvRate(baseUrl)
        assertEquals("11", rate?.rateId)
        assertEquals("48.25", rate?.rateValue)
        assertEquals("1", rate?.usdCurrencyId)
        assertEquals("2", rate?.vesCurrencyId)
    }

    @Test
    fun searchByVehicle_parsesVariantRequiredAndQuoteRequiredProducts() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {
                      "data": {
                        "searchByVehicle": {
                          "__typename": "VariantRequired",
                          "kind": "VEHICLE",
                          "field": "carId",
                          "variable": "Motorización",
                          "options": [
                            { "value": "101", "label": "1.6L F16D3 · Sincrónico" },
                            { "value": "102", "label": "1.6L F16D3 · Automático" }
                          ]
                        }
                      }
                    }
                """.trimIndent()
            )
        )

        val variantOutcome = dataSource.searchByVehicle(
            baseUrl = baseUrl,
            brandId = "1",
            modelId = "2",
            year = 2011
        )
        assertTrue(variantOutcome is RemoteVehicleSearchOutcome.VariantSelectionRequired)
        val required = variantOutcome as RemoteVehicleSearchOutcome.VariantSelectionRequired
        assertEquals("carId", required.field)
        assertEquals(2, required.options.size)

        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {
                      "data": {
                        "searchByVehicle": {
                          "__typename": "ProductSearchResult",
                          "total": 1,
                          "emptyMessage": null,
                          "items": [
                            {
                              "id": "01960000-0000-7000-8000-000000000011",
                              "oemCode": "SEED-011",
                              "name": "Amortiguador Delantero Fiesta",
                              "manufacturerBrand": "Gabriel",
                              "description": "Gas presurizado",
                              "availability": "OUT_OF_STOCK",
                              "category": { "name": "Suspensión", "slug": "suspension" },
                              "alternateCodes": ["G-5120"],
                              "technicalSpecs": null,
                              "price": { "quoteRequired": true, "rateDate": null, "usd": null, "ves": null },
                              "equivalents": [],
                              "compatibility": {
                                "level": "DIRECT",
                                "determinantValue": null,
                                "sources": [{ "title": "Catálogo Gabriel", "version": "2026" }]
                              }
                            }
                          ]
                        }
                      }
                    }
                """.trimIndent()
            )
        )

        val productsOutcome = dataSource.searchByVehicle(
            baseUrl = baseUrl,
            brandId = "1",
            modelId = "2",
            year = 2011,
            carId = "101"
        )
        assertTrue(productsOutcome is RemoteVehicleSearchOutcome.ProductsFound)
        val found = productsOutcome as RemoteVehicleSearchOutcome.ProductsFound
        val mapped = dataSource.mapPublicProductToPartItem(found.items.first(), brandHint = "Ford", modelHint = "Fiesta")
        assertTrue(mapped.quoteRequired)
        assertFalse(mapped.isAvailable)
        assertEquals("Catálogo Gabriel v2026", mapped.technicalSource)
    }

    @Test
    fun createSaleIdempotent_skipsCreateWhenPublicIdAlreadyExists() = runTest {
        val publicId = "01960000-0000-7000-8000-000000000999"
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {
                      "data": {
                        "sales": [
                          {
                            "id": "77",
                            "publicId": "$publicId",
                            "orderNumber": "MOB-00000999",
                            "customerId": "5",
                            "channel": "MOBILE",
                            "status": "CONFIRMED",
                            "fulfillmentStatus": "RECEIVED",
                            "deliveryType": "PICKUP",
                            "deliveryAddress": null,
                            "exchangeRateVes": "48.250000",
                            "subtotalUsd": "24.00",
                            "totalUsd": "24.00",
                            "totalVes": "1158.00",
                            "cancelReason": null,
                            "createdAt": "2026-04-10T10:00:00.000Z",
                            "confirmedAt": "2026-04-10T10:00:00.000Z",
                            "saleLines": []
                          }
                        ]
                      }
                    }
                """.trimIndent()
            )
        )

        val localOrder = SalesOrder(
            sequenceNumber = 1,
            publicId = publicId,
            label = "Pedido #01",
            createdAtLabel = "Ahora",
            vehicleReference = "Chevrolet Aveo 2011",
            deliveryMode = DeliveryMode.STORE_PICKUP,
            itemsSummary = "Pastillas",
            totalUsd = "24.00",
            rateSnapshot = "46.00",
            status = OrderSyncStatus.PENDING_OFFLINE,
            lines = listOf(
                CartItem(
                    partId = "p-1",
                    name = "Pastillas",
                    oemCode = "OEM-1",
                    compatibilityLabel = "Aveo",
                    unitPriceUsd = "24.00",
                    quantity = 1,
                    productBackendId = "50"
                )
            )
        )

        val synced = dataSource.createSaleIdempotent(
            baseUrl = baseUrl,
            order = localOrder,
            partnerId = "5",
            rateContext = BcvRateContext("11", "48.25", "1", "2", "2026-04-10"),
            productBackendIdsByPartId = mapOf("p-1" to "50"),
            accessToken = "jwt-token-abc"
        )

        assertEquals("77", synced.backendId)
        assertEquals("MOB-00000999", synced.orderNumber)
        assertEquals(OrderSyncStatus.RESERVED, synced.status)
        assertEquals(1, server.requestCount)
        val req = server.takeRequest()
        assertEquals("Bearer jwt-token-abc", req.headers["Authorization"])
        assertEquals("es", req.headers["x-lang"])
    }

    @Test
    fun createSaleIdempotent_createsSaleAndSaleLinesWhenNotPresent() = runTest {
        val publicId = "01960000-0000-7000-8000-000000000888"
        // 1. Initial idempotency lookup returns empty
        server.enqueue(MockResponse(code = 200, body = """{"data":{"sales":[]}}"""))
        // 2. createSale returns created Sale
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {
                      "data": {
                        "createSale": {
                          "id": "88",
                          "publicId": "$publicId",
                          "orderNumber": "MOB-00000888",
                          "customerId": "5",
                          "channel": "MOBILE",
                          "status": "CONFIRMED",
                          "fulfillmentStatus": "RECEIVED",
                          "deliveryType": "DELIVERY",
                          "deliveryAddress": "Av. Principal",
                          "exchangeRateVes": "48.250000",
                          "subtotalUsd": "48.00",
                          "totalUsd": "48.00",
                          "totalVes": "2316.00",
                          "cancelReason": null,
                          "createdAt": "2026-04-10T10:00:00.000Z",
                          "confirmedAt": "2026-04-10T10:00:00.000Z",
                          "saleLines": []
                        }
                      }
                    }
                """.trimIndent()
            )
        )
        // 3. createSaleLine
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {
                      "data": {
                        "createSaleLine": {
                          "id": "188",
                          "publicId": "01960000-0000-7000-8000-000000000889",
                          "productId": "50",
                          "qty": "2",
                          "unitPriceUsd": "24.00",
                          "unitPriceVes": "1158.00",
                          "subtotalUsd": "48.00",
                          "subtotalVes": "2316.00"
                        }
                      }
                    }
                """.trimIndent()
            )
        )
        // 4. Final lookup returns full Sale with lines
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {
                      "data": {
                        "sales": [
                          {
                            "id": "88",
                            "publicId": "$publicId",
                            "orderNumber": "MOB-00000888",
                            "customerId": "5",
                            "channel": "MOBILE",
                            "status": "CONFIRMED",
                            "fulfillmentStatus": "RECEIVED",
                            "deliveryType": "DELIVERY",
                            "deliveryAddress": "Av. Principal",
                            "exchangeRateVes": "48.250000",
                            "subtotalUsd": "48.00",
                            "totalUsd": "48.00",
                            "totalVes": "2316.00",
                            "cancelReason": null,
                            "createdAt": "2026-04-10T10:00:00.000Z",
                            "confirmedAt": "2026-04-10T10:00:00.000Z",
                            "saleLines": [
                              {
                                "id": "188",
                                "publicId": "01960000-0000-7000-8000-000000000889",
                                "productId": "50",
                                "qty": "2",
                                "unitPriceUsd": "24.00",
                                "unitPriceVes": "1158.00",
                                "subtotalUsd": "48.00",
                                "subtotalVes": "2316.00",
                                "product": {
                                  "id": "50",
                                  "publicId": "p-1",
                                  "name": "Pastillas",
                                  "oemCode": "OEM-1"
                                }
                              }
                            ]
                          }
                        ]
                      }
                    }
                """.trimIndent()
            )
        )

        val localOrder = SalesOrder(
            sequenceNumber = 1,
            publicId = publicId,
            label = "Pedido #01",
            createdAtLabel = "Ahora",
            vehicleReference = "Chevrolet Aveo 2011",
            deliveryMode = DeliveryMode.DISPATCH,
            deliveryAddress = "Av. Principal",
            itemsSummary = "Pastillas (×2)",
            totalUsd = "48.00",
            rateSnapshot = "48.25",
            status = OrderSyncStatus.PENDING_OFFLINE,
            lines = listOf(
                CartItem(
                    partId = "p-1",
                    name = "Pastillas",
                    oemCode = "OEM-1",
                    compatibilityLabel = "Aveo",
                    unitPriceUsd = "24.00",
                    quantity = 2,
                    productBackendId = "50"
                )
            )
        )

        val created = dataSource.createSaleIdempotent(
            baseUrl = baseUrl,
            order = localOrder,
            partnerId = "5",
            rateContext = BcvRateContext("11", "48.25", "1", "2", "2026-04-10"),
            productBackendIdsByPartId = mapOf("p-1" to "50"),
            accessToken = "jwt-token-abc"
        )

        assertEquals("88", created.backendId)
        assertEquals(OrderSyncStatus.RESERVED, created.status)
        assertEquals(DeliveryMode.DISPATCH, created.deliveryMode)
        assertEquals("Av. Principal", created.deliveryAddress)
        assertEquals(1, created.lines.size)
        assertEquals(4, server.requestCount)
    }

    @Test
    fun normalizeBaseUrl_stripsHealthReadyGraphQlSuffixesAndPreservesHttps() {
        assertEquals(
            "https://promo70api.amoreno.online",
            KarsysGraphQlClient.normalizeBaseUrl("https://promo70api.amoreno.online/health")
        )
        assertEquals(
            "https://promo70api.amoreno.online",
            KarsysGraphQlClient.normalizeBaseUrl("https://promo70api.amoreno.online/ready/")
        )
        assertEquals(
            "https://promo70api.amoreno.online",
            KarsysGraphQlClient.normalizeBaseUrl("https://promo70api.amoreno.online/graphql")
        )
        assertEquals(
            "http://10.0.2.2:3000",
            KarsysGraphQlClient.normalizeBaseUrl("10.0.2.2:3000/health/")
        )
        val expectedDefault = BuildConfig.API_BASE_URL.trimEnd('/')
        assertEquals(
            expectedDefault,
            KarsysGraphQlClient.normalizeBaseUrl("   ")
        )
    }

    @Test
    fun buildConfig_exposesValidEnvironmentFlavorAndRemoteUrl() {
        val envName = BuildConfig.ENVIRONMENT_NAME
        assertEquals("https://promo70api.amoreno.online", BuildConfig.REMOTE_API_BASE_URL)
        assertTrue(envName in setOf("remote", "local"))
        if (envName == "remote") {
            assertEquals("https://promo70api.amoreno.online", BuildConfig.API_BASE_URL)
        }
    }
}
