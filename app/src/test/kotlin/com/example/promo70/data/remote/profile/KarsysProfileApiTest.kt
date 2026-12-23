package com.example.promo70.data.remote.profile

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

class KarsysProfileApiTest {

    private lateinit var server: MockWebServer
    private lateinit var api: KarsysProfileApi
    private lateinit var baseUrl: String

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        baseUrl = server.url("/").toString().trimEnd('/')
        api = KarsysProfileApi()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun RecordedRequest.sentBody(): String = body?.utf8().orEmpty()

    private fun RecordedRequest.variables() =
        Json.parseToJsonElement(sentBody()).jsonObject["variables"]!!.jsonObject

    @Test
    fun myPartner_parsesNullableFields() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {"data":{"myPartner":{"id":"42","publicId":"019b-partner","taxId":null,"name":"Ana Pérez",
                      "email":null,"phone":null,"address":null,"partnerType":"CUSTOMER","customerCategory":null,
                      "acceptsMarketingContact":false}}}
                """.trimIndent()
            )
        )

        val partner = api.myPartner(baseUrl, "a1")

        assertEquals("42", partner?.id)
        assertNull(partner?.taxId)
        assertNull(partner?.customerCategory)
        val request = server.takeRequest()
        assertEquals("Bearer a1", request.headers["Authorization"])
        assertFalse(request.sentBody().contains("creditLimitUsd"))
        assertFalse(request.sentBody().contains("currentBalanceUsd"))
    }

    @Test
    fun myPartner_nullWhenNoRecord() = runTest {
        server.enqueue(MockResponse(code = 200, body = """{"data":{"myPartner":null}}"""))

        assertNull(api.myPartner(baseUrl, "a1"))
    }

    @Test
    fun updateMyPartner_sendsOnlyNonNullFields() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {"data":{"updateMyPartner":{"id":"42","publicId":"019b-partner","taxId":null,"name":"Ana",
                      "email":null,"phone":"0414-0000000","address":null,"partnerType":"CUSTOMER",
                      "customerCategory":"PARTICULAR","acceptsMarketingContact":false}}}
                """.trimIndent()
            )
        )

        val updated = api.updateMyPartner(baseUrl, "a1", MyPartnerUpdate(phone = "0414-0000000"))

        val request = server.takeRequest()
        val input = request.variables()["input"]!!.jsonObject
        assertEquals(setOf("phone"), input.keys)
        assertEquals("0414-0000000", input["phone"]!!.jsonPrimitive.content)
        assertEquals("0414-0000000", updated.phone)
        assertFalse(request.sentBody().contains("creditLimitUsd"))
    }

    @Test
    fun myPermissions_returnsCodes() = runTest {
        server.enqueue(MockResponse(code = 200, body = """{"data":{"myPermissions":["sales.quote.read","*.*.read"]}}"""))

        assertEquals(listOf("sales.quote.read", "*.*.read"), api.myPermissions(baseUrl, "a1"))
    }

    @Test
    fun me_sendsBearer() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {"data":{"me":{"id":"019b-user","username":"ana","email":"ana@example.test",
                      "fullName":"Ana Pérez","emailVerified":true,"roles":[],"partnerId":"42"}}}
                """.trimIndent()
            )
        )

        val me = api.me(baseUrl, "a1")

        val request = server.takeRequest()
        assertEquals("Bearer a1", request.headers["Authorization"])
        assertFalse(request.sentBody().contains("creditLimitUsd"))
        assertEquals("42", me.partnerId)
        assertTrue(me.emailVerified)
    }
}
