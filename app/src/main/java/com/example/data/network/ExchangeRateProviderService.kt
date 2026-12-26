package com.example.data.network

import com.example.domain.ProviderAdapterType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class FetchedRateQuote(
    val currencyCode: String,
    val buyRate: Double,
    val sellRate: Double
)

data class ProviderFetchResult(
    val success: Boolean,
    val quotes: List<FetchedRateQuote> = emptyList(),
    val providerTimestampText: String? = null,
    val sourceLabel: String,
    val rawSnippet: String? = null,
    val errorMessage: String? = null,
    val httpCode: Int? = null,
    val latencyMs: Long = 0L
)

/**
 * Adapter interface supporting multiple exchange rate API JSON schemas.
 * Never fabricates missing buy/sell rates.
 */
interface RateProviderAdapter {
    val type: ProviderAdapterType
    fun parse(jsonBody: String): Pair<List<FetchedRateQuote>, String?>
}

class StandardNestedRatesAdapter(
    override val type: ProviderAdapterType = ProviderAdapterType.STANDARD_NESTED_RATES
) : RateProviderAdapter {
    override fun parse(jsonBody: String): Pair<List<FetchedRateQuote>, String?> {
        val root = JSONObject(jsonBody)
        val timestamp = listOf("updated_at", "timestamp", "date", "last_updated", "rate_date", "as_of")
            .firstNotNullOfOrNull { key ->
                root.optString(key, "").takeIf { it.isNotBlank() && it != "null" }
            }
        val ratesObj = root.optJSONObject("rates") ?: root.optJSONObject("data") ?: root
        val quotes = mutableListOf<FetchedRateQuote>()
        val keys = ratesObj.keys()
        while (keys.hasNext()) {
            val code = keys.next().uppercase().trim()
            if (code.length != 3) continue
            val item = ratesObj.optJSONObject(code) ?: continue
            val buy = readPositiveDouble(item, "buy", "buying", "buyingRate", "bid")
            val sell = readPositiveDouble(item, "sell", "selling", "sellingRate", "ask")
            if (buy != null && sell != null) {
                quotes.add(FetchedRateQuote(code, buy, sell))
            }
        }
        return quotes to timestamp
    }

    private fun readPositiveDouble(obj: JSONObject, vararg keys: String): Double? {
        for (k in keys) {
            if (obj.has(k) && !obj.isNull(k)) {
                val raw = obj.opt(k)
                val value = when (raw) {
                    is Number -> raw.toDouble()
                    is String -> raw.replace(",", "").trim().toDoubleOrNull()
                    null -> null
                    else -> null
                }
                if (value != null && value.isFinite() && value > 0.0) return value
            }
        }
        return null
    }
}

/**
 * Adapter for third-party CBN community JSON feeds such as:
 * https://raw.githubusercontent.com/bukunmialuko/cbn-rates/main/data/latest.json
 * Note: This is NOT an official direct Central Bank of Nigeria API.
 */
class CbnGithubJsonAdapter : RateProviderAdapter {
    override val type: ProviderAdapterType = ProviderAdapterType.CBN_GITHUB_JSON
    private val nestedDelegate = StandardNestedRatesAdapter(ProviderAdapterType.CBN_GITHUB_JSON)

    override fun parse(jsonBody: String): Pair<List<FetchedRateQuote>, String?> {
        val trimmed = jsonBody.trim()
        if (trimmed.startsWith("[")) {
            val arr = org.json.JSONArray(trimmed)
            val quotes = mutableListOf<FetchedRateQuote>()
            var timestamp: String? = null
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val code = obj.optString("currency", obj.optString("code", "")).uppercase().trim()
                if (code.length != 3) continue
                val buy = obj.optDouble("buyingRate", obj.optDouble("buy", Double.NaN))
                val sell = obj.optDouble("sellingRate", obj.optDouble("sell", Double.NaN))
                if (buy.isFinite() && buy > 0.0 && sell.isFinite() && sell > 0.0) {
                    quotes.add(FetchedRateQuote(code, buy, sell))
                }
                if (timestamp == null) {
                    timestamp = obj.optString("rateDate", obj.optString("date", "")).takeIf { it.isNotBlank() }
                }
            }
            return quotes to timestamp
        }
        val (nestedQuotes, ts) = nestedDelegate.parse(trimmed)
        if (nestedQuotes.isNotEmpty()) return nestedQuotes to ts

