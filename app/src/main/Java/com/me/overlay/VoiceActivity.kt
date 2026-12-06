package com.me.overlay
import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.*
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import android.view.KeyEvent
import android.os.*
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.telephony.SmsManager
import android.widget.Toast
import java.util.*

class VoiceActivity : Activity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null; private var ready = false; private var pending: String? = null
    private val p get() = getSharedPreferences("p", 0)
    private val STOP = setOf("call", "karo", "kro", "kar", "do", "de", "ko", "ka", "ki", "phone", "lagao", "laga", "dial", "mila", "milao", "mujhe", "please", "me", "to", "a", "the",
        "message", "sms", "msg", "bhejo", "send", "whatsapp", "par", "pe", "कॉल", "करो", "को", "फोन", "लगाओ")

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (!Gate.ok(this)) { Toast.makeText(this, "Admin ki approval chahiye", Toast.LENGTH_LONG).show(); startActivity(Intent(this, MainActivity::class.java)); finish(); return }
        tts = TextToSpeech(this, this)
        val cmd = intent.getStringExtra("cmd"); if (cmd != null) handle(cmd.lowercase().trim()) else listen()
    }
    override fun onInit(s: Int) { ready = s == TextToSpeech.SUCCESS; tts?.language = Locale("en", "IN"); pending?.let { say(it) }; pending = null }
    override fun onDestroy() { tts?.shutdown(); super.onDestroy() }
    private fun say(t: String) { Toast.makeText(this, t, Toast.LENGTH_LONG).show(); if (ready) tts?.speak(t, TextToSpeech.QUEUE_FLUSH, null, "x") else pending = t }
    private fun finishSoon(ms: Long = 3500) { Handler(Looper.getMainLooper()).postDelayed({ finish() }, ms) }
    private fun has(perm: String) = checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED

    private fun listen() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, p.getString("lang", "en-IN")).putExtra(RecognizerIntent.EXTRA_PROMPT, "Bolo…")
        try { startActivityForResult(i, 1) } catch (e: Exception) { say("Speech recognition nahi mila"); finishSoon() }
    }
    override fun onActivityResult(rq: Int, rs: Int, d: Intent?) {
        super.onActivityResult(rq, rs, d)
        val t = d?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (rs != RESULT_OK || t == null) { finish(); return }
        handle(t.lowercase().trim())
    }

    private fun handle(t: String) {
        when {
            t.contains("whatsapp") && Regex("\\b(ko|to|message|msg|bhejo|karo|kro)\\b").containsMatchIn(t) -> waFlow(t)
            Regex("\\b(message|sms|msg)\\b").containsMatchIn(t) -> smsFlow(t)
            Regex("torch|flashlight|flash light").containsMatchIn(t) -> torch(!Regex("\\b(off|band|bujha|bujhao)\\b").containsMatchIn(t))
            Regex("call (utha|uthao|receive|accept)|phone utha|utha lo").containsMatchIn(t) -> callCtl(true)
            Regex("call (kaat|cut|end|band)|phone kaat|disconnect|call khatam").containsMatchIn(t) -> callCtl(false)
            Regex("speaker (on|chalu)").containsMatchIn(t) -> { getSystemService(AudioManager::class.java).isSpeakerphoneOn = true; finish() }
            Regex("speaker (off|band)").containsMatchIn(t) -> { getSystemService(AudioManager::class.java).isSpeakerphoneOn = false; finish() }
            Regex("notification").containsMatchIn(t) && Regex("padho|batao|sunao|read|kya aaya|aayi").containsMatchIn(t) -> readNotifs()
            Regex("notification (bar|panel|kholo)|notifications kholo").containsMatchIn(t) -> acc { notifs() }
            Regex("quick settings").containsMatchIn(t) -> acc { quick() }
            Regex("screen padho|screen par kya|read screen|screen batao").containsMatchIn(t) -> acc(800) { val s = screenText(); speak(if (s.isBlank()) "Screen par kuch padhne layak nahi mila" else s) }
            Regex("screenshot|screen shot").containsMatchIn(t) -> acc { shot() }
            Regex("screen lock|phone lock|lock karo").containsMatchIn(t) -> acc { lock() }
            Regex("^(back|wapas|peeche)").containsMatchIn(t) -> acc { back() }
            Regex("^(home|ghar jao)").containsMatchIn(t) -> acc { home() }
            Regex("recent apps|recents").containsMatchIn(t) -> acc { recents() }
            Regex("scroll|neeche jao|upar jao").containsMatchIn(t) -> { val d = Regex("neeche|down").containsMatchIn(t); acc { scroll(d) } }
            Regex("^(click|tap|press) .+|.+ (dabao|dabana|click karo|tap karo)$").containsMatchIn(t) -> {
                val x = t.replace(Regex("^(click|tap|press) (karo )?|( dabao| dabana| click karo| tap karo)$"), "").trim(); acc { if (!clickText(x)) speak("$x nahi mila") } }
            Regex("^(likho|type|write) .+").containsMatchIn(t) -> { val x = t.substringAfter(" ").trim(); acc(500) { if (!typeText(x)) speak("Likhne ki jagah nahi mili") } }
            Regex("brightness|roshni").containsMatchIn(t) -> brightness(t)
            Regex("wifi|wi-fi|hotspot|internet (on|off|chalu|band)").containsMatchIn(t) -> panel(true)
            Regex("bluetooth").containsMatchIn(t) -> panel(false)
            Regex("^(yaad rakho|remember|note) .+").containsMatchIn(t) -> { val l = notes(); l.add(t.substringAfter(" ").trim()); saveNotes(l); say("Yaad rakh liya"); finishSoon() }
            Regex("kya yaad hai|my notes|notes padho").containsMatchIn(t) -> { val l = notes(); say(if (l.isEmpty()) "Koi note nahi hai" else l.joinToString(". ")); finishSoon(maxOf(3500L, l.sumOf { it.length } * 80L)) }
            Regex("^(bhool ja|forget) .+").containsMatchIn(t) -> { val k = t.substringAfter(" ").trim(); val l = notes(); val r = l.filter { !it.lowercase().contains(k) }; saveNotes(r); say("${l.size - r.size} note hata diya"); finishSoon() }
            Regex("^(mausam|weather)").containsMatchIn(t) -> weather(t.replace(Regex("^(mausam|weather)\\s*(in|ka|of)?\\s*"), "").trim())
            Regex("^(help|kya kar sakte)").containsMatchIn(t) -> { say("Call, message, WhatsApp, alarm, timer, app kholna, screen padhna, tap aur type, notifications, brightness, volume, mausam aur notes. Baaki baatein mai free AI se karta hu."); finishSoon(8000) }
            Regex("volume|awaaz|awaz").containsMatchIn(t) -> { val up = !Regex("kam|down|low|ghata|lower").containsMatchIn(t)
                getSystemService(AudioManager::class.java).adjustStreamVolume(AudioManager.STREAM_MUSIC, if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI); finish() }
            Regex("\\b(pause|next|play|resume)\\b.*(music|song|gaana|gana)|(music|song|gaana|gana).*(pause|next|play|band)").containsMatchIn(t) -> {
                val k = when { t.contains("next") -> KeyEvent.KEYCODE_MEDIA_NEXT; Regex("pause|band").containsMatchIn(t) -> KeyEvent.KEYCODE_MEDIA_PAUSE; else -> KeyEvent.KEYCODE_MEDIA_PLAY }
                val am = getSystemService(AudioManager::class.java); am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, k)); am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, k)); finish() }
            Regex("\\b(call|phone|dial|lagao|mila|milao)\\b|कॉल|फोन").containsMatchIn(t) -> callFlow(t)
            t.contains("alarm") -> alarm(t)
            t.contains("timer") -> timer(t)
            Regex("^(open |launch )|( kholo| khol do| chalu karo| start karo)$").containsMatchIn(t) -> openApp(t.replace(Regex("^(open |launch )|( kholo| khol do| chalu karo| start karo)$"), "").trim())
            Regex("\\b(time|samay|kitne baje)\\b").containsMatchIn(t) -> { say(android.text.format.DateFormat.format("h:mm a", Date()).toString()); finishSoon() }
            t.contains("battery") -> { say("Battery ${getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)} percent"); finishSoon() }
            t.startsWith("youtube ") -> { view("https://www.youtube.com/results?search_query=" + Uri.encode(t.removePrefix("youtube "))) }
            t.startsWith("search ") || t.startsWith("google ") -> { view("https://www.google.com/search?q=" + Uri.encode(t.substringAfter(" "))) }
            else -> if (!viaAi && (p.getBoolean("ai", true) || !p.getString("gk", "").isNullOrBlank())) ai(t) else { say("Samajh nahi aaya: $t"); finishSoon() }
        }
    }
    // AI baat-cheet: Gemini key ho to Gemini, warna free Pollinations
    private var viaAi = false
    private val SYS = "Tum ek dost jaisa voice assistant ho. Normal baat ka jawab simple Hinglish me 2 chhote vaakya me do. Agar user phone ka kaam maange to sirf ek line me jawab do: CMD: <command>. Commands: bhai ko call karo (naam ko call karo), <naam> ko whatsapp karo ki <message>, <naam> ko message bhejo ki <message>, alarm 7:30, timer 5 minute, open <app>, mausam <shehar>, torch on, torch off, volume up, volume down, brightness 50, screen padho, notification padho, yaad rakho <baat>, search <text>, youtube <text>."
    private fun gemini(q: String, key: String): String? {
        val model = (p.getString("gm", "") ?: "").ifBlank { "gemini-flash-latest" }
        val txt = { s: String -> org.json.JSONArray().put(org.json.JSONObject().put("text", s)) }
        val body = org.json.JSONObject().put("systemInstruction", org.json.JSONObject().put("parts", txt(SYS)))
            .put("contents", org.json.JSONArray().put(org.json.JSONObject().put("role", "user").put("parts", txt(q))))
        val c = java.net.URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent").openConnection() as java.net.HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 8000; c.readTimeout = 20000
        c.setRequestProperty("Content-Type", "application/json"); c.setRequestProperty("x-goog-api-key", key)
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        if (c.responseCode != 200) return when (c.responseCode) { 404 -> "Gemini model ka naam galat hai"; 400, 403 -> "Gemini API key galat hai"; else -> null }
        val parts = org.json.JSONObject(c.inputStream.bufferedReader().readText()).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
        return (0 until parts.length()).joinToString("") { parts.getJSONObject(it).optString("text") }.trim().take(500)
    }
    private fun free(q: String): String? {
        val c = java.net.URL("https://text.pollinations.ai/" + Uri.encode(q) + "?model=openai&system=" + Uri.encode(SYS)).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 15000
        return if (c.responseCode == 200) c.inputStream.bufferedReader().readText().trim().take(500) else null
    }
    private fun ai(q: String) {
        val key = (p.getString("gk", "") ?: "").trim()
        Thread {
            val r = try { if (key.isNotEmpty()) gemini(q, key) ?: free(q) else free(q) } catch (e: Exception) { null }
            runOnUiThread {
                if (r != null && r.trimStart().startsWith("CMD:") && !viaAi) { viaAi = true; handle(r.substringAfter("CMD:").trim().lowercase()) }
                else { say(r ?: "Samajh nahi aaya: $q"); finishSoon(maxOf(3500L, (r?.length ?: 0) * 80L)) }
            }
        }.start()
    }
    private fun view(u: String) { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))); finish() }

    // --- Accessibility: finish karke service se kaam karwate hain, taki neeche wala app active ho ---
    private fun acc(delay: Long = 700, f: AssistService.() -> Unit) {
        val s = AssistService.inst
        if (s == null) { say("Pehle Accessibility allow karo"); startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); finishSoon(); return }
        finish(); s.later(delay, f)
    }
    private fun callCtl(accept: Boolean) {
        if (!has(Manifest.permission.ANSWER_PHONE_CALLS)) { needPerm(); return }
        val tm = getSystemService(android.telecom.TelecomManager::class.java)
        try { if (accept) tm.acceptRingingCall() else if (Build.VERSION.SDK_INT >= 28) tm.endCall() } catch (e: SecurityException) { say("Call ka kaam nahi ho paya") }
        finish()
    }
    private fun readNotifs() {
        val on = (Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: "").contains(packageName)
        if (!on) { say("Pehle Notification access allow karo"); startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); finishSoon(); return }
        val l = NotifService.read().take(5)
        say(if (l.isEmpty()) "Koi nayi notification nahi" else l.joinToString(". ")); finishSoon(maxOf(4000L, l.sumOf { it.length } * 80L))
    }
    private fun waFlow(t: String) {
        val m = Regex("(.+?)\\s+ko\\s+whatsapp\\s*(?:message|msg|bhejo|karo|kro|par|pe)?\\s*(?:ki|ke)?\\s*(.*)").find(t)
            ?: Regex("whatsapp\\s+(?:to\\s+)?(\\S+)\\s+(.*)").find(t)
        if (m == null) { say("Kisko aur kya bhejna hai?"); finishSoon(); return }
        val name = m.groupValues[1].split(" ").filter { it !in STOP }.joinToString(" "); val body = m.groupValues[2].trim()
        val digits = Regex("\\+?\\d[\\d ]{7,14}").find(name)?.value
        if (digits == null && !has(Manifest.permission.READ_CONTACTS)) { needPerm(); return }
        val hit = if (digits != null) digits to digits else lookup(name)
        if (hit == null || body.isEmpty()) { say("Contact ya message samajh nahi aaya"); finishSoon(); return }
        if (p.getBoolean("mc", true)) {
            AlertDialog.Builder(this).setTitle("${hit.first} ko WhatsApp bhejo?").setMessage(body).setPositiveButton("Bhejo") { _, _ -> sendWa(hit.second, body) }
                .setNegativeButton("Nahi") { _, _ -> finish() }.setOnCancelListener { finish() }.show()
        } else sendWa(hit.second, body)
    }
    private fun sendWa(num: String, body: String) {
        val n = num.filter { it.isDigit() }.let { if (it.length == 10) "91$it" else it }
        AssistService.waSend = System.currentTimeMillis() + 20000
        val u = Uri.parse("https://wa.me/$n?text=" + Uri.encode(body))
        try { startActivity(Intent(Intent.ACTION_VIEW, u).setPackage("com.whatsapp")) }
        catch (e: Exception) { try { startActivity(Intent(Intent.ACTION_VIEW, u)) } catch (x: Exception) { say("WhatsApp nahi mila"); finishSoon(); return } }
        if (AssistService.inst == null) Toast.makeText(this, "Accessibility off hai: draft khula hai, bhejna aapko padega", Toast.LENGTH_LONG).show()
        finish()
    }
    private fun brightness(t: String) {
        if (!Settings.System.canWrite(this)) { say("Pehle System settings badalna allow karo"); startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))); finishSoon(); return }
        val cur = Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) * 100 / 255
        val n = Regex("(\\d{1,3})").find(t)?.value?.toInt()
        val pct = (n ?: if (Regex("kam|down|low|ghata").containsMatchIn(t)) cur - 25 else cur + 25).coerceIn(5, 100)
        Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, pct * 255 / 100)
        say("Brightness $pct percent"); finishSoon()
    }
    private fun panel(wifi: Boolean) {
        say("Android app ko ise seedha on ya off nahi karne deta, isliye settings khol di")
        val a = if (!wifi) Settings.ACTION_BLUETOOTH_SETTINGS else if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIFI_SETTINGS
        startActivity(Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finishSoon()
    }
    private fun notes(): MutableList<String> = (p.getString("notes", "") ?: "").split("\n").filter { it.isNotBlank() }.toMutableList()
    private fun saveNotes(l: List<String>) { p.edit().putString("notes", l.takeLast(50).joinToString("\n")).apply() }
    private fun weather(city0: String) {
        val city = city0.ifBlank { p.getString("city", "") ?: "" }
        if (city.isBlank()) { say("Kis shehar ka mausam?"); finishSoon(); return }
        p.edit().putString("city", city).apply()
        Thread {
            val r = try {
                fun get(u: String) = java.net.URL(u).openConnection().apply { connectTimeout = 8000; readTimeout = 10000 }.getInputStream().bufferedReader().readText()
                val g = org.json.JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?count=1&name=" + Uri.encode(city))).optJSONArray("results")?.optJSONObject(0)
                if (g == null) "Shehar nahi mila" else {
                    val w = org.json.JSONObject(get("https://api.open-meteo.com/v1/forecast?latitude=${g.getDouble("latitude")}&longitude=${g.getDouble("longitude")}&current=temperature_2m,relative_humidity_2m&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=1"))
                    val c = w.getJSONObject("current"); val d = w.getJSONObject("daily")
                    "${g.getString("name")}: ${c.getDouble("temperature_2m")} degree, nami ${c.getInt("relative_humidity_2m")} percent. Aaj ${d.getJSONArray("temperature_2m_min").getDouble(0)} se ${d.getJSONArray("temperature_2m_max").getDouble(0)}, barish ${d.getJSONArray("precipitation_probability_max").getInt(0)} percent"
                }
            } catch (e: Exception) { "Mausam nahi mil paya" }
            runOnUiThread { say(r); finishSoon(maxOf(3500L, r.length * 80L)) }
        }.start()
    }

    private fun lookup(n: String): Pair<String, String>? {
        if (n.isBlank() || !has(Manifest.permission.READ_CONTACTS)) return null
        val c = contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null) ?: return null
        var best: Pair<String, String>? = null; var score = 0
        c.use { while (it.moveToNext()) {
            val nm = it.getString(0) ?: continue; val num = it.getString(1) ?: continue; val l = nm.lowercase()
            val s = when { l == n -> 3; l.startsWith(n) -> 2; l.contains(n) || (l.length >= 3 && n.contains(l)) -> 1; else -> 0 }
            if (s > score) { score = s; best = nm to num } } }
        return best
    }
    private fun needPerm(): Boolean { say("Pehle app me Assistant permissions do"); startActivity(Intent(this, MainActivity::class.java)); finish(); return true }

    private fun callFlow(t: String) {
        val digits = Regex("\\+?\\d[\\d ]{5,14}").find(t)?.value?.replace(" ", "")
        val name = t.split(" ").filter { it !in STOP }.joinToString(" ").trim()
        if (digits == null && !has(Manifest.permission.READ_CONTACTS)) { needPerm(); return }
        val hit = if (digits != null) digits to digits else lookup(name)
        if (hit == null) { say("\"$name\" naam ka contact nahi mila"); finishSoon(); return }
        if (p.getBoolean("cc", false)) {
            AlertDialog.Builder(this).setMessage("${hit.first} ko call karu?").setPositiveButton("Haan") { _, _ -> doCall(hit) }
                .setNegativeButton("Nahi") { _, _ -> finish() }.setOnCancelListener { finish() }.show()
        } else doCall(hit)
    }
    private fun doCall(h: Pair<String, String>) {
        if (!has(Manifest.permission.CALL_PHONE)) { needPerm(); return }
        Toast.makeText(this, "${h.first} ko call kar raha hu", Toast.LENGTH_SHORT).show()
        startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(h.second)))); finish()
    }

    private fun smsFlow(t: String) {
        val m = Regex("(.+?)\\s+ko\\s+(?:sms|message|msg)\\s*(?:bhejo|bhej do|karo|kro|send)?\\s*(?:ki|ke|ki baat)?\\s*(.*)").find(t)
            ?: Regex("(?:sms|message|msg)\\s+(?:to\\s+)?(\\S+)\\s+(.*)").find(t)
        if (m == null) { say("Kisko aur kya message bhejna hai?"); finishSoon(); return }
        val name = m.groupValues[1].split(" ").filter { it !in STOP }.joinToString(" "); val body = m.groupValues[2].trim()
        if (!has(Manifest.permission.READ_CONTACTS) || !has(Manifest.permission.SEND_SMS)) { needPerm(); return }
        val hit = lookup(name); if (hit == null || body.isEmpty()) { say("Contact ya message samajh nahi aaya"); finishSoon(); return }
        AlertDialog.Builder(this).setTitle("${hit.first} ko SMS bhejo?").setMessage(body).setPositiveButton("Bhejo") { _, _ ->
            val sm = if (Build.VERSION.SDK_INT >= 31) getSystemService(SmsManager::class.java) else @Suppress("DEPRECATION") SmsManager.getDefault()
            sm.sendMultipartTextMessage(hit.second, null, sm.divideMessage(body), null, null); say("SMS bhej diya"); finishSoon()
        }.setNegativeButton("Nahi") { _, _ -> finish() }.setOnCancelListener { finish() }.show()
    }

    private fun alarm(t: String) {
        val m = Regex("(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm|baje)?").find(t) ?: run { say("Kitne baje ka alarm?"); finishSoon(); return }
        var h = m.groupValues[1].toInt(); val mi = m.groupValues[2].toIntOrNull() ?: 0
        if (m.groupValues[3] == "pm" && h < 12) h += 12; if (m.groupValues[3] == "am" && h == 12) h = 0
        startActivity(Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, h).putExtra(AlarmClock.EXTRA_MINUTES, mi)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Assistant").putExtra(AlarmClock.EXTRA_SKIP_UI, true)); say("Alarm $h:${"%02d".format(mi)}"); finishSoon()
    }
    private fun timer(t: String) {
        val m = Regex("(\\d+)\\s*(second|sec|minute|min|ghanta|hour)").find(t) ?: run { say("Kitne der ka timer?"); finishSoon(); return }
        val n = m.groupValues[1].toInt(); val s = when { m.groupValues[2].startsWith("s") -> n; m.groupValues[2].startsWith("m") -> n * 60; else -> n * 3600 }
        startActivity(Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, s).putExtra(AlarmClock.EXTRA_SKIP_UI, true)); say("Timer set"); finishSoon()
    }
    private fun torch(on: Boolean) {
        try { val cm = getSystemService(CameraManager::class.java); cm.setTorchMode(cm.cameraIdList[0], on); say(if (on) "Torch on" else "Torch off") } catch (e: Exception) { say("Torch nahi chali") }
        finishSoon()
    }
    private fun openApp(n: String) {
        val pm = packageManager
        val hit = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .firstOrNull { val l = it.loadLabel(pm).toString().lowercase(); l == n || l.contains(n) }
        if (hit == null || n.isEmpty()) { say("\"$n\" app nahi mila"); finishSoon(); return }
        startActivity(pm.getLaunchIntentForPackage(hit.activityInfo.packageName)); finish()
    }
}
