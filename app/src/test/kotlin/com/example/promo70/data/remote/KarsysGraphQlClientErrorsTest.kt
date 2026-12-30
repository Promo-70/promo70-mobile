package com.example.promo70.data.remote

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class KarsysGraphQlClientErrorsTest {

    private lateinit var server: MockWebServer
    private lateinit var client: KarsysGraphQlClient
    private lateinit var baseUrl: String

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        baseUrl = server.url("/").toString().trimEnd('/')
        client = KarsysGraphQlClient()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private suspend fun executeExpectingError(body: String): KarsysGraphQlException {
        server.enqueue(MockResponse(code = 200, body = body))
        try {
            client.execute(
                baseUrl = baseUrl,
                query = "query Probe { probe }",
                deserializer = JsonObject.serializer()
            )
            fail("Se esperaba KarsysGraphQlException")
            throw IllegalStateException()
        } catch (ex: KarsysGraphQlException) {
            return ex
        }
    }

    @Test
    fun parsesTopLevelReason() = runTest {
        val ex = executeExpectingError(
            """{"errors":[{"message":"x","extensions":{"code":"UNAUTHENTICATED","reason":"REUSED"}}]}"""
        )
        assertEquals("UNAUTHENTICATED", ex.code)
        assertEquals("REUSED", ex.extensionReason)
    }

    @Test
    fun parsesRequoteDetail() = runTest {
        val ex = executeExpectingError(
            """{"errors":[{"message":"Vencida","extensions":{"code":"CONFLICT","details":{"field":"validUntil","requote":true}}}]}"""
        )
        assertEquals("validUntil", ex.field)
        assertTrue(ex.requote)
    }

    @Test
    fun parsesDetailsFieldReasonAndTraceId() = runTest {
        val ex = executeExpectingError(
            """{"errors":[{"message":"Este campo es obligatorio.","extensions":{"code":"VAL-001","traceId":"tr-123","details":{"field":"code","reason":"REQUIRED"}}}]}"""
        )
        assertEquals("Este campo es obligatorio.", ex.message)
        assertEquals("VAL-001", ex.code)
        assertEquals("code", ex.field)
        assertEquals("REQUIRED", ex.reason)
        assertEquals("tr-123", ex.traceId)
    }

    @Test
    fun parsesLockedUntil() = runTest {
        val ex = executeExpectingError(
            """{"errors":[{"message":"Bloqueada","extensions":{"code":"ACCOUNT_LOCKED","lockedUntil":"2026-12-22T18:30:00.000Z"}}]}"""
        )
        assertEquals("ACCOUNT_LOCKED", ex.code)
        assertEquals("2026-12-22T18:30:00.000Z", ex.lockedUntil)
    }
}
