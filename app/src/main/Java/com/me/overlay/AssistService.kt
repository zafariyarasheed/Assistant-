package com.me.overlay
import android.accessibilityservice.AccessibilityService
import android.os.*
import android.speech.tts.TextToSpeech
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

// Sirf aapke voice command par kaam karta hai. Screen ka data kahin bheja nahi jata.
class AssistService : AccessibilityService() {
    companion object { var inst: AssistService? = null; @Volatile var waSend = 0L }
    private var tts: TextToSpeech? = null
    override fun onServiceConnected() { inst = this; tts = TextToSpeech(this) { tts?.language = Locale("en", "IN") } }
    override fun onUnbind(i: android.content.Intent?): Boolean { inst = null; tts?.shutdown(); return super.onUnbind(i) }
    override fun onInterrupt() {}

    // WhatsApp ka message draft khulne par "Send" button dabata hai
    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (waSend < System.currentTimeMillis() || e.packageName?.startsWith("com.whatsapp") != true) return
        val r = rootInActiveWindow ?: return
        val pkg = e.packageName.toString()
        val n = r.findAccessibilityNodeInfosByViewId("$pkg:id/send").firstOrNull()
            ?: r.findAccessibilityNodeInfosByText("Send").firstOrNull { it.contentDescription?.toString().equals("Send", true) }
        if (n != null && climb(n)) waSend = 0
    }

    fun speak(t: String) { tts?.speak(t.take(1500), TextToSpeech.QUEUE_FLUSH, null, "a") }
    fun later(ms: Long, f: AssistService.() -> Unit) { Handler(Looper.getMainLooper()).postDelayed({ f(this@AssistService) }, ms) }
    private fun walk(n: AccessibilityNodeInfo?, f: (AccessibilityNodeInfo) -> Unit) {
        if (n == null) return
        if (n.isVisibleToUser) f(n)
        for (i in 0 until n.childCount) walk(n.getChild(i), f)
    }
    private fun climb(n: AccessibilityNodeInfo): Boolean {
        var x: AccessibilityNodeInfo? = n
        while (x != null) { if (x.isClickable) return x.performAction(AccessibilityNodeInfo.ACTION_CLICK); x = x.parent }
        return false
    }
    fun screenText(): String {
        val sb = StringBuilder()
        walk(rootInActiveWindow) { n -> val t = n.text ?: n.contentDescription; if (t != null && t.isNotBlank()) sb.append(t).append(". ") }
        return sb.toString().take(1500)
    }
    fun clickText(t: String): Boolean = rootInActiveWindow?.findAccessibilityNodeInfosByText(t)?.any { climb(it) } ?: false
    fun typeText(t: String): Boolean {
        val f = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        val cur = if (f.isShowingHintText) "" else (f.text?.toString() ?: "")
        val b = Bundle(); b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, if (cur.isEmpty()) t else "$cur $t")
        return f.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)
    }
    fun scroll(down: Boolean): Boolean {
        var done = false
        walk(rootInActiveWindow) { n -> if (!done && n.isScrollable) done = n.performAction(if (down) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) }
        return done
    }
    fun back() = performGlobalAction(GLOBAL_ACTION_BACK)
    fun home() = performGlobalAction(GLOBAL_ACTION_HOME)
    fun recents() = performGlobalAction(GLOBAL_ACTION_RECENTS)
    fun notifs() = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
    fun quick() = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
    fun lock() = if (Build.VERSION.SDK_INT >= 28) performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) else false
    fun shot() = if (Build.VERSION.SDK_INT >= 28) performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT) else false
}
