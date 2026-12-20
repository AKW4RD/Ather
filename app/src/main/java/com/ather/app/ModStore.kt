package com.ather.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Backup(val ns: Ns, val key: String, val original: String?)

data class ModState(
    val enabled: Boolean = false,
    val option: Double? = null,
    val backups: List<Backup> = emptyList()
)

class ModStore(ctx: Context) {
    private val sp = ctx.getSharedPreferences("ather", Context.MODE_PRIVATE)

    private fun obj(name: String) = JSONObject(sp.getString(name, "{}") ?: "{}")

    fun installed(): Map<String, String> {
        val o = obj("installed")
        return o.keys().asSequence().associateWith { o.getString(it) }
    }

    fun install(id: String, raw: String) {
        val o = obj("installed")
        o.put(id, raw)
        sp.edit().putString("installed", o.toString()).commit()
    }

    fun uninstall(id: String) {
        val i = obj("installed"); i.remove(id)
        val s = obj("state"); s.remove(id)
        sp.edit().putString("installed", i.toString()).putString("state", s.toString()).commit()
    }

    fun state(id: String): ModState {
        val s = obj("state").optJSONObject(id) ?: return ModState()
        val arr = s.optJSONArray("backups") ?: JSONArray()
        val backups = (0 until arr.length()).mapNotNull { i ->
            val b = arr.getJSONObject(i)
            val ns = Ns.of(b.getString("ns")) ?: return@mapNotNull null
            Backup(ns, b.getString("key"), if (b.isNull("orig")) null else b.getString("orig"))
        }
        return ModState(
            enabled = s.optBoolean("enabled", false),
            option = if (s.isNull("option")) null else s.getDouble("option"),
            backups = backups
        )
    }

    fun saveState(id: String, st: ModState) {
        val s = obj("state")
        val arr = JSONArray()
        st.backups.forEach {
            arr.put(JSONObject().put("ns", it.ns.id).put("key", it.key)
                .put("orig", it.original ?: JSONObject.NULL))
        }
        s.put(id, JSONObject()
            .put("enabled", st.enabled)
            .put("option", st.option ?: JSONObject.NULL)
            .put("backups", arr))
        sp.edit().putString("state", s.toString()).commit()
    }
}
