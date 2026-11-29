package com.brightwick.dividends.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** One per-share distribution, dated by its ex-dividend date. */
data class DivEvent(val exDate: LocalDate, val amount: Double)

/** A change in the per-share rate between two consecutive distributions. */
data class RateChange(val date: LocalDate, val from: Double, val to: Double) {
    val pct: Double get() = if (from == 0.0) 0.0 else (to - from) / from * 100
    val isCut: Boolean get() = to < from
}

/**
 * What we know about a fund's distributions, worked out from its payment history.
 * Future dates are ESTIMATES that follow the past schedule until the fund announces.
 */
data class DivInfo(
    val history: List<DivEvent>,
    val currency: String?,
    val fetchedAt: Long = System.currentTimeMillis(),
) {
    val sorted: List<DivEvent> get() = history.sortedBy { it.exDate }
    val last: DivEvent? get() = sorted.lastOrNull()
    val rate: Double get() = last?.amount ?: 0.0

    /** Payments per year: 52, 24, 12, 4, 2 or 1, from the typical gap between recent ex-dates. */
    val perYear: Int
        get() {
            val s = sorted.takeLast(9)
            if (s.size < 2) return if (s.isEmpty()) 0 else 12
            val gaps = s.zipWithNext { a, b -> ChronoUnit.DAYS.between(a.exDate, b.exDate) }.sorted()
            val med = gaps[gaps.size / 2]
            return when {
                med <= 10 -> 52
                // Every other week: gaps are 14 days apart and keep the same weekday, unlike the 15th / month-end pattern.
                gaps.all { it == 14L } -> 26
                med <= 21 -> 24
                med <= 45 -> 12
                med <= 120 -> 4
                med <= 240 -> 2
                else -> 1
            }
        }

    val annualPerShare: Double get() = rate * perYear

    /** Is the fund still paying? No distribution for 2.5 normal gaps means suspended. */
    val active: Boolean
        get() {
            val l = last ?: return false
            if (perYear == 0) return false
            val gapDays = 365L / perYear
            return ChronoUnit.DAYS.between(l.exDate, LocalDate.now()) < gapDays * 5 / 2
        }

    /** Most recent change in the per-share rate, ignoring tiny wobbles under 0.5%. */
    val lastChange: RateChange?
        get() {
            val s = sorted
            for (i in s.lastIndex downTo 1) {
                val a = s[i - 1].amount; val b = s[i].amount
                if (a > 0 && abs(b - a) / a > 0.005) return RateChange(s[i].exDate, a, b)
            }
            return null
        }

    /** Rate change vs. about a year ago, in percent. */
    val change12m: Double?
        get() {
            val l = last ?: return null
            val yearAgo = sorted.lastOrNull { it.exDate <= l.exDate.minusDays(330) } ?: return null
            return if (yearAgo.amount == 0.0) null else (l.amount - yearAgo.amount) / yearAgo.amount * 100
        }

    /**
     * The weekday a fund always uses for ex-dates (e.g. Friday for Hamilton DayMAX), if at least
     * 6 of its last 8 ex-dates fell on it. Estimates then snap to that weekday on or before the target.
     */
    val usualWeekday: java.time.DayOfWeek?
        get() {
            val recent = sorted.takeLast(8)
            if (recent.size < 4) return null
            val top = recent.groupingBy { it.exDate.dayOfWeek }.eachCount().maxByOrNull { it.value } ?: return null
            return if (top.value * 4 >= recent.size * 3) top.key else null
        }

    /** Snap a target date back to the fund's usual weekday, else off the weekend. */
    private fun snap(d: LocalDate): LocalDate {
        val w = usualWeekday ?: return priorBusinessDay(d)
        var x = d
        while (x.dayOfWeek != w) x = x.minusDays(1)
        // If that weekday is a market holiday, the fund moves to the trading day before.
        return priorBusinessDay(x)
    }

    /**
     * Estimated future ex-dates up to [until].
     *  - Weekly / every two weeks: step 7 / 14 days from the last ex-date.
     *  - Semi-monthly: a mid-month target (the latest mid-month day the fund has used, e.g. the 15th)
     *    and month-end, each snapped to the fund's usual weekday on or before.
     *  - Monthly: the same day-of-month target (or month-end), snapped the same way.
     *  - Quarterly and slower: step from the last ex-date.
     * Holidays aren't known, so an estimate can land on one.
     */
    fun projectedExDates(until: LocalDate): List<LocalDate> {
        val s = sorted
        val l = s.lastOrNull() ?: return emptyList()
        val n = perYear
        if (n == 0 || !active) return emptyList()
        val recent = s.takeLast(8).map { it.exDate }
        val out = sortedSetOf<LocalDate>()
        fun monthEndish(d: LocalDate) = d.dayOfMonth >= d.lengthOfMonth() - 6
        when (n) {
            52, 26 -> {
                val step = if (n == 52) 7L else 14L
                var d = l.exDate.plusDays(step)
                while (d <= until) { out += priorBusinessDay(d); d = d.plusDays(step) }
            }
            24, 12 -> {
                val mids = recent.filter { !monthEndish(it) }.map { it.dayOfMonth }
                val hasEnd = recent.any { monthEndish(it) }
                // Mid-month target: the latest day used (a 13th or 14th is usually a 15th moved back to a Friday).
                // With a fixed weekday, each mid date d = snap(target), so target is in [max(d), min(d) + 6]; take the top.
                val midTarget = if (mids.isEmpty()) null
                    else if (usualWeekday != null) maxOf(mids.max(), minOf(mids.min() + 6, 28))
                    else mids.max()
                var ym = java.time.YearMonth.from(l.exDate)
                while (ym.atDay(1) <= until) {
                    val targets = mutableListOf<LocalDate>()
                    if (midTarget != null && (n == 24 || !hasEnd)) targets += ym.atDay(minOf(midTarget, ym.lengthOfMonth()))
                    if (hasEnd && (n == 24 || midTarget == null || recent.count { monthEndish(it) } * 2 >= recent.size)) targets += ym.atEndOfMonth()
                    targets.map { snap(it) }.filter { it > l.exDate && it <= until }.forEach { out += it }
                    ym = ym.plusMonths(1)
                }
            }
            else -> {
                val step = (12 / n).toLong()
                var k = 1L
                while (true) {
                    val d = l.exDate.plusMonths(step * k)
                    if (d > until) break
                    out += snap(d)
                    k++
                }
            }
        }
        return out.filter { it > l.exDate }.distinct()
    }

    fun toJson(): JSONObject {
        val a = JSONArray()
        history.forEach { a.put(JSONObject().put("d", it.exDate.toString()).put("a", it.amount)) }
        return JSONObject().put("h", a).put("c", currency ?: JSONObject.NULL).put("t", fetchedAt)
    }

    companion object {
        fun fromJson(o: JSONObject): DivInfo {
            val a = o.optJSONArray("h") ?: JSONArray()
            val h = (0 until a.length()).mapNotNull { i ->
                val e = a.optJSONObject(i) ?: return@mapNotNull null
                runCatching { DivEvent(LocalDate.parse(e.getString("d")), e.getDouble("a")) }.getOrNull()
            }
            return DivInfo(h, if (o.isNull("c")) null else o.optString("c"), o.optLong("t"))
        }

        /** Parses the "events.dividends" block of a Yahoo chart response. */
        fun fromYahoo(result: JSONObject): DivInfo {
            val divs = result.optJSONObject("events")?.optJSONObject("dividends")
            val out = mutableListOf<DivEvent>()
            divs?.keys()?.forEach { k ->
                val e = divs.optJSONObject(k) ?: return@forEach
                val ts = e.optLong("date", k.toLongOrNull() ?: return@forEach)
                val amt = e.optDouble("amount", Double.NaN)
                if (!amt.isNaN() && amt > 0) out += DivEvent(Instant.ofEpochSecond(ts).atZone(ZoneOffset.UTC).toLocalDate(), amt)
            }
            val cur = result.optJSONObject("meta")?.optString("currency")?.takeIf { it.isNotBlank() }
            return DivInfo(out.distinctBy { it.exDate }.sortedBy { it.exDate }, cur)
        }
    }
}

