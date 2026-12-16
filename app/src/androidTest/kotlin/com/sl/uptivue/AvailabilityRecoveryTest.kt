package com.sl.uptivue

import android.util.Log
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sl.uptivue.core.availability.ContractOutcome
import com.sl.uptivue.core.availability.ProbeOutcome
import com.sl.uptivue.core.availability.StageObservation
import com.sl.uptivue.data.EvidenceDatabase
import com.sl.uptivue.data.network.AVAILABILITY_MIGRATION
import com.sl.uptivue.data.network.AvailabilityStore
import com.sl.uptivue.data.network.ContractHistory
import com.sl.uptivue.data.network.DefaultNetworkObserver
import com.sl.uptivue.data.network.EndpointCipher
import com.sl.uptivue.data.network.HttpsEndpoint
import com.sl.uptivue.data.network.HttpsProbe
import com.sl.uptivue.data.network.ManualAvailabilityCheck
import com.sl.uptivue.data.network.ManualCheckResult
import com.sl.uptivue.data.network.STAGE_TRACE_MIGRATION
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.util.Base64
import java.util.UUID
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

@RunWith(AndroidJUnit4::class)
class AvailabilityRecoveryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun fixtureProbe(encoded: String): HttpsProbe {
        val cert =
            CertificateFactory
                .getInstance("X.509")
                .generateCertificate(ByteArrayInputStream(Base64.getDecoder().decode(encoded)))
        val store =
            KeyStore.getInstance(KeyStore.getDefaultType()).apply {
                load(null, null)
                setCertificateEntry("fixture", cert)
            }
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(store)
        val trust = factory.trustManagers.filterIsInstance<X509TrustManager>().single()
        val tls = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }
        val client =
            HttpsProbe
                .secureBuilder()
                .sslSocketFactory(tls.socketFactory, trust)
                .build()
        return HttpsProbe(client)
    }

    @Test
    fun observedHttpFailureAndRecoveryAreLinkedToRealChecks() =
        runBlocking {
            val args = InstrumentationRegistry.getArguments()
            val port = requireNotNull(args.getString("fixturePort")).toInt()
            require(port == 18443)
            val probe = fixtureProbe(requireNotNull(args.getString("fixtureCertificate")))
            val endpoint = requireNotNull(HttpsEndpoint.parse("https://127.0.0.1:$port/health"))
            val name = "recovery-fixture-${UUID.randomUUID()}.db"
            val database =
                Room
                    .databaseBuilder(context, EvidenceDatabase::class.java, name)
                    .addMigrations(AVAILABILITY_MIGRATION, STAGE_TRACE_MIGRATION)
                    .build()
            val observer = DefaultNetworkObserver(context)
            val store = AvailabilityStore(database.availability(), EndpointCipher())
            val checks = ManualAvailabilityCheck(store, observer, probe)
            try {
                val id = requireNotNull(store.create(endpoint, 0))
                assertTrue(requireNotNull(store.history(id)).records.isEmpty())

                assertRecoveryJourney(store, checks, id)
            } finally {
                checks.stopObservation()
                database.close()
                context.deleteDatabase(name)
            }
            Unit
        }

    private suspend fun assertRecoveryJourney(
        store: AvailabilityStore,
        checks: ManualAvailabilityCheck,
        id: UUID,
    ) {
        assertEquals(ManualCheckResult.RECORDED, checks.run(id))
        val first = requireNotNull(store.history(id))
        assertEquals(
            "Initial raw observation",
            ProbeOutcome.HttpResponse(204),
            first.timeline.latest
                ?.latest
                ?.outcome,
        )
        assertEquals("Initial assessment", ContractOutcome.OBSERVED_SUCCESS, first.timeline.latest?.outcome)
        assertTrue(first.timeline.incidents.isEmpty())

        assertEquals(ManualCheckResult.RECORDED, checks.run(id))
        val failed = requireNotNull(store.history(id))
        assertEquals(
            "Failure raw observation",
            ProbeOutcome.HttpResponse(503),
            failed.timeline.latest
                ?.latest
                ?.outcome,
        )
        assertEquals("Failure assessment", ContractOutcome.CONFIRMED_VIOLATION, failed.timeline.latest?.outcome)
        val incident = failed.timeline.incidents.single()
        assertNull(incident.recovery)
        assertEquals(incident.confirmation.latest.id, incident.firstFailureId)

        assertEquals(ManualCheckResult.RECORDED, checks.run(id))
        val recovered = requireNotNull(store.history(id))
        assertEquals(
            "Recovery raw observation",
            ProbeOutcome.HttpResponse(204),
            recovered.timeline.latest
                ?.latest
                ?.outcome,
        )
        assertEquals(
            "Recovery assessment",
            ContractOutcome.OBSERVED_SUCCESS,
            recovered.timeline.latest?.outcome,
        )
        val resolved = recovered.timeline.incidents.single()
        assertEquals(incident.confirmation.latest.id, resolved.confirmation.latest.id)
        assertEquals(
            recovered.timeline.latest
                ?.latest
                ?.id,
            resolved.recovery?.id,
        )
        assertComparableHistory(recovered)
    }

    private fun assertComparableHistory(recovered: ContractHistory) {
        assertEquals(
            listOf(
                ProbeOutcome.HttpResponse(204),
                ProbeOutcome.HttpResponse(503),
                ProbeOutcome.HttpResponse(204),
            ),
            recovered.records.map { it.evidence().outcome },
        )
        assertTrue(recovered.records.all { it.scopeGap == null && it.pathToken != null })
        assertEquals(
            1,
            recovered.records
                .map { it.pathToken }
                .toSet()
                .size,
        )
        assertEquals(
            1,
            recovered.records
                .map { it.sessionId }
                .toSet()
                .size,
        )
        assertEquals(0, recovered.timeline.ignoredObservations)
        assertObservedStages(recovered)
    }

    private fun assertObservedStages(history: ContractHistory) {
        for (record in history.records) {
            val stages = requireNotNull(record.evidence().stages)
            val completed = StageObservation.COMPLETION_OBSERVED
            assertEquals(completed, stages.connection)
            assertEquals(completed, stages.tls)
            assertEquals(completed, stages.http)
            assertEquals(completed, stages.connectionFamilies?.ipv4)
            assertEquals(StageObservation.NOT_OBSERVED, stages.connectionFamilies?.ipv6)
            Log.i("UptivueRecoveryFixture", "Persisted stages: $stages")
        }
    }
}
