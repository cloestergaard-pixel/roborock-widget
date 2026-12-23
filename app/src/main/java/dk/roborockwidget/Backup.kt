package dk.roborockwidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** Eksport og import af hele opsætningen, så en anden telefon kan blive klar med det samme. */
object Backup {
    private val LOGIN = setOf("u", "s", "h", "k", "mqtt", "api", "homeid", "email", "country", "cc", "base", "devices")
    private val SKIP_PREFIX = listOf("w_", "act_", "pg_", "st_", "lastclean_", "tpl_", "ws_", "err_", "tank_", "wat_", "plan_", "mon_", "evlog", "preset_id", "plan_ts_", "boot_try")
    private val SKIP = setOf("locked", "lockpin", "tpl_count")

    fun locked(p: SharedPreferences) = p.getBoolean("locked", false)

    fun templates(p: SharedPreferences): List<String> {
        val n = p.getInt("tpl_count", 0)
        return (0 until n).mapNotNull { p.getString("tpl_$it", null) }
    }

    fun templateName(json: String, i: Int): String = try {
        val o = JSONObject(json)
        val t = o.optString("title", "")
        if (t.isNotBlank()) t else {
            val ra = o.optJSONArray("robots")
            val g = ra?.optJSONObject(0)?.optJSONArray("groups")?.optJSONObject(0)?.optString("title", "") ?: ""
            if (g.isNotBlank()) g else "Widget ${i + 1}"
        }
    } catch (_: Exception) { "Widget ${i + 1}" }

    private fun widgetIds(ctx: Context): List<Int> = try {
        AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, RoborockWidget::class.java)).sorted()
    } catch (_: Exception) { emptyList() }

    /** Færdig opsætning bygget ind i selve appen (assets/preset.json): hentes automatisk første gang. */
    private fun presetText(ctx: Context): String? = try { ctx.assets.open("preset.json").use { String(it.readBytes()) } } catch (_: Exception) { null }

    /** Er der en færdig opsætning i filen, som endnu ikke er hentet eller afvist? */
    fun presetPending(ctx: Context, p: SharedPreferences): Boolean {
        val txt = presetText(ctx) ?: return false
        return p.getString("preset_id", "") != txt.hashCode().toString()
    }

    /** På en ny telefon hentes opsætningen automatisk. Findes der allerede widgets, spørges brugeren først. */
    fun applyPreset(ctx: Context, force: Boolean = false) {
        val txt = presetText(ctx) ?: return
        val p = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE)
        val id = txt.hashCode().toString()
        if (p.getString("preset_id", "") == id) return
        if (!force && p.all.keys.any { it.startsWith("w_") }) return
        import(ctx, p, txt)
        p.edit().putString("preset_id", id).apply()
    }

    fun declinePreset(ctx: Context) {
        val txt = presetText(ctx) ?: return
        ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE).edit().putString("preset_id", txt.hashCode().toString()).apply()
    }

    fun export(ctx: Context, p: SharedPreferences, withLogin: Boolean, pin: String?): String {
        val prefs = JSONObject()
        for ((k, v) in p.all) {
            if (SKIP_PREFIX.any { k.startsWith(it) } || k in SKIP) continue
            if (!withLogin && k in LOGIN) continue
            val e = JSONObject()
            when (v) {
                is Boolean -> e.put("t", "b").put("v", v)
                is Int -> e.put("t", "i").put("v", v)
                is Long -> e.put("t", "l").put("v", v)
                is Float -> e.put("t", "f").put("v", v.toDouble())
                is String -> e.put("t", "s").put("v", v)
                else -> continue
            }
            prefs.put(k, e)
        }
        val widgets = JSONArray()
        val ids = (p.all.keys.filter { it.startsWith("w_") }.mapNotNull { it.removePrefix("w_").toIntOrNull() }).sorted()
        ids.forEach { id -> p.getString("w_$id", null)?.let { widgets.put(it) } }
        // er der kun skabeloner (importeret tidligere), tages de med
        if (widgets.length() == 0) templates(p).forEach { widgets.put(it) }
        return JSONObject().put("app", "roborock-widget").put("v", 1).put("login", withLogin)
            .put("prefs", prefs).put("widgets", widgets).put("pin", pin ?: "").toString()
    }

    /** Importerer. Returnerer en besked til brugeren. */
    fun import(ctx: Context, p: SharedPreferences, text: String): String {
        val o = try { JSONObject(text) } catch (_: Exception) { return "Det er ikke en gyldig opsætningsfil." }
        if (o.optString("app") != "roborock-widget") return "Det er ikke en opsætningsfil fra Roborock-appen."
        val prefs = o.optJSONObject("prefs") ?: return "Filen er tom."
        val widgets = o.optJSONArray("widgets") ?: JSONArray()
        val fileHasLogin = o.optBoolean("login", false)
        val e = p.edit()
        for (k in p.all.keys.toList()) {
            val keep = (!fileHasLogin && k in LOGIN)
            if (!keep) e.remove(k)
        }
        for (k in prefs.keys()) {
            if (!fileHasLogin && k in LOGIN) continue
            val x = prefs.optJSONObject(k) ?: continue
            when (x.optString("t")) {
                "b" -> e.putBoolean(k, x.optBoolean("v"))
                "i" -> e.putInt(k, x.optInt("v"))
                "l" -> e.putLong(k, x.optLong("v"))
                "f" -> e.putFloat(k, x.optDouble("v").toFloat())
                "s" -> e.putString(k, x.optString("v"))
            }
        }
        val tpl = (0 until widgets.length()).map { widgets.getString(it) }
        e.putInt("tpl_count", tpl.size)
        tpl.forEachIndexed { i, t -> e.putString("tpl_$i", t) }
        val ids = widgetIds(ctx)
        if (tpl.isNotEmpty()) ids.forEachIndexed { i, id -> e.putString("w_$id", tpl[i % tpl.size]) }
        val pin = o.optString("pin", "")
        if (pin.isNotEmpty()) e.putBoolean("locked", true)
        e.putBoolean("wizard_done", true).putBoolean("theme_v2", true)
        e.apply()
        try { Lang.init(ctx); Theme.init(ctx); Monitor.schedule(ctx) } catch (_: Throwable) {}
        StatusLine.refreshWidgets(ctx)
        return "Opsætningen er hentet" + (if (tpl.isNotEmpty()) " (${tpl.size} widget" + (if (tpl.size == 1) "" else "s") + ")." else ".") +
            (if (!fileHasLogin) " Du skal selv logge ind." else "") +
            (if (tpl.isNotEmpty()) " Tilføj nu en widget fra hjemmeskærmen, så vælger du en færdig." else "")
    }
}
