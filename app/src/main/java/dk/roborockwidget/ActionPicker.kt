package dk.roborockwidget

import android.app.Activity
import android.app.AlertDialog
import android.content.SharedPreferences

/** Vælg en handling (kommando, rum eller rutine) til en talekommando. */
object ActionPicker {
    fun choose(act: Activity, p: SharedPreferences, duid: String, onDone: (Cfg.Slot) -> Unit) {
        val busy = AlertDialog.Builder(act).setMessage("Henter rutiner og valgmuligheder...").setCancelable(false).create()
        busy.show()
        Thread {
            val scenes = try { Rr.scenes(p, duid) } catch (_: Exception) { emptyList() }
            act.runOnUiThread {
                busy.dismiss()
                val names = Cfg.ACTIONS.map { it.first }.toMutableList()
                names.add("Rengør bestemt rum (1, 2 eller 3 gange)")
                scenes.forEach { names.add("Rutine: " + it.second) }
                Ui.pick(act, "Hvad skal ske?", names) { w ->
                    val n = Cfg.ACTIONS.size
                    when {
                        w < n -> onDone(Cfg.Slot(Cfg.ACTIONS[w].second, "cmd", Cfg.ACTIONS[w].third))
                        w == n -> pickRoom(act, p, duid, onDone)
                        else -> scenes[w - n - 1].let { onDone(Cfg.Slot(it.second, "scene", it.first.toString())) }
                    }
                }
            }
        }.start()
    }

    private fun pickRoom(act: Activity, p: SharedPreferences, duid: String, onDone: (Cfg.Slot) -> Unit) {
        val busy = AlertDialog.Builder(act).setMessage("Henter rum fra støvsugeren (kan tage lidt tid)...").setCancelable(false).create()
        busy.show()
        Thread {
            val res = try { Rr.rooms(p, duid) } catch (e: Exception) { null }
            act.runOnUiThread {
                busy.dismiss()
                if (res == null || res.isEmpty()) {
                    AlertDialog.Builder(act).setMessage("Kunne ikke hente rum. Støvsugeren skal have et gemt kort, og skal være online.")
                        .setPositiveButton("OK", null).show()
                } else {
                    Ui.pick(act, "Vælg rum", res.map { it.second }) { r ->
                        Ui.pick(act, "Antal gange", listOf("1 gang", "2 gange", "3 gange")) { t ->
                            val times = t + 1
                            val room = res[r]
                            val spec = "app_segment_clean|[{\"segments\":[${room.first}],\"repeat\":$times}]"
                            onDone(Cfg.Slot(room.second + " ×" + times, "cmd", spec))
                        }
                    }
                }
            }
        }.start()
    }
}