        // Support object schema where rates map contains arrays/objects with centralRate or buying/selling fields
        val root = JSONObject(trimmed)
        val dateText = listOf("date", "rate_date", "updated_at", "timestamp", "fetched_at")
            .firstNotNullOfOrNull { root.optString(it, "").takeIf { s -> s.isNotBlank() && s != "null" } }
        val quotes = mutableListOf<FetchedRateQuote>()
        val currenciesNode = root.optJSONObject("currencies") ?: root.optJSONObject("rates")
        if (currenciesNode != null) {
            val keys = currenciesNode.keys()
            while (keys.hasNext()) {
                val rawKey = keys.next().trim()
                val code = rawKey.uppercase().take(3)
                val obj = currenciesNode.optJSONObject(rawKey) ?: continue
                val buy = listOf("buy", "buying", "buying_rate", "buyingRate", "bid")
                    .firstNotNullOfOrNull { k -> obj.optDouble(k, Double.NaN).takeIf { it.isFinite() && it > 0.0 } }
                val sell = listOf("sell", "selling", "selling_rate", "sellingRate", "ask")
                    .firstNotNullOfOrNull { k -> obj.optDouble(k, Double.NaN).takeIf { it.isFinite() && it > 0.0 } }
                if (buy != null && sell != null) {
                    quotes.add(FetchedRateQuote(code, buy, sell))
                }
            }
        }
        return quotes to dateText
    }
}

class FlatCurrencyMapAdapter : RateProviderAdapter {
    override val type: ProviderAdapterType = ProviderAdapterType.FLAT_CURRENCY_MAP

    override fun parse(jsonBody: String): Pair<List<FetchedRateQuote>, String?> {
        val root = JSONObject(jsonBody)
        val ts = root.optString("timestamp", root.optString("date", "")).takeIf { it.isNotBlank() }
        val quotes = mutableListOf<FetchedRateQuote>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val key = keys.next().uppercase().trim()
            if (key.length == 3) {
                val obj = root.optJSONObject(key) ?: continue
                val buy = obj.optDouble("buy", Double.NaN)
                val sell = obj.optDouble("sell", Double.NaN)
                if (buy.isFinite() && buy > 0.0 && sell.isFinite() && sell > 0.0) {
                    quotes.add(FetchedRateQuote(key, buy, sell))
                }
            }
        }
        return quotes to ts
    }
}

class ExchangeRateProviderService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    private val adapters: Map<ProviderAdapterType, RateProviderAdapter> = mapOf(
        ProviderAdapterType.CBN_GITHUB_JSON to CbnGithubJsonAdapter(),
        ProviderAdapterType.STANDARD_NESTED_RATES to StandardNestedRatesAdapter(),
        ProviderAdapterType.FLAT_CURRENCY_MAP to FlatCurrencyMapAdapter()
    )

    suspend fun fetchRates(
        endpointUrl: String,
        adapterType: ProviderAdapterType
    ): ProviderFetchResult = withContext(Dispatchers.IO) {
        val cleanUrl = endpointUrl.trim()
        val label = when (adapterType) {
            ProviderAdapterType.CBN_GITHUB_JSON -> "Community CBN JSON Feed (Unofficial)"
            ProviderAdapterType.STANDARD_NESTED_RATES -> "Nested Rates API"
            ProviderAdapterType.FLAT_CURRENCY_MAP -> "Flat Currency API"
        }
        if (!cleanUrl.startsWith("https://") && !cleanUrl.startsWith("http://")) {
            return@withContext ProviderFetchResult(
                success = false,
                sourceLabel = label,
                errorMessage = "Provider URL must start with https:// or http://"
            )
        }
        val startMs = System.currentTimeMillis()
        try {
            val request = Request.Builder()
                .url(cleanUrl)
                .header("Accept", "application/json")
                .header("User-Agent", "FX-Display-Board-Android/1.0")
                .build()
            client.newCall(request).execute().use { response ->
                val latency = System.currentTimeMillis() - startMs
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext ProviderFetchResult(
                        success = false,
                        sourceLabel = label,
                        httpCode = response.code,
                        latencyMs = latency,
                        rawSnippet = body.take(280),
                        errorMessage = "HTTP ${response.code}: ${response.message.ifBlank { "Request failed" }}"
                    )
                }
                val adapter = adapters[adapterType] ?: CbnGithubJsonAdapter()
                val (quotes, ts) = adapter.parse(body)
                if (quotes.isEmpty()) {
                    return@withContext ProviderFetchResult(
                        success = false,
                        sourceLabel = label,
                        httpCode = response.code,
                        latencyMs = latency,
                        providerTimestampText = ts,
                        rawSnippet = body.take(280),
                        errorMessage = "No valid BUY/SELL currency pairs matched the selected adapter schema."
                    )
                }
                ProviderFetchResult(
                    success = true,
                    quotes = quotes,
                    providerTimestampText = ts,
                    sourceLabel = label,
                    rawSnippet = body.take(280),
                    httpCode = response.code,
                    latencyMs = latency
                )
            }
        } catch (e: Exception) {
            ProviderFetchResult(
                success = false,
                sourceLabel = label,
                latencyMs = System.currentTimeMillis() - startMs,
                errorMessage = e.localizedMessage ?: "Network error while fetching exchange rates"
            )
        }
    }
}
