package com.sl.uptivue.data.notification

import com.sl.uptivue.core.contract.Applicability
import com.sl.uptivue.core.contract.EvaluationMoment
import com.sl.uptivue.core.contract.EventScope
import com.sl.uptivue.core.contract.EventWindow
import com.sl.uptivue.core.contract.EventWindowEvaluator
import com.sl.uptivue.core.contract.WindowAssessment
import com.sl.uptivue.core.contract.WindowEvidence
import com.sl.uptivue.core.contract.WindowOutcome
import com.sl.uptivue.core.contract.WindowUncertainty
import com.sl.uptivue.data.CallbackReceipt
import com.sl.uptivue.data.CallbackSource

private const val STANDARD_DEADLINE_MILLIS = 120_000L
private const val QUICK_DEADLINE_MILLIS = 30_000L
private const val QUICK_GRACE_MILLIS = 15_000L
private const val MEDIUM_DEADLINE_MILLIS = 60_000L
private const val MEDIUM_GRACE_MILLIS = 30_000L

internal enum class NotificationWindowTemplate(
    val deadlineMillis: Long,
    val graceMillis: Long,
) {
    STANDARD(STANDARD_DEADLINE_MILLIS, 0L),
    QUICK(QUICK_DEADLINE_MILLIS, QUICK_GRACE_MILLIS),
    MEDIUM(MEDIUM_DEADLINE_MILLIS, MEDIUM_GRACE_MILLIS),
    ;

    val durationMillis: Long get() = deadlineMillis + graceMillis
}

internal fun notificationWindow(
    source: String,
    now: Long,
    template: NotificationWindowTemplate,
    scope: EventScope,
): NotificationCheck.Waiting? =
    if (now < 0 || now > Long.MAX_VALUE - template.durationMillis || !validNotificationSource(source)) {
        null
    } else {
        NotificationCheck.Waiting(
            source,
            now,
            template,
            scope,
        )
    }

internal fun assessNotificationReceipt(
    waiting: NotificationCheck.Waiting,
    receipt: CallbackReceipt,
): WindowAssessment {
    val matchesStart =
        receipt.startedElapsedMillis == waiting.startedAt &&
            receipt.referenceElapsedMillis == waiting.startedAt
    if (receipt.source != CallbackSource.SELECTED_NOTIFICATION_POST ||
        !matchesStart ||
        receipt.completedElapsedMillis >= waiting.expiresAt
    ) {
        return WindowAssessment(WindowOutcome.UNKNOWN, uncertainty = WindowUncertainty.CONFLICTING_EVIDENCE)
    }
    // Called only after a matched package callback; saved redacted receipts cannot be rebound later.
    val window = EventWindow(waiting.scope, waiting.startedAt, waiting.deadlineAt, waiting.expiresAt - 1)
    val point = WindowEvidence.MatchingPoint(receipt.evidenceId, waiting.scope, receipt.completedElapsedMillis)
    return EventWindowEvaluator.evaluate(
        window,
        EvaluationMoment(receipt.sessionId, receipt.completedElapsedMillis),
        Applicability.Unconditional,
        listOf(point),
    )
}
