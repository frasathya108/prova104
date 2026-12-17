package it.trackerprezzi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import it.trackerprezzi.Format
import it.trackerprezzi.data.Product
import it.trackerprezzi.ui.theme.priceDownColor
import it.trackerprezzi.ui.theme.priceUpColor

/** Foto del prodotto su sfondo bianco (quasi tutti i negozi usano foto scontornate). */
@Composable
fun ProductImage(url: String?, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.padding(4.dp),
            )
        } else {
            Text("🏷️", style = MaterialTheme.typography.headlineSmall)
        }
    }
}

/** Variazione rispetto al prezzo di quando il prodotto e' stato aggiunto: "▼ 12%". */
@Composable
fun ChangeBadge(product: Product, modifier: Modifier = Modifier) {
    val from = product.initialPrice ?: return
    val to = product.currentPrice ?: return
    if (from <= 0 || kotlin.math.abs(to - from) < 0.005) return
    val down = to < from
    val color = if (down) priceDownColor() else priceUpColor()
    val pct = kotlin.math.abs((to - from) / from * 100)
    val label = (if (down) "▼ " else "▲ ") + if (pct < 1) "<1%" else "${pct.toInt()}%"
    Surface(
        color = color.copy(alpha = 0.14f),
        contentColor = color,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

fun sourceLabel(source: String, hasSelector: Boolean): String = when {
    hasSelector || source == "selector" -> "Letto dall'elemento che hai toccato"
    source == "heuristic" -> "Trovato in automatico: controlla che sia quello giusto"
    else -> "Rilevato dalla pagina del prodotto"
}

fun statusText(p: Product): String? = when {
    p.available == false -> "Non disponibile"
    p.lastError != null -> "⚠ ${p.lastError}"
    p.targetPrice != null && p.currentPrice != null && p.currentPrice <= p.targetPrice ->
        "🎯 Sotto il tuo obiettivo (${Format.price(p.targetPrice, p.currency)})"
    p.targetPrice != null -> "Obiettivo: ${Format.price(p.targetPrice, p.currency)}"
    p.currentPrice != null && p.lowestPrice != null && p.highestPrice != null &&
        p.highestPrice > p.lowestPrice && p.currentPrice <= p.lowestPrice + 0.001 -> "⭐ Minimo storico"
    else -> null
}
