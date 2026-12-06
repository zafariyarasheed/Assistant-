package com.me.overlay
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

// Notifications sirf RAM me (aakhri 20), "notification padho" bolne par sunane ke liye. Kahin bheji nahi jati.
class NotifService : NotificationListenerService() {
    companion object {
        private val items = ArrayList<String>()
        fun read(): List<String> = synchronized(items) { items.toList() }
    }
    override fun onNotificationPosted(s: StatusBarNotification) {
        if (s.packageName == packageName) return
        val e = s.notification.extras
        val t = e.getCharSequence("android.title")?.toString() ?: return
        val x = e.getCharSequence("android.text")?.toString() ?: ""
        val app = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(s.packageName, 0)).toString() } catch (ex: Exception) { s.packageName }
        synchronized(items) { items.add(0, "$app: $t. $x"); while (items.size > 20) items.removeAt(items.size - 1) }
    }
}
