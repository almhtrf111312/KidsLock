package com.kidslock.app

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat

/**
 * Parent check. MODE_EXIT (opened by the volume combo): success ends the lock and opens the
 * phone's normal home screen. MODE_VERIFY: success returns RESULT_OK (used to open the parent panel).
 */
class UnlockActivity : AppCompatActivity() {

    companion object {
        @Volatile var visible = false
        const val EXTRA_MODE = "mode"
        const val MODE_EXIT = 0
        const val MODE_VERIFY = 1
    }

    private var mode = MODE_VERIFY
    private lateinit var pw: EditText
    private lateinit var msg: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        mode = intent.getIntExtra(EXTRA_MODE, MODE_VERIFY)
        if (!Prefs.hasPassword(this)) {
            // No password means the lock stays on. The parent sets one from the parent panel.
            if (mode == MODE_EXIT) {
                finish()
                return
            }
            success()
            return
        }

        val root = vbox().apply {
            setPadding(dp(20), dp(28), dp(20), dp(24))
            setBackgroundColor(kl(R.color.kl_bg))
        }
        val card = section()
        card.addView(text("كلمة سر ولي الأمر", 20f, true))
        pw = field("كلمة السر").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSingleLine = true
        }
        card.addView(pw, wide())
        msg = muted("")
        card.addView(msg)
        card.addView(button("فتح") { tryPassword() }.primary(), wide())
        if (bioUsable()) card.addView(button("البصمة") { showBio() }.quiet(), wide())
        // Leaving this screen without the password keeps the lock on.
        card.addView(button("رجوع") { finish() }.quiet(), wide())
        root.addView(card, sectionGap())
        setContentView(root)

        if (mode == MODE_EXIT && bioUsable()) root.post { showBio() }
    }

    override fun onStart() {
        super.onStart()
        visible = true
    }

    override fun onStop() {
        visible = false
        super.onStop()
        // Back or leaving the password screen keeps the lock, and returns to it.
        if (Prefs.isLocked(this)) Kiosk.holdLock(this)
    }

    private fun bioUsable(): Boolean =
        Prefs.biometric(this) &&
            BiometricManager.from(this).canAuthenticate(BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    private fun tryPassword() {
        val left = Prefs.lockoutLeft(this)
        if (left > 0) {
            msg.text = "محاولات غلط كتير. استنى ${(left / 1000) + 1} ثانية."
            return
        }
        val chars = CharArray(pw.text.length).also { pw.text.getChars(0, pw.text.length, it, 0) }
        val ok = chars.isNotEmpty() && Prefs.checkPassword(this, chars)
        chars.fill('\u0000')
        pw.text.clear()
        if (ok) {
            success()
        } else {
            Prefs.registerFail(this)
            msg.text = "كلمة السر غلط"
        }
    }

    private fun showBio() {
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    success()
                }
            })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("KidsLock")
            .setSubtitle("تأكيد ولي الأمر")
            .setNegativeButtonText("كلمة السر")
            .setAllowedAuthenticators(BIOMETRIC_WEAK)
            .build()
        try {
            prompt.authenticate(info)
        } catch (_: Exception) {
        }
    }

    private fun success() {
        Prefs.resetFails(this)
        if (mode == MODE_EXIT) {
            Kiosk.stopLock(this)
            if (!Kiosk.openNormalHome(this)) {
                startActivity(android.content.Intent(this, MainActivity::class.java)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        } else {
            setResult(Activity.RESULT_OK)
        }
        finish()
    }
}
