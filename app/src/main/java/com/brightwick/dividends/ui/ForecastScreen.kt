package com.brightwick.dividends.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import com.brightwick.dividends.data.incomeRows
import java.time.Year
import kotlin.math.roundToInt

@Composable
fun ForecastScreen(vm: AppViewModel) {
    val quotes by vm.quotes.collectAsState()
    val positions by vm.positions.collectAsState()
    val divs by vm.dividends.collectAsState()
    val info by vm.divInfo.collectAsState()
    val acct by vm.selectedAccount.collectAsState()
    val goal by vm.monthlyGoal.collectAsState()
    val holdings = remember(quotes, positions, divs, acct, info) { vm.holdings(positions, divs, acct, info) }
    val rows = remember(holdings, info) { vm.incomeRows(holdings, info) }
    val value0 = holdings.sumOf { it.valueCad }
    val income0 = rows.sumOf { it.annualCad }
    // Your funds' own 12-month change in payout, weighted by income: the honest starting assumption.
    val weighted = rows.filter { it.annualCad > 0 && it.info?.change12m != null }
    val histChange = if (weighted.isEmpty()) 0.0 else weighted.sumOf { it.annualCad * it.info!!.change12m!! } / weighted.sumOf { it.annualCad }

    var contrib by rememberSaveable { mutableFloatStateOf(500f) }
    var g by rememberSaveable { mutableFloatStateOf(histChange.coerceIn(-20.0, 10.0).roundToInt().toFloat()) }
    var p by rememberSaveable { mutableFloatStateOf(0f) }
    var drip by rememberSaveable { mutableStateOf(true) }
    var years by rememberSaveable { mutableIntStateOf(10) }

    var value = value0
    var y = if (value0 > 0) income0 / value0 else 0.0
    val monthly = mutableListOf<Double>()
    var goalYear: Int? = null
    for (t in 1..years) {
        val income = value * y
        value = value * (1 + p / 100) + contrib * 12 + if (drip) income else 0.0
        y = y * (1 + g / 100) / (1 + p / 100)
        val m = value * y / 12
        monthly += m
        if (goalYear == null && goal > 0 && m >= goal) goalYear = Year.now().value + t
    }
    val end = monthly.lastOrNull() ?: 0.0

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
            T("Forecast", 24.sp, weight = FontWeight.ExtraBold)
            T("How your income could snowball", 13.sp, C.muted)
        }
        Column(
            Modifier.padding(20.dp).fillMaxWidth().background(C.heroBg, RoundedCornerShape(18.dp))
                .border(1.dp, C.heroBorder, RoundedCornerShape(18.dp)).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            T("Monthly income in ${Year.now().value + years}", 13.sp, C.heroLabel, FontWeight.SemiBold)
            T(money(end).removeSuffix(".00") + " /mo", 36.sp, weight = FontWeight.ExtraBold, num = true)
            Line("Today", money(income0 / 12) + " /mo")
            if (goal > 0) Line("${money(goal).removeSuffix(".00")} /mo goal", goalYear?.let { "reached in $it" } ?: "not reached in $years years",
                if (goalYear != null) C.mint else C.warn)
            Line("Portfolio value then", money(value).removeSuffix(".00"))
        }

        Box(Modifier.padding(horizontal = 20.dp)) {
            Bars(monthly, monthly.map { false }, emptyList(), height = 140.dp, color = C.mint)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
            T("${Year.now().value + 1}", 10.sp, C.muted, modifier = Modifier.weight(1f))
            T("${Year.now().value + years}", 10.sp, C.muted)
        }

        Card(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
            T("Assumptions", 15.sp, weight = FontWeight.ExtraBold)
            SliderRow("Add each month", money(contrib.toDouble()).removeSuffix(".00"), contrib, 0f..3000f, 29) { contrib = it }
            SliderRow("Distribution change per year", sign(g), g, -20f..10f, 29, if (g < 0) C.warn else C.mint) { g = it.roundToInt().toFloat() }
            T("Your income-weighted 12-month payout change: ${pct(histChange)}. Covered-call funds often trim payouts.", 11.sp, C.muted)
            SliderRow("Price change per year", sign(p), p, -20f..10f, 29, if (p < 0) C.warn else C.mint) { p = it.roundToInt().toFloat() }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                T("Reinvest distributions (DRIP)", 14.sp, weight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Switch(drip, { drip = it }, colors = SwitchDefaults.colors(checkedTrackColor = C.mint, checkedThumbColor = C.bg))
            }
            Row(Modifier.fillMaxWidth().background(C.bg, RoundedCornerShape(12.dp)).padding(4.dp)) {
                listOf(5, 10, 20).forEach { n -> Pill(years == n, "$n years", { years = n }, Modifier.weight(1f)) }
            }
            T("Before tax. A projection, not a promise: it assumes these rates hold every year.", 11.sp, C.muted)
        }
    }
}

private fun sign(v: Float): String = (if (v > 0) "+" else if (v < 0) "−" else "") + kotlin.math.abs(v.roundToInt()) + "% / yr"

@Composable
private fun Line(label: String, value: String, color: androidx.compose.ui.graphics.Color = C.text) {
    Row(Modifier.fillMaxWidth()) {
        T(label, 13.sp, C.heroLabel, modifier = Modifier.weight(1f))
        T(value, 13.sp, color, FontWeight.ExtraBold, num = true)
    }
}

@Composable
private fun SliderRow(
    label: String, valueLabel: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int,
    valueColor: androidx.compose.ui.graphics.Color = C.text, onChange: (Float) -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            T(label, 13.sp, C.textSoft, modifier = Modifier.weight(1f))
            T(valueLabel, 13.sp, valueColor, FontWeight.ExtraBold, num = true)
        }
        Slider(value, onChange, valueRange = range, steps = steps,
            colors = SliderDefaults.colors(thumbColor = C.mint, activeTrackColor = C.mint, inactiveTrackColor = C.border),
            modifier = Modifier.height(36.dp))
    }
}
