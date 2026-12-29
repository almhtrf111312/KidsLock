package com.kidslock.app

import java.net.URI

/** Reads one YouTube video id out of a link the parent pasted. Anything else is refused. */
object YoutubeLink {
    private val ID = Regex("^[A-Za-z0-9_-]{11}$")
    private val PATH_KINDS = setOf("embed", "shorts", "live", "v")

    fun videoId(raw: String): String? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        if (ID.matches(text)) return text
        val uri = try {
            URI(if (text.contains("://")) text else "https://$text")
        } catch (_: Exception) {
            return null
        }
        val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return null
        val parts = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
        if (host == "youtu.be") return parts.firstOrNull()?.takeIf { ID.matches(it) }
        if (host != "youtube.com" && host != "youtube-nocookie.com" && host != "music.youtube.com") return null
        query(uri.rawQuery, "v")?.let { if (ID.matches(it)) return it }
        if (parts.size >= 2 && parts[0] in PATH_KINDS && ID.matches(parts[1])) return parts[1]
        return null
    }

    private fun query(raw: String?, key: String): String? {
        if (raw.isNullOrEmpty()) return null
        for (pair in raw.split('&')) {
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            if (pair.substring(0, eq) == key) return pair.substring(eq + 1)
        }
        return null
    }
}
