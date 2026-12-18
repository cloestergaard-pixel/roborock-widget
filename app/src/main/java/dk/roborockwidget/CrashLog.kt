package dk.roborockwidget

import android.content.Context

/** Gemmer den sidste fejl, så den kan vises i appen. */
object CrashLog {
    fun save(ctx: Context, t: Throwable) {
        try {
            val sw = java.io.StringWriter()
            t.printStackTrace(java.io.PrintWriter(sw))
            ctx.applicationContext.getSharedPreferences("crash", Context.MODE_PRIVATE).edit()
                .putString("last", sw.toString().take(1800)).apply()
        } catch (_: Throwable) {}
    }

    fun last(ctx: Context): String = ctx.getSharedPreferences("crash", Context.MODE_PRIVATE).getString("last", "") ?: ""
    fun clear(ctx: Context) { ctx.getSharedPreferences("crash", Context.MODE_PRIVATE).edit().clear().apply() }

    fun install(app: android.app.Application) {
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { th, t ->
            save(app, t)
            old?.uncaughtException(th, t)
        }
    }
}
