package com.kidslock.app

import org.junit.Assert.assertEquals
import org.junit.Test

class LockTimerTest {
    private val minute = 60_000L

    @Test
    fun zeroMeansNoTimer() {
        assertEquals(0L, LockTimer.until(1_000L, 0))
        assertEquals(0L, LockTimer.until(1_000L, -5))
        assertEquals(1_000L + 30 * minute, LockTimer.until(1_000L, 30))
    }

    @Test
    fun countsDownAndNeverGoesBelowZero() {
        val now = 1_000_000L
        assertEquals(30 * minute, LockTimer.remainingMs(now + 30 * minute, now))
        assertEquals(0L, LockTimer.remainingMs(now + 30 * minute, now + 31 * minute))
        assertEquals(0L, LockTimer.remainingMs(0L, now))
    }

    @Test
    fun writesTheTimeLeftInArabic() {
        val now = 5_000_000L
        assertEquals("باقي دقيقة", LockTimer.leftText(now + minute, now))
        assertEquals("باقي 25 دقيقة", LockTimer.leftText(now + 25 * minute, now))
        assertEquals("باقي ساعة", LockTimer.leftText(now + 60 * minute, now))
        assertEquals("باقي ساعتين", LockTimer.leftText(now + 120 * minute, now))
        assertEquals("باقي 3 ساعات", LockTimer.leftText(now + 180 * minute, now))
        assertEquals("باقي ساعة و30 دقيقة", LockTimer.leftText(now + 90 * minute, now))
        assertEquals("الوقت خلص", LockTimer.leftText(now, now))
    }
}
