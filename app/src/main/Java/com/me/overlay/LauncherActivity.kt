package com.me.overlay
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// Sabse pehle yahi khulta hai. Isme koi risky cheez nahi: pichhla crash dikhata hai, warna MainActivity chalata hai.
class LauncherActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val crash = getSharedPreferences("crash", 0).getString("t", null)
        if (crash != null) { show("Pichhli baar app band hua tha. Ye poora text mujhe bhej do:\n\n$crash"); return }
        try { startActivity(Intent(this, MainActivity::class.java)); finish() }
        catch (e: Throwable) { show("App shuru nahi hua. Ye text bhej do:\n\n" + Log.getStackTraceString(e)) }
    }
    private fun show(t: String) {
        val tv = TextView(this).apply { text = t; textSize = 12f; setTextIsSelectable(true); setPadding(30, 30, 30, 30) }
        val copy = Button(this).apply { text = "Text copy karo"; setOnClickListener { getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("crash", t)) } }
        val retry = Button(this).apply { text = "Dobara try karo"; setOnClickListener {
            getSharedPreferences("crash", 0).edit().clear().apply(); recreate() } }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(0, 60, 0, 0); addView(copy); addView(retry)
            addView(ScrollView(this@LauncherActivity).apply { addView(tv) }) })
    }
}
