package com.brightwick.dividends.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.brightwick.dividends.data.CalEvent
import com.brightwick.dividends.data.Ticker
import com.brightwick.dividends.data.expectedByMonth
import com.brightwick.dividends.data.expectedFor
import com.brightwick.dividends.data.incomeRows
import com.brightwick.dividends.data.receivedByMonth
import com.brightwick.dividends.data.recentChanges
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val monDay = DateTimeFormatter.ofPattern("MMM d", Locale.CANADA)
fun shortDate(d: LocalDate): String = d.format(monDay)
fun rate(v: Double): String {
    val four = String.format(Locale.CANADA, "%.4f", v)
    return "$" + if (four.endsWith("0")) String.format(Locale.CANADA, "%.3f", v) else four
}

@Composable
fun IncomeScreen(vm: AppViewModel, onOpen: (Ticker) -> Unit, onCalendar: () -> Unit, onSettings: () -> Unit) {
    val quotes by vm.quotes.collectAsState()
    val positions by vm.positions.collectAsState()
    val divs by vm.dividends.collectAsState()
    val info by vm.divInfo.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val acct by vm.selectedAccount.collectAsState()
    val syncing by vm.syncing.collectAsState()
    val divLoading by vm.divLoading.collectAsState()
    val lastSync by vm.lastSync.collectAsState()
    val msg by vm.message.collectAsState()
    val goal by vm.monthlyGoal.collectAsState()
    var future by rememberSaveable { mutableStateOf(false) }
    var editGoal by remember { mutableStateOf(false) }

    val holdings = remember(quotes, positions, divs, acct, info) { vm.holdings(positions, divs, acct, info) }
    val rows = remember(holdings, info) { vm.incomeRows(holdings, info) }
    val past = remember(divs, acct, quotes) { vm.receivedByMonth(acct) }
    val next = remember(holdings, info, divs, acct) { vm.expectedByMonth(holdings, info, acct) }
    val today = LocalDate.now()
    val upcoming = remember(holdings, info, divs) {
        holdings.flatMap { vm.expectedFor(it, info[it.ticker.id], today, today.plusDays(14)) }.sortedBy { it.date }
    }

    val annual = rows.sumOf { it.annualCad }
    val value = holdings.sumOf { it.valueCad }
    val cost = holdings.sumOf { it.costCad }
    val last12 = past.sumOf { it.second }
    val thisMonthReceived = past.last().second
    val thisMonthExpected = next.first().second
    val changes = recentChanges(rows)

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T("Dividend Tracker · ${syncedLabel(lastSync)}", 12.sp, C.muted, FontWeight.SemiBold)
                T("Income", 24.sp, weight = FontWeight.ExtraBold)
            }
            IconButton(onClick = { vm.syncBroker(); vm.refreshDividendInfo(force = true) }, modifier = Modifier.size(48.dp)) {
                if (syncing || divLoading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = C.mint)
                else Icon(Icons.Filled.Sync, contentDescription = "Sync", tint = C.text)
            }
        }
        msg?.let { Banner(it, Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }

        if (positions.isEmpty()) {
            Card(Modifier.padding(20.dp)) {
                T("No holdings yet", 16.sp, weight = FontWeight.Bold)
                T("Add your SnapTrade keys in More → Settings to pull your Wealthsimple holdings and dividends.", 13.sp, C.muted)
                Button(onClick = onSettings) { Text("Open Settings") }
            }
        } else {

        if (accounts.size > 1) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val chip = FilterChipDefaults.filterChipColors(selectedContainerColor = C.mint, selectedLabelColor = C.bg, labelColor = C.textSoft)
                FilterChip(acct == null, { vm.selectAccount(null) }, { Text("All") }, colors = chip)
                accounts.forEach { a -> FilterChip(acct == a.id, { vm.selectAccount(a.id) }, { Text(a.name) }, colors = chip) }
            }
        }

        // Forward income hero
        Column(
            Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth()
                .background(C.heroBg, RoundedCornerShape(18.dp)).border(1.dp, C.heroBorder, RoundedCornerShape(18.dp)).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                T("Forward annual income", 13.sp, C.heroLabel, FontWeight.SemiBold)
                T(money(annual).removeSuffix(".00"), 38.sp, weight = FontWeight.ExtraBold, num = true)
                if (last12 > 0) {
                    val g = (annual - last12) / last12 * 100
                    T("${pct(g)} vs. ${money(last12)} received in the last 12 months", 13.sp, C.gain(g), FontWeight.Bold, num = true)
                }
            }
            Row(Modifier.fillMaxWidth()) {
                HeroStat("Per month", money(annual / 12), Modifier.weight(1f))
                HeroStat("Per day", money(annual / 365), Modifier.weight(1f))
                HeroStat("Yield · on cost", "${if (value > 0) String.format(Locale.CANADA, "%.1f", annual / value * 100) else "—"}% · ${if (cost > 0) String.format(Locale.CANADA, "%.1f", annual / cost * 100) else "—"}%", Modifier.weight(1.2f))
            }
            if (goal > 0) {
                val f = (annual / 12 / goal).toFloat()
                Column(Modifier.clickable { editGoal = true }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        T("Goal: ${money(goal).removeSuffix(".00")} / month", 12.sp, C.heroLabel, FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        T("${(f * 100).toInt()}% there", 12.sp, C.text, FontWeight.Bold, num = true)
                    }
                    ProgressBar(f, track = C.bg)
                }
            } else {
                TextButton(onClick = { editGoal = true }) { Text("Set a monthly income goal", color = C.mint) }
            }
        }
        if (divLoading && info.isEmpty()) T("Loading distribution history…", 12.sp, C.muted, modifier = Modifier.padding(horizontal = 20.dp))

        // This month
        Card(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
            val monthName = YearMonth.now().month.getDisplayName(TextStyle.FULL, Locale.CANADA)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                T("$monthName paycheque", 15.sp, weight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                T("${money(thisMonthReceived)} of ~${money(thisMonthExpected)}", 13.sp, C.muted, num = true)
            }
            ProgressBar(if (thisMonthExpected > 0) (thisMonthReceived / thisMonthExpected).toFloat() else 0f)
            upcoming.firstOrNull { it.kind == CalEvent.Kind.PAY }?.let { e ->
                Row(Modifier.fillMaxWidth()) {
                    T("Next: ${e.ticker.display} pays ${shortDate(e.date)}", 13.sp, C.muted, modifier = Modifier.weight(1f))
                    T("est. ${money(e.amountCad)}", 13.sp, C.mint, FontWeight.ExtraBold, num = true)
                }
            }
        }

        // Income by month
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                T("Income by month", 17.sp, weight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                Row(Modifier.background(C.surface, RoundedCornerShape(12.dp)).padding(3.dp)) {
                    Pill(!future, "12 mo", { future = false })
                    Pill(future, "Next 12", { future = true })
                }
            }
            Spacer(Modifier.height(14.dp))
            val data = if (future) next else past
            Bars(
                values = data.map { it.second },
                dashed = data.map { future },
                labels = data.map { it.first.month.getDisplayName(TextStyle.NARROW, Locale.CANADA) },
                height = 130.dp,
            )
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(C.mint, RoundedCornerShape(3.dp))); T("Received", 12.sp, C.muted)
                Box(Modifier.size(10.dp).border(1.5.dp, C.mint, RoundedCornerShape(3.dp))); T("Expected", 12.sp, C.muted)
                Spacer(Modifier.weight(1f))
                T(money(data.sumOf { it.second }).removeSuffix(".00"), 12.sp, C.text, FontWeight.Bold, num = true)
            }
        }

        // Distribution changes
        if (changes.isNotEmpty()) {
            Column(
                Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp).fillMaxWidth()
                    .background(C.warnBg, RoundedCornerShape(16.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                T("${changes.size} distribution ${if (changes.size == 1) "change" else "changes"} in the last 60 days", 15.sp, C.warn, FontWeight.ExtraBold)
                changes.take(6).forEach { (r, c) ->
                    Row(Modifier.fillMaxWidth().clickable { onOpen(r.h.ticker) }) {
                        T("${r.h.ticker.display} ${if (c.isCut) "cut" else "raised"}", 13.sp, weight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        T("${rate(c.from)} → ${rate(c.to)} · ${pct(c.pct)}", 13.sp, if (c.isCut) C.warn else C.mint, FontWeight.Bold, num = true)
                    }
                }
                T("Forward income already uses the new rates.", 12.sp, C.textSoft)
            }
        }

        // Next 14 days
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                T("Next 14 days", 17.sp, weight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                TextButton(onClick = onCalendar) { Text("Calendar", color = C.mint) }
            }
            if (upcoming.isEmpty()) T(if (info.isEmpty()) "Waiting for distribution history…" else "No payments or ex-dates expected.", 13.sp, C.muted)
            upcoming.take(10).forEach { e -> EventRow(e) { onOpen(e.ticker) } }
        }

        // Income sources
        val top = rows.filter { it.paysIncome }.sortedByDescending { it.annualCad }.take(6)
        if (top.isNotEmpty()) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                T("Where your income comes from", 17.sp, weight = FontWeight.ExtraBold)
                top.forEach { r ->
                    val share = if (annual > 0) r.annualCad / annual else 0.0
                    Column(Modifier.clickable { onOpen(r.h.ticker) }, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(Modifier.fillMaxWidth()) {
                            T(r.h.ticker.display, 13.sp, weight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                            T("${money(r.annualCad).removeSuffix(".00")} / yr · ${(share * 100).toInt()}%", 13.sp, C.muted, num = true)
                        }
                        ProgressBar(share.toFloat(), track = C.line, height = 6.dp)
                    }
                }
            }
        }
        }
        T("Dates and amounts marked \"est.\" follow each fund's past schedule until it announces. Before tax.",
            11.sp, C.muted, modifier = Modifier.padding(20.dp))
    }

    if (editGoal) GoalDialog(goal, { editGoal = false }) { vm.setGoal(it); editGoal = false }
}

