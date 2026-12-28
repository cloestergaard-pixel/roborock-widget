package dk.roborockwidget

import android.content.Context

/** Version: Hoved.Under-ddmmåå, fx 10.03-281226. */
object Version {
    /** Hele versionen, fx 10.03-281226. */
    fun name(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"
    } catch (_: Throwable) { "?" }

    /** Kun Hoved.Under, fx 10.03. */
    fun base(ctx: Context): String = name(ctx).substringBefore("-")
}
