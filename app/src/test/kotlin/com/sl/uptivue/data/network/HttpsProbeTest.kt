package com.sl.uptivue.data.network

import com.sl.uptivue.core.availability.ProbeFailure
import com.sl.uptivue.core.availability.ProbeOutcome
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLHandshakeException

class HttpsProbeTest {
    @Test
    fun endpointInputBoundary() {
        val base = "https://example.test/"
        val maximum = base + "a".repeat(2048 - base.length)
        assertNotNull(HttpsEndpoint.parse(maximum))
        assertNull(HttpsEndpoint.parse(maximum + "a"))
        assertNotNull(HttpsEndpoint.parse("HTTPS://example.test/path"))
        for (invalid in listOf(
            "https://example.test/?",
            "https://example.test/#",
            "https://:pass@example.test/",
            "https://example.test/\u007f",
            "https://example.test/\u00a0",
        )) {
            assertNull(HttpsEndpoint.parse(invalid))
        }
    }

    @Test
    fun canonicalEndpointFitsTheSameBoundAndCanBeReopened() {
        val base = "https://example.test/"
        val count = (2048 - base.length) / 6
        val input = base + "é".repeat(count) + "a".repeat(2048 - base.length - count * 6)
        val canonical = requireNotNull(HttpsEndpoint.parse(input)).url.toString()
        assertEquals(2048, canonical.length)
        assertEquals(canonical, HttpsEndpoint.parse(canonical)?.url?.toString())
        assertNull(HttpsEndpoint.parse(input + "a"))
        assertNull(HttpsEndpoint.parse(base + "é".repeat(1000)))
    }

    @Test fun endpointPolicy() {
        for (valid in listOf(
            "https://example.test/health",
            "https://192.168.1.1:8443/",
            "https://[::1]:8443/health",
        )) {
            assertNotNull(valid, HttpsEndpoint.parse(valid))
        }
        for (invalid in listOf(
            "http://example.test/",
            "https://",
            "ftp://example.test/",
            "https://" + "fixture-user:fixture-password@" + "example.test/",
            "https://@example.test/",
            "https:////example.test/",
            "https://example.test/?secret=1",
            "https://example.test/#fragment",
            "https://example.test/\n",
            " https://example.test/",
            "https://example.test/\\foo",
            "https://example.test/" + "a".repeat(2048),
        )) {
            assertNull(HttpsEndpoint.parse(invalid))
        }
        assertEquals("HttpsEndpoint(redacted)", HttpsEndpoint.parse("https://example.test/private")?.toString())
    }

    @Test fun controlledTlsHeadSuccessAndNoRedirect() =
        runBlocking {
            val cert =
                HeldCertificate
                    .Builder()
                    .commonName("localhost")
                    .addSubjectAlternativeName("127.0.0.1")
                    .build()
            val serverTls = HandshakeCertificates.Builder().heldCertificate(cert).build()
            val clientTls = HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
            MockWebServer().use { server ->
                server.useHttps(serverTls.sslSocketFactory(), false)
                server.start(InetAddress.getByName("127.0.0.1"), 0)
                val connections = AtomicInteger()
                val client =
                    HttpsProbe
                        .secureBuilder()
                        .proxy(Proxy.NO_PROXY)
                        .eventListener(
                            object : EventListener() {
                                override fun connectStart(
                                    call: Call,
                                    inetSocketAddress: InetSocketAddress,
                                    proxy: Proxy,
                                ) {
                                    connections.incrementAndGet()
                                }
                            },
                        ).sslSocketFactory(clientTls.sslSocketFactory(), clientTls.trustManager)
                        .build()
                val probe = HttpsProbe(client)
                val endpoint =
                    requireNotNull(
                        HttpsEndpoint.parse(
                            server
                                .url("/health")
                                .newBuilder()
                                .host("127.0.0.1")
                                .build()
                                .toString(),
                        ),
                    )
                server.enqueue(MockResponse().setResponseCode(204))
                assertEquals(ProbeOutcome.HttpResponse(204), probe.check(endpoint))
                val first = requireNotNull(server.takeRequest(2, TimeUnit.SECONDS))
                assertEquals("HEAD", first.method)
                assertEquals("/health", first.path)
                assertNull(first.getHeader("Authorization"))
                assertNull(first.getHeader("Cookie"))
                server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", server.url("/redirect")))
                assertEquals(ProbeOutcome.HttpResponse(302), probe.check(endpoint))
                assertEquals("/health", requireNotNull(server.takeRequest(2, TimeUnit.SECONDS)).path)
                assertEquals(2, server.requestCount)
                assertNoRetry(server, probe, endpoint, connections)
            }
            Unit
        }

