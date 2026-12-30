package com.kidslock.app

import android.app.Activity
import android.app.AlertDialog
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.widget.CheckBox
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
        // KidsLock is no longer a home screen. If an older version left it as home, turn that off.
        Kiosk.setHomeEnabled(this, false)
        Kiosk.rememberCurrentHome(this)
        box = vbox().apply { setPadding(dp(16), dp(12), dp(16), dp(28)) }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(kl(R.color.kl_bg))
            addView(box)
        })
        parentOk = false
        // While locked, opening the app icon must not leave the lock. The parent exits with the volume hold.
        if (Prefs.isLocked(this)) {
            Kiosk.holdLock(this)
            finish()
            return
        }
        if (!Prefs.hasPassword(this)) askNewPassword(first = true) else askParent()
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
        var pending: CharArray? = null
        lateinit var panel: PinPad
        panel = PinPad(
            context = this,
            title = if (first) "حط كلمة سر ولي الأمر" else "كلمة سر جديدة",
            subtitle = "أرقام بس، من 4 لـ 8. اللوحة قريبة للإيد.",
            confirmLabel = "متابعة",
            showBack = true,
            onBack = {
                pending?.fill('\u0000')
                if (first) finish() else render()
            },
            onConfirm = { chars ->
                val firstPin = pending
                if (firstPin == null) {
                    pending = chars.copyOf()
                    panel.clear()
                    panel.message.text = "أعد كتابة نفس الأرقام، وبعدين حفظ"
                } else if (!firstPin.contentEquals(chars)) {
                    firstPin.fill('\u0000')
                    pending = null
                    panel.clear()
                    panel.message.text = "الرقمين مو متطابقين. ابدأ من الأول."
                } else {
                    Prefs.setPassword(this, chars)
                    firstPin.fill('\u0000')
                    pending = null
                    Toast.makeText(this, "انحفظت. لا تنساها.", Toast.LENGTH_LONG).show()
                    parentOk = true
                    render()
                }
            },
        )
        setContentView(panel.root)
    }

    // ---------- panel ----------

    private fun render() {
        if (!parentOk) return
        if (box.parent == null) {
            setContentView(ScrollView(this).apply {
                setBackgroundColor(kl(R.color.kl_bg))
                addView(box)
            })
        }
        box.removeAllViews()
        val locked = Prefs.isLocked(this)
        box.addView(
            header(
                if (locked) "القفل شغّال" else "القفل مطفي",
                if (locked) "القفل شغّال. الخروج بكبس الصوت فوق وتحت." else "جهّز الروابط أو برنامج واحد، وبعدين شغّل القفل."
            ),
            sectionGap()
        )

        val apps = section()
        apps.addView(text("1) برنامج واحد", 16f, true))
        val chosenApp = Prefs.lockedApp(this)
        apps.addView(muted(
            if (chosenApp == null) "ما في برنامج مختار. إذا قفلت على برنامج، الطفل بيضل فيه وما بيرجع يغيّره."
            else "البرنامج المختار جاهز. القفل على البرنامج ما بيفتح قائمة البرامج."
        ))
        apps.addView(button(if (chosenApp == null) "اختيار برنامج واحد" else "تغيير البرنامج") {
            startActivity(Intent(this, AppsActivity::class.java))
        }.quiet(), wide())
        box.addView(apps, sectionGap())

        val video = section()
        video.addView(text("روابط يوتيوب", 16f, true))
        val savedVideos = Prefs.lockedVideos(this)
        video.addView(muted(
            if (savedVideos.isEmpty()) "ما في روابط. إذا قفلت على الروابط، الطفل بيشوف هدول الروابط بس، بلا برامج."
            else "الروابط المحفوظة: ${savedVideos.size}. جنب كل رابط اسمه وزر حذف الرابط."
        ))
        val name = field("اسم الرابط")
        name.setSingleLine()
        val link = field("رابط فيديو يوتيوب").apply {
            setSingleLine()
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
        video.addView(name, wide())
        video.addView(link, wide())
        video.addView(button("إضافة الرابط") {
            val id = YoutubeLink.videoId(link.text.toString())
            if (id == null) {
                Toast.makeText(this, "هاد مو رابط فيديو يوتيوب", Toast.LENGTH_LONG).show()
            } else {
                Prefs.addLockedVideo(this, id, name.text.toString())
                Toast.makeText(this, "انضاف. الطفل بيشوف اسم الرابط.", Toast.LENGTH_LONG).show()
                render()
            }
        }.primary(), wide())
        savedVideos.forEach { item ->
            val row = section()
            row.addView(text(item.name, 16f, true))
            row.addView(muted(item.id))
            row.addView(button("حذف الرابط") {
                Prefs.removeLockedVideo(this, item.id)
                render()
            }.danger(), wide())
            video.addView(row, wide())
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
        permRow(perms, "الظهور فوق التطبيقات (ضروري)", Settings.canDrawOverlays(this)) {
            open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        permRow(perms, "الوصول لبيانات الاستخدام (ضروري)", Kiosk.hasUsageAccess(this)) {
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
        exit.addView(text("طريقة الخروج: اكبس زر الصوت فوق وزر الصوت تحت مع بعض، وضل كابس 5 ثواني. بتطلع شاشة كلمة السر أو البصمة.", 15f, true))
        exit.addView(muted("القفل ما بيحتاج يصير شاشة رئيسية. بعد التشغيل، الطفل ما بيقدر يطلع إلا بكبس زر الصوت فوق وتحت 5 ثواني، وبعدين كلمة السر. إذا ما انكتبت كلمة السر، القفل بيضل شغّال."))
        if (locked) {
            exit.addView(button("إيقاف القفل") {
                Kiosk.stopLock(this)
                render()
            }.danger(), wide())
        } else {
            exit.addView(button("▶ تشغيل القفل") { startLock() }.primary(), wide())
        }
        if (Kiosk.isDefaultHome(this) || Kiosk.homeEnabled(this)) {
            exit.addView(button("إلغاء KidsLock كشاشة رئيسية") {
                Kiosk.setHomeEnabled(this, false)
                Toast.makeText(this, "رجع لانشر الهاتف الأساسي", Toast.LENGTH_SHORT).show()
                Kiosk.openNormalHome(this)
                render()
            }.quiet(), wide())
        }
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
        if (!Prefs.hasPassword(this)) missing.add("كلمة سر ولي الأمر")
        if (!Prefs.passwordIsPin(this)) missing.add("كلمة سر جديدة من لوحة الأرقام")
        if (!Kiosk.accessibilityEnabled(this)) missing.add("خدمة إمكانية الوصول")
        if (!Settings.canDrawOverlays(this)) missing.add("الظهور فوق التطبيقات")
        if (!Kiosk.hasUsageAccess(this)) missing.add("بيانات الاستخدام")
        if (missing.isNotEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("ناقص شي ضروري")
                .setMessage("لازم تفعّل: " + missing.joinToString("، "))
                .setPositiveButton("تمام", null)
                .show()
            return
        }
        val videos = Prefs.lockedVideos(this)
        val app = Prefs.lockedApp(this)
        if (videos.isEmpty() && app == null) {
            AlertDialog.Builder(this)
                .setTitle("ناقص شي ضروري")
                .setMessage("ضيف روابط، أو اختار برنامج واحد.")
                .setPositiveButton("تمام", null)
                .show()
            return
        }
        val hint = "طريقة الخروج: اكبس زر الصوت فوق وزر الصوت تحت مع بعض، وضل كابس 5 ثواني. بعدها بتطلع كلمة السر. إذا ما انكتبت كلمة السر، القفل بيضل شغّال."
        val dialog = AlertDialog.Builder(this)
            .setTitle("قبل تشغيل القفل")
            .setMessage(hint)
            .setNegativeButton("إلغاء", null)
        if (videos.isNotEmpty()) dialog.setPositiveButton("قفل على الروابط") { _, _ -> doStart(Prefs.MODE_LINKS) }
        if (app != null) dialog.setNeutralButton("قفل على البرنامج") { _, _ -> doStart(Prefs.MODE_APP) }
        dialog.show()
    }

    private fun doStart(mode: String) {
        Kiosk.setHomeEnabled(this, false)
        Prefs.setLockMode(this, mode)
        Prefs.setLocked(this, true)
        Kiosk.startWatcher(this)
        Kiosk.bringBack(this)
        parentOk = false
        finish()
    }
}
