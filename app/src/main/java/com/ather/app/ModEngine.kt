package com.ather.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings

class ModEngine(private val ctx: Context, private val store: ModStore) {

    fun hasSystem(): Boolean = Settings.System.canWrite(ctx)

    fun hasSecure(): Boolean =
        ctx.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    private fun read(ns: Ns, key: String): String? {
        val cr = ctx.contentResolver
        return when (ns) {
            Ns.SYSTEM -> Settings.System.getString(cr, key)
            Ns.GLOBAL -> Settings.Global.getString(cr, key)
            Ns.SECURE -> Settings.Secure.getString(cr, key)
        }
    }

    private fun write(ns: Ns, key: String, value: String): Boolean {
        val cr = ctx.contentResolver
        return try {
            when (ns) {
                Ns.SYSTEM -> Settings.System.putString(cr, key, value)
                Ns.GLOBAL -> Settings.Global.putString(cr, key, value)
                Ns.SECURE -> Settings.Secure.putString(cr, key, value)
            }
        } catch (e: SecurityException) {
            false
        }
    }

    private fun permissionProblem(mod: Mod): String? {
        if (mod.actions.any { it.ns == Ns.SYSTEM } && !hasSystem())
            return "Allow 'Modify system settings' for Ather in the Setup tab first."
        if (mod.needsSecure && !hasSecure())
            return "This mod needs the adb-granted secure-settings permission (see Setup tab)."
        return null
    }

    private fun restore(mod: Mod, b: Backup): Boolean {
        val fallback = mod.actions.firstOrNull { it.ns == b.ns && it.key == b.key }?.fallback
        val target = b.original ?: fallback ?: return true // nothing known to restore to
        return write(b.ns, b.key, target)
    }

    fun enable(mod: Mod, option: Double?, claimedByOthers: Set<String>): Result<Unit> {
        permissionProblem(mod)?.let { return Result.failure(IllegalStateException(it)) }
        mod.actions.firstOrNull { it.id in claimedByOthers }?.let {
            return Result.failure(IllegalStateException("${it.key} is already controlled by another enabled mod."))
        }
        val backups = mod.actions.map { Backup(it.ns, it.key, read(it.ns, it.key)) }
        val done = mutableListOf<Backup>()
        for ((i, a) in mod.actions.withIndex()) {
            if (!write(a.ns, a.key, mod.resolve(a, option))) {
                done.forEach { restore(mod, it) }
                return Result.failure(IllegalStateException("Android refused the write to ${a.key}; changes rolled back."))
            }
            done += backups[i]
        }
        store.saveState(mod.id, ModState(true, option, backups))
        return Result.success(Unit)
    }

    fun disable(mod: Mod): Result<Unit> {
        val st = store.state(mod.id)
        val failed = st.backups.filter { !restore(mod, it) }
        if (failed.isNotEmpty())
            return Result.failure(IllegalStateException("Could not restore ${failed.joinToString { it.key }}. Mod left enabled."))
        store.saveState(mod.id, ModState(false, st.option, emptyList()))
        return Result.success(Unit)
    }

    fun updateOption(mod: Mod, option: Double): Result<Unit> {
        val st = store.state(mod.id)
        if (!st.enabled) {
            store.saveState(mod.id, st.copy(option = option))
            return Result.success(Unit)
        }
        for (a in mod.actions.filter { it.value == ModParser.TEMPLATE }) {
            if (!write(a.ns, a.key, mod.resolve(a, option)))
                return Result.failure(IllegalStateException("Android refused the write to ${a.key}."))
        }
        store.saveState(mod.id, st.copy(option = option))
        return Result.success(Unit)
    }
}
