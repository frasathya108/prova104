package it.trackerprezzi.scrape

import java.net.URI
import java.net.URLEncoder

object UrlUtils {
    private val urlRegex = Regex("https?://[^\\s<>\"']+", RegexOption.IGNORE_CASE)
    private val asinRegex = Regex(
        "(?:/dp/|/gp/product/|/gp/aw/d/|/gp/offer-listing/|/exec/obidos/asin/)([A-Z0-9]{10})(?:[/?#]|$)",
        RegexOption.IGNORE_CASE,
    )
    private val amazonHost = Regex("(^|\\.)amazon\\.[a-z.]+$")
    private val trackingParams = setOf(
        "fbclid", "gclid", "gbraid", "wbraid", "msclkid", "dclid", "ref", "ref_", "tag", "srsltid",
        "_ga", "_gl", "mc_cid", "mc_eid", "igshid", "si", "spm", "psc", "smid", "th",
    )
    private val domainLike = Regex("^[\\w-]+(\\.[\\w-]+)+(:\\d+)?(/.*)?$")

    /** Primo link contenuto in un testo (es. "Guarda questo prodotto! https://amzn.eu/d/abc"). */
    fun findUrl(text: String?): String? =
        text?.let { urlRegex.find(it)?.value?.trimEnd('.', ',', ')', ']', '!', '?', ';') }

    /** Quello che l'utente scrive nella barra: un link, un dominio o una ricerca. */
    fun toLoadableUrl(input: String): String? {
        val t = input.trim()
        if (t.isEmpty()) return null
        findUrl(t)?.let { return it }
        if (!t.contains(' ') && domainLike.matches(t)) return "https://$t"
        return "https://www.google.com/search?q=" + URLEncoder.encode(t, "UTF-8")
    }

    /** Rende stabile il link di un prodotto: niente parametri di tracciamento, Amazon ridotto a /dp/ASIN. */
    fun normalize(url: String): String {
        val trimmed = url.trim()
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return trimmed
        val host = uri.host?.lowercase() ?: return trimmed
        if (amazonHost.containsMatchIn(host)) {
            asinRegex.find(uri.rawPath ?: "")?.let { m ->
                val h = if (host.startsWith("m.")) "www." + host.removePrefix("m.") else host
                return "https://$h/dp/${m.groupValues[1].uppercase()}"
            }
        }
        val query = uri.rawQuery
            ?.split('&')
            ?.filter { param ->
                val key = param.substringBefore('=').lowercase()
                key.isNotEmpty() && !key.startsWith("utm_") && key !in trackingParams
            }
            ?.joinToString("&")
        return buildString {
            append(uri.scheme ?: "https").append("://").append(uri.rawAuthority ?: host)
            append(uri.rawPath ?: "")
            if (!query.isNullOrEmpty()) append('?').append(query)
        }
    }

    /** "www.amazon.it" -> "amazon.it" */
    fun storeName(url: String): String {
        val host = runCatching { URI(url.trim()).host }.getOrNull() ?: return url
        return host.lowercase().removePrefix("www.").removePrefix("m.")
    }
}
