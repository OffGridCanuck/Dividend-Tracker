package com.brightwick.dividends.data

import android.content.Context
import org.json.JSONArray

/**
 * Settings and cached data, kept in the app's private storage on the phone.
 * Backups are switched off in the manifest so keys never leave the device.
 */
class Store(context: Context) {
    private val p = context.getSharedPreferences("portfolio", Context.MODE_PRIVATE)

    var snapClientId: String
        get() = p.getString("snapClientId", "").orEmpty()
        set(v) = p.edit().putString("snapClientId", v.trim()).apply()
    var snapConsumerKey: String
        get() = p.getString("snapConsumerKey", "").orEmpty()
        set(v) = p.edit().putString("snapConsumerKey", v.trim()).apply()
    var snapUserId: String
        get() = p.getString("snapUserId", "").orEmpty()
        set(v) = p.edit().putString("snapUserId", v.trim()).apply()
    var snapUserSecret: String
        get() = p.getString("snapUserSecret", "").orEmpty()
        set(v) = p.edit().putString("snapUserSecret", v.trim()).apply()

    /** "yahoo" or "twelve". */
    var provider: String
        get() = p.getString("provider", "twelve") ?: "twelve"
        set(v) = p.edit().putString("provider", v).apply()
    var twelveKey: String
        get() = p.getString("twelveKey", "").orEmpty()
        set(v) = p.edit().putString("twelveKey", v.trim()).apply()

    var includeDividends: Boolean
        get() = p.getBoolean("incDiv", true)
        set(v) = p.edit().putBoolean("incDiv", v).apply()
    var lastFx: Double
        get() = p.getFloat("lastFx", 1.39f).toDouble()
        set(v) = p.edit().putFloat("lastFx", v.toFloat()).apply()
    var lastSync: Long
        get() = p.getLong("lastSync", 0)
        set(v) = p.edit().putLong("lastSync", v).apply()

    var accounts: List<Account>
        get() = arr("accounts").map { Account(it.getString("id"), it.getString("name")) }
        set(v) = putArr("accounts", v.map { org.json.JSONObject().put("id", it.id).put("name", it.name) })
    var positions: List<Position>
        get() = arr("positions").mapNotNull { runCatching { Position.fromJson(it) }.getOrNull() }
        set(v) = putArr("positions", v.map { it.toJson() })
    var dividends: List<Dividend>
        get() = arr("dividends").mapNotNull { runCatching { Dividend.fromJson(it) }.getOrNull() }
        set(v) = putArr("dividends", v.map { it.toJson() })
    var watchlist: List<WatchItem>
        get() = if (!p.contains("watchlist")) defaultWatchlist
            else arr("watchlist").mapNotNull { runCatching { WatchItem.fromJson(it) }.getOrNull() }
        set(v) = putArr("watchlist", v.map { it.toJson() })

    private fun arr(key: String): List<org.json.JSONObject> {
        val a = runCatching { JSONArray(p.getString(key, "[]")) }.getOrElse { JSONArray() }
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
    }

    private fun putArr(key: String, items: List<org.json.JSONObject>) {
        val a = JSONArray(); items.forEach { a.put(it) }
        p.edit().putString(key, a.toString()).apply()
    }

    /** Monthly income goal in CAD; 0 = not set. */
    var monthlyGoal: Double
        get() = p.getFloat("goal", 0f).toDouble()
        set(v) = p.edit().putFloat("goal", v.toFloat()).apply()

    /** Distribution history per ticker id, cached so the app opens instantly. */
    var divInfo: Map<String, DivInfo>
        get() {
            val o = runCatching { org.json.JSONObject(p.getString("divInfo2", "{}")) }.getOrElse { org.json.JSONObject() }
            return o.keys().asSequence().mapNotNull { k -> o.optJSONObject(k)?.let { k to DivInfo.fromJson(it) } }.toMap()
        }
        set(v) {
            val o = org.json.JSONObject(); v.forEach { (k, i) -> o.put(k, i.toJson()) }
            p.edit().putString("divInfo2", o.toString()).apply()
        }

    /** Tickers whose distribution-change notices are switched off (on by default). */
    var changeMuted: Set<String>
        get() = p.getStringSet("changeMuted", emptySet()) ?: emptySet()
        set(v) = p.edit().putStringSet("changeMuted", HashSet(v)).apply()
    /** Tickers with an ex-date reminder switched on (off by default). */
    var exReminders: Set<String>
        get() = p.getStringSet("exReminders", emptySet()) ?: emptySet()
        set(v) = p.edit().putStringSet("exReminders", HashSet(v)).apply()
    /** Last per-share rate the background check has seen, per ticker id. */
    fun lastSeenRate(id: String): Double? = p.getFloat("seen_$id", -1f).toDouble().takeIf { it >= 0 }
    fun setLastSeenRate(id: String, v: Double) = p.edit().putFloat("seen_$id", v.toFloat()).apply()
    fun remindedFor(id: String): String? = p.getString("rem_$id", null)
    fun setRemindedFor(id: String, date: String) = p.edit().putString("rem_$id", date).apply()

    /** Target weights in percent: account id -> ticker id -> percent. Set per account only. */
    var targets: Map<String, Map<String, Double>>
        get() {
            val o = runCatching { org.json.JSONObject(p.getString("targets", "{}")) }.getOrElse { org.json.JSONObject() }
            return o.keys().asSequence().associateWith { a ->
                val inner = o.optJSONObject(a) ?: org.json.JSONObject()
                inner.keys().asSequence().associateWith { inner.optDouble(it, 0.0) }
            }
        }
        set(v) {
            val o = org.json.JSONObject()
            v.forEach { (a, m) -> val i = org.json.JSONObject(); m.forEach { (k, x) -> i.put(k, x) }; o.put(a, i) }
            p.edit().putString("targets", o.toString()).apply()
        }

    val hasSnapKeys: Boolean get() = snapClientId.isNotBlank() && snapConsumerKey.isNotBlank()

    fun provider(): QuoteProvider =
        if (provider == "yahoo" || twelveKey.isBlank()) YahooProvider() else TwelveDataProvider(twelveKey)

    companion object {
        val defaultWatchlist = listOf(
            WatchItem(Ticker("TD", "CA")), WatchItem(Ticker("BNS", "CA")), WatchItem(Ticker("AAPL", "US")),
        )
    }
}
