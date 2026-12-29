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
        box = vbox().apply { setPadding(dp(16), dp(12), dp(16), dp(28)) }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(kl(R.color.kl_bg))
            addView(box)
        })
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
        val a = field("كلمة السر (4 خانات أو أكتر)").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val b = field("أعد كتابة كلمة السر").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        wrap.addView(a, wide())
        wrap.addView(b, wide())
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
        val status = section()
        status.addView(text(if (locked) "الحالة: القفل شغّال" else "الحالة: القفل مطفي", 20f, true))
        status.addView(muted(if (locked) "الهاتف مقفول على اللي اخترته." else "القفل مطفي. جهّز الخيارات وبعدين شغّله."))
        box.addView(status, sectionGap())

        val apps = section()
        apps.addView(text("1) التطبيقات", 16f, true))
        apps.addView(button("اختيار التطبيقات المسموحة (${Prefs.allowed(this).size})") {
            startActivity(Intent(this, AppsActivity::class.java))
        }.quiet(), wide())
        box.addView(apps, sectionGap())

        val video = section()
        video.addView(text("قفل على فيديو يوتيوب", 16f, true))
        val savedVideo = Prefs.lockedVideo(this)
        video.addView(muted(
            if (savedVideo == null) "ما في فيديو مقفول. إذا حطيت رابط، القفل بيفتح هالفيديو لحاله، والطفل ما بيقدر يقلّب لفيديو تاني."
            else "الفيديو المقفول: $savedVideo"
        ))
        val link = field("رابط فيديو يوتيوب").apply {
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            if (savedVideo != null) setText("https://www.youtube.com/watch?v=$savedVideo")
        }
        video.addView(link, wide())
        video.addView(button("حفظ الفيديو") {
            val id = YoutubeLink.videoId(link.text.toString())
            if (id == null) {
                Toast.makeText(this, "هاد مو رابط فيديو يوتيوب", Toast.LENGTH_LONG).show()
            } else {
                Prefs.setLockedVideo(this, id)
                Toast.makeText(this, "انحفظ. وقت تشغيل القفل بينفتح هالفيديو بس.", Toast.LENGTH_LONG).show()
                render()
            }
        }.quiet(), wide())
        if (savedVideo != null) {
            video.addView(button("شيل قفل الفيديو") {
                Prefs.setLockedVideo(this, null)
                render()
            }.quiet(), wide())
        }
        box.addView(video, sectionGap())

        val secret = section()
        secret.addView(text("2) كلمة السر والبصمة", 16f, true))
        secret.addView(button("تغيير كلمة السر") { askNewPassword(first = false) }.quiet(), wide())
        val bioState = BiometricManager.from(this).canAuthenticate(BIOMETRIC_WEAK)
        val bio = CheckBox(this).apply {
            text = "فك القفل بالبصمة كمان"
            textSize = 16f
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
        secret.addView(bio, wide())
        if (bioState != BiometricManager.BIOMETRIC_SUCCESS) {
            secret.addView(muted("ما في بصمة مسجلة على الجهاز، سجّلها من إعدادات الهاتف أول."))
        }
        secret.addView(muted("انتبه: أي بصمة مسجلة على الهاتف بتفتح القفل. لا تسجّل بصمة الطفل على الجهاز."))
        box.addView(secret, sectionGap())

        val perms = section()
        perms.addView(text("3) أذونات الهاتف", 16f, true))
        permRow(perms, "خدمة KidsLock بإمكانية الوصول (ضروري)", Kiosk.accessibilityEnabled(this)) {
            open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        if (Build.VERSION.SDK_INT >= 33 && !Kiosk.accessibilityEnabled(this)) {
            perms.addView(muted("إذا الهاتف قال \"إعداد مقيّد\": افتح معلومات التطبيق، اكبس النقاط التلاتة فوق، واختار \"السماح بالإعدادات المقيّدة\"، وبعدين ارجع شغّل الخدمة."))
            perms.addView(button("فتح معلومات التطبيق") { openAppDetails() }.quiet(), wide())
        }
        permRow(perms, "الظهور فوق التطبيقات (حماية إضافية)", Settings.canDrawOverlays(this)) {
            open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        permRow(perms, "الوصول لبيانات الاستخدام (حماية إضافية)", Kiosk.hasUsageAccess(this)) {
            open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        permRow(perms, "بلا قيود على البطارية", Kiosk.ignoresBattery(this)) {
            open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")),
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
        permRow(perms, "منع حذف التطبيق (مدير الجهاز)", Kiosk.adminActive(this)) {
            open(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, Kiosk.adminComponent(this))
                .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, getString(R.string.admin_desc)))
        }
        perms.addView(muted("لا تربط أي خدمة باختصار أزرار الصوت بإعدادات إمكانية الوصول، لأن كبس الصوتين مع بعض بيشغّل الاختصار."))
        box.addView(perms, sectionGap())

        if (Kiosk.isXiaomi()) {
            val mi = section()
            mi.addView(text("4) شاومي / ريدمي / بوكو", 16f, true))
            mi.addView(muted("هاد ما بقدر أتأكد منه من جوّا التطبيق، لازم تفعّلهم بإيدك:"))
            mi.addView(button("التشغيل التلقائي: فعّل KidsLock") {
                open(Intent().setComponent(ComponentName("com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity")))
            }.quiet(), wide())
            mi.addView(button("أذونات أخرى: \"عرض النوافذ المنبثقة أثناء العمل بالخلفية\" و\"الظهور فوق التطبيقات\"") {
                open(Intent("miui.intent.action.APP_PERM_EDITOR")
                    .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
                    .putExtra("extra_pkgname", packageName),
                    Intent("miui.intent.action.APP_PERM_EDITOR")
                        .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.AppPermissionsEditorActivity")
                        .putExtra("extra_pkgname", packageName))
            }.quiet(), wide())
            mi.addView(button("توفير البطارية: اختار \"بلا قيود\"") { openAppDetails() }.quiet(), wide())
            mi.addView(muted("وبشاشة التطبيقات الأخيرة اكبس مطوّل على KidsLock واقفله (القفل الصغير) حتى ما ينسكّر."))
            box.addView(mi, sectionGap())
        }

        val exit = section()
        exit.addView(text("طريقة الخروج: اكبس زر الصوت فوق وزر الصوت تحت مع بعض، وضل كابس 10 ثواني. بتطلع شاشة كلمة السر أو البصمة.", 15f, true))
        exit.addView(muted("الشاشة الرئيسية: KidsLock بيصير شاشة رئيسية بس وقت تكبس تشغيل القفل، ووقت تفك القفل بيرجع لانشر الهاتف لحاله."))
        if (locked) {
            exit.addView(button("إيقاف القفل") {
                Kiosk.stopLock(this)
                render()
            }.danger(), wide())
        } else {
            exit.addView(button("▶ تشغيل القفل") { startLock() }.primary(), wide())
        }
        exit.addView(button("إلغاء KidsLock كشاشة رئيسية") {
            Kiosk.stopLock(this)
            Toast.makeText(this, "رجع لانشر الهاتف الأساسي", Toast.LENGTH_SHORT).show()
            Kiosk.openNormalHome(this)
            render()
        }.quiet(), wide())
        box.addView(exit, sectionGap())
    }

    private fun permRow(parent: LinearLayout, title: String, ok: Boolean, action: () -> Unit) {
        val row = hbox().apply { setPadding(0, dp(6), 0, dp(6)) }
        val label = text(title, 15f)
        label.setTextColor(kl(if (ok) R.color.kl_ok else R.color.kl_text))
        row.addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(muted(if (ok) "جاهز" else "ناقص"))
        if (!ok) row.addView(button("فتح", action).quiet())
        parent.addView(row)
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
