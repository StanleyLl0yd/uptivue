package com.sl.uptivue.data.notification

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class NotificationObservationService : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        NotificationObservation.connectionChanged(applicationContext, true)
    }

    override fun onListenerDisconnected() {
        NotificationObservation.connectionChanged(applicationContext, false)
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (NotificationObservation.check.value is NotificationCheck.Waiting) {
            NotificationObservation.posted(applicationContext, sbn?.packageName)
        }
    }

    override fun onDestroy() {
        NotificationObservation.connectionChanged(applicationContext, false)
        super.onDestroy()
    }
}
