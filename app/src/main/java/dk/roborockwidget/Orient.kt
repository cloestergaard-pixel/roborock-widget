package dk.roborockwidget

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo

/** Låsning af skærmretning i appens skærme: 0 = automatisk, 1 = stående, 2 = liggende. */
object Orient {
    val NAMES = listOf("Automatisk", "Stående (låst)", "Liggende (låst)")

    fun mode(ctx: Context) = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE).getInt("orient", 0).coerceIn(0, 2)

    fun apply(a: Activity) {
        try {
            a.requestedOrientation = when (mode(a)) {
                1 -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                2 -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        } catch (_: Throwable) {}
    }
}
