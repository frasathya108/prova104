package it.trackerprezzi.scrape

import android.content.Context
import org.json.JSONObject
import org.json.JSONTokener

/** Quello che extract.js ha trovato nella pagina. */
data class ExtractResult(
    val url: String,
    val title: String,
    val priceText: String,
    val machine: Boolean,
    val currency: String,
    val image: String,
    val available: Boolean?,
    val source: String,
    val blocked: Boolean,
    val selectorMissing: Boolean,
) {
    val price: Double? get() = PriceParser.parse(priceText, machine)

    companion object {
        /** evaluateJavascript restituisce il valore codificato in JSON: qui una stringa che contiene a sua volta JSON. */
        fun fromJsResult(raw: String?): ExtractResult? {
            if (raw.isNullOrBlank() || raw == "null") return null
            return runCatching {
                val json = when (val decoded = JSONTokener(raw).nextValue()) {
                    is String -> JSONObject(decoded)
                    is JSONObject -> decoded
                    else -> return null
                }
                ExtractResult(
                    url = json.optString("url"),
                    title = json.optString("title"),
                    priceText = json.optString("price"),
                    machine = json.optBoolean("machine"),
                    currency = json.optString("currency"),
                    image = json.optString("image"),
                    available = if (!json.has("available") || json.isNull("available")) null else json.optBoolean("available"),
                    source = json.optString("source"),
                    blocked = json.optBoolean("blocked"),
                    selectorMissing = json.optBoolean("selectorMissing"),
                )
            }.getOrNull()
        }
    }
}

/** Script JavaScript iniettati nelle pagine (in app/src/main/assets). */
object Scripts {
    private const val PLACEHOLDER = "__SELECTOR__"
    @Volatile private var extractSrc: String? = null
    @Volatile private var pickerSrc: String? = null

    private fun load(context: Context, name: String): String =
        context.assets.open(name).bufferedReader().use { it.readText() }

    fun extract(context: Context, selector: String?): String {
        val src = extractSrc ?: load(context, "extract.js").also { extractSrc = it }
        val arg = if (selector.isNullOrBlank()) "null" else JSONObject.quote(selector)
        val idx = src.lastIndexOf(PLACEHOLDER)
        if (idx < 0) return src
        return src.substring(0, idx) + arg + src.substring(idx + PLACEHOLDER.length)
    }

    fun picker(context: Context): String = pickerSrc ?: load(context, "picker.js").also { pickerSrc = it }

    const val STOP_PICKER = "window.__tpPickerStop && window.__tpPickerStop();"
}
