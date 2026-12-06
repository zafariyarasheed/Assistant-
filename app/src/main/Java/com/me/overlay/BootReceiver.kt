package com.me.overlay
import android.app.*
import android.content.*

// Phone restart ke baad "Hamesha suno" on tha to ek notification deta hai; tap karne par wapas chalu hota hai.
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (!c.getSharedPreferences("p", 0).getBoolean("lon", false)) return
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("b", "Assistant", NotificationManager.IMPORTANCE_DEFAULT))
        val pi = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        nm.notify(3, Notification.Builder(c, "b").setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("Assistant chalu karne ke liye tap karo").setContentIntent(pi).setAutoCancel(true).build())
    }
}
