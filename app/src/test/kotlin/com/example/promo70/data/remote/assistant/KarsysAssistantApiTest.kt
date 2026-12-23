package com.example.promo70.data.remote.assistant

import com.example.promo70.model.AssistantInputMode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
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

class KarsysAssistantApiTest {

    private lateinit var server: MockWebServer
    private lateinit var api: KarsysAssistantApi
    private lateinit var baseUrl: String

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        baseUrl = server.url("/").toString().trimEnd('/')
        api = KarsysAssistantApi()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun RecordedRequest.sentBody(): String = body?.utf8().orEmpty()

    private fun RecordedRequest.input() =
        Json.parseToJsonElement(sentBody()).jsonObject["variables"]!!.jsonObject["input"]!!.jsonObject

    @Test
    fun ask_sendsMobileChannelAndOptionalVehicle() = runTest {
        server.enqueue(MockResponse(code = 200, body = FALLBACK_BODY))
        server.enqueue(MockResponse(code = 200, body = FALLBACK_BODY))

        api.ask(
            baseUrl = baseUrl,
            text = "pastillas de freno",
            carId = "13",
            vehicleText = null,
            accessToken = null
        )
        val withCar = server.takeRequest().input()
        assertEquals("pastillas de freno", withCar["text"]!!.jsonPrimitive.content)
        assertEquals("MOBILE", withCar["channel"]!!.jsonPrimitive.content)
        assertEquals("13", withCar["carId"]!!.jsonPrimitive.content)
        assertTrue(withCar["carId"]!!.jsonPrimitive.isString)
        assertNull(withCar["vehicleText"])

        api.ask(
            baseUrl = baseUrl,
            text = "pastillas de freno",
            carId = null,
            vehicleText = null,
            accessToken = null
        )
        val withoutVehicle = server.takeRequest().input()
        assertNull(withoutVehicle["carId"])
        assertNull(withoutVehicle["vehicleText"])
        assertEquals("MOBILE", withoutVehicle["channel"]!!.jsonPrimitive.content)
    }

    @Test
    fun ask_parsesFallback() = runTest {
        server.enqueue(MockResponse(code = 200, body = FALLBACK_BODY))

        val answer = api.ask(baseUrl, "pastillas", null, null, null)
        val response = answer.toResponse(AssistantInputMode.TEXT)

        assertTrue(response.fallback)
        assertEquals(listOf("searchByCode", "searchByVehicle"), response.fallbackOperations)
        assertTrue(response.candidates.isEmpty())
        assertEquals("ABSTAIN", answer.status)
        assertEquals(
            "El asistente no está disponible ahora. Busca por código o por vehículo.",
            response.message
        )
    }

    @Test
    fun ask_parsesCandidatesWithSources() = runTest {
        server.enqueue(MockResponse(code = 200, body = CANDIDATE_BODY))

        val response = api.ask(baseUrl, "filtro", null, null, null)
            .toResponse(AssistantInputMode.TEXT)

        assertEquals(listOf("Manual Toyota v3 · p. 12"), response.candidates[0].sources)
        assertTrue(response.lowConfidence)
        assertEquals(response.candidates[0].partId, response.candidateParts[0].id)
        assertEquals(0.62, response.candidates[0].confidenceScore, 0.0001)
    }

    @Test
    fun confirm_sendsIds() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """{"data":{"confirmAssistantCandidate":{"queryId":"$QUERY_ID","productId":"$PRODUCT_ID","confirmed":true}}}"""
            )
        )

        val confirmation = api.confirm(baseUrl, QUERY_ID, PRODUCT_ID, "token-1")

        assertTrue(confirmation.confirmed)
        val vars = Json.parseToJsonElement(server.takeRequest().sentBody())
            .jsonObject["variables"]!!.jsonObject
        assertEquals(QUERY_ID, vars["queryId"]!!.jsonPrimitive.content)
        assertEquals(PRODUCT_ID, vars["productId"]!!.jsonPrimitive.content)
        assertFalse(server.takeRequestCountAfterConfirm())
    }

    private fun MockWebServer.takeRequestCountAfterConfirm(): Boolean = requestCount > 1

    companion object {
        private const val QUERY_ID = "01a2a34d-d9be-76b3-9417-811631bf1d07"
        private const val PRODUCT_ID = "01a249ef-81ee-70dc-89ab-6e6ca0f2e3fc"
        private const val FALLBACK_BODY =
            """{"data":{"askAssistant":{"queryId":"$QUERY_ID","status":"ABSTAIN","clarification":null,"message":"El asistente no está disponible ahora. Busca por código o por vehículo.","lowConfidence":false,"fallback":true,"fallbackOperations":["searchByCode","searchByVehicle"],"candidates":[]}}}"""
        private const val CANDIDATE_BODY =
            """{"data":{"askAssistant":{"queryId":"$QUERY_ID","status":"ANSWER","clarification":null,"message":null,"lowConfidence":true,"fallback":false,"fallbackOperations":[],"candidates":[{"confidence":0.62,"suggestion":true,"product":{"id":"$PRODUCT_ID","oemCode":"90915-YZZE1","name":"Filtro de aceite Toyota","manufacturerBrand":"Toyota","availability":"AVAILABLE"},"sources":[{"title":"Manual Toyota","version":"3","page":12.0,"section":null}]}]}}}"""
    }
}
