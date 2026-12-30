package com.kidslock.app

/** Lock duration helpers. A duration of 0 means "until the parent stops the lock". */
object LockTimer {
    fun until(now: Long, minutes: Int): Long =
        if (minutes <= 0) 0L else now + minutes * 60_000L

    fun remainingMs(until: Long, now: Long): Long =
        if (until <= 0L) 0L else (until - now).coerceAtLeast(0L)

    /** Short Arabic line for the time left, e.g. "باقي 25 دقيقة". */
    fun leftText(until: Long, now: Long): String {
        val ms = remainingMs(until, now)
        if (ms <= 0L) return "الوقت خلص"
        val totalMin = ((ms + 59_999L) / 60_000L).toInt()
        val h = totalMin / 60
        val m = totalMin % 60
        if (h == 0) return if (m == 1) "باقي دقيقة" else "باقي $m دقيقة"
        val hours = when (h) {
            1 -> "ساعة"
            2 -> "ساعتين"
            else -> "$h ساعات"
        }
        return if (m == 0) "باقي $hours" else "باقي $hours و$m دقيقة"
    }
}
