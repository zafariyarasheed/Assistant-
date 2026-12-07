package com.me.overlay
import android.app.Application
import android.util.Log

// Crash hone par error text save karta hai; agli baar app kholne par screen par dikhta hai.
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try { getSharedPreferences("crash", 0).edit().putString("t", Log.getStackTraceString(e).take(3500)).commit() } catch (x: Throwable) {}
            prev?.uncaughtException(t, e)
        }
    }
}
