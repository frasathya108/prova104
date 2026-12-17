package it.trackerprezzi.scrape

/**
 * Trasforma un prezzo scritto in qualsiasi formato in un numero:
 * "1.299,00 €", "€1,299.00", "29,99€", "1.299", "12.99", "350".
 * [machine] = il valore viene da dati strutturati (JSON-LD, meta) dove il punto e' sempre il decimale.
 */
object PriceParser {
    fun parse(raw: String?, machine: Boolean = false): Double? {
        if (raw.isNullOrBlank()) return null
        val s = raw.replace(Regex("[^0-9.,]"), "").trim('.', ',')
        if (s.isEmpty()) return null
        if (machine && !s.contains(',')) return s.toDoubleOrNull()?.takeIf { valid(it) }

        val lastDot = s.lastIndexOf('.')
        val lastComma = s.lastIndexOf(',')
        val normalized = when {
            lastDot >= 0 && lastComma >= 0 -> {
                val decimal = if (lastDot > lastComma) '.' else ','
                val thousands = if (decimal == '.') "," else "."
                s.replace(thousands, "").replace(decimal, '.')
            }
            lastComma >= 0 -> singleSeparator(s, ',')
            lastDot >= 0 -> singleSeparator(s, '.')
            else -> s
        }
        return normalized.toDoubleOrNull()?.takeIf { valid(it) }
    }

    private fun valid(v: Double) = v > 0 && v < 100_000_000

    private fun singleSeparator(s: String, sep: Char): String {
        val parts = s.split(sep)
        val last = parts.last()
        return when {
            // "29,99" / "12.5": separatore decimale
            last.length in 1..2 -> parts.dropLast(1).joinToString("") + "." + last
            // "1.299" / "1,299,000": separatore delle migliaia
            parts.drop(1).all { it.length == 3 } -> parts.joinToString("")
            else -> parts.first() + "." + parts.drop(1).joinToString("")
        }
    }
}
