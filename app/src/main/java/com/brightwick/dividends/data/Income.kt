package com.brightwick.dividends.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** A holding seen through an income lens. All money in CAD unless named otherwise. */
data class IncomeRow(
    val h: Holding,
    val info: DivInfo?,
    val annualCad: Double,
    val health: Health,
    val nextPay: LocalDate?,
    val nextEx: LocalDate?,
    val yieldPct: Double?,
    val yocPct: Double?,
) {
    val paysIncome: Boolean get() = annualCad > 0
}

fun AppViewModel.currencyOf(h: Holding, info: DivInfo?): String = info?.currency ?: h.currency

/** Typical days between ex-date and pay date for this holding, learned from your own payments. */
fun AppViewModel.payLagDays(t: Ticker, info: DivInfo?): Long {
    val default = if (t.market == "CA") 7L else 14L
    val ex = info?.sorted ?: return default
    val lags = dividends.value.filter { it.tickerId == t.id }.mapNotNull { d ->
        val pay = runCatching { LocalDate.parse(d.date) }.getOrNull() ?: return@mapNotNull null
        val before = ex.lastOrNull { it.exDate <= pay } ?: return@mapNotNull null
        ChronoUnit.DAYS.between(before.exDate, pay).takeIf { it in 0..45 }
    }.sorted()
    return if (lags.isEmpty()) default else lags[lags.size / 2]
}

fun healthOf(h: Holding): Health = when {
    h.priceGainCad >= 0 -> Health.GROWING
    h.totalGainCad(true) >= 0 -> Health.COVERED
    else -> Health.ERODING
}

fun AppViewModel.incomeRows(holdings: List<Holding>, info: Map<String, DivInfo>): List<IncomeRow> {
    val today = LocalDate.now()
    return holdings.map { h ->
        val i = info[h.ticker.id]
        val cur = currencyOf(h, i)
        val annual = if (i != null && i.active) toCad(h.units * i.annualPerShare, cur) else 0.0
        val annualNative = if (i != null && i.active) i.annualPerShare else 0.0
        val upcoming = expectedFor(h, i, today, today.plusMonths(13))
        IncomeRow(
            h = h, info = i, annualCad = annual, health = healthOf(h),
            nextPay = upcoming.firstOrNull { it.kind == CalEvent.Kind.PAY }?.date,
            nextEx = i?.projectedExDates(today.plusMonths(13))?.firstOrNull { it >= today }
                ?: i?.last?.exDate?.takeIf { it >= today },
            yieldPct = h.price?.takeIf { it > 0 && annualNative > 0 }?.let { annualNative / it * 100 },
            yocPct = h.avgCost?.takeIf { it > 0 && annualNative > 0 }?.let { annualNative / it * 100 },
        )
    }
}

/** Expected (estimated) pay and ex events for one holding between two dates, in CAD. */
fun AppViewModel.expectedFor(h: Holding, info: DivInfo?, from: LocalDate, to: LocalDate): List<CalEvent> {
    val i = info ?: return emptyList()
    val last = i.last ?: return emptyList()
    if (!i.active) return emptyList()
    val cur = currencyOf(h, i)
    val lag = payLagDays(h.ticker, i)
    val out = mutableListOf<CalEvent>()
    // The latest known ex-date may still be waiting to pay.
    val lastPay = nextBusinessDay(last.exDate.plusDays(lag))
    val alreadyPaid = dividends.value.any { d ->
        d.tickerId == h.ticker.id && runCatching { LocalDate.parse(d.date) >= last.exDate }.getOrDefault(false)
    }
    if (!alreadyPaid && lastPay >= from && lastPay <= to) {
        out += CalEvent(h.ticker, lastPay, CalEvent.Kind.PAY, toCad(h.units * last.amount, cur), last.amount, h.units, true)
    }
    for (ex in i.projectedExDates(to.plusDays(lag))) {
        if (ex >= from && ex <= to) out += CalEvent(h.ticker, ex, CalEvent.Kind.EX, toCad(h.units * i.rate, cur), i.rate, h.units, true)
        val pay = nextBusinessDay(ex.plusDays(lag))
        if (pay >= from && pay <= to) out += CalEvent(h.ticker, pay, CalEvent.Kind.PAY, toCad(h.units * i.rate, cur), i.rate, h.units, true)
    }
    return out.sortedBy { it.date }
}

/** Every calendar event in a date range: actual payments received, past ex-dates, and estimates. */
fun AppViewModel.calendarEvents(holdings: List<Holding>, info: Map<String, DivInfo>, from: LocalDate, to: LocalDate, account: String?): List<CalEvent> {
    val today = LocalDate.now()
    val out = mutableListOf<CalEvent>()
    val byId = holdings.associateBy { it.ticker.id }
    // Received payments (actual, from Wealthsimple).
    dividends.value.filter { account == null || it.accountId == account }.forEach { d ->
        val date = runCatching { LocalDate.parse(d.date) }.getOrNull() ?: return@forEach
        if (date < from || date > to) return@forEach
        val t = byId[d.tickerId]?.ticker ?: d.tickerId?.let { id ->
            val parts = id.split(":"); if (parts.size == 2) Ticker(parts[0], parts[1]) else null
        } ?: return@forEach
        out += CalEvent(t, date, CalEvent.Kind.PAY, toCad(d.amount, d.currency), null, null, false)
    }
    holdings.forEach { h ->
        val i = info[h.ticker.id] ?: return@forEach
        // Past ex-dates from history.
        i.history.filter { it.exDate in from..to && it.exDate < today }.forEach {
            out += CalEvent(h.ticker, it.exDate, CalEvent.Kind.EX, toCad(h.units * it.amount, currencyOf(h, i)), it.amount, h.units, false)
        }
        out += expectedFor(h, i, maxOf(from, today), to)
    }
    return out.sortedBy { it.date }
}

/** Income received per month for the last 12 months (oldest first), CAD. */
fun AppViewModel.receivedByMonth(account: String?): List<Pair<YearMonth, Double>> {
    val now = YearMonth.now()
    val months = (11 downTo 0).map { now.minusMonths(it.toLong()) }
    val sums = dividends.value.filter { account == null || it.accountId == account }.groupBy {
        runCatching { YearMonth.from(LocalDate.parse(it.date)) }.getOrNull()
    }.mapValues { (_, l) -> l.sumOf { toCad(it.amount, it.currency) } }
    return months.map { it to (sums[it] ?: 0.0) }
}

/** Expected income per month for the next 12 months starting this month, CAD. This month = received + still to come. */
fun AppViewModel.expectedByMonth(holdings: List<Holding>, info: Map<String, DivInfo>, account: String?): List<Pair<YearMonth, Double>> {
    val now = YearMonth.now()
    val today = LocalDate.now()
    val events = holdings.flatMap { expectedFor(it, info[it.ticker.id], today, now.plusMonths(11).atEndOfMonth()) }
        .filter { it.kind == CalEvent.Kind.PAY }
    val received = receivedByMonth(account).last().second
    return (0 until 12).map { k ->
        val ym = now.plusMonths(k.toLong())
        val exp = events.filter { YearMonth.from(it.date) == ym }.sumOf { it.amountCad }
        ym to (exp + if (k == 0) received else 0.0)
    }
}

/** Distribution changes in the last [days] days, newest first. */
fun recentChanges(rows: List<IncomeRow>, days: Long = 60): List<Pair<IncomeRow, RateChange>> {
    val cutoff = LocalDate.now().minusDays(days)
    return rows.mapNotNull { r -> r.info?.lastChange?.takeIf { it.date >= cutoff }?.let { r to it } }
        .sortedByDescending { it.second.date }
}