@Composable
private fun HeroStat(label: String, value: String, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        T(label, 12.sp, C.heroLabel)
        T(value, 15.sp, weight = FontWeight.ExtraBold, num = true, maxLines = 1)
    }
}

@Composable
fun EventRow(e: CalEvent, onClick: () -> Unit) {
    Column {
        HorizontalDivider(color = C.line)
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                T(e.date.month.getDisplayName(TextStyle.SHORT, Locale.CANADA).uppercase(), 11.sp, C.muted)
                T(e.date.dayOfMonth.toString(), 18.sp, weight = FontWeight.ExtraBold, num = true)
            }
            Column(Modifier.weight(1f)) {
                T(e.ticker.display, 14.sp, weight = FontWeight.ExtraBold)
                val what = if (e.kind == CalEvent.Kind.EX) "Ex-date · own it the day before" else "Pay date"
                T(what + if (e.estimated) " · est." else "", 12.sp, C.muted, maxLines = 1)
            }
            if (e.kind == CalEvent.Kind.EX) Badge("EX", C.warnBg, C.warn) else Badge("PAY", C.heroBg, C.mint)
            T(money(e.amountCad), 14.sp, if (e.kind == CalEvent.Kind.EX) C.textSoft else C.mint, FontWeight.ExtraBold, num = true)
        }
    }
}

@Composable
fun GoalDialog(current: Double, onDismiss: () -> Unit, onSave: (Double) -> Unit) {
    var text by remember { mutableStateOf(if (current > 0) current.toInt().toString() else "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Monthly income goal") },
        text = {
            OutlinedTextField(text, { text = it.filter { c -> c.isDigit() } }, label = { Text("Dollars per month (CAD)") }, singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
        },
        confirmButton = { TextButton(onClick = { onSave(text.toDoubleOrNull() ?: 0.0) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
