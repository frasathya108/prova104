package it.trackerprezzi

import it.trackerprezzi.scrape.PriceParser
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Currency
import java.util.Date
import java.util.Locale

object Format {
    private val italian = Locale.ITALY

    fun price(value: Double?, currency: String = "EUR"): String {
        if (value == null) return "—"
        return runCatching {
            val nf = NumberFormat.getCurrencyInstance(italian)
            nf.currency = Currency.getInstance(currency.ifBlank { "EUR" }.uppercase())
            nf.format(value)
        }.getOrElse { String.format(italian, "%.2f %s", value, currency) }
    }

    /** Numero da mettere in un campo di testo modificabile: "89,99" */
    fun plain(value: Double): String = String.format(italian, "%.2f", value)

    fun percent(from: Double, to: Double): String {
        if (from <= 0.0) return ""
        val pct = (to - from) / from * 100
        return String.format(italian, "%+.0f%%", pct)
    }

    fun parseUserPrice(text: String): Double? = PriceParser.parse(text, machine = false)

    fun ago(timestamp: Long?): String {
        if (timestamp == null) return "mai"
        val minutes = (System.currentTimeMillis() - timestamp) / 60_000
        return when {
            minutes < 1 -> "adesso"
            minutes < 60 -> "$minutes min fa"
            minutes < 120 -> "1 ora fa"
            minutes < 24 * 60 -> "${minutes / 60} ore fa"
            minutes < 48 * 60 -> "ieri"
            else -> "${minutes / (24 * 60)} giorni fa"
        }
    }

    fun date(timestamp: Long): String = SimpleDateFormat("d MMM yyyy, HH:mm", italian).format(Date(timestamp))

    fun shortDate(timestamp: Long): String = SimpleDateFormat("d MMM", italian).format(Date(timestamp))

    fun currencySymbol(currency: String): String =
        runCatching { Currency.getInstance(currency.ifBlank { "EUR" }.uppercase()).getSymbol(italian) }.getOrDefault("€")
}
