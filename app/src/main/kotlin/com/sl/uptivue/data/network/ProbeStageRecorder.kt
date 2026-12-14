package com.sl.uptivue.data.network

import com.sl.uptivue.core.availability.ConnectionFamilies
import com.sl.uptivue.core.availability.ProbeOutcome
import com.sl.uptivue.core.availability.ProbeStages
import com.sl.uptivue.core.availability.StageObservation
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.Handshake
import okhttp3.Protocol
import okhttp3.Response
import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.UnknownHostException
import javax.net.ssl.SSLException

internal data class ProbeMeasurement(
    val outcome: ProbeOutcome,
    val stages: ProbeStages? = null,
)

internal enum class ProbeStage { DNS, CONNECTION, TLS, HTTP, IPV4, IPV6, UNCLASSIFIED }

internal enum class ConnectionEvent { START, COMPLETE, FAIL }

internal class ProbeStageRecorder {
    private val flags = IntArray(ProbeStage.entries.size)

    @Synchronized
    fun start(stage: ProbeStage) {
        flags[stage.ordinal] = flags[stage.ordinal] or STARTED
    }

    @Synchronized
    fun complete(stage: ProbeStage) {
        flags[stage.ordinal] = flags[stage.ordinal] or COMPLETED
    }

    @Synchronized
    fun fail(stage: ProbeStage) {
        flags[stage.ordinal] = flags[stage.ordinal] or FAILED
    }

    @Synchronized
    fun failIfStartedOnly(stage: ProbeStage) {
        if (flags[stage.ordinal] == STARTED) fail(stage)
    }

    @Synchronized
    fun connection(
        target: InetSocketAddress,
        event: ConnectionEvent,
    ) {
        val family =
            when (target.address) {
                is Inet4Address -> ProbeStage.IPV4
                is Inet6Address -> ProbeStage.IPV6
                else -> ProbeStage.UNCLASSIFIED
            }
        val flag =
            when (event) {
                ConnectionEvent.START -> STARTED
                ConnectionEvent.COMPLETE -> COMPLETED
                ConnectionEvent.FAIL -> FAILED
            }
        flags[ProbeStage.CONNECTION.ordinal] = flags[ProbeStage.CONNECTION.ordinal] or flag
        flags[family.ordinal] = flags[family.ordinal] or flag
    }

    @Synchronized
    fun snapshot(): ProbeStages =
        ProbeStages(
            status(ProbeStage.DNS),
            status(ProbeStage.CONNECTION),
            status(ProbeStage.TLS),
            status(ProbeStage.HTTP),
            ConnectionFamilies(status(ProbeStage.IPV4), status(ProbeStage.IPV6), status(ProbeStage.UNCLASSIFIED)),
        )

    private fun status(stage: ProbeStage): StageObservation {
        val value = flags[stage.ordinal]
        return when {
            value and COMPLETED != 0 && value and FAILED != 0 -> StageObservation.COMPLETION_AND_FAILURE
            value and COMPLETED != 0 -> StageObservation.COMPLETION_OBSERVED
            value and FAILED != 0 -> StageObservation.FAILURE_OBSERVED
            value and STARTED != 0 -> StageObservation.STARTED_ONLY
            else -> StageObservation.NOT_OBSERVED
        }
    }

    private companion object {
        const val STARTED = 1
        const val COMPLETED = 2
        const val FAILED = 4
    }
}

@Suppress("TooManyFunctions") // Individual OkHttp observation callbacks.
internal class ProbeStageListener(
    private val recorder: ProbeStageRecorder,
) : EventListener() {
    override fun dnsStart(
        call: Call,
        domainName: String,
    ) = recorder.start(ProbeStage.DNS)

    override fun dnsEnd(
        call: Call,
        domainName: String,
        inetAddressList: List<InetAddress>,
    ) {
        if (inetAddressList.isNotEmpty()) recorder.complete(ProbeStage.DNS) else recorder.fail(ProbeStage.DNS)
    }

    override fun connectStart(
        call: Call,
        inetSocketAddress: InetSocketAddress,
        proxy: Proxy,
    ) = recorder.connection(inetSocketAddress, ConnectionEvent.START)

    override fun secureConnectStart(call: Call) = recorder.start(ProbeStage.TLS)

    override fun secureConnectEnd(
        call: Call,
        handshake: Handshake?,
    ) {
        if (handshake != null) recorder.complete(ProbeStage.TLS)
    }

    override fun connectEnd(
        call: Call,
        inetSocketAddress: InetSocketAddress,
        proxy: Proxy,
        protocol: Protocol?,
    ) = recorder.connection(inetSocketAddress, ConnectionEvent.COMPLETE)

    override fun connectFailed(
        call: Call,
        inetSocketAddress: InetSocketAddress,
        proxy: Proxy,
        protocol: Protocol?,
        ioe: IOException,
    ) {
        recorder.connection(inetSocketAddress, ConnectionEvent.FAIL)
        if (ioe is SSLException) recorder.failIfStartedOnly(ProbeStage.TLS)
    }

    override fun requestHeadersStart(call: Call) = recorder.start(ProbeStage.HTTP)

    override fun responseHeadersEnd(
        call: Call,
        response: Response,
    ) = recorder.complete(ProbeStage.HTTP)

    override fun requestFailed(
        call: Call,
        ioe: IOException,
    ) = recorder.fail(ProbeStage.HTTP)

    override fun responseFailed(
        call: Call,
        ioe: IOException,
    ) = recorder.fail(ProbeStage.HTTP)

    override fun callFailed(
        call: Call,
        ioe: IOException,
    ) {
        if (ioe is UnknownHostException) recorder.failIfStartedOnly(ProbeStage.DNS)
    }
}
