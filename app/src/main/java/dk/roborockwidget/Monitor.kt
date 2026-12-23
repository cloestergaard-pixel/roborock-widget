package dk.roborockwidget

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import kotlin.math.abs
import org.json.JSONObject

/** Tjekker støvsugerens status i baggrunden og sender notifikationer. */
object Monitor {
    private val ACTIVE = setOf(5, 11, 16, 17, 18, 22, 23, 26)

    private fun on(ctx: Context) = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE).getBoolean("alerts", true)

    fun schedule(ctx: Context) {
        try { scheduleInner(ctx) } catch (t: Throwable) { CrashLog.save(ctx, t) }
    }

    private fun scheduleInner(ctx: Context) {
        val js = ctx.getSystemService(JobScheduler::class.java)
        val p = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE)
        if (!on(ctx) || Rr.devices(p).isEmpty()) { js.cancel(1); js.cancel(2); return }
        if (js.getPendingJob(1) != null) return
        js.schedule(
            JobInfo.Builder(1, ComponentName(ctx, StatusJob::class.java))
                .setPeriodic(15 * 60 * 1000L)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .build()
        )
    }

    /** Et ekstra tjek om få minutter, fx efter at rengøringen er startet. */
    fun boost(ctx: Context) {
        try { boostInner(ctx) } catch (t: Throwable) { CrashLog.save(ctx, t) }
    }

    private fun boostInner(ctx: Context) {
        if (!on(ctx)) return
        val js = ctx.getSystemService(JobScheduler::class.java)
        js.schedule(
            JobInfo.Builder(2, ComponentName(ctx, StatusJob::class.java))
                .setMinimumLatency(60 * 1000L)
                .setOverrideDeadline(3 * 60 * 1000L)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .build()
        )
    }

    fun check(ctx: Context) {
        val p = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE)
        if (!on(ctx)) return
        val devs = Rr.devices(p)
        var anyActive = false
        for (dv in devs) {
            val base = abs(dv.duid.hashCode() % 10000) * 10
            val prefix = if (devs.size > 1) dv.name + ": " else ""
            val key = "mon_${dv.duid}"
            val last = p.getString(key, null)?.split(",")
            val lastState = last?.getOrNull(0)?.toIntOrNull() ?: -1
            val lastErr = last?.getOrNull(2)?.toIntOrNull() ?: 0
            var low = last?.getOrNull(3) == "1"
            var fails = last?.getOrNull(4)?.toIntOrNull() ?: 0
            var offNotified = last?.getOrNull(5) == "1"

            val st = try { Rr.statusInfo(p, dv.duid) } catch (e: Exception) { null }
            if (st == null) {
                fails++
                if (fails >= 3 && !offNotified && p.getBoolean("al_off", true)) {
                    Alerts.notify(ctx, base + 4, "📵", "Støvsugeren svarer ikke", prefix + "Tjek, at den er tændt og har wifi.")
                    offNotified = true
                    EventLog.add(p, "📵", "Støvsugeren svarer ikke", if (devs.size > 1) dv.name else null)
                }
                p.edit().putString(key, "$lastState,${last?.getOrNull(1) ?: -1},$lastErr,${if (low) 1 else 0},$fails,${if (offNotified) 1 else 0}").apply()
                continue
            }
            fails = 0
            offNotified = false
            StatusLine.save(p, dv.duid, st.state, st.battery)
            StatusLine.saveExtra(p, dv.duid, st)
            if (System.currentTimeMillis() - p.getLong("plan_ts_${dv.duid}", 0L) > 30 * 60 * 1000L) {
                Rr.refreshPlanSummary(p, dv.duid)
                p.edit().putLong("plan_ts_${dv.duid}", System.currentTimeMillis()).apply()
            }
            if (st.state in ACTIVE && lastState !in ACTIVE) p.edit().putBoolean("tank_${dv.duid}", false).apply()
            val rn = if (devs.size > 1) dv.name else null
            if (lastState != st.state && lastState != -1) {
                if (st.state in ACTIVE && lastState !in ACTIVE) EventLog.add(p, "▶", "Rengøring startet", rn)
                else if (st.state == 10 && lastState != 10) EventLog.add(p, "⏸", "Sat på pause", rn)
                else if ((st.state == 6 || st.state == 15) && lastState !in listOf(6, 15)) EventLog.add(p, "🏠", "Kører hjem til laderen", rn)
                else if ((st.state == 8 || st.state == 100) && lastState !in listOf(8, 100)) EventLog.add(p, "🔌", "Står på laderen (batteri ${st.battery}%)", rn)
            }
            if (lastState in ACTIVE && st.state !in ACTIVE && st.state != 12 && st.state != 10) {
                val ct0 = p.getString("lastclean_${dv.duid}", null)?.split(",")
                val sec0 = maxOf(st.cleanSec, ct0?.getOrNull(0)?.toIntOrNull() ?: 0)
                val m20 = maxOf(st.cleanM2, ct0?.getOrNull(1)?.toIntOrNull() ?: 0)
                EventLog.add(p, "✅", "Rengøring færdig" + (if (sec0 > 0) ": ${maxOf(1, sec0 / 60)} min" else "") + (if (m20 > 0) ", $m20 m²" else ""), rn)
            }
            if (st.error != 0 && st.error != lastErr) EventLog.add(p, "⚠", ErrorCodes.text(st.error), rn)
            if (st.waterShort == 1 && !p.getBoolean("wat_${dv.duid}", false)) EventLog.add(p, "💧", "Vandtanken er tom", rn)
            if (st.state in ACTIVE && (st.cleanSec > 0 || st.cleanM2 > 0)) p.edit().putString("lastclean_${dv.duid}", "${st.cleanSec},${st.cleanM2}").apply()

            if (p.getBoolean("al_done", true) && lastState in ACTIVE && st.state !in ACTIVE && st.state != 12 && st.state != 10) {
                val bat = if (st.battery >= 0) "\nBatteriet er på ${st.battery}%" else ""
                val ct = p.getString("lastclean_${dv.duid}", null)?.split(",")
                val sec = maxOf(st.cleanSec, ct?.getOrNull(0)?.toIntOrNull() ?: 0)
                val m2 = maxOf(st.cleanM2, ct?.getOrNull(1)?.toIntOrNull() ?: 0)
                val what = if (sec > 0) "\nDen rengjorde i ${maxOf(1, sec / 60)} min" + (if (m2 > 0) " og $m2 m²" else "") + "." else ""
                Alerts.notify(ctx, base + 1, "✅", "Rengøringen er færdig", prefix + "Støvsugeren er færdig og kører hjem til laderen." + what + bat, dv.duid, false)
            }
            if (p.getBoolean("al_err", true) && (st.error != 0 || st.state == 12) && st.error != lastErr) {
                val stuck = st.error in ErrorCodes.STUCK
                var where = ""
                if (stuck) {
                    try {
                        val mp = Rr.fetchMap(p, dv.duid, 10)
                        val rb = mp?.robot
                        val id = if (mp != null && rb != null) mp.roomAt(rb[0], rb[1]) else null
                        val nm = if (id != null) try { JSONObject(p.getString("seg_${dv.duid}", "{}") ?: "{}").optString(id.toString(), "") } catch (_: Exception) { "" } else ""
                        if (nm.isNotEmpty()) where = "\nDen sidder fast i: $nm."
                    } catch (_: Exception) {}
                }
                val title = if (stuck) "Støvsugeren sidder fast" else "Støvsugeren har brug for hjælp"
                Alerts.notify(ctx, base + 2, "⚠️", title, prefix + ErrorCodes.text(st.error) + where, dv.duid, true)
            }
            // Vand: tom tank, og husk at tømme tanken efter gulvvask
            if (p.getBoolean("al_water", true)) {
                val wk = "wat_${dv.duid}"
                if (st.waterShort == 1 && !p.getBoolean(wk, false)) {
                    Alerts.notify(ctx, base + 5, "💧", "Vandtanken er tom", prefix + "Fyld vand i tanken, så den kan vaske gulv.", dv.duid, false)
                    p.edit().putBoolean(wk, true).apply()
                }
                if (st.waterShort == 0) p.edit().putBoolean(wk, false).apply()
                if (lastState in ACTIVE && st.state !in ACTIVE && st.state != 12 && st.state != 10 && st.waterBox == 1 && st.waterMode in 201..208) {
                    p.edit().putBoolean("tank_${dv.duid}", true).apply()
                    Alerts.notify(ctx, base + 6, "🪣", "Husk at tømme vandtanken", prefix + "Tøm og tør vandtanken og moppen, så den ikke bliver fugtig.", dv.duid, false)
                }
            }
            val charging = st.state == 8 || st.state == 100
            if (p.getBoolean("al_batt", true)) {
                if (st.battery in 0..20 && !charging && !low) {
                    EventLog.add(p, "🔋", "Lavt batteri: ${st.battery}%", if (devs.size > 1) dv.name else null)
                    Alerts.notify(ctx, base + 3, "🔋", "Lavt batteri", prefix + "Batteriet er lavt: ${st.battery}%", dv.duid, false)
                    low = true
                }
                if (st.battery >= 40 || charging) low = false
            }
            p.edit().putString(key, "${st.state},${st.battery},${st.error},${if (low) 1 else 0},0,0").apply()
            if (st.state in ACTIVE) anyActive = true
        }
        StatusLine.refreshWidgets(ctx)
        if (anyActive) boost(ctx)
    }
}

class StatusJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Thread {
            try { Monitor.check(applicationContext) } catch (_: Exception) {}
            jobFinished(params, false)
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = false
}
