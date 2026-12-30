package com.kidslock.app

import org.junit.Assert.assertEquals
import org.junit.Test

class LockedVideosTest {
    @Test
    fun keepsTheNameAndStillReadsTheOldIdList() {
        val named = listOf(LockedVideo("dQw4w9WgXcQ", "أغنية"), LockedVideo("abcdefghijk", "درس"))
        assertEquals(named, LockedVideos.decode(LockedVideos.encode(named), null))
        assertEquals(
            listOf(LockedVideo("dQw4w9WgXcQ", "فيديو 1"), LockedVideo("abcdefghijk", "فيديو 2")),
            LockedVideos.decode("dQw4w9WgXcQ,abcdefghijk", null)
        )
        assertEquals(
            listOf(LockedVideo("dQw4w9WgXcQ", "فيديو 1")),
            LockedVideos.decode(null, "dQw4w9WgXcQ")
        )
        assertEquals("درس", LockedVideos.cleanName("  درس  ", "فيديو 1"))
        assertEquals("فيديو 1", LockedVideos.cleanName("   ", "فيديو 1"))
    }
}
