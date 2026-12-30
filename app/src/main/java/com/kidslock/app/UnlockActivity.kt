package com.kidslock.app

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.view.WindowManager
import android.widget.EditText
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat

/**
 * Parent check. MODE_EXIT (opened by the volume combo): success ends the lock and opens the
 * phone's normal home screen. MODE_VERIFY: success returns RESULT_OK (used to open the parent panel).
 * The password is entered on a number panel, not in a text window.
 */
class UnlockActivity : AppCompatActivity() {

    companion object {
        @Volatile var visible = false
        const val EXTRA_MODE = "mode"
        const val MODE_EXIT = 0
        const val MODE_VERIFY = 1
    }

    private var mode = MODE_VERIFY
    private var pad: PinPad? = null
    private var legacy: EditText? = null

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

        if (!Prefs.passwordIsPin(this)) {
            showLegacy()
            return
        }
        showPad()
        if (mode == MODE_EXIT && bioUsable()) window.decorView.post { showBio() }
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

    private fun showPad() {
        val extra = if (bioUsable()) button("البصمة") { showBio() }.quiet() else null
        val panel = PinPad(
            context = this,
            title = "كلمة سر ولي الأمر",
            subtitle = "اكتب الأرقام من اللوحة تحت",
            confirmLabel = "فتح",
            showBack = true,
            onBack = { finish() },
            onConfirm = { chars -> tryPassword(chars) },
            extra = extra,
        )
        pad = panel
        setContentView(panel.root)
    }

    /** Older passwords may contain letters. New passwords are digits on the panel. */
    private fun showLegacy() {
        val root = vbox().apply {
            setPadding(dp(20), dp(28), dp(20), dp(24))
            setBackgroundColor(kl(R.color.kl_bg))
        }
        val card = section()
        card.addView(text("كلمة سر ولي الأمر", 20f, true))
        card.addView(muted("هيدي كلمة السر القديمة. بعد ما تفتح، بدّلها لأرقام من اللوحة."))
        val field = field("كلمة السر").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSingleLine = true
        }
        legacy = field
        card.addView(field, wide())
        val msg = muted("")
        card.addView(msg)
        card.addView(button("فتح") {
            val left = Prefs.lockoutLeft(this)
            if (left > 0) {
                msg.text = "محاولات غلط كتير. استنى ${(left / 1000) + 1} ثانية."
                return@button
            }
            val chars = CharArray(field.text.length).also { field.text.getChars(0, field.text.length, it, 0) }
            val ok = chars.isNotEmpty() && Prefs.checkPassword(this, chars)
            chars.fill('\u0000')
            field.text.clear()
            if (ok) success() else {
                Prefs.registerFail(this)
                msg.text = "كلمة السر غلط"
            }
        }.primary(), wide())
        if (bioUsable()) card.addView(button("البصمة") { showBio() }.quiet(), wide())
        card.addView(button("رجوع") { finish() }.quiet(), wide())
        root.addView(card, sectionGap())
        setContentView(root)
        if (mode == MODE_EXIT && bioUsable()) root.post { showBio() }
    }

    private fun bioUsable(): Boolean =
        Prefs.biometric(this) &&
            BiometricManager.from(this).canAuthenticate(BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    private fun tryPassword(chars: CharArray) {
        val left = Prefs.lockoutLeft(this)
        if (left > 0) {
            pad?.message?.text = "محاولات غلط كتير. استنى ${(left / 1000) + 1} ثانية."
            pad?.clear()
            return
        }
        val ok = chars.isNotEmpty() && Prefs.checkPassword(this, chars)
        pad?.clear()
        if (ok) {
            success()
        } else {
            Prefs.registerFail(this)
            pad?.message?.text = "كلمة السر غلط"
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
