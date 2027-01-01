package dk.roborockwidget

import android.content.SharedPreferences

/** Hvilke rum der kan vælges under "Flere rum". Som udgangspunkt alle rum med navn. */
object MultiRooms {
    fun isNamed(name: String) = name.isNotBlank() && !Regex("^Rum \\d+$").matches(name.trim())

    private fun set(p: SharedPreferences, key: String, duid: String): MutableSet<Int> =
        (p.getString(key + duid, "") ?: "").split(",").mapNotNull { it.toIntOrNull() }.toMutableSet()

    fun allowed(p: SharedPreferences, duid: String, id: Int, name: String): Boolean {
        if (id in set(p, "multi_off_", duid)) return false
        if (id in set(p, "multi_on_", duid)) return true
        return isNamed(name)
    }

    fun filter(p: SharedPreferences, duid: String, rooms: List<Pair<Int, String>>) = rooms.filter { allowed(p, duid, it.first, it.second) }

    fun save(p: SharedPreferences, duid: String, rooms: List<Pair<Int, String>>, checked: List<Boolean>) {
        val off = set(p, "multi_off_", duid); val on = set(p, "multi_on_", duid)
        rooms.forEachIndexed { i, r ->
            if (checked[i]) { on.add(r.first); off.remove(r.first) } else { off.add(r.first); on.remove(r.first) }
        }
        p.edit().putString("multi_off_$duid", off.joinToString(",")).putString("multi_on_$duid", on.joinToString(",")).apply()
    }
}
