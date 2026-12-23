package dk.roborockwidget

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Fejllog for appen (adskilt fra loggen over rengøring). Gemmer den sidste fejl og en fil med alle seneste fejl. */
object CrashLog {
    private const val MAX_BYTES = 60_000

    private fun file(ctx: Context) = File(ctx.applicationContext.filesDir, "errors.txt")

    fun save(ctx: Context, t: Throwable, crashed: Boolean = false) {
        try {
            val sw = java.io.StringWriter()
            t.printStackTrace(java.io.PrintWriter(sw))
            val trace = sw.toString()
            val app = ctx.applicationContext
            app.getSharedPreferences("crash", Context.MODE_PRIVATE).edit().putString("last", trace.take(1800)).apply()
            val ver = try { app.packageManager.getPackageInfo(app.packageName, 0).let { it.versionName + " (" + (if (android.os.Build.VERSION.SDK_INT >= 28) it.longVersionCode else 0) + ")" } } catch (_: Throwable) { "?" }
            val head = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()) +
                (if (crashed) "  APPEN LUKKEDE" else "  fejl fanget") +
                "  v" + ver + "  Android " + android.os.Build.VERSION.RELEASE + "  " + android.os.Build.MODEL
            val entry = head + "\n" + trace.take(3500) + "\n\n"
            val f = file(app)
            var old = if (f.exists()) f.readText() else ""
            var all = entry + old
            if (all.length > MAX_BYTES) all = all.take(MAX_BYTES).substringBeforeLast("\n\n") + "\n\n"
            f.writeText(all)
        } catch (_: Throwable) {}
    }

    fun all(ctx: Context): String = try { file(ctx).takeIf { it.exists() }?.readText() ?: "" } catch (_: Throwable) { "" }
    fun count(ctx: Context): Int = all(ctx).split("\n\n").count { it.isNotBlank() }
    fun last(ctx: Context): String = ctx.getSharedPreferences("crash", Context.MODE_PRIVATE).getString("last", "") ?: ""
    fun clear(ctx: Context) {
        ctx.getSharedPreferences("crash", Context.MODE_PRIVATE).edit().clear().apply()
    }
    fun clearAll(ctx: Context) { clear(ctx); try { file(ctx).delete() } catch (_: Throwable) {} }

    fun install(app: android.app.Application) {
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { th, t ->
            save(app, t, true)
            old?.uncaughtException(th, t)
        }
    }
}
