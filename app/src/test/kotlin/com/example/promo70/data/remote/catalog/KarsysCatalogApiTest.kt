package com.example.promo70.data.remote.catalog

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class KarsysCatalogApiTest {

    private lateinit var server: MockWebServer
    private lateinit var api: KarsysCatalogApi
    private lateinit var baseUrl: String

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        baseUrl = server.url("/").toString().trimEnd('/')
        api = KarsysCatalogApi()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun RecordedRequest.sentBody(): String = body?.utf8().orEmpty()

    private fun RecordedRequest.variables() =
        Json.parseToJsonElement(sentBody()).jsonObject["variables"]!!.jsonObject

    @Test
    fun vehicleModels_sendsBrandIdAsString() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """{"data":{"vehicleModels":[{"id":"6","name":"Corolla"}]}}"""
            )
        )

        val models = api.vehicleModels(baseUrl, "3")

        assertEquals(1, models.size)
        assertEquals("6", models.first().id)
        assertEquals("Corolla", models.first().name)
        val brandId = server.takeRequest().variables()["brandId"]!!.jsonPrimitive
        assertTrue(brandId.isString)
        assertEquals("3", brandId.content)
    }

    @Test
    fun vehicleYears_returnsNewestFirst() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """{"data":{"vehicleYears":[2027,2026,2000]}}"""
            )
        )

        val years = api.vehicleYears(baseUrl, "6")

        assertEquals(listOf(2027, 2026, 2000), years)
        val modelId = server.takeRequest().variables()["modelId"]!!.jsonPrimitive
        assertTrue(modelId.isString)
        assertEquals("6", modelId.content)
    }

    @Test
    fun currentRate_parsesDecimalString() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {"data":{"currentRate":{"rateValue":"947.402800","effectiveDate":"2026-12-23T04:00:00.000Z"}}}
                """.trimIndent()
            )
        )

        val rate = api.currentRate(baseUrl)

        assertEquals("947.402800", rate?.rateValue)
        assertEquals("2026-12-23T04:00:00.000Z", rate?.effectiveDate)
        assertNull(server.takeRequest().headers["Authorization"])
    }

    @Test
    fun currentRate_nullWhenNoRate() = runTest {
        server.enqueue(MockResponse(code = 200, body = """{"data":{"currentRate":null}}"""))

        assertNull(api.currentRate(baseUrl))
    }

    @Test
    fun productPrice_withToken_sendsBearer() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {"data":{"productPrice":{
                      "usd":"38.00","ves":"36001.306400","rateValue":"947.402800",
                      "rateDate":"2026-12-23T04:00:00.000Z","quoteRequired":false,"quoteMessage":null
                    }}}
                """.trimIndent()
            )
        )

        val price = api.productPrice(
            baseUrl = baseUrl,
            productPublicId = "01960000-0000-7000-8000-000000000011",
            quantity = 2,
            accessToken = "tok-1"
        )

        assertEquals("38.00", price.usd)
        assertEquals("36001.306400", price.ves)
        assertEquals("947.402800", price.rateValue)
        assertFalse(price.quoteRequired)
        val request = server.takeRequest()
        assertEquals("Bearer tok-1", request.headers["Authorization"])
        val variables = request.variables()
        assertEquals("01960000-0000-7000-8000-000000000011", variables["productId"]!!.jsonPrimitive.content)
        val quantity = variables["quantity"] as JsonPrimitive
        assertFalse(quantity.isString)
        assertEquals("2", quantity.content)
    }

    @Test
    fun productPrice_withoutToken_omitsAuthorization() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {"data":{"productPrice":{
                      "usd":null,"ves":null,"rateValue":null,"rateDate":null,
                      "quoteRequired":true,"quoteMessage":"Solicita una cotización"
                    }}}
                """.trimIndent()
            )
        )

        val price = api.productPrice(
            baseUrl = baseUrl,
            productPublicId = "01960000-0000-7000-8000-000000000011",
            quantity = 1,
            accessToken = null
        )

        assertTrue(price.quoteRequired)
        assertEquals("Solicita una cotización", price.quoteMessage)
        assertNull(price.usd)
        assertNull(server.takeRequest().headers["Authorization"])
    }

    @Test
    fun searchByVehicle_mapsVariantRequired() = runTest {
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

        val outcome = api.searchByVehicle(
            baseUrl,
            VehicleSearchRequest(brandId = "1", modelId = "2", year = 2011)
        )

        assertTrue(outcome is RemoteVehicleSearchOutcome.VariantSelectionRequired)
        val required = outcome as RemoteVehicleSearchOutcome.VariantSelectionRequired
        assertEquals("carId", required.field)
        assertEquals("Motorización", required.variable)
        assertEquals(2, required.options.size)
        assertNull(server.takeRequest().headers["Authorization"])
    }

    @Test
    fun searchByVehicle_mapsProducts() = runTest {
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
                              "price": {
                                "quoteRequired": true,
                                "rateDate": null,
                                "rateValue": null,
                                "quoteMessage": "Solicita una cotización",
                                "usd": null,
                                "ves": null
                              },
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

        val outcome = api.searchByVehicle(
            baseUrl,
            VehicleSearchRequest(brandId = "1", modelId = "2", year = 2011, carId = "101")
        )

        assertTrue(outcome is RemoteVehicleSearchOutcome.ProductsFound)
        val found = outcome as RemoteVehicleSearchOutcome.ProductsFound
        val mapped = found.items.first().toPartItem(brandHint = "Ford", modelHint = "Fiesta")
        assertTrue(mapped.quoteRequired)
        assertFalse(mapped.isAvailable)
        assertEquals("Catálogo Gabriel v2026", mapped.technicalSource)
        val input = server.takeRequest().variables()["input"]!!.jsonObject
        assertEquals("101", input["carId"]!!.jsonPrimitive.content)
    }
}
