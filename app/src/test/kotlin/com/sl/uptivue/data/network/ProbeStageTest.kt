package com.sl.uptivue.data.network

import com.sl.uptivue.core.availability.ConnectionFamilies
import com.sl.uptivue.core.availability.ProbeFailure
import com.sl.uptivue.core.availability.ProbeOutcome
import com.sl.uptivue.core.availability.ProbeStages
import com.sl.uptivue.core.availability.StageObservation
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.UnknownHostException

class ProbeStageTest {
    @Test
    fun flagsDoNotInventSuccessOrEraseObservedFailures() {
        val recorder = ProbeStageRecorder()
        assertEquals(StageObservation.NOT_OBSERVED, recorder.snapshot().dns)
        recorder.start(ProbeStage.DNS)
        assertEquals(StageObservation.STARTED_ONLY, recorder.snapshot().dns)
        recorder.failIfStartedOnly(ProbeStage.DNS)
        assertEquals(StageObservation.FAILURE_OBSERVED, recorder.snapshot().dns)
        recorder.complete(ProbeStage.DNS)
        assertEquals(StageObservation.COMPLETION_AND_FAILURE, recorder.snapshot().dns)
        assertEquals(StageObservation.NOT_OBSERVED, recorder.snapshot().connection)
    }

    @Test
    fun codecRejectsMalformedAndUnknownTraceVersions() {
        val stages =
            ProbeStages(
                StageObservation.NOT_OBSERVED,
                StageObservation.FAILURE_OBSERVED,
                StageObservation.STARTED_ONLY,
                StageObservation.COMPLETION_AND_FAILURE,
            )
        assertEquals(stages, StageTraceCodec.decode(StageTraceCodec.encode(stages)))
        assertNull(StageTraceCodec.decode(null))
        assertNull(StageTraceCodec.decode("2,NOT_OBSERVED,NOT_OBSERVED,NOT_OBSERVED,NOT_OBSERVED"))
        assertNull(StageTraceCodec.decode("1,HEALTHY,NOT_OBSERVED,NOT_OBSERVED,NOT_OBSERVED"))
        assertNull(StageTraceCodec.decode("x".repeat(193)))
        assertNull(StageTraceCodec.decode("3,NOT_OBSERVED,NOT_OBSERVED,NOT_OBSERVED,NOT_OBSERVED"))
        val legacy = "1,NOT_OBSERVED,FAILURE_OBSERVED,STARTED_ONLY,COMPLETION_AND_FAILURE"
        assertEquals(stages, StageTraceCodec.decode(legacy))
        val mixed =
            stages.copy(
                connectionFamilies =
                    ConnectionFamilies(
                        StageObservation.COMPLETION_AND_FAILURE,
                        StageObservation.STARTED_ONLY,
                        StageObservation.NOT_OBSERVED,
                    ),
            )
        val encoded = StageTraceCodec.encode(mixed)
        assertEquals(mixed, StageTraceCodec.decode(encoded))
        assertNull(StageTraceCodec.decode(encoded.replace("STARTED_ONLY", "INVALID")))
        assertNull(StageTraceCodec.decode(encoded.substringBeforeLast(',')))
        assertNull(StageTraceCodec.decode("$encoded,NOT_OBSERVED"))
    }

    @Test
    fun actualIpv4TlsExchangeReportsObservedStagesNotEndpointSuccess() =
        runBlocking {
            val loopback = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
            assertActualTlsExchange(loopback, ipv6 = false)
        }

    @Test
    fun actualIpv6TlsExchangeReportsObservedStagesNotEndpointSuccess() =
        runBlocking {
            val loopback = InetAddress.getByName("::1")
            assertActualTlsExchange(loopback, ipv6 = true)
        }