/** Toronto Stock Exchange holidays (rules-based, so no yearly updates needed). */
object TsxHolidays {
    private val cache = mutableMapOf<Int, Set<LocalDate>>()

    private fun nthWeekday(y: Int, m: Int, w: java.time.DayOfWeek, n: Int): LocalDate =
        LocalDate.of(y, m, 1).with(java.time.temporal.TemporalAdjusters.dayOfWeekInMonth(n, w))

    /** A weekend holiday is observed on the Monday after (Sunday Boxing Day after Christmas: Tuesday). */
    private fun observed(d: LocalDate): LocalDate = when (d.dayOfWeek) {
        java.time.DayOfWeek.SATURDAY -> d.plusDays(2)
        java.time.DayOfWeek.SUNDAY -> d.plusDays(1)
        else -> d
    }

    private fun easter(y: Int): LocalDate {
        val a = y % 19; val b = y / 100; val c = y % 100; val d = b / 4; val e = b % 4
        val f = (b + 8) / 25; val g = (b - f + 1) / 3; val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4; val k = c % 4; val l = (32 + 2 * e + 2 * i - h - k) % 7; val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31; val day = (h + l - 7 * m + 114) % 31 + 1
        return LocalDate.of(y, month, day)
    }

    fun of(y: Int): Set<LocalDate> = cache.getOrPut(y) {
        val xmas = observed(LocalDate.of(y, 12, 25))
        var boxing = observed(LocalDate.of(y, 12, 26))
        if (boxing == xmas) boxing = boxing.plusDays(1)
        val victoria = LocalDate.of(y, 5, 24).with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
        setOf(
            observed(LocalDate.of(y, 1, 1)),
            nthWeekday(y, 2, java.time.DayOfWeek.MONDAY, 3), // Family Day
            easter(y).minusDays(2), // Good Friday
            victoria,
            observed(LocalDate.of(y, 7, 1)), // Canada Day
            nthWeekday(y, 8, java.time.DayOfWeek.MONDAY, 1), // Civic Holiday
            nthWeekday(y, 9, java.time.DayOfWeek.MONDAY, 1), // Labour Day
            nthWeekday(y, 10, java.time.DayOfWeek.MONDAY, 2), // Thanksgiving
            xmas, boxing,
        )
    }

    fun isClosed(d: LocalDate): Boolean =
        d.dayOfWeek == java.time.DayOfWeek.SATURDAY || d.dayOfWeek == java.time.DayOfWeek.SUNDAY || d in of(d.year)
}

/** Weekend or TSX holiday -> the trading day before. */
fun priorBusinessDay(d: LocalDate): LocalDate {
    var x = d
    while (TsxHolidays.isClosed(x)) x = x.minusDays(1)
    return x
}

/** Weekend or TSX holiday -> the trading day after. Pay dates land on business days. */
fun nextBusinessDay(d: LocalDate): LocalDate {
    var x = d
    while (TsxHolidays.isClosed(x)) x = x.plusDays(1)
    return x
}

/** An expected (future) or received (past) payment, placed on the calendar. */
data class CalEvent(
    val ticker: Ticker,
    val date: LocalDate,
    val kind: Kind,
    val amountCad: Double,
    val perShare: Double?,
    val units: Double?,
    val estimated: Boolean,
) {
    enum class Kind { PAY, EX }
}

/** How a holding has done once distributions are counted. */
enum class Health(val label: String) { GROWING("Growing"), COVERED("Covered"), ERODING("Eroding") }
