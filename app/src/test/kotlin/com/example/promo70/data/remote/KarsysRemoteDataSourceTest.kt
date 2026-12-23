package com.example.promo70.data.remote

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
}
