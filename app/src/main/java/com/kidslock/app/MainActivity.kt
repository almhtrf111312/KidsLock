package com.kidslock.app

import android.app.Activity
import android.app.AlertDialog
import android.app.admin.DevicePolicyManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat

/** Parent panel: password, allowed apps, phone permissions, Start. Always behind the parent password. */
class MainActivity : AppCompatActivity() {

    companion object {
        /** True while the parent has passed the check in this panel. */
        @Volatile var parentOk = false
        private var leftAt = 0L
    }

    private lateinit var box: LinearLayout
    private var pendingStart = false
    private var waitingHomeSettings = false

    private val verify = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            parentOk = true
            render()
        } else {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingStart = savedInstanceState?.getBoolean("pendingStart") ?: false
        waitingHomeSettings = savedInstanceState?.getBoolean("waitingHome") ?: false
        // Lock is off: KidsLock must not stay the home screen.
        if (!Prefs.isLocked(this) && !pendingStart) Kiosk.setHomeEnabled(this, false)
        Kiosk.rememberCurrentHome(this)
        box = vbox().apply { setPadding(dp(16), dp(12), dp(16), dp(24)) }
        setContentView(ScrollView(this).apply { addView(box) })
        parentOk = false
        if (!Prefs.hasPassword(this)) askNewPassword(first = true) else askParent()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("pendingStart", pendingStart)
        outState.putBoolean("waitingHome", waitingHomeSettings)
    }

    override fun onStop() {
        super.onStop()
        leftAt = SystemClock.elapsedRealtime()
    }

    override fun onRestart() {
        super.onRestart()
        // Coming back after more than 2 minutes away: ask again.
        if (parentOk && SystemClock.elapsedRealtime() - leftAt > 120_000L) {
            parentOk = false
            askParent()
        }
    }

    override fun onResume() {
        super.onResume()
        Kiosk.rememberCurrentHome(this)
        if (pendingStart && waitingHomeSettings) {
            // We are on our way to the phone's home-screen settings; check when the parent comes back.
            waitingHomeSettings = false
        } else if (pendingStart) {
            pendingStart = false
            if (Kiosk.isDefaultHome(this)) {
                doStart()
                return
            }
            Kiosk.setHomeEnabled(this, false)
            Toast.makeText(this, "ما انختار KidsLock كشاشة رئيسية، القفل ما اشتغل", Toast.LENGTH_LONG).show()
        }
        if (parentOk) render()
    }

    override fun onDestroy() {
        if (isFinishing) parentOk = false
        super.onDestroy()
    }

    private fun askParent() {
        box.removeAllViews()
        verify.launch(
            Intent(this, UnlockActivity::class.java).putExtra(UnlockActivity.EXTRA_MODE, UnlockActivity.MODE_VERIFY)
        )
    }

    // ---------- password ----------

    private fun askNewPassword(first: Boolean) {
        val wrap = vbox().apply { setPadding(dp(20), dp(8), dp(20), 0) }
        val a = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = "كلمة السر (4 خانات أو أكتر)"
        }
        val b = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = "أعد كتابة كلمة السر"
        }
        wrap.addView(a)
        wrap.addView(b)
        val d = AlertDialog.Builder(this)
            .setTitle(if (first) "حط كلمة سر ولي الأمر" else "كلمة سر جديدة")
            .setView(wrap)
            .setCancelable(false)
            .setPositiveButton("حفظ", null)
            .setNegativeButton("إلغاء") { _, _ -> if (first) finish() }
            .create()
        d.setOnShowListener {
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val p1 = a.text.toString()
                val p2 = b.text.toString()
                when {
                    p1.length < 4 -> Toast.makeText(this, "كلمة السر قصيرة", Toast.LENGTH_SHORT).show()
                    p1 != p2 -> Toast.makeText(this, "الكلمتين مو متطابقين", Toast.LENGTH_SHORT).show()
                    else -> {
                        Prefs.setPassword(this, p1.toCharArray())
                        Toast.makeText(this, "انحفظت. لا تنساها.", Toast.LENGTH_LONG).show()
                        d.dismiss()
                        parentOk = true
                        render()
                    }
                }
            }
        }
        d.show()
    }

    // ---------- panel ----------

    private fun render() {
        if (!parentOk) return
        box.removeAllViews()
        val locked = Prefs.isLocked(this)
        box.addView(text(if (locked) "الحالة: القفل شغّال" else "الحالة: القفل مطفي", 18f, true))

        box.addView(text("1) التطبيقات", 17f, true))
        box.addView(button("اختيار التطبيقات المسموحة (${Prefs.allowed(this).size})") {
            startActivity(Intent(this, AppsActivity::class.java))
        })

        box.addView(text("قفل على فيديو يوتيوب", 17f, true))
        val savedVideo = Prefs.lockedVideo(this)
        box.addView(text(
            if (savedVideo == null) "ما في فيديو مقفول. إذا حطيت رابط، القفل بيفتح هالفيديو لحاله، والطفل ما بيقدر يقلّب لفيديو تاني."
            else "الفيديو المقفول: $savedVideo",
            13f
        ))
        val link = EditText(this).apply {
            hint = "رابط فيديو يوتيوب"
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            if (savedVideo != null) setText("https://www.youtube.com/watch?v=$savedVideo")
        }
        box.addView(link)
        box.addView(button("حفظ الفيديو") {
            val id = YoutubeLink.videoId(link.text.toString())
            if (id == null) {
                Toast.makeText(this, "هاد مو رابط فيديو يوتيوب", Toast.LENGTH_LONG).show()
            } else {
                Prefs.setLockedVideo(this, id)
                Toast.makeText(this, "انحفظ. وقت تشغيل القفل بينفتح هالفيديو بس.", Toast.LENGTH_LONG).show()
                render()
            }
        })
        if (savedVideo != null) {
            box.addView(button("شيل قفل الفيديو") {
                Prefs.setLockedVideo(this, null)
                render()
            })
        }

        box.addView(text("2) كلمة السر والبصمة", 17f, true))
        box.addView(button("تغيير كلمة السر") { askNewPassword(first = false) })
        val bioState = BiometricManager.from(this).canAuthenticate(BIOMETRIC_WEAK)
        val bio = CheckBox(this).apply {
            text = "فك القفل بالبصمة كمان"
            isChecked = Prefs.biometric(this@MainActivity) && bioState == BiometricManager.BIOMETRIC_SUCCESS
            isEnabled = bioState == BiometricManager.BIOMETRIC_SUCCESS
        }
        bio.setOnCheckedChangeListener { cb, on ->
            if (!on) {
                Prefs.setBiometric(this, false)
            } else {
                cb.isChecked = false
                confirmBio { Prefs.setBiometric(this, true); render() }
            }
        }
        box.addView(bio)
        if (bioState != BiometricManager.BIOMETRIC_SUCCESS) {
            box.addView(text("ما في بصمة مسجلة على الجهاز، سجّلها من إعدادات الهاتف أول.", 13f))
        }
        box.addView(text("انتبه: أي بصمة مسجلة على الهاتف بتفتح القفل. لا تسجّل بصمة الطفل على الجهاز.", 13f))

        box.addView(text("3) أذونات الهاتف", 17f, true))
        permRow("خدمة KidsLock بإمكانية الوصول (ضروري)", Kiosk.accessibilityEnabled(this)) {
            open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        if (Build.VERSION.SDK_INT >= 33 && !Kiosk.accessibilityEnabled(this)) {
            box.addView(text("إذا الهاتف قال \"إعداد مقيّد\": افتح معلومات التطبيق، اكبس النقاط التلاتة فوق، واختار \"السماح بالإعدادات المقيّدة\"، وبعدين ارجع شغّل الخدمة.", 13f))
            box.addView(button("فتح معلومات التطبيق") { openAppDetails() })
        }
        permRow("الظهور فوق التطبيقات (حماية إضافية)", Settings.canDrawOverlays(this)) {
            open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        permRow("الوصول لبيانات الاستخدام (حماية إضافية)", Kiosk.hasUsageAccess(this)) {
            open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        permRow("بلا قيود على البطارية", Kiosk.ignoresBattery(this)) {
            open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")),
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
        permRow("منع حذف التطبيق (مدير الجهاز)", Kiosk.adminActive(this)) {
            open(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, Kiosk.adminComponent(this))
                .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, getString(R.string.admin_desc)))
        }
        box.addView(text("لا تربط أي خدمة باختصار أزرار الصوت بإعدادات إمكانية الوصول، لأن كبس الصوتين مع بعض بيشغّل الاختصار.", 13f))

        if (Kiosk.isXiaomi()) {
            box.addView(text("4) شاومي / ريدمي / بوكو", 17f, true))
            box.addView(text("هاد ما بقدر أتأكد منه من جوّا التطبيق، لازم تفعّلهم بإيدك:", 13f))
            box.addView(button("التشغيل التلقائي: فعّل KidsLock") {
                open(Intent().setComponent(ComponentName("com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity")))
            })
            box.addView(button("أذونات أخرى: \"عرض النوافذ المنبثقة أثناء العمل بالخلفية\" و\"الظهور فوق التطبيقات\"") {
                open(Intent("miui.intent.action.APP_PERM_EDITOR")
                    .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
                    .putExtra("extra_pkgname", packageName),
                    Intent("miui.intent.action.APP_PERM_EDITOR")
                        .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.AppPermissionsEditorActivity")
                        .putExtra("extra_pkgname", packageName))
            })
            box.addView(button("توفير البطارية: اختار \"بلا قيود\"") { openAppDetails() })
            box.addView(text("وبشاشة التطبيقات الأخيرة اكبس مطوّل على KidsLock واقفله (القفل الصغير) حتى ما ينسكّر.", 13f))
        }

        box.addView(text("طريقة الخروج: اكبس زر الصوت فوق وزر الصوت تحت مع بعض، وضل كابس 10 ثواني. بتطلع شاشة كلمة السر أو البصمة.", 15f, true))

        box.addView(text("الشاشة الرئيسية: KidsLock بيصير شاشة رئيسية بس وقت تكبس تشغيل القفل، ووقت تفك القفل بيرجع لانشر الهاتف لحاله.", 13f))
        if (locked) {
            box.addView(button("إيقاف القفل") {
                Kiosk.stopLock(this)
                render()
            })
        } else {
            box.addView(button("▶ تشغيل القفل") { startLock() })
        }
        box.addView(button("إلغاء KidsLock كشاشة رئيسية") {
            Kiosk.stopLock(this)
            Toast.makeText(this, "رجع لانشر الهاتف الأساسي", Toast.LENGTH_SHORT).show()
            Kiosk.openNormalHome(this)
            render()
        })
    }

    private fun permRow(title: String, ok: Boolean, action: () -> Unit) {
        val row = hbox()
        row.addView(text((if (ok) "✅ " else "❌ ") + title, 15f),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if (!ok) row.addView(button("فتح", action))
        box.addView(row)
    }

    private fun confirmBio(onOk: () -> Unit) {
        val p = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onOk()
            })
        p.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("تأكيد البصمة")
                .setNegativeButtonText("إلغاء")
                .setAllowedAuthenticators(BIOMETRIC_WEAK)
                .build()
        )
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 7 && pendingStart && !Kiosk.isDefaultHome(this)) {
            // Some phones (Xiaomi) answer the system request without showing it: open the settings screen.
            waitingHomeSettings = true
            open(Intent(Settings.ACTION_HOME_SETTINGS), Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
                Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun requestHome() {
        if (Build.VERSION.SDK_INT >= 29) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                try {
                    @Suppress("DEPRECATION")
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), 7)
                    return
                } catch (_: Exception) {
                }
            }
        }
        open(Intent(Settings.ACTION_HOME_SETTINGS), Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS))
    }

    private fun openAppDetails() {
        open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }

    /** Tries each intent until one opens. */
    private fun open(vararg intents: Intent) {
        for (i in intents) {
            try {
                startActivity(i)
                return
            } catch (_: Exception) {
            }
        }
        Toast.makeText(this, "ما قدرت افتح الشاشة، دوّر عليها بالإعدادات", Toast.LENGTH_LONG).show()
    }

    private fun startLock() {
        val missing = ArrayList<String>()
        if (!Kiosk.accessibilityEnabled(this)) missing.add("خدمة إمكانية الوصول")
        if (missing.isNotEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("ناقص شي ضروري")
                .setMessage("لازم تفعّل: " + missing.joinToString("، "))
                .setPositiveButton("تمام", null)
                .show()
            return
        }
        val weak = ArrayList<String>()
        if (!Settings.canDrawOverlays(this)) weak.add("الظهور فوق التطبيقات")
        if (!Kiosk.hasUsageAccess(this)) weak.add("بيانات الاستخدام")
        if (Prefs.lockedVideo(this) == null && Prefs.allowed(this).isEmpty()) weak.add("ما اخترت ولا تطبيق ولا فيديو")
        if (weak.isNotEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("تنبيه")
                .setMessage("ناقص: " + weak.joinToString("، ") + ". بدك تكمل هيك؟")
                .setPositiveButton("كمّل") { _, _ -> becomeHomeThenStart() }
                .setNegativeButton("لا", null)
                .show()
        } else {
            becomeHomeThenStart()
        }
    }

    /** Turns on the KidsLock home entry and, if needed, asks the phone to make it the default home. */
    private fun becomeHomeThenStart() {
        Kiosk.setHomeEnabled(this, true)
        if (Kiosk.isDefaultHome(this)) {
            doStart()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("خطوة أخيرة")
            .setMessage("الهاتف رح يسألك عن الشاشة الرئيسية: اختار KidsLock (ودائماً إذا سألك). بعدها القفل بيشتغل لحاله.")
            .setCancelable(false)
            .setPositiveButton("تمام") { _, _ ->
                pendingStart = true
                requestHome()
            }
            .setNegativeButton("إلغاء") { _, _ -> Kiosk.setHomeEnabled(this, false) }
            .show()
    }

    private fun doStart() {
        Prefs.setLocked(this, true)
        Kiosk.startWatcher(this)
        val screen = if (Prefs.lockedVideo(this) != null) LockedVideoActivity::class.java else LauncherActivity::class.java
        startActivity(Intent(this, screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        parentOk = false
        finish()
    }
}
