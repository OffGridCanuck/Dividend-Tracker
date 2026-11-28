package com.brightwick.dividends.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.brightwick.dividends.data.calendarEvents
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun CalendarScreen(vm: AppViewModel, onOpen: (Ticker) -> Unit) {
    val quotes by vm.quotes.collectAsState()
    val positions by vm.positions.collectAsState()
    val divs by vm.dividends.collectAsState()
    val info by vm.divInfo.collectAsState()
    val acct by vm.selectedAccount.collectAsState()
    var offset by rememberSaveable { mutableStateOf(0) }
    var showEx by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }

    val month = YearMonth.now().plusMonths(offset.toLong())
    val holdings = remember(quotes, positions, divs, acct, info) { vm.holdings(positions, divs, acct, info) }
    val events = remember(holdings, info, divs, month, acct) {
        vm.calendarEvents(holdings, info, month.atDay(1), month.atEndOfMonth(), acct)
    }
    val shown = events.filter { showEx || it.kind == CalEvent.Kind.PAY }
    val payTotal = events.filter { it.kind == CalEvent.Kind.PAY }.sumOf { it.amountCad }
    val received = events.filter { it.kind == CalEvent.Kind.PAY && !it.estimated }.sumOf { it.amountCad }
    val selDate = LocalDate.parse(selected)
    val byDay = shown.groupBy { it.date }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { offset-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month", tint = C.text) }
            Column(Modifier.weight(1f)) {
                T("Calendar", 24.sp, weight = FontWeight.ExtraBold)
                T(month.month.getDisplayName(TextStyle.FULL, Locale.CANADA) + " " + month.year, 13.sp, C.muted)
            }
            IconButton(onClick = { offset++ }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month", tint = C.text) }
            Column(horizontalAlignment = Alignment.End) {
                T(if (offset < 0) "Received" else "Expected", 12.sp, C.muted)
                T(money(payTotal), 18.sp, C.mint, FontWeight.ExtraBold, num = true)
            }
        }
        if (offset == 0 && received > 0) T("${money(received)} received so far this month", 12.sp, C.muted, modifier = Modifier.padding(horizontal = 20.dp))

        Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp).fillMaxWidth().background(C.surface, RoundedCornerShape(12.dp)).padding(4.dp)) {
            Pill(!showEx, "Pay dates", { showEx = false }, Modifier.weight(1f))
            Pill(showEx, "Pay + ex-dates", { showEx = true }, Modifier.weight(1f))
        }

        // Month grid
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth()) {
                listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { T(it, 11.sp, C.muted) }
                }
            }
            val lead = month.atDay(1).dayOfWeek.value % 7
            val cells: List<LocalDate?> = List(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    week.forEach { d ->
                        if (d == null) Spacer(Modifier.weight(1f))
                        else {
                            val ev = byDay[d].orEmpty()
                            val sel = d == selDate
                            val isToday = d == LocalDate.now()
                            Column(
                                Modifier.weight(1f).height(52.dp)
                                    .background(if (sel) C.heroBg else C.surface, RoundedCornerShape(10.dp))
                                    .border(if (sel) 1.5.dp else 1.dp, if (sel) C.mint else if (isToday) C.muted else C.line, RoundedCornerShape(10.dp))
                                    .clickable { selected = d.toString() },
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                            ) {
                                T(d.dayOfMonth.toString(), 14.sp, weight = FontWeight.Bold, num = true)
                                Row(Modifier.padding(top = 4.dp).height(6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    if (ev.any { it.kind == CalEvent.Kind.PAY }) Box(Modifier.size(6.dp).background(C.mint, CircleShape))
                                    if (ev.any { it.kind == CalEvent.Kind.EX }) Box(Modifier.size(6.dp).background(C.warn, RoundedCornerShape(1.dp)))
                                }
                            }
                        }
                    }
                    repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Row(Modifier.padding(top = 8.dp, start = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(C.mint, CircleShape)); T("Pay date", 12.sp, C.muted)
                Box(Modifier.size(8.dp).background(C.warn, RoundedCornerShape(1.dp))); T("Ex-date (own it the day before)", 12.sp, C.muted)
            }
        }

        // Selected day
        Card(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
            val dayEv = byDay[selDate].orEmpty()
            Row(Modifier.fillMaxWidth()) {
                T(selDate.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.CANADA)), 16.sp, weight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                val t = dayEv.filter { it.kind == CalEvent.Kind.PAY }.sumOf { it.amountCad }
                if (t > 0) T(money(t), 14.sp, C.mint, FontWeight.ExtraBold, num = true)
            }
            if (dayEv.isEmpty()) T("Nothing on this day. Tap a day with a dot.", 13.sp, C.muted)
            dayEv.forEach { e -> DayEventRow(e) { onOpen(e.ticker) } }
        }

        // Whole month list
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp)) {
            T("All of ${month.month.getDisplayName(TextStyle.FULL, Locale.CANADA)}", 17.sp, weight = FontWeight.ExtraBold, modifier = Modifier.padding(bottom = 6.dp))
            if (shown.isEmpty()) T("No payments this month.", 13.sp, C.muted)
            shown.forEach { e -> EventRow(e) { onOpen(e.ticker) } }
            T("Estimated dates follow each fund's past schedule until it announces. Received amounts come from Wealthsimple.",
                11.sp, C.muted, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

@Composable
private fun DayEventRow(e: CalEvent, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (e.kind == CalEvent.Kind.EX) Badge("EX", C.warnBg, C.warn) else Badge("PAY", C.heroBg, C.mint)
        Column(Modifier.weight(1f)) {
            T(e.ticker.display, 14.sp, weight = FontWeight.ExtraBold)
            val detail = if (e.units != null && e.perShare != null) "${qty(e.units)} sh × ${rate(e.perShare)}" else "Received"
            T(detail + if (e.estimated) " · est." else "", 12.sp, C.muted, num = true)
        }
        T(money(e.amountCad), 14.sp, weight = FontWeight.ExtraBold, num = true)
    }
}
