package com.example.promo70.data.remote.auth

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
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

class KarsysAuthApiTest {

    private lateinit var server: MockWebServer
    private lateinit var api: KarsysAuthApi
    private lateinit var baseUrl: String

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        baseUrl = server.url("/").toString().trimEnd('/')
        api = KarsysAuthApi()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun RecordedRequest.variables(): JsonObject {
        val body = Json.parseToJsonElement(this.body?.utf8().orEmpty()).jsonObject
        return body["variables"]!!.jsonObject
    }

    private fun authPayloadJson(field: String) = """
        {"data":{"$field":{
          "accessToken":"a1","expiresIn":3600,
          "refreshToken":"r1","refreshExpiresIn":2592000,
          "user":{"id":"019b-user","username":"taller.prueba","email":"taller.prueba@example.test",
                  "fullName":"Taller de Prueba","emailVerified":true,"roles":[],"partnerId":"42"}
        }}}
    """.trimIndent()

    @Test
    fun login_sendsMobileClientAndParsesTokens() = runTest {
        server.enqueue(MockResponse(code = 200, body = authPayloadJson("login")))

        val payload = api.login(baseUrl, "  taller.prueba@example.test ", "clave-de-prueba-1")

        val input = server.takeRequest().variables()["input"]!!.jsonObject
        assertEquals("MOBILE", input["client"]!!.jsonPrimitive.content)
        assertEquals("taller.prueba@example.test", input["login"]!!.jsonPrimitive.content)
        assertEquals("r1", payload.refreshToken)
        assertEquals(2592000, payload.refreshExpiresIn)
        assertEquals("42", payload.user.partnerId)
    }

    @Test
    fun register_returnsVerificationSentWithoutTokens() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {"data":{"register":{"verificationSent":true,
                      "user":{"id":"019b-new","username":"ana.perez","email":"ana@example.test",
                              "fullName":"Ana Pérez","emailVerified":false,"roles":[],"partnerId":"77"}}}}
                """.trimIndent()
            )
        )

        val result = api.register(baseUrl, "Ana.Perez", "ANA@Example.test", "Ana Pérez", "clave-segura-1")

        val input = server.takeRequest().variables()["input"]!!.jsonObject
        assertEquals("ana.perez", input["username"]!!.jsonPrimitive.content)
        assertEquals("ana@example.test", input["email"]!!.jsonPrimitive.content)
        assertTrue(result.verificationSent)
        assertFalse(result.user.emailVerified)
    }

    @Test
    fun refresh_sendsTokenVariable() = runTest {
        server.enqueue(MockResponse(code = 200, body = authPayloadJson("refreshToken")))

        val payload = api.refresh(baseUrl, "r0")

        assertEquals("r0", server.takeRequest().variables()["token"]!!.jsonPrimitive.content)
        assertEquals("a1", payload.accessToken)
        assertEquals("r1", payload.refreshToken)
    }

    @Test
    fun logout_sendsBearerAndRefreshToken() = runTest {
        server.enqueue(MockResponse(code = 200, body = """{"data":{"logout":true}}"""))

        assertTrue(api.logout(baseUrl, accessToken = "a1", refreshToken = "r1"))

        val request = server.takeRequest()
        assertEquals("Bearer a1", request.headers["Authorization"])
        assertEquals("r1", request.variables()["refreshToken"]!!.jsonPrimitive.content)
    }

    @Test
    fun logoutAll_sendsBearer() = runTest {
        server.enqueue(MockResponse(code = 200, body = """{"data":{"logoutAll":true}}"""))

        assertTrue(api.logoutAll(baseUrl, accessToken = "a1"))

        assertEquals("Bearer a1", server.takeRequest().headers["Authorization"])
    }

    @Test
    fun resendVerification_and_requestReset_returnTrue() = runTest {
        server.enqueue(MockResponse(code = 200, body = """{"data":{"resendVerificationEmail":true}}"""))
        server.enqueue(MockResponse(code = 200, body = """{"data":{"requestPasswordReset":true}}"""))

        assertTrue(api.resendVerificationEmail(baseUrl, " Ana@Example.test "))
        assertTrue(api.requestPasswordReset(baseUrl, "ana@example.test"))

        val resend = server.takeRequest()
        assertEquals("ana@example.test", resend.variables()["email"]!!.jsonPrimitive.content)
        assertNull(resend.headers["Authorization"])
    }
}
