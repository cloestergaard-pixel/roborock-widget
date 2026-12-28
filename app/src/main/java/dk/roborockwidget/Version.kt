package dk.roborockwidget

import android.content.Context

/** Versionsnummeret er nummeret på udgivelsen. Nyt nummer ved hver ny udgave. */
object Version {
    fun number(ctx: Context): Int = try {
        @Suppress("DEPRECATION") ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionCode
    } catch (_: Throwable) { 0 }
}
