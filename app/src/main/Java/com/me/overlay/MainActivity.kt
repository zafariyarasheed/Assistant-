package com.me.overlay
import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONObject

class MainActivity : Activity() {
    private lateinit var w: WebView
    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = 0xFF0B0D1A.toInt(); window.navigationBarColor = 0xFF0B0D1A.toInt()
        w = WebView(this).apply {
            settings.javaScriptEnabled = true; settings.allowFileAccess = false; settings.domStorageEnabled = true
            setBackgroundColor(0xFF0B0D1A.toInt()); addJavascriptInterface(Bridge(), "Native"); loadUrl("file:///android_asset/ui.html")
        }
        setContentView(w)
    }
    private fun refresh() { w.evaluateJavascript("window.refresh&&refresh()", null) }
    override fun onResume() {
        super.onResume(); refresh()
        if (getSharedPreferences("p", 0).getBoolean("lon", false) && Gate.ok(this) && has(Manifest.permission.RECORD_AUDIO)) startForegroundService(Intent(this, ListenService::class.java))
    }
    override fun onRequestPermissionsResult(r: Int, p: Array<out String>, g: IntArray) { refresh() }
    private fun has(x: String) = checkSelfPermission(x) == android.content.pm.PackageManager.PERMISSION_GRANTED

    inner class Bridge {
        private val p get() = getSharedPreferences("p", 0)
        private fun ui(f: () -> Unit) { runOnUiThread(f) }
        // --- approval ---
        @JavascriptInterface fun deviceId(): String = Gate.deviceId(this@MainActivity)
        @JavascriptInterface fun getCode(): String = p.getString("act", "") ?: ""
        @JavascriptInterface fun valid(): Boolean = Gate.valid(this@MainActivity)
        @JavascriptInterface fun setBlocked(b: Boolean) { p.edit().putBoolean("blk", b).apply() }
        @JavascriptInterface fun activate(code: String): String {
            val r = Gate.check(this@MainActivity, code)
            if (r == 1) p.edit().putString("act", code.trim()).apply()
            return when (r) { 1 -> "ok"; -1 -> "exp"; else -> "bad" }
        }
        @JavascriptInterface fun share(t: String) { ui { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), "Bhejo")) } }
        @JavascriptInterface fun copy(t: String) { ui { getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("t", t)) } }
        // --- update ---
        @JavascriptInterface fun version(): String = try { packageManager.getPackageInfo(packageName, 0).versionName ?: "" } catch (e: Exception) { "" }
        @JavascriptInterface fun checkUpdate() { Thread { val u = Updater.check(this@MainActivity); runOnUiThread { w.evaluateJavascript("window.onUpdate&&onUpdate(${u ?: "null"})", null) } }.start() }
        @JavascriptInterface fun installUpdate(url: String) { ui { Updater.install(this@MainActivity, url) } }
        // --- settings ---
        @JavascriptInterface fun get(): String = JSONObject().apply {
            put("name", p.getString("name", "Dost")); put("cc", p.getBoolean("cc", false)); put("ai", p.getBoolean("ai", true))
            put("lang", p.getString("lang", "en-IN")); put("wake", p.getString("wake", "assistant")); put("lon", p.getBoolean("lon", false)); put("mc", p.getBoolean("mc", true)); put("gk", p.getString("gk", "")); put("gm", p.getString("gm", ""))
        }.toString()
        @JavascriptInterface fun save(j: String) {
            val o = JSONObject(j)
            p.edit().putString("name", o.optString("name", "Dost").ifBlank { "Dost" }).putBoolean("cc", o.optBoolean("cc")).putBoolean("ai", o.optBoolean("ai", true)).putBoolean("mc", o.optBoolean("mc", true)).putString("gk", o.optString("gk")).putString("gm", o.optString("gm"))
                .putString("lang", o.optString("lang", "en-IN").ifBlank { "en-IN" }).putString("wake", o.optString("wake", "assistant").ifBlank { "assistant" }).apply()
        }
        @JavascriptInterface fun perms(): String = JSONObject().apply {
            put("overlay", Settings.canDrawOverlays(this@MainActivity))
            put("phone", has(Manifest.permission.CALL_PHONE) && has(Manifest.permission.READ_CONTACTS) && has(Manifest.permission.SEND_SMS) && has(Manifest.permission.RECORD_AUDIO) && has(Manifest.permission.ANSWER_PHONE_CALLS))
            put("access", (Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "").contains("$packageName/"))
            put("notif", (Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: "").contains(packageName))
            put("write", Settings.System.canWrite(this@MainActivity))
            put("battery", getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName))
        }.toString()
        @JavascriptInterface fun ask(k: String) { ui {
            when (k) {
                "overlay" -> startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                "phone" -> requestPermissions(arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_CONTACTS, Manifest.permission.SEND_SMS,
                    Manifest.permission.RECORD_AUDIO, Manifest.permission.ANSWER_PHONE_CALLS, "android.permission.POST_NOTIFICATIONS"), 2)
                "access" -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                "notif" -> startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                "write" -> startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
                "battery" -> startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            } } }
        @JavascriptInterface fun listen(on: Boolean) { ui {
            if (on && !Gate.ok(this@MainActivity)) return@ui
            p.edit().putBoolean("lon", on).apply(); val i = Intent(this@MainActivity, ListenService::class.java)
            if (on) startForegroundService(i) else stopService(i) } }
        @JavascriptInterface fun bolo() { ui { if (Gate.ok(this@MainActivity)) startActivity(Intent(this@MainActivity, VoiceActivity::class.java)) } }
    }
}
