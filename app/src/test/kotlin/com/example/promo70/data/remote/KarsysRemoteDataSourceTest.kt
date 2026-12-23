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
import org.junit.Assert.assertNull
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
    fun fetchCatalogProducts_preservesInternalSkuAndSeparatesCarFromEngineCompatibilities() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {
                      "data": {
                        "products": [
                          {
                            "id": "24",
                            "publicId": "prod-24",
                            "oemCode": "G54119",
                            "internalSku": "SEED-012",
                            "name": "Amortiguador delantero Gabriel Chevrolet Aveo",
                            "manufacturer": { "id": "4", "name": "Gabriel" },
                            "description": null,
                            "fitmentType": "SPECIFIC",
                            "priceUsd": "38",
                            "qtyAvailable": "4",
                            "qtyReserved": "0",
                            "technicalSpecs": null,
                            "category": { "id": "25", "name": "Amortiguadores", "slug": "suspension/amortiguadores", "sortOrder": 1, "parentId": "24", "determinantVariableName": "Posición" },
                            "productAlternateCodes": [{ "alternateCode": "ALT-G54", "brandReference": "Gabriel", "technicalSource": null }],
                            "productEquivalencesAsProduct": [
                              {
                                "equivalentProduct": {
                                  "id": "29",
                                  "oemCode": "M-72295",
                                  "manufacturer": { "id": "8", "name": "Monroe" },
                                  "name": "Amortiguador equivalente Monroe"
                                },
                                "technicalSource": null
                              }
                            ],
                            "productCompatibilities": [
                              {
                                "determinantVariableValue": "Delantero",
                                "car": {
                                  "id": "19",
                                  "carModelId": "8",
                                  "yearFrom": 2005,
                                  "yearTo": 2015,
                                  "transmission": "Sincrónico",
                                  "versionTrim": "LS",
                                  "engine": { "id": "15", "code": "F16D3", "displacementL": "1.6" },
                                  "carModel": { "id": "8", "name": "Aveo", "carBrand": { "id": "7", "name": "Chevrolet" } }
                                },
                                "engine": null,
                                "technicalSource": { "title": "Catálogo Gabriel", "version": "2026" }
                              }
                            ]
                          }
                        ]
                      }
                    }
                """.trimIndent()
            )
        )

        val items = dataSource.fetchCatalogProducts(baseUrl)
        assertEquals(1, items.size)
        val part = items.first()
        assertEquals("SEED-012", part.internalSku)
        assertEquals("Gabriel", part.manufacturerBrand)
        assertEquals("Monroe M-72295", part.equivalence)
        assertEquals(listOf("19"), part.compatibleCarIds)
        // Compatibilidad por car específico NO debe filtrarse como compatibilidad genérica de motor
        assertTrue(part.compatibleEngineIds.isEmpty())
        assertTrue(part.compatibleApplications.first().contains("Sincrónico · LS"))
        assertTrue(part.hasExplicitCompatibilityData)
        assertNull(part.imageUrl)

        val requestBody = server.takeRequest().body?.utf8().orEmpty()
        assertTrue(requestBody.contains("manufacturer {"))
        assertFalse(requestBody.contains("manufacturerBrand"))
    }

    @Test
    fun normalizeValidImageUrl_acceptsHttpHttpsAndRejectsBlankOrInvalid() {
        assertEquals(
            "https://cdn.karsys.example/parts/hx3.jpg",
            KarsysRemoteDataSource.normalizeValidImageUrl("  https://cdn.karsys.example/parts/hx3.jpg  ")
        )
        assertNull(KarsysRemoteDataSource.normalizeValidImageUrl(null))
        assertNull(KarsysRemoteDataSource.normalizeValidImageUrl(""))
        assertNull(KarsysRemoteDataSource.normalizeValidImageUrl("   "))
        assertNull(KarsysRemoteDataSource.normalizeValidImageUrl("not-a-valid-url"))
        assertNull(KarsysRemoteDataSource.normalizeValidImageUrl("ftp://cdn.karsys.example/img.png"))
    }

    @Test
    fun fetchCatalogProducts_mapsValidImageUrlFromTechnicalSpecsWithoutPollutingSummary() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {
                      "data": {
                        "products": [
                          {
                            "id": "10",
                            "publicId": "prod-10",
                            "oemCode": "HX3-15W40-1L",
                            "internalSku": "SEED-001",
                            "name": "Aceite mineral Shell Helix HX3 15W40 1L",
                            "manufacturer": { "id": "1", "name": "Shell" },
                            "description": null,
                            "fitmentType": "UNIVERSAL",
                            "priceUsd": "8.50",
                            "qtyAvailable": "10",
                            "qtyReserved": "0",
                            "technicalSpecs": {
                              "volumen": "1 L",
                              "imageUrl": "https://cdn.karsys.example/parts/hx3.png"
                            },
                            "category": { "id": "3", "name": "Lubricantes", "slug": "lubricantes", "sortOrder": 1, "parentId": null, "determinantVariableName": null },
                            "productAlternateCodes": [],
                            "productEquivalencesAsProduct": [],
                            "productCompatibilities": []
                          }
                        ]
                      }
                    }
                """.trimIndent()
            )
        )

        val items = dataSource.fetchCatalogProducts(baseUrl)
        assertEquals(1, items.size)
        val part = items.first()
        assertEquals("Shell", part.manufacturerBrand)
        assertEquals("Shell", part.brand)
        assertEquals("https://cdn.karsys.example/parts/hx3.png", part.imageUrl)
        assertEquals("volumen: 1 L", part.yearsLabel)
        assertFalse(part.equivalence.contains("cdn.karsys.example"))
    }

    @Test
    fun fetchCatalogProducts_handlesNullManufacturerGracefully() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {
                      "data": {
                        "products": [
                          {
                            "id": "11",
                            "publicId": "prod-11",
                            "oemCode": "OEM-NULL-MFR",
                            "internalSku": "SEED-099",
                            "name": "Correa de tiempo genérica",
                            "manufacturer": null,
                            "description": null,
                            "fitmentType": "SPECIFIC",
                            "priceUsd": "15.00",
                            "qtyAvailable": "2",
                            "qtyReserved": "0",
                            "technicalSpecs": null,
                            "category": { "id": "2", "name": "Motor", "slug": "motor", "sortOrder": 1, "parentId": null, "determinantVariableName": null },
                            "productAlternateCodes": [],
                            "productEquivalencesAsProduct": [],
                            "productCompatibilities": []
                          }
                        ]
                      }
                    }
                """.trimIndent()
            )
        )

        val items = dataSource.fetchCatalogProducts(baseUrl)
        assertEquals(1, items.size)
        val part = items.first()
        assertEquals("", part.manufacturerBrand)
        assertEquals("Repuesto automotriz", part.equivalence)
    }
}
