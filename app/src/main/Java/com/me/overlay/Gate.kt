package com.me.overlay
import android.content.Context
import android.provider.Settings
import java.security.*
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

// Admin ki approval: har device ka ID hota hai; admin us ID ke liye signed code deta hai.
object Gate {
    private const val PUB = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEpav+w1ZOapchWW5wQ52JmmGadrNT9We2Uvi3CVnKI1JZm0IpgBlmI3s5mORgQ+g2nh0NUjd4/630fcrPtnYBkw=="
    fun deviceId(c: Context): String {
        val a = Settings.Secure.getString(c.contentResolver, Settings.Secure.ANDROID_ID) ?: "0"
        return MessageDigest.getInstance("SHA-256").digest((a + c.packageName).toByteArray()).take(5).joinToString("") { "%02X".format(it) }
    }
    private fun der(rs: ByteArray): ByteArray {
        fun i(b: ByteArray): ByteArray { var x = b.dropWhile { it == 0.toByte() }.toByteArray(); if (x.isEmpty()) x = byteArrayOf(0); if (x[0] < 0) x = byteArrayOf(0) + x; return byteArrayOf(2, x.size.toByte()) + x }
        val r = i(rs.copyOfRange(0, 32)); val s = i(rs.copyOfRange(32, 64))
        return byteArrayOf(0x30, (r.size + s.size).toByte()) + r + s
    }
    /** 1 = sahi, 0 = galat, -1 = expire */
    fun check(c: Context, code: String): Int = try {
        val parts = code.trim().split("."); val exp = parts[0].toLong()
        if (exp > 0 && exp < System.currentTimeMillis() / 86400000L) -1 else {
            val v = Signature.getInstance("SHA256withECDSA")
            v.initVerify(KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(PUB))))
            v.update("${deviceId(c)}|$exp".toByteArray())
            if (v.verify(der(Base64.getUrlDecoder().decode(parts[1])))) 1 else 0 }
    } catch (e: Exception) { 0 }
    fun valid(c: Context) = check(c, c.getSharedPreferences("p", 0).getString("act", "") ?: "") == 1
    fun ok(c: Context) = valid(c) && !c.getSharedPreferences("p", 0).getBoolean("blk", false)
}
