package it.trackerprezzi.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.trackerprezzi.Format
import it.trackerprezzi.data.PricePoint
import it.trackerprezzi.data.Product
import it.trackerprezzi.ui.theme.priceDownColor
import it.trackerprezzi.ui.theme.priceUpColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(vm: TrackerViewModel, id: Long, onBack: () -> Unit, onOpenBrowser: (String) -> Unit) {
    val productFlow = remember(id) { vm.product(id) }
    val pointsFlow = remember(id) { vm.points(id) }
    val product by productFlow.collectAsStateWithLifecycle(initialValue = null)
    val points by pointsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    val p = product
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(p?.store.orEmpty()) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Indietro") }
                },
                actions = {
                    if (p != null) {
                        IconButton(onClick = { renaming = true }) { Icon(Icons.Default.Edit, contentDescription = "Rinomina") }
                        IconButton(onClick = {
                            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "${p.title}\n${p.url}")
                            context.startActivity(Intent.createChooser(send, null))
                        }) { Icon(Icons.Default.Share, contentDescription = "Condividi") }
                        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, contentDescription = "Smetti di seguire") }
                    }
                },
            )
        },
    ) { pad ->
        if (p == null) {
            Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Header(p)
            PriceCard(p, checking = vm.checkingId == p.id, onCheck = { vm.checkOne(p.id) }, onOpenPage = { onOpenBrowser(p.url) }, onOpenExternal = {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(p.url)))
                } catch (e: ActivityNotFoundException) { /* nessun browser installato */ }
            })
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Andamento del prezzo", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(12.dp))
                    if (points.size >= 2) {
                        PriceChart(points, p.currency, Modifier.fillMaxWidth().height(200.dp))
                    } else {
                        Text(
                            "Il grafico si riempie man mano che il prezzo cambia. Per ora è sempre ${Format.price(p.currentPrice, p.currency)}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Stat("Minimo", Format.price(p.lowestPrice, p.currency))
                        Stat("Massimo", Format.price(p.highestPrice, p.currency))
                        Stat("Quando l'hai aggiunto", Format.price(p.initialPrice, p.currency))
                    }
                }
            }
            AlertCard(vm, p)
            if (points.size >= 2) History(points, p.currency)
        }
    }

    if (confirmDelete && p != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Smettere di seguire?") },
            text = { Text("\"${p.title}\" e il suo storico dei prezzi verranno eliminati.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.delete(p.id)
                    onBack()
                }) { Text("Elimina") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annulla") } },
        )
    }

    if (renaming && p != null) {
        var name by remember { mutableStateOf(p.title) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Rinomina") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, maxLines = 3, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(onClick = {
                    vm.rename(p.id, name)
                    renaming = false
                }) { Text("Salva") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Annulla") } },
        )
    }
}

@Composable
private fun Header(p: Product) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ProductImage(p.imageUrl, Modifier.size(96.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(p.title, style = MaterialTheme.typography.titleMedium, maxLines = 5)
            Text("Seguito dal ${Format.shortDate(p.addedAt)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PriceCard(p: Product, checking: Boolean, onCheck: () -> Unit, onOpenPage: () -> Unit, onOpenExternal: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Format.price(p.currentPrice, p.currency), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(12.dp))
                ChangeBadge(p)
            }
            val prev = p.previousPrice
            val cur = p.currentPrice
            if (prev != null && cur != null && p.lastChange != null) {
                val down = cur < prev
                Text(
                    (if (down) "Sceso" else "Salito") + " da ${Format.price(prev, p.currency)} · ${Format.ago(p.lastChange)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (down) priceDownColor() else priceUpColor(),
                )
            }
            when (p.available) {
                false -> Text("Non disponibile", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                true -> Text("Disponibile", color = priceDownColor(), style = MaterialTheme.typography.bodyMedium)
                null -> Unit
            }
            Text("Controllato ${Format.ago(p.lastChecked)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            p.lastError?.let {
                Spacer(Modifier.height(4.dp))
                Text("⚠ $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onCheck, enabled = !checking) {
                    if (checking) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Controllo…")
                    } else {
                        Text("Controlla ora")
                    }
                }
                FilledTonalButton(onClick = onOpenPage) { Text("Apri pagina") }
            }
            TextButton(onClick = onOpenExternal) { Text("Apri nel browser del telefono") }
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun AlertCard(vm: TrackerViewModel, p: Product) {
    val focus = LocalFocusManager.current
    var targetText by remember(p.id) { mutableStateOf(p.targetPrice?.let { Format.plain(it) } ?: "") }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Avvisi", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Notifiche per questo prodotto", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Switch(checked = p.notify, onCheckedChange = { vm.setNotify(p.id, it) })
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it },
                    label = { Text("Prezzo obiettivo") },
                    suffix = { Text(Format.currencySymbol(p.currency)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = {
                    val value = Format.parseUserPrice(targetText)
                    vm.setTarget(p.id, value)
                    targetText = value?.let { Format.plain(it) } ?: ""
                    focus.clearFocus()
                }) { Text("Salva") }
            }
            Text(
                if (p.targetPrice == null) "Ti avviso quando il prezzo scende sotto questa cifra."
                else "Ti avviso quando scende a ${Format.price(p.targetPrice, p.currency)} o meno.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (p.selector != null) {
                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Il prezzo viene letto dall'elemento che hai toccato sulla pagina.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { vm.clearSelector(p.id) }) { Text("Torna automatico") }
                }
            }
        }
    }
}

@Composable
private fun History(points: List<PricePoint>, currency: String) {
    val rows = points.sortedByDescending { it.timestamp }.take(20)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Cambi di prezzo", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            rows.forEachIndexed { i, pt ->
                val older = rows.getOrNull(i + 1)
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(Format.date(pt.timestamp), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    if (pt.available == false) {
                        Text("non disp. ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                    if (older != null && kotlin.math.abs(older.price - pt.price) >= 0.005) {
                        val down = pt.price < older.price
                        Text(
                            Format.percent(older.price, pt.price) + "  ",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (down) priceDownColor() else priceUpColor(),
                        )
                    }
                    Text(Format.price(pt.price, currency), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
                if (i < rows.lastIndex) HorizontalDivider()
            }
        }
    }
}
