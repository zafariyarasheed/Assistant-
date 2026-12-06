package com.me.overlay
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

// GitHub Releases se auto-update: naya release aate hi app me "Update" card aata hai.
object Updater {
    const val REPO = "YOUR_USER/YOUR_REPO"   // <-- yahan apna GitHub username/repo likho (jaise ali/assistant)
    private fun cur(c: Context): Long { val i = c.packageManager.getPackageInfo(c.packageName, 0); return if (Build.VERSION.SDK_INT >= 28) i.longVersionCode else i.versionCode.toLong() }
    fun check(c: Context): JSONObject? = try {
        if (REPO.startsWith("YOUR_")) null else {
            val k = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
            k.connectTimeout = 8000; k.readTimeout = 10000; k.setRequestProperty("Accept", "application/vnd.github+json")
            val j = JSONObject(k.inputStream.bufferedReader().readText())
            val v = j.getString("tag_name").trim('v', 'V').toLong()
            val a = j.getJSONArray("assets"); var url = ""
            for (i in 0 until a.length()) { val n = a.getJSONObject(i).getString("browser_download_url"); if (n.endsWith(".apk")) url = n }
            if (v > cur(c) && url.isNotEmpty()) JSONObject().put("version", v).put("url", url).put("notes", j.optString("name")) else null
        }
    } catch (e: Exception) { null }

    fun install(a: Activity, url: String) {
        if (!url.startsWith("https://github.com/$REPO/releases/")) { Toast.makeText(a, "Update link sahi nahi", Toast.LENGTH_LONG).show(); return }
        if (!a.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(a, "Pehle 'is source se install karne do' allow karo, phir dobara dabao", Toast.LENGTH_LONG).show()
            a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${a.packageName}"))); return
        }
        Thread {
            try {
                val f = File(a.getExternalFilesDir(null), "update.apk")
                val k = URL(url).openConnection() as HttpURLConnection
                k.connectTimeout = 10000; k.readTimeout = 30000; k.instanceFollowRedirects = true
                k.inputStream.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                a.runOnUiThread {
                    val u = FileProvider.getUriForFile(a, a.packageName + ".fp", f)
                    a.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(u, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            } catch (e: Exception) { a.runOnUiThread { Toast.makeText(a, "Download nahi ho paya", Toast.LENGTH_LONG).show() } }
        }.start()
    }
}
