package com.kidslock.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YoutubeLinkTest {
    @Test
    fun readsTheVideoIdAndRejectsAnythingElse() {
        assertEquals("dQw4w9WgXcQ", YoutubeLink.videoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", YoutubeLink.videoId("https://youtu.be/dQw4w9WgXcQ?t=12"))
        assertEquals("dQw4w9WgXcQ", YoutubeLink.videoId("https://m.youtube.com/shorts/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", YoutubeLink.videoId("https://www.youtube.com/embed/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", YoutubeLink.videoId("dQw4w9WgXcQ"))
        assertNull(YoutubeLink.videoId("https://www.youtube.com/results?search_query=cats"))
        assertNull(YoutubeLink.videoId("https://example.com/watch?v=dQw4w9WgXcQ"))
        assertNull(YoutubeLink.videoId("https://www.youtube.com/watch?v=short"))
        assertNull(YoutubeLink.videoId(""))
    }
}
