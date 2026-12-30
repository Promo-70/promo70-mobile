package com.example.promo70.data.remote.catalog

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class PublicCatalogSourceTest {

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

    private fun RecordedRequest.variables() =
        Json.parseToJsonElement(body?.utf8().orEmpty()).jsonObject["variables"]!!.jsonObject

    @Test
    fun disabled_throwsWithoutNetwork() = runTest {
        val source = PublicCatalogSource(enabled = false)

        try {
            source.categories(baseUrl)
            fail("categories debía lanzar FeatureUnavailableException")
        } catch (error: FeatureUnavailableException) {
            assertEquals("Disponible próximamente", error.message)
        }

        try {
            source.products(baseUrl)
            fail("products debía lanzar FeatureUnavailableException")
        } catch (error: FeatureUnavailableException) {
            assertEquals("Disponible próximamente", error.message)
        }

        assertEquals(0, server.requestCount)
    }

    @Test
    fun enabled_parsesCategories() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {"data":{"publicCategories":[
                      {"id":"25","name":"Amortiguadores","slug":"suspension/amortiguadores","parentId":"24","determinantVariableName":"Posición"}
                    ]}}
                """.trimIndent()
            )
        )
        val source = PublicCatalogSource(enabled = true)

        val categories = source.categories(baseUrl)

        assertEquals(1, categories.size)
        assertEquals("25", categories.first().id)
        assertEquals("Amortiguadores", categories.first().name)
        assertEquals("suspension/amortiguadores", categories.first().slug)
        assertEquals("24", categories.first().parentId)
        assertEquals("Posición", categories.first().determinantVariableName)
    }

    @Test
    fun enabled_productsSendsFilters() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {"data":{"publicProducts":[
                      {
                        "id": "01960000-0000-7000-8000-000000000011",
                        "oemCode": "SEED-011",
                        "name": "Amortiguador Delantero Fiesta",
                        "manufacturerBrand": "Gabriel",
                        "description": null,
                        "availability": "AVAILABLE",
                        "category": { "name": "Suspensión", "slug": "suspension" },
                        "alternateCodes": [],
                        "technicalSpecs": null,
                        "price": { "quoteRequired": false, "usd": "38.00", "ves": "36001.31", "rateValue": "947.402800", "rateDate": null, "quoteMessage": null },
                        "equivalents": []
                      }
                    ]}}
                """.trimIndent()
            )
        )
        val source = PublicCatalogSource(enabled = true)

        val products = source.products(
            baseUrl = baseUrl,
            categoryId = "25",
            search = "amortiguador",
            skip = 10,
            take = 20
        )

        assertEquals(1, products.size)
        assertEquals("SEED-011", products.first().oemCode)
        val variables = server.takeRequest().variables()
        assertEquals("25", variables["categoryId"]!!.jsonPrimitive.content)
        assertEquals("amortiguador", variables["search"]!!.jsonPrimitive.content)
        assertEquals("10", variables["skip"]!!.jsonPrimitive.content)
        assertEquals("20", variables["take"]!!.jsonPrimitive.content)
        assertTrue(variables["categoryId"]!!.jsonPrimitive.isString)
    }
}
