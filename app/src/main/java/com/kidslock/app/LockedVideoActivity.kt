package com.kidslock.app

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Full-screen player for one YouTube video the parent saved.
 * The child can only play, pause, and move 10 seconds back or forward.
 * Touches on the video itself are swallowed, so YouTube's own buttons cannot open another video.
 */
class LockedVideoActivity : AppCompatActivity() {

    private var web: WebView? = null
    private var shownId: String? = null
    private var parentBtn: View? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val videoId = chosenVideo()
        if (!Prefs.isLocked(this) || videoId == null) {
            finish()
            return
        }

        val root = FrameLayout(this)
        val player = WebView(this).apply {
            setBackgroundColor(0xFF000000.toInt())
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.setSupportMultipleWindows(false)
            settings.javaScriptCanOpenWindowsAutomatically = false
            // Sites often refuse the stock WebView mark. The player still stays inside this screen.
            settings.userAgentString = settings.userAgentString.replace("; wv", "")
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    // The video plays inside an iframe, and that frame must be allowed to load.
                    // A move of the page itself is refused, so a tap cannot open YouTube or another video.
                    return request.isForMainFrame
                }
            }
            // YouTube error 152-4 happens when the page claims to be youtube.com.
            // The page must identify itself as this app, and the iframe still loads from YouTube.
            loadDataWithBaseURL(
                EMBED_ORIGIN,
                playerHtml(videoId),
                "text/html",
                "utf-8",
                null
            )
        }
        shownId = videoId
        web = player
        root.addView(player, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        // Swallow every touch on the video. The only controls are the buttons below.
        root.addView(View(this).apply {
            setOnTouchListener { _, _ -> true }
        }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        // Top strip: the name the parent gave this video, and the little lock dots.
        val videoName = Prefs.lockedVideos(this).firstOrNull { it.id == videoId }?.name ?: "KidsLock"
        val top = hbox().apply {
            setBackgroundColor(0x99000000.toInt())
            setPadding(dp(14), dp(10), dp(10), dp(10))
            addView(
                text(videoName, 15f, true).apply { setTextColor(0xFFFFFFFF.toInt()) },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
            addView(lockDots(0x99FFFFFF.toInt()))
        }
        root.addView(
            top,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP)
        )

        val bar = hbox().apply {
            setPadding(dp(8), dp(6), dp(8), dp(10))
            gravity = Gravity.CENTER
        }
        bar.addView(barButton("رجوع ١٠ ث") { seekBy(-10) }, weight())
        bar.addView(barButton("تشغيل / إيقاف") { runJs("toggle()") }, weight())
        bar.addView(barButton("تقديم ١٠ ث") { seekBy(10) }, weight())
        bar.addView(barButton("القائمة") { leaveToList() }, weight())
        val exitHint = text("للخروج: اكبس الصوت فوق وتحت 5 ثواني، بعدين كلمة السر", 13f).apply {
            setTextColor(0xFFDCEBFF.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(8), dp(8), 0)
        }
        val bottom = vbox().apply {
            setBackgroundColor(0xE60A1220.toInt())
            addView(exitHint, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        root.addView(
            bottom,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
        )
        // If the phone switched the volume-key service off, the parent still needs a way to the password.
        parentBtn = button("ولي الأمر: فك القفل") {
            startActivity(
                Intent(this, UnlockActivity::class.java)
                    .putExtra(UnlockActivity.EXTRA_MODE, UnlockActivity.MODE_EXIT)
            )
        }.quiet().apply { visibility = View.GONE }
        root.addView(
            parentBtn,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START).apply {
                topMargin = dp(60)
                marginStart = dp(8)
            }
        )
        setContentView(root)
        hideBars()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Back leaves the video and returns to the allowed list. It does not leave the lock.
                leaveToList()
            }
        })
    }

    override fun onStart() {
        super.onStart()
        Kiosk.kidsVisible = true
    }

    override fun onStop() {
        Kiosk.kidsVisible = false
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        if (Kiosk.checkExpiry(this)) {
            Kiosk.openNormalHome(this)
            finish()
            return
        }
        val videoId = chosenVideo()
        if (!Prefs.isLocked(this) || videoId == null) {
            finish()
            return
        }
        if (videoId != shownId) {
            recreate()
            return
        }
        hideBars()
        parentBtn?.visibility =
            if (!Kiosk.accessibilityEnabled(this) || !LockAccessibilityService.connected) View.VISIBLE else View.GONE
        web?.onResume()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        Kiosk.holdLock(this)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!LockAccessibilityService.connected && ExitHold.onKey(this, event)) return true
        return super.dispatchKeyEvent(event)
    }

    override fun onPause() {
        web?.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        web?.apply {
            loadUrl("about:blank")
            destroy()
        }
        web = null
        super.onDestroy()
    }

    private fun chosenVideo(): String? {
        val mode = Prefs.lockMode(this)
        if (mode == Prefs.MODE_APP || mode == Prefs.MODE_ALLOWED) return null
        val allowed = Prefs.lockedVideoIds(this)
        val asked = intent.getStringExtra(EXTRA_ID)
        return asked?.takeIf { it in allowed } ?: allowed.firstOrNull()
    }

    private fun leaveToList() {
        startActivity(Intent(this, LauncherActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        finish()
    }

    private fun seekBy(seconds: Int) = runJs("seekBy($seconds)")

    private fun runJs(js: String) {
        web?.evaluateJavascript(js, null)
    }

    private fun hideBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun weight() = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
        marginStart = dp(3)
        marginEnd = dp(3)
    }

    companion object {
        const val EXTRA_ID = "video_id"
        /** Third-party origin YouTube accepts for an embedded player. Not youtube.com. */
        const val EMBED_ORIGIN = "https://com.kidslock.app"
    }

    /** videoId is already checked as 11 safe characters, so it can go into the page. */
    private fun playerHtml(videoId: String): String = """
        <!DOCTYPE html>
        <html>
        <head>
        <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1">
        <meta name="referrer" content="strict-origin-when-cross-origin">
        <style>
          html, body, #player { margin:0; padding:0; width:100%; height:100%; background:#000; overflow:hidden; }
        </style>
        </head>
        <body>
        <div id="player"></div>
        <script src="https://www.youtube.com/iframe_api"></script>
        <script>
          var player;
          function onYouTubeIframeAPIReady() {
            player = new YT.Player('player', {
              width: '100%',
              height: '100%',
              videoId: '$videoId',
              playerVars: {
                controls: 0,
                rel: 0,
                modestbranding: 1,
                playsinline: 1,
                fs: 0,
                disablekb: 1,
                iv_load_policy: 3,
                cc_load_policy: 0,
                origin: '$EMBED_ORIGIN'
              },
              events: {
                onReady: function (e) { e.target.playVideo(); },
                onStateChange: function (e) {
                  if (e.data === 0) e.target.pauseVideo();
                },
                onError: function () {
                  document.body.innerHTML = '<div style="color:#fff;padding:28px;font-size:18px;text-align:center">هالفيديو ما اشتغل جوّا القفل. ولي الأمر يقدر يحط رابط تاني.</div>';
                }
              }
            });
          }
          function seekBy(sec) {
            if (!player || !player.getCurrentTime) return;
            var t = player.getCurrentTime() + sec;
            var d = player.getDuration() || 0;
            if (t < 0) t = 0;
            if (d > 0 && t > d) t = d;
            player.seekTo(t, true);
          }
          function toggle() {
            if (!player || !player.getPlayerState) return;
            if (player.getPlayerState() === 1) player.pauseVideo();
            else player.playVideo();
          }
        </script>
        </body>
        </html>
    """.trimIndent()
}