    private suspend fun assertActualTlsExchange(
        loopback: InetAddress,
        ipv6: Boolean,
    ) {
        val cert = HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
        val serverTls = HandshakeCertificates.Builder().heldCertificate(cert).build()
        val clientTls = HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
        MockWebServer().use { server ->
            server.useHttps(serverTls.sslSocketFactory(), false)
            server.start(loopback, 0)
            val endpoint = requireNotNull(HttpsEndpoint.parse("https://localhost:${server.port}/health"))
            val client =
                HttpsProbe
                    .secureBuilder()
                    .proxy(Proxy.NO_PROXY)
                    .dns { listOf(loopback) }
                    .sslSocketFactory(clientTls.sslSocketFactory(), clientTls.trustManager)
                    .build()
            server.enqueue(MockResponse().setResponseCode(503))
            val measured = HttpsProbe(client).measure(endpoint)
            assertEquals(ProbeOutcome.HttpResponse(503), measured.outcome)
            val completed = StageObservation.COMPLETION_OBSERVED
            val absent = StageObservation.NOT_OBSERVED
            val families =
                if (ipv6) {
                    ConnectionFamilies(absent, completed, absent)
                } else {
                    ConnectionFamilies(completed, absent, absent)
                }
            assertEquals(ProbeStages(completed, completed, completed, completed, families), measured.stages)
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun refusedCertificateDoesNotInventHttpCompletion() =
        runBlocking {
            val cert = HeldCertificate.Builder().addSubjectAlternativeName("127.0.0.1").build()
            val tls = HandshakeCertificates.Builder().heldCertificate(cert).build()
            MockWebServer().use { server ->
                server.useHttps(tls.sslSocketFactory(), false)
                server.start(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)), 0)
                val endpoint = requireNotNull(HttpsEndpoint.parse("https://127.0.0.1:${server.port}/health"))
                server.enqueue(MockResponse().setResponseCode(204))
                val client = HttpsProbe.secureBuilder().proxy(Proxy.NO_PROXY).build()
                val measured = HttpsProbe(client).measure(endpoint)
                assertEquals(ProbeOutcome.Failed(ProbeFailure.TLS), measured.outcome)
                assertEquals(StageObservation.FAILURE_OBSERVED, measured.stages?.tls)
                assertEquals(StageObservation.NOT_OBSERVED, measured.stages?.http)
                assertEquals(StageObservation.FAILURE_OBSERVED, measured.stages?.connectionFamilies?.ipv4)
                assertEquals(StageObservation.NOT_OBSERVED, measured.stages?.connectionFamilies?.ipv6)
                assertEquals(0, server.requestCount)
            }
        }

    @Test
    fun lookupFailureDoesNotInventLaterStages() =
        runBlocking {
            val client =
                HttpsProbe
                    .secureBuilder()
                    .proxy(Proxy.NO_PROXY)
                    .dns { throw UnknownHostException("fixture lookup failure") }
                    .build()
            val endpoint = requireNotNull(HttpsEndpoint.parse("https://example.test/health"))
            val measured = HttpsProbe(client).measure(endpoint)
            assertEquals(ProbeOutcome.Failed(ProbeFailure.DNS), measured.outcome)
            assertEquals(
                ProbeStages(
                    StageObservation.FAILURE_OBSERVED,
                    StageObservation.NOT_OBSERVED,
                    StageObservation.NOT_OBSERVED,
                    StageObservation.NOT_OBSERVED,
                    ConnectionFamilies(
                        StageObservation.NOT_OBSERVED,
                        StageObservation.NOT_OBSERVED,
                        StageObservation.NOT_OBSERVED,
                    ),
                ),
                measured.stages,
            )
        }

    @Test
    fun mixedConnectionTargetsKeepFailuresAndUnknownWithoutResolving() {
        val recorder = ProbeStageRecorder()
        val ipv4 = InetSocketAddress(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)), 443)
        val ipv6 = InetSocketAddress(InetAddress.getByName("::1"), 443)
        val unresolved = InetSocketAddress.createUnresolved("example.test", 443)
        recorder.connection(ipv4, ConnectionEvent.START)
        recorder.connection(ipv4, ConnectionEvent.FAIL)
        recorder.connection(ipv4, ConnectionEvent.COMPLETE)
        recorder.connection(ipv6, ConnectionEvent.START)
        recorder.connection(unresolved, ConnectionEvent.START)
        val result = recorder.snapshot()
        assertEquals(StageObservation.COMPLETION_AND_FAILURE, result.connection)
        assertEquals(
            ConnectionFamilies(
                StageObservation.COMPLETION_AND_FAILURE,
                StageObservation.STARTED_ONLY,
                StageObservation.STARTED_ONLY,
            ),
            result.connectionFamilies,
        )
    }
}
