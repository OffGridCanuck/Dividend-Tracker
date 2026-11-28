package com.brightwick.dividends.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brightwick.dividends.data.AppViewModel
import com.brightwick.dividends.data.IncomeRow
import com.brightwick.dividends.data.Ticker
import com.brightwick.dividends.data.incomeRows
import java.util.Locale

fun freqLabel(perYear: Int?): String = when (perYear) {
    12 -> "Monthly"
    4 -> "Quarterly"
    2 -> "Semi-annual"
    1 -> "Annual"
    else -> "No payout"
}

@Composable
fun HoldingsScreen(vm: AppViewModel, onOpen: (Ticker) -> Unit) {
    val quotes by vm.quotes.collectAsState()
    val positions by vm.positions.collectAsState()
    val divs by vm.dividends.collectAsState()
    val info by vm.divInfo.collectAsState()
    val acct by vm.selectedAccount.collectAsState()
    var sort by rememberSaveable { mutableStateOf("income") }

    val holdings = remember(quotes, positions, divs, acct, info) { vm.holdings(positions, divs, acct, info) }
    val rows = remember(holdings, info) { vm.incomeRows(holdings, info) }
    val sorted = when (sort) {
        "yield" -> rows.sortedByDescending { it.yieldPct ?: -1.0 }
        "yoc" -> rows.sortedByDescending { it.yocPct ?: -1.0 }
        "tr" -> rows.sortedByDescending { if (it.h.costCad > 0) it.h.totalGainCad(true) / it.h.costCad else -1e9 }
        "next" -> rows.sortedBy { it.nextPay ?: java.time.LocalDate.MAX }
        else -> rows.sortedByDescending { it.annualCad }
    }
    val annual = rows.sumOf { it.annualCad }
    val value = holdings.sumOf { it.valueCad }
    val payers = rows.count { it.paysIncome }
    val monthly = rows.count { it.paysIncome && it.info?.perYear == 12 }

    LazyColumn(Modifier.fillMaxWidth()) {
        item {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
                T("Holdings", 24.sp, weight = FontWeight.ExtraBold)
                T("$payers payers · $monthly monthly · avg yield ${if (value > 0) String.format(Locale.CANADA, "%.1f%%", annual / value * 100) else "—"}", 13.sp, C.muted, num = true)
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("income" to "Income", "yield" to "Yield", "yoc" to "Yield on cost", "tr" to "Total return", "next" to "Next pay")
                    .forEach { (k, l) -> Pill(sort == k, l, { sort = k }) }
            }
        }
        items(sorted, key = { it.h.ticker.id }) { r ->
            Column(Modifier.padding(horizontal = 20.dp)) {
                HorizontalDivider(color = C.line)
                IncomeHoldingRow(r) { onOpen(r.h.ticker) }
            }
        }
        item {
            Card(Modifier.padding(20.dp)) {
                T("Income health", 14.sp, weight = FontWeight.ExtraBold)
                T("Growing: the price is up and it pays you on top.", 12.sp, C.mint)
                T("Covered: the price is down, but distributions received more than make up for it.", 12.sp, C.blue)
                T("Eroding: the price drop is bigger than everything it has paid you.", 12.sp, C.warn)
            }
        }
    }
}

@Composable
private fun IncomeHoldingRow(r: IncomeRow, onClick: () -> Unit) {
    val h = r.h
    val tr = h.totalGainCad(true)
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    T(h.ticker.display, 16.sp, weight = FontWeight.ExtraBold)
                    val (bg, fg) = C.health(r.health)
                    Badge(r.health.label, bg, fg)
                }
                T(h.name, 12.sp, C.muted, maxLines = 1)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                T(if (r.paysIncome) money(r.annualCad).removeSuffix(".00") + " /yr" else "No payout", 16.sp, if (r.paysIncome) C.mint else C.muted, FontWeight.ExtraBold, num = true)
                T(if (r.paysIncome) "${money(r.annualCad / 12)} /mo · next ${r.nextPay?.let { shortDate(it) } ?: "—"}" else freqLabel(r.info?.perYear),
                    12.sp, C.muted, num = true)
            }
        }
        Row(Modifier.fillMaxWidth()) {
            MiniStat("Yield", r.yieldPct?.let { String.format(Locale.CANADA, "%.1f%%", it) } ?: "—", C.text, Modifier.weight(1f))
            MiniStat("On cost", r.yocPct?.let { String.format(Locale.CANADA, "%.1f%%", it) } ?: "—", C.text, Modifier.weight(1f))
            MiniStat("Received", money(h.currentDividendsCad).removeSuffix(".00"), C.mint, Modifier.weight(1f))
            MiniStat("Total return", pct(if (h.costCad > 0) tr / h.costCad * 100 else null), if (tr >= 0) C.mint else C.warn, Modifier.weight(1f))
        }
    }
}

@Composable
fun MiniStat(label: String, value: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        T(label, 11.sp, C.muted)
        T(value, 13.sp, color, FontWeight.ExtraBold, num = true, maxLines = 1)
    }
}
