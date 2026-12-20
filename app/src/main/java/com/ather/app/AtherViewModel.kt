package com.ather.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

class Source(val mod: Mod, val raw: String)
class Entry(val mod: Mod, val state: ModState)

class AtherViewModel(app: Application) : AndroidViewModel(app) {
    private val store = ModStore(app)
    private val engine = ModEngine(app, store)

    var installed by mutableStateOf<List<Entry>>(emptyList()); private set
    var catalog by mutableStateOf<List<Source>>(emptyList()); private set
    var canSystem by mutableStateOf(false); private set
    var canSecure by mutableStateOf(false); private set
    var busy by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null)
    var pending by mutableStateOf<Source?>(null)

    init {
        catalog = loadCatalog()
        refresh()
    }

    private fun loadCatalog(): List<Source> {
        val am = getApplication<Application>().assets
        return (am.list("mods") ?: emptyArray()).sorted().mapNotNull { f ->
            runCatching {
                val raw = am.open("mods/$f").bufferedReader().use { it.readText() }
                Source(ModParser.parse(raw).getOrThrow(), raw)
            }.getOrNull()
        }
    }

    fun refresh() {
        canSystem = engine.hasSystem()
        canSecure = engine.hasSecure()
        installed = store.installed().values
            .mapNotNull { ModParser.parse(it).getOrNull() }
            .sortedBy { it.name }
            .map { Entry(it, store.state(it.id)) }
    }

    private fun claimedByOthers(id: String): Set<String> =
        installed.filter { it.mod.id != id && it.state.enabled }
            .flatMap { e -> e.mod.actions.map { it.id } }.toSet()

    fun setEnabled(e: Entry, on: Boolean) {
        val r = if (on) engine.enable(e.mod, e.state.option, claimedByOthers(e.mod.id)) else engine.disable(e.mod)
        r.onFailure { message = it.message }
        refresh()
    }

    fun setOption(e: Entry, value: Double) {
        engine.updateOption(e.mod, value).onFailure { message = it.message }
        refresh()
    }

    fun install(src: Source) {
        if (installed.any { it.mod.id == src.mod.id }) {
            message = "${src.mod.name} is already installed. Uninstall it first to replace it."
            return
        }
        store.install(src.mod.id, src.raw)
        refresh()
    }

    fun uninstall(e: Entry) {
        if (e.state.enabled) {
            val r = engine.disable(e.mod)
            if (r.isFailure) { message = r.exceptionOrNull()?.message; return }
        }
        store.uninstall(e.mod.id)
        refresh()
    }

    fun preview(input: String) {
        val t = input.trim()
        if (t.startsWith("{")) { showPending(t); return }
        viewModelScope.launch {
            busy = true
            val r = withContext(Dispatchers.IO) { runCatching { fetch(t) } }
            busy = false
            r.onSuccess { showPending(it) }.onFailure { message = "Download failed: ${it.message}" }
        }
    }

    private fun showPending(raw: String) {
        ModParser.parse(raw)
            .onSuccess { pending = Source(it, raw) }
            .onFailure { message = "Invalid mod: ${it.message}" }
    }

    private fun fetch(url: String): String {
        val u = URL(url)
        require(u.protocol == "https") { "only https links are allowed" }
        val c = u.openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.instanceFollowRedirects = false
        try {
            require(c.responseCode == 200) { "server answered ${c.responseCode}" }
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            var total = 0
            c.inputStream.use { s ->
                while (true) {
                    val n = s.read(buf)
                    if (n < 0) break
                    total += n
                    require(total <= 65536) { "file larger than 64 KB" }
                    out.write(buf, 0, n)
                }
            }
            return out.toString(Charsets.UTF_8.name())
        } finally {
            c.disconnect()
        }
    }
}
