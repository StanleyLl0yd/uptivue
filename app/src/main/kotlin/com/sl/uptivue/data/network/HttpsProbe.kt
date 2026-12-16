package com.sl.uptivue.data.network

import com.sl.uptivue.core.availability.CoverageGap
import com.sl.uptivue.core.availability.ProbeFailure
import com.sl.uptivue.core.availability.ProbeOutcome
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Authenticator
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.CookieJar
import okhttp3.EventListener
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLException
import kotlin.coroutines.resume

class HttpsEndpoint private constructor(
    internal val url: HttpUrl,
) {
    companion object {
        fun parse(input: String): HttpsEndpoint? =
            input
                .takeIf(::validInput)
                ?.takeIf(::validAuthority)
                ?.toHttpUrlOrNull()
                ?.takeIf(::validUrl)
                ?.let(::HttpsEndpoint)

        internal const val MAX_ENDPOINT_LENGTH = 2048

        private fun validInput(input: String): Boolean =
            input.length in 1..MAX_ENDPOINT_LENGTH &&
                input.none { it.isWhitespace() || it.isISOControl() } &&
                input.startsWith("https://", ignoreCase = true) &&
                '\\' !in input

        private fun validAuthority(input: String): Boolean {
            val authority = input.substringAfter("://").substringBefore('/')
            return authority.isNotEmpty() && '@' !in authority
        }

        private fun validUrl(url: HttpUrl): Boolean =
            url.isHttps &&
                url.toString().length <= MAX_ENDPOINT_LENGTH &&
                url.encodedUsername.isEmpty() &&
                url.encodedPassword.isEmpty() &&
                noUrlExtras(url)

        private fun noUrlExtras(url: HttpUrl): Boolean = url.encodedQuery == null && url.encodedFragment == null
    }

    override fun toString(): String = "HttpsEndpoint(redacted)"
}

private const val HTTP_SERVICE_UNAVAILABLE = 503
private const val IO_TIMEOUT_SECONDS = 5L
private const val CALL_TIMEOUT_SECONDS = 10L
private const val HTTP_MIN = 100
private const val HTTP_MAX = 599

private class ExchangeBudget {
    val attempted = AtomicBoolean(false)
    val stages = ProbeStageRecorder()

    @Volatile var observedStatus: Int? = null
}

@Singleton
class HttpsProbe internal constructor(
    private val client: OkHttpClient,
) {
    @Inject
    constructor() : this(secureBuilder().build())

    suspend fun check(endpoint: HttpsEndpoint): ProbeOutcome = measure(endpoint).outcome

    internal suspend fun measure(endpoint: HttpsEndpoint): ProbeMeasurement =
        suspendCancellableCoroutine { continuation ->
            val budget = ExchangeBudget()
            val request =
                Request
                    .Builder()
                    .url(endpoint.url)
                    .head()
                    .tag(ExchangeBudget::class.java, budget)
                    .build()
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(
                        call: Call,
                        e: IOException,
                    ) {
                        continuation.resume(
                            ProbeMeasurement(
                                budget.observedStatus?.let(::responseOutcome) ?: ProbeOutcome.Failed(classify(e)),
                                budget.stages.snapshot(),
                            ),
                        )
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response,
                    ) {
                        val result = responseOutcome(budget.observedStatus ?: response.code)
                        try {
                            response.close()
                        } catch (_: IOException) {
                            // The HEAD response status was already observed.
                        }
                        continuation.resume(ProbeMeasurement(result, budget.stages.snapshot()))
                    }
                },
            )
        }

    companion object {
        internal fun secureBuilder(): OkHttpClient.Builder =
            OkHttpClient
                .Builder()
                .connectTimeout(IO_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(IO_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .writeTimeout(IO_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(false)
                .cookieJar(CookieJar.NO_COOKIES)
                .authenticator(Authenticator.NONE)
                .proxyAuthenticator(Authenticator.NONE)
                .cache(null)
                .connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
                .eventListenerFactory(::stageListener)
                .addNetworkInterceptor { chain ->
                    val budget =
                        chain.request().tag(ExchangeBudget::class.java)
                            ?: throw IOException("Missing probe exchange budget")
                    if (!budget.attempted.compareAndSet(false, true)) {
                        throw IOException("Additional HTTP exchange refused")
                    }
                    val response = chain.proceed(chain.request())
                    budget.observedStatus = response.code
                    budget.stages.complete(ProbeStage.HTTP)
                    if (response.code == HTTP_SERVICE_UNAVAILABLE) {
                        // The client must not initiate a new connection for a 503 Retry-After.
                        response.newBuilder().removeHeader("Retry-After").build()
                    } else {
                        response
                    }
                }

        private fun stageListener(call: Call): EventListener {
            val budget = call.request().tag(ExchangeBudget::class.java)
            return if (budget == null) EventListener.NONE else ProbeStageListener(budget.stages)
        }

        private fun responseOutcome(code: Int): ProbeOutcome =
            if (code in HTTP_MIN..HTTP_MAX) {
                ProbeOutcome.HttpResponse(code)
            } else {
                ProbeOutcome.Unobserved(CoverageGap.UNAVAILABLE)
            }

        internal fun classify(error: IOException): ProbeFailure =
            when (error) {
                is UnknownHostException -> ProbeFailure.DNS
                is SSLException -> ProbeFailure.TLS
                is SocketTimeoutException -> ProbeFailure.TIMEOUT
                is ConnectException, is NoRouteToHostException -> ProbeFailure.CONNECTION
                else -> ProbeFailure.IO
            }
    }
}
