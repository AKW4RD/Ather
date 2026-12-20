package com.ather.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val vm: AtherViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AtherTheme { AtherApp(vm) } }
    }

    override fun onResume() {
        super.onResume()
        vm.refresh()
    }
}

@Composable
fun AtherTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFFCCFF00),
            onPrimary = Color(0xFF111111),
            secondary = Color(0xFF4CFF00),
            tertiary = Color(0xFFFF1A1A),
            background = Color(0xFF1B1B1B),
            surface = Color(0xFF1B1B1B),
            surfaceVariant = Color(0xFF2A2A2A),
            onSurfaceVariant = Color(0xFFBDBDBD),
            surfaceContainer = Color(0xFF242424)
        ),
        content = content
    )
}

@Composable
fun AtherApp(vm: AtherViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) {
        vm.message?.let { snack.showSnackbar(it); vm.message = null }
    }
    val titles = listOf("Mods", "Explore", "Setup")
    val glyphs = listOf("◉", "✦", "⚙")
    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            NavigationBar {
                titles.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Text(glyphs[i]) },
                        label = { Text(t) }
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> ModsTab(vm)
                1 -> ExploreTab(vm)
                else -> SetupTab(vm)
            }
        }
    }
}

@Composable
fun Header(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
}

@Composable
fun ModsTab(vm: AtherViewModel) {
    if (vm.installed.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text("No mods installed yet. Open Explore to add one.", textAlign = TextAlign.Center)
        }
        return
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Header("Installed mods") }
        items(vm.installed, key = { it.mod.id }) { ModCard(it, vm) }
    }
}

@Composable
fun ModCard(e: Entry, vm: AtherViewModel) {
    val m = e.mod
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(m.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "v${m.version} · ${m.author}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = e.state.enabled, onCheckedChange = { vm.setEnabled(e, it) })
            }
            Spacer(Modifier.height(8.dp))
            Text(m.description, style = MaterialTheme.typography.bodyMedium)
            m.option?.let { o ->
                var v by remember(m.id) {
                    mutableFloatStateOf((e.state.option ?: o.default).toFloat())
                }
                Spacer(Modifier.height(8.dp))
                Text("${o.label}: ${String.format(Locale.US, "%.${o.decimals}f", v)}${o.unit}")
                Slider(
                    value = v,
                    onValueChange = { v = it },
                    valueRange = o.min.toFloat()..o.max.toFloat(),
                    onValueChangeFinished = { vm.setOption(e, v.toDouble()) }
                )
            }
            TextButton(onClick = { vm.uninstall(e) }) { Text("Uninstall") }
        }
    }
}

@Composable
fun ExploreTab(vm: AtherViewModel) {
    var input by rememberSaveable { mutableStateOf("") }
    val have = vm.installed.map { it.mod.id }.toSet()
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Header("Import a mod")
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("https:// link or mod JSON") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
                Button(onClick = { vm.preview(input) }, enabled = !vm.busy && input.isNotBlank()) {
                    Text(if (vm.busy) "Fetching…" else "Preview")
                }
            }
        }
        vm.pending?.let { p -> item { PreviewCard(p, vm) } }
        item { Header("Bundled catalog") }
        items(vm.catalog, key = { it.mod.id }) { s -> CatalogCard(s, s.mod.id in have, vm) }
    }
}

@Composable
fun ChangeList(m: Mod) {
    m.actions.forEach {
        Text(
            "${it.ns.id}  ${it.key} = ${it.value}",
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
fun PreviewCard(p: Source, vm: AtherViewModel) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Review before installing", color = MaterialTheme.colorScheme.tertiary)
            Text(p.mod.name, style = MaterialTheme.typography.titleMedium)
            Text("by ${p.mod.author}", style = MaterialTheme.typography.bodySmall)
            Text(p.mod.description)
            Text("This mod would change:")
            ChangeList(p.mod)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.install(p); vm.pending = null }) { Text("Install") }
                TextButton(onClick = { vm.pending = null }) { Text("Dismiss") }
            }
        }
    }
}

@Composable
fun CatalogCard(s: Source, installed: Boolean, vm: AtherViewModel) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(s.mod.name, style = MaterialTheme.typography.titleMedium)
            Text(s.mod.description)
            Text(
                if (s.mod.needsSecure) "Needs the adb-granted permission"
                else "Needs 'Modify system settings'",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = { vm.install(s) }, enabled = !installed) {
                Text(if (installed) "Installed" else "Install")
            }
        }
    }
}

@Composable
fun StatusRow(label: String, ok: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (ok) "●" else "○", color = if (ok) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary)
        Text("$label: ${if (ok) "granted" else "not granted"}")
    }
}

@Composable
fun SetupTab(vm: AtherViewModel) {
    val ctx = LocalContext.current
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Header("Permissions")
        StatusRow("Modify system settings", vm.canSystem)
        Button(onClick = {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}"))
            )
        }) { Text("Open the permission screen") }
        StatusRow("Secure and global settings", vm.canSecure)
        Text("Grant it once from a computer with USB debugging on:")
        SelectionContainer {
            Text(
                "adb shell pm grant com.ather.app android.permission.WRITE_SECURE_SETTINGS",
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Header("Limits")
        Text(
            "Ather changes Android system settings and restores your original values when a mod is switched off. " +
                "It cannot hook or modify other apps; that needs root and an Xposed-style framework."
        )
    }
}
