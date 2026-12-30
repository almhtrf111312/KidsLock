package com.kidslock.app

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** All persistent state. Locked state is written with commit() so it survives a sudden reboot. */
object Prefs {
    private const val NAME = "kidslock"
    private const val K_LOCKED = "locked"
    private const val K_ALLOWED = "allowed"
    private const val K_VIDEO = "locked_video"
    private const val K_VIDEOS = "locked_videos"
    private const val K_SALT = "pw_salt"
    private const val K_HASH = "pw_hash"
    private const val K_BIO = "biometric"
    private const val K_FALLBACK = "fallback_home"
    private const val K_FAILS = "fails"
    private const val K_LOCKOUT = "lockout_until"
    private const val ITERATIONS = 60_000

    private fun sp(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun isLocked(c: Context) = sp(c).getBoolean(K_LOCKED, false)
    fun setLocked(c: Context, v: Boolean) {
        sp(c).edit().putBoolean(K_LOCKED, v).commit()
    }

    private val VIDEO_ID = Regex("^[A-Za-z0-9_-]{11}$")

    /** YouTube videos the child may watch. The old single-video key is still read once. */
    fun lockedVideos(c: Context): List<String> {
        val saved = sp(c).getString(K_VIDEOS, null)
        val list = saved?.split(',')?.map { it.trim() }?.filter { VIDEO_ID.matches(it) }?.distinct().orEmpty()
        if (list.isNotEmpty()) return list
        val old = sp(c).getString(K_VIDEO, null)?.takeIf { VIDEO_ID.matches(it) }
        return listOfNotNull(old)
    }

    fun addLockedVideo(c: Context, id: String) {
        if (!VIDEO_ID.matches(id)) return
        val next = (lockedVideos(c) + id).distinct()
        sp(c).edit().putString(K_VIDEOS, next.joinToString(",")).remove(K_VIDEO).commit()
    }

    fun removeLockedVideo(c: Context, id: String) {
        val next = lockedVideos(c).filter { it != id }
        val e = sp(c).edit().remove(K_VIDEO)
        if (next.isEmpty()) e.remove(K_VIDEOS) else e.putString(K_VIDEOS, next.joinToString(","))
        e.commit()
    }

    fun allowed(c: Context): Set<String> = sp(c).getStringSet(K_ALLOWED, emptySet())?.toSet() ?: emptySet()
    fun setAllowed(c: Context, v: Set<String>) {
        sp(c).edit().putStringSet(K_ALLOWED, HashSet(v)).commit()
    }

    fun biometric(c: Context) = sp(c).getBoolean(K_BIO, false)
    fun setBiometric(c: Context, v: Boolean) {
        sp(c).edit().putBoolean(K_BIO, v).apply()
    }

    fun fallbackHome(c: Context): String? = sp(c).getString(K_FALLBACK, null)
    fun setFallbackHome(c: Context, v: String) {
        sp(c).edit().putString(K_FALLBACK, v).apply()
    }

    fun hasPassword(c: Context) = sp(c).contains(K_HASH)

    fun setPassword(c: Context, pw: CharArray) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = derive(pw, salt)
        sp(c).edit()
            .putString(K_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(K_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            .commit()
    }

    fun checkPassword(c: Context, pw: CharArray): Boolean {
        val s = sp(c)
        val salt = Base64.decode(s.getString(K_SALT, null) ?: return false, Base64.NO_WRAP)
        val stored = Base64.decode(s.getString(K_HASH, null) ?: return false, Base64.NO_WRAP)
        return MessageDigest.isEqual(stored, derive(pw, salt))
    }

    private fun derive(pw: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pw, salt, ITERATIONS, 256)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /** Milliseconds left before another password try is accepted (0 = allowed now). */
    fun lockoutLeft(c: Context): Long =
        (sp(c).getLong(K_LOCKOUT, 0L) - System.currentTimeMillis()).coerceAtLeast(0L)

    /** Every 5 wrong passwords in a row adds a wait: 30 s, 60 s, ... up to 10 minutes. */
    fun registerFail(c: Context) {
        val s = sp(c)
        val fails = s.getInt(K_FAILS, 0) + 1
        val e = s.edit().putInt(K_FAILS, fails)
        if (fails % 5 == 0) {
            val wait = (30_000L * (fails / 5)).coerceAtMost(600_000L)
            e.putLong(K_LOCKOUT, System.currentTimeMillis() + wait)
        }
        e.commit()
    }

    fun resetFails(c: Context) {
        sp(c).edit().putInt(K_FAILS, 0).putLong(K_LOCKOUT, 0L).apply()
    }
}
