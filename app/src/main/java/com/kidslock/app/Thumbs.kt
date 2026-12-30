package com.kidslock.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** YouTube thumbnails for the saved links: loaded off the UI thread, kept in a small memory cache. */
object Thumbs {
    private val cache = LruCache<String, Bitmap>(24)
    private val io = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())

    fun url(videoId: String) = "https://i.ytimg.com/vi/$videoId/mqdefault.jpg"

    /** Puts the thumbnail into the view, or leaves the placeholder when it cannot be loaded. */
    fun into(view: ImageView, videoId: String) {
        view.tag = videoId
        val hit = cache.get(videoId)
        if (hit != null) {
            view.setImageBitmap(hit)
            return
        }
        view.setImageDrawable(null)
        io.execute {
            val bmp = cache.get(videoId) ?: download(url(videoId))?.also { cache.put(videoId, it) }
            if (bmp == null) return@execute
            main.post {
                if (view.tag == videoId) view.setImageBitmap(bmp)
            }
        }
    }

    private fun download(address: String): Bitmap? = try {
        val conn = URL(address).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 5_000
            conn.readTimeout = 5_000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "Mozilla/5.0")
            conn.inputStream.use { BitmapFactory.decodeStream(it) }
        } finally {
            conn.disconnect()
        }
    } catch (_: Exception) {
        null
    }
}
