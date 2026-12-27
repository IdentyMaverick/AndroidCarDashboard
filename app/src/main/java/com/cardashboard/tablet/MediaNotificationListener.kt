package com.cardashboard.tablet

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class MediaNotificationListener : NotificationListenerService() {
    override fun onListenerConnected() {
        ListenerBus.connected = true
        ListenerBus.notifyChanged()
    }

    override fun onListenerDisconnected() {
        ListenerBus.connected = false
        ListenerBus.notifyChanged()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        ListenerBus.notifyChanged()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        ListenerBus.notifyChanged()
    }
}

object ListenerBus {
    @Volatile
    var connected: Boolean = false

    @Volatile
    var callback: (() -> Unit)? = null

    fun notifyChanged() {
        callback?.invoke()
    }
}
