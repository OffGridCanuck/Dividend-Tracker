package com.brightwick.dividends.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brightwick.dividends.data.AppViewModel
import com.brightwick.dividends.data.Pt
import com.brightwick.dividends.data.Range
import com.brightwick.dividends.data.Ticker
import com.brightwick.dividends.data.healthOf
import com.brightwick.dividends.data.expectedFor
import com.brightwick.dividends.data.incomeRows
import java.util.Locale
import kotlin.math.ceil

@Composable
fun HoldingScreen(vm: AppViewModel, ticker: Ticker, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val quotes by vm.quotes.collectAsState()
    val positions by vm.positions.collectAsState()
    val divs by vm.dividends.collectAsState()
    val info by vm.divInfo.collectAsState()
    val acct by vm.selectedAccount.collectAsState()
    val watch by vm.watchlist.collectAsState()
    val muted by vm.changeMuted.collectAsState()
    val reminders by vm.exReminders.collectAsState()
    val h = remember(quotes, positions, divs, acct, info) { vm.holdings(positions, divs, acct, info).firstOrNull { it.ticker.id == ticker.id } }
    val row = remember(h, info) { h?.let { vm.incomeRows(listOf(it), info).first() } }
    val i = info[ticker.id]
    val q = quotes[vm.provider.symbolFor(ticker)]
    var range by remember { mutableStateOf(Range.Y1) }
    var series by remember { mutableStateOf<List<Pt>>(emptyList()) }
    var showAlert by remember { mutableStateOf(false) }
    LaunchedEffect(ticker, range) {
        series = emptyList()
        series = runCatching { vm.provider.history(vm.provider.symbolFor(ticker), range) }.getOrDefault(emptyList())
    }
    LaunchedEffect(ticker) { if (i == null) vm.refreshDividendInfo() }
    val onWatch = watch.any { it.ticker.id == ticker.id }
    val alert = watch.firstOrNull { it.ticker.id == ticker.id }?.alert
    val px = q?.price ?: h?.price

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = C.text) }
            Column(Modifier.weight(1f)) {
                T(ticker.display, 18.sp, weight = FontWeight.ExtraBold)
                T("${h?.name ?: q?.name ?: ""} · ${ticker.exchangeLabel}", 12.sp, C.muted, maxLines = 1)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                T(px?.let { "$" + price(it) } ?: "—", 32.sp, weight = FontWeight.ExtraBold, num = true)
                T("${q?.change?.let { money(it, true) } ?: "—"} (${pct(q?.changePct)}) today", 13.sp, C.gain(q?.changePct), FontWeight.Bold, num = true)
            }
            if (h != null) { val (bg, fg) = C.health(healthOf(h)); Badge(healthOf(h).label, bg, fg) }
        }
        if (row != null && row.paysIncome) {
            val nextAmt = vm.expectedFor(row.h, i, java.time.LocalDate.now(), java.time.LocalDate.now().plusMonths(13))
                .firstOrNull { it.kind == com.brightwick.dividends.data.CalEvent.Kind.PAY }
            Row(
                Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp).fillMaxWidth()
                    .background(C.heroBg, RoundedCornerShape(12.dp)).border(1.dp, C.heroBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    T("Next ${freqLabel(i?.perYear).lowercase()} payment", 12.sp, C.heroLabel)
                    T(nextAmt?.let { shortDate(it.date) + " (est.)" } ?: "—", 15.sp, weight = FontWeight.ExtraBold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    T(nextAmt?.let { money(it.amountCad) } ?: money(row.annualCad / 12), 18.sp, C.mint, FontWeight.ExtraBold, num = true)
                    T("${money(row.annualCad / 12)} /mo average", 11.sp, C.heroLabel, num = true)
                }
            }
        }

        // Income stats grid
        val perYear = i?.perYear ?: 0
        val annualPs = i?.annualPerShare ?: 0.0
        val stats = listOf(
            "Pays" to (if (i?.rate != null && perYear > 0) "${rate(i.rate)} ${freqLabel(perYear).lowercase()}" else "—"),
            "Fwd yield" to (if (px != null && px > 0 && annualPs > 0) String.format(Locale.CANADA, "%.1f%%", annualPs / px * 100) else "—"),
            "On your cost" to (row?.yocPct?.let { String.format(Locale.CANADA, "%.1f%%", it) } ?: "—"),
            "Your income" to (row?.annualCad?.takeIf { it > 0 }?.let { money(it).removeSuffix(".00") + " /yr" } ?: "—"),
            "Next pay" to (row?.nextPay?.let { shortDate(it) + " est." } ?: "—"),
            "12-mo rate" to (i?.change12m?.let { pct(it) } ?: "—"),
        )
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            stats.chunked(3).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    line.forEach { (k, v) ->
                        Column(
                            Modifier.weight(1f).background(C.surface, RoundedCornerShape(12.dp)).border(1.dp, C.border, RoundedCornerShape(12.dp)).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            T(k, 11.sp, C.muted)
                            val color = when {
                                k == "Your income" -> C.mint
                                k == "12-mo rate" && (i?.change12m ?: 0.0) < 0 -> C.warn
                                else -> C.text
                            }
                            T(v, 14.sp, color, FontWeight.ExtraBold, num = true, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Paying you or paying you back?
        if (h != null) {
            val loss = h.priceGainCad
            val recv = h.currentDividendsCad
            val total = loss + recv
            Card(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
                T(if (loss < 0) "Is it paying you, or paying you back?" else "Price gain plus income", 15.sp, weight = FontWeight.ExtraBold)
                Row(Modifier.fillMaxWidth()) {
                    T(if (loss < 0) "Price loss on your shares" else "Price gain on your shares", 13.sp, C.muted, modifier = Modifier.weight(1f))
                    T(money(loss, true), 13.sp, if (loss < 0) C.warn else C.mint, FontWeight.ExtraBold, num = true)
                }
                Row(Modifier.fillMaxWidth()) {
                    T("Distributions on shares you hold", 13.sp, C.muted, modifier = Modifier.weight(1f))
                    T(money(recv, true), 13.sp, C.mint, FontWeight.ExtraBold, num = true)
                }
                if (loss < 0) ProgressBar((recv / -loss).toFloat(), track = C.warnBg, height = 10.dp)
                Row(Modifier.fillMaxWidth()) {
                    T("Total return", 13.sp, weight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    T("${money(total, true)} (${pct(if (h.costCad > 0) total / h.costCad * 100 else null)})", 13.sp, if (total >= 0) C.mint else C.warn, FontWeight.ExtraBold, num = true)
                }
                if (loss < 0) {
                    val share = (recv / -loss * 100).coerceAtMost(999.0)
                    val monthlyNow = (row?.annualCad ?: 0.0) / 12
                    val text = if (total >= 0) "Distributions have more than made up for the price drop (${share.toInt()}% covered)."
                    else if (monthlyNow > 0) "Distributions have made up ${share.toInt()}% of the price drop. At today's rate and price, the rest takes about ${ceil(-total / monthlyNow).toInt()} more months."
                    else "Distributions have made up ${share.toInt()}% of the price drop."
                    T(text, 12.sp, C.textSoft)
                }
                if (h.soldDividendsCad > 0.5) T("Not counted: ${money(h.soldDividendsCad)} paid on shares you've since sold. Those belong with the gain or loss you made when you sold them.", 11.sp, C.muted)
                if (h.currency == "USD") T("U.S. dollar amounts are converted at today's rate.", 11.sp, C.muted)
            }
        }

        // Distribution history
        if (i != null && i.history.isNotEmpty()) {
            val hist = i.sorted.takeLast(18)
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    T("Distribution per share", 17.sp, weight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    T("last ${hist.size} payments", 12.sp, C.muted)
                }
                Spacer(Modifier.height(12.dp))
                val mx = hist.maxOf { it.amount }
                Row(Modifier.fillMaxWidth().height(110.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
                    hist.forEachIndexed { k, e ->
                        val cut = k > 0 && e.amount < hist[k - 1].amount * 0.995
                        val raise = k > 0 && e.amount > hist[k - 1].amount * 1.005
                        Box(Modifier.weight(1f).height((106 * e.amount / mx).toFloat().coerceAtLeast(2f).dp)
                            .background(if (cut) C.warn else if (raise) C.mint else C.mintDim, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    T(shortDate(hist.first().exDate) + " " + hist.first().exDate.year, 10.sp, C.muted, modifier = Modifier.weight(1f))
                    T(shortDate(hist.last().exDate) + " " + hist.last().exDate.year, 10.sp, C.muted)
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(C.mintDim, RoundedCornerShape(3.dp))); T("Unchanged", 12.sp, C.muted)
                    Box(Modifier.size(10.dp).background(C.warn, RoundedCornerShape(3.dp))); T("Cut", 12.sp, C.muted)
                    Box(Modifier.size(10.dp).background(C.mint, RoundedCornerShape(3.dp))); T("Raised", 12.sp, C.muted)
                }
                i.lastChange?.let { c ->
                    T("Last change ${shortDate(c.date)} ${c.date.year}: ${rate(c.from)} → ${rate(c.to)} (${pct(c.pct)})", 12.sp, if (c.isCut) C.warn else C.mint, modifier = Modifier.padding(top = 6.dp))
                }
            }
        } else if (i != null) {
            T("No distributions found for ${ticker.display}.", 13.sp, C.muted, modifier = Modifier.padding(20.dp))
        }

        // Payments to you
        if (h != null && h.dividends.isNotEmpty()) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
                T("Payments to you", 17.sp, weight = FontWeight.ExtraBold, modifier = Modifier.padding(bottom = 6.dp))
                h.dividends.take(12).forEach { d ->
                    HorizontalDivider(color = C.line)
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                        T(d.date, 13.sp, C.textSoft, modifier = Modifier.weight(1f))
                        T("${price(d.amount)} ${d.currency}", 13.sp, C.mint, FontWeight.ExtraBold, num = true)
                    }
                }
                HorizontalDivider(color = C.line)
                T("${h.dividends.size} payments · ${money(h.dividendsCad)} in total", 12.sp, C.muted, num = true, modifier = Modifier.padding(top = 8.dp))
            }
        }

        // Price chart
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
            T("Price", 17.sp, weight = FontWeight.ExtraBold)
            Box(Modifier.fillMaxWidth().height(140.dp).padding(top = 8.dp), contentAlignment = Alignment.Center) {
                if (series.size < 2) T("Loading chart…", 12.sp, C.muted)
                else LineChart(series, Modifier.fillMaxWidth().height(130.dp),
                    if (series.last().v >= series.first().v) C.up else C.down, 2.dp, baseline = h?.avgCost)
            }
            if (h?.avgCost != null) T("Dashed line: your average cost ${price(h.avgCost)}", 11.sp, C.mint)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Range.entries.forEach { r -> Pill(r == range, r.label, { range = r }) }
            }
        }

        // Alerts
        Card(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp), pad = 6.dp) {
            ToggleRow("Tell me when the distribution changes", ticker.id !in muted) { vm.setChangeAlert(ticker, it) }
            HorizontalDivider(color = C.line)
            ToggleRow("Remind me the day before ex-date", ticker.id in reminders) { vm.setExReminder(ticker, it) }
        }

        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { if (onWatch) vm.removeWatch(ticker) else vm.addWatch(if (ticker.market == "CA") "${ticker.base}.${ticker.venue}" else ticker.base) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) { Text(if (onWatch) "On watchlist ✓" else "Add to watchlist", color = C.text) }
            Button(
                onClick = { showAlert = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = C.heroBg, contentColor = C.mint),
            ) { Text(if (alert != null) "Alert ${price(alert)}" else "Price alert") }
        }
    }

    if (showAlert) AlertDialogFor(ticker.display, alert, q?.price, onDismiss = { showAlert = false }) { v ->
        vm.setAlert(ticker, v); showAlert = false
    }
}

@Composable
private fun ToggleRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        T(label, 14.sp, weight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Switch(on, onChange, colors = SwitchDefaults.colors(checkedTrackColor = C.mint, checkedThumbColor = C.bg))
    }
}

@Composable
fun AlertDialogFor(sym: String, current: Double?, last: Double?, onDismiss: () -> Unit, onSave: (Double?) -> Unit) {
    var text by remember { mutableStateOf(current?.let { price(it).replace(",", "") } ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Price alert for $sym") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("You'll get a notification when the price crosses this level. The app checks about every 15 minutes." +
                    (last?.let { " Last price: ${price(it)}." } ?: ""), fontSize = 13.sp)
                OutlinedTextField(text, { text = it }, label = { Text("Alert price") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
        },
        confirmButton = { TextButton(onClick = { text.toDoubleOrNull()?.let(onSave) }) { Text("Save") } },
        dismissButton = {
            Row {
                if (current != null) TextButton(onClick = { onSave(null) }) { Text("Remove") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

