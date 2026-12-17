package it.trackerprezzi.ui

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import it.trackerprezzi.data.NotifyMode
import android.provider.Settings as AndroidSettings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: TrackerViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    var interval by remember { mutableIntStateOf(vm.settings.intervalHours) }
    var mode by remember { mutableStateOf(vm.settings.notifyMode) }
    var restock by remember { mutableStateOf(vm.settings.notifyRestock) }
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Impostazioni") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Indietro") }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Section("Controllo automatico dei prezzi")
            listOf(1 to "Ogni ora", 3 to "Ogni 3 ore", 6 to "Ogni 6 ore", 12 to "Ogni 12 ore", 24 to "Una volta al giorno").forEach { (h, label) ->
                Choice(label, selected = interval == h) {
                    interval = h
                    vm.setInterval(h)
                }
            }
            Hint("Android può ritardare i controlli quando il telefono è in risparmio energetico o senza connessione.")

            Section("Notifiche")
            Choice("A ogni ribasso", selected = mode == NotifyMode.EVERY_DROP) {
                mode = NotifyMode.EVERY_DROP
                vm.setNotifyMode(mode)
            }
            Choice("Solo quando arriva al mio prezzo obiettivo", selected = mode == NotifyMode.TARGET_ONLY) {
                mode = NotifyMode.TARGET_ONLY
                vm.setNotifyMode(mode)
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Avvisami quando un prodotto torna disponibile", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = restock, onCheckedChange = {
                    restock = it
                    vm.setNotifyRestock(it)
                })
            }
            OutlinedButton(onClick = {
                context.startActivity(
                    Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName)
                )
            }) { Text("Impostazioni notifiche di Android") }

            Section("Se le notifiche non arrivano")
            Hint(
                "Su alcuni telefoni (Xiaomi, Huawei, Oppo, Samsung…) il risparmio batteria ferma le app in background. " +
                    "Togli le restrizioni di batteria per Tracker Prezzi: i controlli partiranno puntuali."
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = {
                runCatching { context.startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            }) { Text("Apri impostazioni batteria") }

            Section("Info")
            Hint(
                "Tracker Prezzi $version · tutto resta sul tuo telefono: nessun account, nessun server. " +
                    "I prezzi vengono letti aprendo la pagina del prodotto, come faresti tu."
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 20.dp, bottom = 4.dp),
    )
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 8.dp))
    }
}
