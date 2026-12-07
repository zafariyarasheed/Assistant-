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
import android.util.Log
import android.webkit.WebView
import android.widget.*
import org.json.JSONObject

class MainActivity : Activity() {
    private lateinit var w: WebView
    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val crash = getSharedPreferences("crash", 0).getString("t", null)
        if (crash != null) { showText("Pichhli baar app crash hua tha. Neeche ka text bhej do:\n\n$crash"); return }
        try {
        window.statusBarColor = 0xFF0B0D1A.toInt(); window.navigationBarColor = 0xFF0B0D1A.toInt()
        w = WebView(this).apply {
            settings.javaScriptEnabled = true; settings.allowFileAccess = false; settings.domStorageEnabled = true
            setBackgroundColor(0xFF0B0D1A.toInt()); addJavascriptInterface(Bridge(), "Native"); loadUrl("file:///android_asset/ui.html")
        }
        setContentView(w)
        } catch (e: Throwable) { showText("Start me error aaya. Ye text bhej do:\n\n" + Log.getStackTraceString(e)) }
    }
    private fun showText(t: String) {
        val tv = TextView(this).apply { text = t; textSize = 12f; setTextIsSelectable(true); setPadding(30, 30, 30, 30) }
        val bt = Button(this).apply { text = "Copy karo aur aage badho"; setOnClickListener {
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("crash", t))
            getSharedPreferences("crash", 0).edit().clear().apply(); recreate() } }
        setContentView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 60, 0, 0); addView(bt); addView(ScrollView(this@MainActivity).apply { addView(tv) }) })
    }
    private fun refresh() { if (::w.isInitialized) w.evaluateJavascript("window.refresh&&refresh()", null) }
    override fun onResume() {
        super.onResume(); refresh()
        if (::w.isInitialized && getSharedPreferences("p", 0).getBoolean("lon", false) && Gate.ok(this) && has(Manifest.permission.RECORD_AUDIO)) startForegroundService(Intent(this, ListenService::class.java))
    }
    override fun onRequestPermissionsResult(r: Int, p: Array<out String>, g: IntArray) { refresh() }
    private fun has(x: String) = checkSelfPermission(x) == android.content.pm.PackageManager.PERMISSION_GRANTED

    inner class Bridge {
        private val p get() = getSharedPreferences("p", 0)
        private fun ui(f: () -> Unit) { runOnUiThread(f) }
        // --- approval ---
        @JavascriptInterface fun deviceId(): String = try { Gate.deviceId(this@MainActivity) } catch (e: Throwable) { "0000000000" }
        @JavascriptInterface fun getCode(): String = p.getString("act", "") ?: ""
        @JavascriptInterface fun valid(): Boolean = try { Gate.valid(this@MainActivity) } catch (e: Throwable) { false }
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
        @JavascriptInterface fun get(): String = try { JSONObject().apply {
            put("name", p.getString("name", "Dost")); put("cc", p.getBoolean("cc", false)); put("ai", p.getBoolean("ai", true))
            put("lang", p.getString("lang", "en-IN")); put("wake", p.getString("wake", "assistant")); put("lon", p.getBoolean("lon", false)); put("mc", p.getBoolean("mc", true)); put("gk", p.getString("gk", "")); put("gm", p.getString("gm", ""))
        }.toString() } catch (e: Throwable) { "{}" }
        @JavascriptInterface fun save(j: String) { try {
            val o = JSONObject(j)
            p.edit().putString("name", o.optString("name", "Dost").ifBlank { "Dost" }).putBoolean("cc", o.optBoolean("cc")).putBoolean("ai", o.optBoolean("ai", true)).putBoolean("mc", o.optBoolean("mc", true)).putString("gk", o.optString("gk")).putString("gm", o.optString("gm"))
                .putString("lang", o.optString("lang", "en-IN").ifBlank { "en-IN" }).putString("wake", o.optString("wake", "assistant").ifBlank { "assistant" }).apply()
        } catch (e: Throwable) {} }
        @JavascriptInterface fun perms(): String = try { JSONObject().apply {
            put("overlay", Settings.canDrawOverlays(this@MainActivity))
            put("phone", has(Manifest.permission.CALL_PHONE) && has(Manifest.permission.READ_CONTACTS) && has(Manifest.permission.SEND_SMS) && has(Manifest.permission.RECORD_AUDIO) && has(Manifest.permission.ANSWER_PHONE_CALLS))
            put("access", (Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "").contains("$packageName/"))
            put("notif", (Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: "").contains(packageName))
            put("write", Settings.System.canWrite(this@MainActivity))
            put("battery", getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName))
        }.toString() } catch (e: Throwable) { "{}" }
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
