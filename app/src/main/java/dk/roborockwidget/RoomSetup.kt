package dk.roborockwidget

import android.app.Activity
import android.app.AlertDialog
import android.content.SharedPreferences

/** Opsætning af en rumknap trin for trin. */
object RoomSetup {
    fun run(act: Activity, p: SharedPreferences, dev: Rr.Dev, onDone: (Cfg.Slot) -> Unit) {
        val busy = AlertDialog.Builder(act, Theme.dialog).setMessage(Lang.tr("Henter rum fra ") + dev.name + " (kan tage lidt tid)...").setCancelable(false).create()
        busy.show()
        Thread {
            val rooms = try { Rr.rooms(p, dev.duid) } catch (e: Exception) { null }
            act.runOnUiThread {
                busy.dismiss()
                if (rooms == null || rooms.isEmpty()) {
                    AlertDialog.Builder(act, Theme.dialog)
                        .setMessage(Lang.tr("Kunne ikke hente rum fra ") + dev.name + ". Støvsugeren skal være online og have et gemt kort med rum.")
                        .setPositiveButton(Lang.tr("OK"), null).show()
                    return@runOnUiThread
                }
                val named = rooms.count { !it.second.startsWith("Rum ") }
                Ui.pickMulti(act, "Vælg rum på ${dev.name} (${rooms.size} rum, $named med navn)", rooms.map { it.second }) { sel ->
                    fun next(times: Int, askTimes: Boolean) {
                        Ui.pick(act, "Skal appen spørge om støvsug, mop eller begge, hver gang du trykker?", listOf("Nej, brug det jeg vælger nu", "Ja, spørg mig først")) { a ->
                            val ask = a == 1
                            val ids = sel.map { rooms[it].first }
                            val names = sel.map { rooms[it].second }
                            if (ask) settings(act, ids, names, times, true, "vac", askTimes, onDone)
                            else Ui.pick(act, "Hvad skal ske i rummet?", listOf("Støvsug", "Mop", "Begge samtidig", "Begge efter hinanden (støvsug først)")) { m ->
                                settings(act, ids, names, times, false, listOf("vac", "mop", "both", "seq")[m], askTimes, onDone)
                            }
                        }
                    }
                    Ui.pick(act, "Skal appen spørge, om rummet skal køre 1 eller 2 gange, hver gang du trykker?", listOf("Nej, jeg vælger antal gange nu", "Ja, spørg mig hver gang (1 eller 2 gange)")) { q ->
                        if (q == 1) next(1, true)
                        else Ui.pick(act, "Antal gange", listOf("1 gang", "2 gange", "3 gange")) { t -> next(t + 1, false) }
                    }
                }
            }
        }.start()
    }

    private fun settings(act: Activity, ids: List<Int>, names: List<String>, times: Int, ask: Boolean, mode: String, askTimes: Boolean, onDone: (Cfg.Slot) -> Unit) {
        val needFan = ask || mode != "mop"
        val needWater = ask || mode != "vac"
        fun finish(fan: Int, water: Int) {
            val spec = RoomSpec.S(ids, names, times, mode, ask, fan, water, askTimes)
            onDone(Cfg.Slot(RoomSpec.label(spec), "room", RoomSpec.encode(spec)))
        }
        fun waterStep(fan: Int) {
            if (!needWater) finish(fan, 0)
            else Ui.pick(act, "Vandmængde til mopning", listOf("Lav", "Mellem", "Høj")) { w -> finish(fan, 201 + w) }
        }
        if (needFan) {
            Ui.pick(act, "Sugestyrke til støvsugning", listOf("Behold støvsugerens indstilling", "Stille", "Balanceret", "Turbo", "Max")) { f ->
                waterStep(if (f == 0) 0 else 100 + f)
            }
        } else waterStep(0)
    }
}
