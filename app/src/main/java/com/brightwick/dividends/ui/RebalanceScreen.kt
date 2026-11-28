package com.brightwick.dividends.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brightwick.dividends.data.AppViewModel
import com.brightwick.dividends.data.Holding
import com.brightwick.dividends.data.Ticker
import java.util.Locale
import kotlin.math.abs

/** One holding on the rebalancing page. Money in CAD; shares in the holding's own units. */
private data class RebRow(
    val h: Holding,
    val weightPct: Double,
    val targetPct: Double?,
    val diffCad: Double?,
    val diffShares: Double?,
)

@Composable
fun RebalanceScreen(vm: AppViewModel, onOpen: (Ticker) -> Unit) {
    val quotes by vm.quotes.collectAsState()
    val positions by vm.positions.collectAsState()
    val divs by vm.dividends.collectAsState()
    val info by vm.divInfo.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val targets by vm.targets.collectAsState()
    // This page keeps its own account choice; targets can only be edited for one account.
    var acct by rememberSaveable { mutableStateOf<String?>(accounts.singleOrNull()?.id) }

    val accountIds = accounts.map { it.id }
    val perAccount = remember(quotes, positions, divs, info, accounts) {
        accountIds.associateWith { a -> vm.holdings(positions, divs, a, info) }
    }

    fun rowsFor(a: String): List<RebRow> {
        val hs = perAccount[a].orEmpty()
        val total = hs.sumOf { it.valueCad }
        val t = targets[a].orEmpty()
        return hs.map { h ->
            val w = if (total > 0) h.valueCad / total * 100 else 0.0
            val tp = t[h.ticker.id]
            val diff = tp?.let { it / 100 * total - h.valueCad }
            RebRow(h, w, tp, diff, diff?.let { sharesFor(vm, h, it) })
        }
    }

    val rows: List<RebRow> = remember(perAccount, targets, acct) {
        val a = acct
        if (a != null) rowsFor(a)
        else {
            // All accounts: weights are of the combined total; targets and trades add up each account's own.
            val all = vm.holdings(positions, divs, null, info)
            val grand = all.sumOf { it.valueCad }
            val byAcct = accountIds.associateWith { rowsFor(it).associateBy { r -> r.h.ticker.id } }
            all.map { h ->
                val parts = byAcct.values.mapNotNull { it[h.ticker.id] }
                val withTarget = accountIds.filter { targets[it].orEmpty().isNotEmpty() }
                val targetCad = withTarget.sumOf { id ->
                    val accTotal = perAccount[id].orEmpty().sumOf { it.valueCad }
                    (targets[id]?.get(h.ticker.id) ?: 0.0) / 100 * accTotal
                }
                val anyTarget = parts.any { it.targetPct != null }
                val diff = if (anyTarget) parts.sumOf { it.diffCad ?: 0.0 } else null
                RebRow(
                    h, if (grand > 0) h.valueCad / grand * 100 else 0.0,
                    if (anyTarget && grand > 0) targetCad / grand * 100 else null,
                    diff, diff?.let { sharesFor(vm, h, it) },
                )
            }
        }
    }.sortedByDescending { it.h.valueCad }

    val total = rows.sumOf { it.h.valueCad }
    val targetSum = acct?.let { a -> targets[a].orEmpty().filterKeys { k -> rows.any { it.h.ticker.id == k } }.values.sum() }
    val buys = rows.sumOf { (it.diffCad ?: 0.0).coerceAtLeast(0.0) }
    val sells = rows.sumOf { (it.diffCad ?: 0.0).coerceAtMost(0.0) }

    LazyColumn(Modifier.fillMaxWidth()) {
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                T("Rebalancing", 24.sp, weight = FontWeight.ExtraBold)
                T("Set a target weight for each holding in an account. The app works out what to buy or sell to get there.", 13.sp, C.muted)
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val chip = FilterChipDefaults.filterChipColors(selectedContainerColor = C.mint, selectedLabelColor = C.bg, labelColor = C.textSoft)
                if (accounts.size > 1) FilterChip(acct == null, { acct = null }, { Text("All accounts") }, colors = chip)
                accounts.forEach { a -> FilterChip(acct == a.id, { acct = a.id }, { Text(a.name) }, colors = chip) }
            }
        }
        item {
            Card(Modifier.padding(horizontal = 20.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Stat(if (acct == null) "All accounts" else "Account value", money(total).removeSuffix(".00"), modifier = Modifier.weight(1f))
                    if (targetSum != null) Stat("Targets set", String.format(Locale.CANADA, "%.1f%%", targetSum),
                        if (abs(targetSum - 100) < 0.05) C.mint else C.warn, Modifier.weight(1f))
                }
                if (buys > 0.5 || sells < -0.5) {
                    Row(Modifier.fillMaxWidth()) {
                        Stat("To buy", money(buys), C.mint, Modifier.weight(1f))
                        Stat("To sell", money(-sells), C.warn, Modifier.weight(1f))
                    }
                }
                when {
                    acct == null -> T("Targets are set one account at a time. This view adds up each account's targets and trades; weights are of all accounts together.", 12.sp, C.muted)
                    targetSum != null && abs(targetSum - 100) >= 0.05 ->
                        T("Targets add up to ${String.format(Locale.CANADA, "%.1f", targetSum)}%. Make them total 100% for a full rebalance. Holdings without a target are left alone.", 12.sp, C.warn)
                    else -> T("Trades use today's prices and this account's value only. Cash isn't included.", 12.sp, C.muted)
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp)) {
                T("Holding · shares · value", 11.sp, C.muted, modifier = Modifier.weight(1f))
                T("Weight → target", 11.sp, C.muted)
            }
        }
        items(rows, key = { it.h.ticker.id }) { r ->
            Column(Modifier.padding(horizontal = 20.dp)) {
                HorizontalDivider(color = C.line)
                RebalanceRow(r, acct, onOpen = { onOpen(r.h.ticker) }) { pct -> acct?.let { vm.setTarget(it, r.h.ticker.id, pct) } }
            }
        }
        item { T("Shares to trade are rounded to 2 decimals. Check prices before placing an order; this page doesn't trade for you.", 11.sp, C.muted, modifier = Modifier.padding(20.dp)) }
    }
}

