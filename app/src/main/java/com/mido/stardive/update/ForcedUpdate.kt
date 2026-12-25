package com.mido.stardive.update

import android.app.Activity
import android.app.Application
import android.app.PendingIntent
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageInstaller
import android.database.Cursor
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** Forced in-app update: latest GitHub release, non-dismissible Arabic screen,
 * downloads and installs the APK from inside the game. */
object ForcedUpdate {
    private const val REPO = "mido-stardive"
    @Volatile private var lastCheck = 0L
    @Volatile private var pending: Triple<String, String, String>? = null
    fun check(activity: Activity) {
        pending?.let { launch(activity, it); return }
        val now = System.currentTimeMillis()
        if (now - lastCheck < 30_000) return
        lastCheck = now
        Thread {
            try {
                val conn = URL("https://api.github.com/repos/mido-mb/$REPO/releases/latest")
                    .openConnection() as HttpURLConnection
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.setRequestProperty("User-Agent", "MidoForcedUpdate")
                conn.connectTimeout = 10_000; conn.readTimeout = 10_000
                if (conn.responseCode != 200) return@Thread
                val json = JSONObject(conn.inputStream.bufferedReader().readText())
                val tag = json.optString("tag_name")
                val current = activity.packageManager.getPackageInfo(activity.packageName, 0).versionName ?: "0"
                if (!isNewer(tag, current)) return@Thread
                var apk = ""
                val assets = json.optJSONArray("assets")
                if (assets != null) for (i in 0 until assets.length()) {
                    val a = assets.optJSONObject(i) ?: continue
                    if (a.optString("name").endsWith(".apk", true)) { apk = a.optString("browser_download_url"); break }
                }
                if (apk.isEmpty()) return@Thread
                val info = Triple(tag, apk, json.optString("body"))
                pending = info
                activity.runOnUiThread { if (!activity.isFinishing) launch(activity, info) }
            } catch (_: Exception) {}
        }.start()
    }
    private fun launch(activity: Activity, info: Triple<String, String, String>) {
        if (activity is ForcedUpdateActivity) return
        activity.startActivity(Intent(activity, ForcedUpdateActivity::class.java).apply {
            putExtra("version", info.first); putExtra("url", info.second); putExtra("notes", info.third)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        })
    }
    fun isNewer(latest: String, current: String): Boolean {
        fun parts(v: String) = v.trim().removePrefix("v").removePrefix("V")
            .split(Regex("[^0-9]+")) .filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: 0 }
        val a = parts(latest); val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}

class ForcedUpdateInitProvider : ContentProvider() {
    override fun onCreate(): Boolean {
        val app = context?.applicationContext as? Application ?: return true
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(a: Activity) { if (a !is ForcedUpdateActivity) ForcedUpdate.check(a) }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
        return true
    }
    override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(u: Uri): String? = null
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<out String>?): Int = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<out String>?): Int = 0
}

class ForcedUpdateActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var progress: ProgressBar
    private lateinit var button: Button
    private var apkFile: File? = null
    private var downloading = false
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val version = intent.getStringExtra("version") ?: ""
        val notes = intent.getStringExtra("notes") ?: ""
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(64, 64, 64, 64); setBackgroundColor(Color.parseColor("#0B1026"))
        }
        fun text(t: String, size: Float, color: String, bold: Boolean = false) = TextView(this).apply {
            text = t; textSize = size; gravity = Gravity.CENTER
            setTextColor(Color.parseColor(color)); setPadding(0, 16, 0, 16)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }
        root.addView(text("⬆️", 56f, "#FFFFFF"))
        root.addView(text("يوجد تحديث جديد", 30f, "#FFFFFF", true))
        root.addView(text("هذا التحديث إجباري. لازم تنزّل النسخة الجديدة $version من داخل اللعبة باش تقدر تكمل تلعب.", 18f, "#D0D5DD"))
        if (notes.isNotBlank()) root.addView(text(notes.take(600), 15f, "#98A2B3"))
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; visibility = View.GONE }
        root.addView(progress)
        status = text("", 16f, "#FFFFFF"); root.addView(status)
        button = Button(this).apply { text = "تنزيل التحديث وتثبيته"; textSize = 19f; setOnClickListener { startDownload() } }
        root.addView(button)
        setContentView(ScrollView(this).apply { addView(root) })
        handleInstallResult(intent)
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); handleInstallResult(intent) }
    @Deprecated("Forced") override fun onBackPressed() {}
    override fun onResume() { super.onResume(); val f = apkFile; if (f != null && f.exists() && canInstall()) install(f) }
    private fun canInstall() = Build.VERSION.SDK_INT < 26 || packageManager.canRequestPackageInstalls()
    private fun startDownload() {
        if (downloading) return
        val url = intent.getStringExtra("url") ?: return
        downloading = true; button.isEnabled = false
        progress.visibility = View.VISIBLE; progress.progress = 0
        status.text = "جاري تنزيل التحديث..."
        Thread {
            try {
                val dir = File(cacheDir, "updates").apply { mkdirs() }
                val out = File(dir, "update.apk")
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.instanceFollowRedirects = true
                conn.setRequestProperty("User-Agent", "MidoForcedUpdate")
                conn.connectTimeout = 15_000; conn.readTimeout = 30_000
                val total = conn.contentLengthLong
                conn.inputStream.use { input -> FileOutputStream(out).use { output ->
                    val buf = ByteArray(64 * 1024); var done = 0L
                    while (true) { val n = input.read(buf); if (n < 0) break; output.write(buf, 0, n); done += n
                        if (total > 0) runOnUiThread { val p = (done * 100 / total).toInt(); progress.progress = p; status.text = "جاري التنزيل... $p%" } }
                } }
                apkFile = out
                runOnUiThread { downloading = false; button.isEnabled = true
                    if (canInstall()) install(out) else {
                        status.text = "اسمح للعبة بتثبيت التحديثات، وبعدها ارجع هنا."
                        startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
                    } }
            } catch (e: Exception) {
                runOnUiThread { downloading = false; button.isEnabled = true; status.text = "فشل التنزيل. تحقق من الإنترنت وعاود المحاولة." }
            }
        }.start()
    }
    private fun install(file: File) {
        try {
            status.text = "جاري تثبيت التحديث..."
            val installer = packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(packageName)
            val session = installer.openSession(installer.createSession(params))
            session.openWrite("update.apk", 0, file.length()).use { output -> FileInputStream(file).use { it.copyTo(output) }; session.fsync(output) }
            val result = Intent(this, ForcedUpdateActivity::class.java).setAction("com.mido.stardive.update.INSTALL_RESULT").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val pending = PendingIntent.getActivity(this, 7, result, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            session.commit(pending.intentSender); session.close()
        } catch (e: Exception) { status.text = "فشل التثبيت. عاود المحاولة."; button.isEnabled = true }
    }
    private fun handleInstallResult(intent: Intent?) {
        if (intent?.action != "com.mido.stardive.update.INSTALL_RESULT") return
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION") val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (confirm != null) startActivity(confirm)
            }
            PackageInstaller.STATUS_SUCCESS -> finish()
            else -> if (::status.isInitialized) { status.text = "ما تكملش التثبيت. عاود المحاولة."; button.isEnabled = true }
        }
    }
}
