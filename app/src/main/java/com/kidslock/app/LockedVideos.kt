package com.kidslock.app

/** One YouTube video the parent saved: the 11-character id and the name shown next to it. */
data class LockedVideo(val id: String, val name: String)

/** Saves and reads the named video list. The old comma-separated ids are still read. */
object LockedVideos {
    private val VIDEO_ID = Regex("^[A-Za-z0-9_-]{11}$")

    fun cleanName(raw: String, fallback: String): String {
        val name = raw.replace('\n', ' ').replace('\t', ' ').trim().take(40)
        return name.ifEmpty { fallback }
    }

    fun encode(items: List<LockedVideo>): String =
        items.joinToString("\n") { "${it.id}\t${cleanName(it.name, it.id)}" }

    fun decode(saved: String?, legacySingle: String?): List<LockedVideo> {
        val fromList = parse(saved)
        if (fromList.isNotEmpty()) return fromList
        val old = legacySingle?.trim()?.takeIf { VIDEO_ID.matches(it) } ?: return emptyList()
        return listOf(LockedVideo(old, "فيديو 1"))
    }

    private fun parse(saved: String?): List<LockedVideo> {
        if (saved.isNullOrBlank()) return emptyList()
        val lines = if (saved.contains('\t') || saved.contains('\n')) {
            saved.split('\n')
        } else {
            saved.split(',')
        }
        val out = ArrayList<LockedVideo>()
        val seen = HashSet<String>()
        for (line in lines) {
            val parts = line.split('\t', limit = 2)
            val id = parts[0].trim()
            if (!VIDEO_ID.matches(id) || !seen.add(id)) continue
            val fallback = "فيديو ${out.size + 1}"
            val name = if (parts.size > 1) cleanName(parts[1], fallback) else fallback
            out.add(LockedVideo(id, name))
        }
        return out
    }
}