    private suspend fun assertNoRetry(
        server: MockWebServer,
        probe: HttpsProbe,
        endpoint: HttpsEndpoint,
        connections: AtomicInteger,
    ) {
        server.enqueue(
            MockResponse()
                .setResponseCode(503)
                .addHeader("Retry-After", "0")
                .addHeader("Connection", "close"),
        )
        server.enqueue(MockResponse().setResponseCode(204))
        val before = connections.get()
        assertEquals(ProbeOutcome.HttpResponse(503), probe.check(endpoint))
        assertEquals("/health", requireNotNull(server.takeRequest(2, TimeUnit.SECONDS)).path)
        assertEquals(3, server.requestCount)
        assertEquals("503 must not initiate another connection", 1, connections.get() - before)
        assertEquals(ProbeOutcome.HttpResponse(204), probe.check(endpoint))
        assertEquals("/health", requireNotNull(server.takeRequest(2, TimeUnit.SECONDS)).path)
        assertEquals(4, server.requestCount)
    }

    @Test fun untrustedCertificateRejectedByProductionClient() =
        runBlocking {
            val cert =
                HeldCertificate
                    .Builder()
                    .commonName("localhost")
                    .addSubjectAlternativeName("127.0.0.1")
                    .build()
            val tls = HandshakeCertificates.Builder().heldCertificate(cert).build()
            MockWebServer().use { server ->
                server.useHttps(tls.sslSocketFactory(), false)
                server.start(InetAddress.getByName("127.0.0.1"), 0)
                val endpoint =
                    requireNotNull(
                        HttpsEndpoint.parse(
                            server
                                .url("/health")
                                .newBuilder()
                                .host("127.0.0.1")
                                .build()
                                .toString(),
                        ),
                    )
                server.enqueue(MockResponse().setResponseCode(204))
                val tlsStarted = AtomicBoolean(false)
                val client =
                    HttpsProbe
                        .secureBuilder()
                        .proxy(Proxy.NO_PROXY)
                        .eventListener(
                            object : EventListener() {
                                override fun secureConnectStart(call: Call) {
                                    tlsStarted.set(true)
                                }
                            },
                        ).build()
                val result = HttpsProbe(client).check(endpoint)
                assertTrue("Fixture must reach TLS handshake; outcome: $result", tlsStarted.get())
                assertEquals(
                    "Untrusted TLS fixture must fail during certificate validation",
                    ProbeOutcome.Failed(ProbeFailure.TLS),
                    result,
                )
                assertEquals(0, server.requestCount)
            }
            Unit
        }

    @Test fun failureClassification() {
        assertEquals(ProbeFailure.DNS, HttpsProbe.classify(UnknownHostException()))
        assertEquals(ProbeFailure.CONNECTION, HttpsProbe.classify(ConnectException()))
        assertEquals(ProbeFailure.TLS, HttpsProbe.classify(SSLHandshakeException("fixture")))
        assertEquals(ProbeFailure.TIMEOUT, HttpsProbe.classify(SocketTimeoutException()))
        assertEquals(ProbeFailure.IO, HttpsProbe.classify(IOException()))
    }
}
