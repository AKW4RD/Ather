package com.ather.app

import org.json.JSONObject
import java.util.Locale

enum class Ns(val id: String) {
    SYSTEM("system"), GLOBAL("global"), SECURE("secure");

    companion object {
        fun of(s: String): Ns? = values().firstOrNull { it.id == s }
    }
}

data class Action(val ns: Ns, val key: String, val value: String, val fallback: String?) {
    val id: String get() = "${ns.id}:$key"
}

data class Option(
    val label: String,
    val min: Double,
    val max: Double,
    val default: Double,
    val unit: String,
    val decimals: Int,
    val writeDecimals: Int,
    val scale: Double
)

data class Mod(
    val id: String,
    val name: String,
    val author: String,
    val version: String,
    val description: String,
    val actions: List<Action>,
    val option: Option?
) {
    val needsSecure: Boolean get() = actions.any { it.ns != Ns.SYSTEM }

    fun resolve(a: Action, chosen: Double?): String {
        if (a.value != ModParser.TEMPLATE) return a.value
        val o = option ?: error("mod ${id} has a template value but no option")
        val v = (chosen ?: o.default).coerceIn(o.min, o.max) * o.scale
        return if (o.writeDecimals == 0) Math.round(v).toString()
        else String.format(Locale.US, "%.${o.writeDecimals}f", v)
    }
}

object ModParser {
    const val TEMPLATE = "{value}"
    private val ID = Regex("^[a-z0-9][a-z0-9-]{2,47}$")
    private val VALUE = Regex("^[A-Za-z0-9_.-]{1,16}$")

    // Only these settings can ever be written by a mod, including imported ones.
    private val ALLOWED = setOf(
        "global:window_animation_scale",
        "global:transition_animation_scale",
        "global:animator_duration_scale",
        "system:font_scale",
        "system:screen_off_timeout",
        "system:show_touches",
        "system:pointer_location",
        "system:haptic_feedback_enabled",
        "system:sound_effects_enabled",
        "secure:long_press_timeout"
    )

    fun parse(text: String): Result<Mod> = runCatching {
        require(text.length <= 65536) { "mod file too large" }
        val o = JSONObject(text)
        val id = o.getString("id")
        require(ID.matches(id)) { "bad id" }
        val name = o.getString("name").trim()
        require(name.length in 1..40) { "bad name" }
        val author = o.getString("author").trim()
        require(author.length in 1..40) { "bad author" }
        val version = o.getString("version").trim()
        require(version.length in 1..16) { "bad version" }
        val description = o.getString("description").trim()
        require(description.length in 1..400) { "bad description" }
        val option = o.optJSONObject("option")?.let { parseOption(it) }
        val arr = o.getJSONArray("actions")
        require(arr.length() in 1..8) { "actions must hold 1 to 8 entries" }
        val actions = (0 until arr.length()).map { i ->
            val a = arr.getJSONObject(i)
            val ns = Ns.of(a.getString("ns")) ?: throw IllegalArgumentException("unknown namespace")
            val key = a.getString("key")
            require("${ns.id}:$key" in ALLOWED) { "setting $key is not supported by Ather" }
            val value = a.getString("value")
            require((value == TEMPLATE && option != null) || VALUE.matches(value)) { "bad value for $key" }
            val fallback = if (a.has("fallback")) a.getString("fallback") else null
            require(fallback == null || VALUE.matches(fallback)) { "bad fallback for $key" }
            Action(ns, key, value, fallback)
        }
        require(actions.map { it.id }.toSet().size == actions.size) { "duplicate setting in actions" }
        Mod(id, name, author, version, description, actions, option)
    }

    private fun parseOption(o: JSONObject): Option {
        val label = o.getString("label").trim()
        require(label.length in 1..40) { "bad option label" }
        val min = o.getDouble("min")
        val max = o.getDouble("max")
        val def = o.getDouble("default")
        require(min.isFinite() && max.isFinite() && def.isFinite()) { "option numbers must be finite" }
        require(min < max && def in min..max) { "option range is invalid" }
        val unit = o.optString("unit", "")
        require(unit.length <= 8) { "bad unit" }
        val decimals = o.optInt("decimals", 0)
        val writeDecimals = o.optInt("writeDecimals", 0)
        require(decimals in 0..4 && writeDecimals in 0..4) { "bad decimals" }
        val scale = o.optDouble("scale", 1.0)
        require(scale.isFinite() && scale > 0.0) { "bad scale" }
        return Option(label, min, max, def, unit, decimals, writeDecimals, scale)
    }
}
