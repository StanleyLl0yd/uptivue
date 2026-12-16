package com.sl.uptivue.data.notification

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.MainThread
import com.sl.uptivue.core.contract.EventScope
import com.sl.uptivue.core.contract.WindowAssessment
import com.sl.uptivue.data.CallbackReceipt
import com.sl.uptivue.data.CallbackReceiptFactory
import com.sl.uptivue.data.CallbackSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

internal enum class ListenerAccess { UNKNOWN, DENIED, GRANTED_NOT_CONNECTED, CONNECTED }

internal sealed interface NotificationCheck {
    data object Idle : NotificationCheck

    data object Expired : NotificationCheck

    data object Interrupted : NotificationCheck

    data class Waiting(
        val source: String,
        val startedAt: Long,
        val template: NotificationWindowTemplate,
        val scope: EventScope,
    ) : NotificationCheck {
        val expiresAt: Long get() = startedAt + template.durationMillis
        val deadlineAt: Long get() = startedAt + template.deadlineMillis - 1
    }

    data class Observed(
        val source: String,
        val elapsedMillis: Long,
        val template: NotificationWindowTemplate,
        val receipt: CallbackReceipt? = null,
        val assessment: WindowAssessment? = null,
    ) : NotificationCheck
}

internal const val MAX_PACKAGE_LENGTH = 255
private val packagePattern = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

internal fun validNotificationSource(id: String) = id.length <= MAX_PACKAGE_LENGTH && packagePattern.matches(id)

internal fun expireCheck(
    check: NotificationCheck,
    now: Long,
): NotificationCheck =
    when {
        check !is NotificationCheck.Waiting -> check
        now < check.startedAt -> NotificationCheck.Interrupted
        now >= check.expiresAt -> NotificationCheck.Expired
        else -> check
    }

internal fun observeNotificationPost(
    check: NotificationCheck,
    source: String?,
    now: Long,
): NotificationCheck {
    val current = expireCheck(check, now)
    if (current !is NotificationCheck.Waiting || current.source != source) return current
    return NotificationCheck.Observed(current.source, now - current.startedAt, current.template)
}

internal object NotificationObservation {
    private val mutableAccess = MutableStateFlow(ListenerAccess.UNKNOWN)
    val access = mutableAccess.asStateFlow()
    private val mutableCheck = MutableStateFlow<NotificationCheck>(NotificationCheck.Idle)
    val check = mutableCheck.asStateFlow()
    private var connected = false
    private val handler = Handler(Looper.getMainLooper())
    private val expiry = Runnable { expire() }

    @MainThread
    fun refresh(context: Context) {
        val granted =
            try {
                val component = ComponentName(context, NotificationObservationService::class.java)
                val manager = context.getSystemService(NotificationManager::class.java)
                manager?.isNotificationListenerAccessGranted(component)
            } catch (_: RuntimeException) {
                null
            }
        mutableAccess.value =
            when (granted) {
                true -> if (connected) ListenerAccess.CONNECTED else ListenerAccess.GRANTED_NOT_CONNECTED
                false -> ListenerAccess.DENIED
                null -> ListenerAccess.UNKNOWN
            }
        if (granted == false) connected = false
        if (access.value != ListenerAccess.CONNECTED) stop()
        expire()
    }

    @MainThread
    fun connectionChanged(
        context: Context,
        active: Boolean,
    ) {
        connected = active
        refresh(context)
    }

    @MainThread
    fun start(
        context: Context,
        source: String,
        template: NotificationWindowTemplate = NotificationWindowTemplate.STANDARD,
    ) {
        refresh(context)
        if (check.value is NotificationCheck.Waiting || access.value != ListenerAccess.CONNECTED) return
        val scope = EventScope(UUID.randomUUID(), 1, UUID.randomUUID(), CallbackReceiptFactory.sessionId)
        val waiting = notificationWindow(source, SystemClock.elapsedRealtime(), template, scope) ?: return
        mutableCheck.value = waiting
        handler.removeCallbacks(expiry)
        handler.postDelayed(expiry, template.durationMillis)
    }

    @MainThread
    fun stop() {
        handler.removeCallbacks(expiry)
        if (check.value is NotificationCheck.Waiting) mutableCheck.value = NotificationCheck.Interrupted
    }

    @MainThread
    fun clear() {
        handler.removeCallbacks(expiry)
        mutableCheck.value = NotificationCheck.Idle
    }

    @MainThread
    fun acceptingPosts(): Boolean {
        expire()
        return check.value is NotificationCheck.Waiting
    }

    @MainThread
    fun posted(
        context: Context,
        source: String?,
    ) {
        val pending = check.value as? NotificationCheck.Waiting ?: return
        if (pending.source != source) return
        refresh(context)
        if (access.value == ListenerAccess.CONNECTED) {
            val now = SystemClock.elapsedRealtime()
            val observed = observeNotificationPost(check.value, source, now)
            mutableCheck.value =
                if (observed is NotificationCheck.Observed) {
                    val receipt =
                        CallbackReceiptFactory.capture(
                            CallbackSource.SELECTED_NOTIFICATION_POST,
                            System.currentTimeMillis(),
                            pending.startedAt,
                            pending.startedAt,
                            now,
                        )
                    observed.copy(receipt = receipt, assessment = assessNotificationReceipt(pending, receipt))
                } else {
                    observed
                }
            if (check.value !is NotificationCheck.Waiting) handler.removeCallbacks(expiry)
        }
    }

    @MainThread
    private fun expire() {
        val current = expireCheck(check.value, SystemClock.elapsedRealtime())
        mutableCheck.value = current
        if (current !is NotificationCheck.Waiting) handler.removeCallbacks(expiry)
    }
}
