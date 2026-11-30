package dk.roborockwidget

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Vibration og lyd ved tryk. Slås til og fra med indstillingen "fb". */
object Fb {
    @Suppress("DEPRECATION")
    private fun vibrator(ctx: Context): Vibrator =
        if (Build.VERSION.SDK_INT >= 31)
            (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        else ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator

    @Suppress("DEPRECATION")
    fun buzz(ctx: Context, ms: Long) {
        try {
            val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            vibrator(ctx).vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE), attrs)
        } catch (_: Exception) {}
    }

    fun beep(ctx: Context) {
        try {
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 90)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 200)
            Handler(Looper.getMainLooper()).postDelayed({ tg.release() }, 500)
        } catch (_: Exception) {}
    }

    /** Kort feedback ved tryk (kun hvis lyd og vibration er slået til). */
    fun tap(ctx: Context, ms: Long = 80, withBeep: Boolean = false) {
        val p = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE)
        if (!p.getBoolean("fb", true)) return
        buzz(ctx, ms)
        if (withBeep) beep(ctx)
    }

    /** Test: vibrerer lidt længere og fortæller, om telefonen har vibration. */
    fun test(ctx: Context): String {
        val has = try { vibrator(ctx).hasVibrator() } catch (_: Exception) { false }
        if (!has) return "Telefonen siger, at den ikke har vibration."
        buzz(ctx, 500)
        beep(ctx)
        return "Test sendt: du skulle mærke en lang vibration og høre et bip. " +
            "Mærkede du ingenting, så tjek telefonens indstillinger for lyd og vibration, og at LYD OG VIBRATION er TIL i appen."
    }
}