private fun sharesFor(vm: AppViewModel, h: Holding, diffCad: Double): Double? {
    val px = h.price?.takeIf { it > 0 } ?: return null
    val native = if (h.currency.equals("USD", true)) diffCad / vm.fx() else diffCad
    return native / px
}

@Composable
private fun RebalanceRow(r: RebRow, acct: String?, onOpen: () -> Unit, onTarget: (Double?) -> Unit) {
    val h = r.h
    val tr = h.totalGainCad(true)
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clickable(onClick = onOpen), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    T(h.ticker.display, 16.sp, weight = FontWeight.ExtraBold)
                    T("  ${qty(h.units)} sh", 12.sp, C.muted, num = true)
                }
                T(money(h.valueCad), 14.sp, weight = FontWeight.Bold, num = true)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    T("Divs ${money(h.currentDividendsCad).removeSuffix(".00")}", 12.sp, C.mint, num = true)
                    T("Return ${pct(if (h.costCad > 0) tr / h.costCad * 100 else null)}", 12.sp, if (tr >= 0) C.mint else C.warn, num = true)
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                T(String.format(Locale.CANADA, "%.1f%%", r.weightPct), 15.sp, weight = FontWeight.ExtraBold, num = true)
                if (acct != null) TargetField(r.targetPct, onTarget)
                else T(r.targetPct?.let { "target " + String.format(Locale.CANADA, "%.1f%%", it) } ?: "no target", 12.sp, C.muted, num = true)
            }
        }
        val d = r.diffCad
        if (d != null) {
            val tiny = abs(d) < 1.0
            Row(
                Modifier.fillMaxWidth().background(if (tiny) C.surface else if (d > 0) C.heroBg else C.warnBg, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                if (tiny) T("On target", 13.sp, C.textSoft, FontWeight.Bold)
                else {
                    T(if (d > 0) "Buy" else "Sell", 13.sp, if (d > 0) C.mint else C.warn, FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    T(r.diffShares?.let { String.format(Locale.CANADA, "%,.2f sh · ", abs(it)) } ?: "", 13.sp, C.text, FontWeight.Bold, num = true)
                    T(money(abs(d)), 13.sp, if (d > 0) C.mint else C.warn, FontWeight.ExtraBold, num = true)
                }
            }
        }
    }
}

@Composable
private fun TargetField(value: Double?, onChange: (Double?) -> Unit) {
    var text by remember(value == null) { mutableStateOf(value?.let { trimPct(it) } ?: "") }
    OutlinedTextField(
        value = text,
        onValueChange = { v ->
            val clean = v.filter { it.isDigit() || it == '.' }.take(6)
            text = clean
            if (clean.isEmpty()) onChange(null) else clean.toDoubleOrNull()?.takeIf { it <= 100 }?.let { onChange(it) }
        },
        modifier = Modifier.width(96.dp),
        singleLine = true,
        placeholder = { Text("target", fontSize = 12.sp) },
        suffix = { Text("%", fontSize = 13.sp) },
        textStyle = TextStyle(fontSize = 14.sp, textAlign = TextAlign.End, color = C.text),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = C.mint, unfocusedBorderColor = C.border),
    )
}

private fun trimPct(v: Double): String = if (v == Math.floor(v)) v.toInt().toString() else String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')
