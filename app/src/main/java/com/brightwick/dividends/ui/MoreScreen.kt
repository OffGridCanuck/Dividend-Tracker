package com.brightwick.dividends.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brightwick.dividends.data.AppViewModel

enum class Sub { MARKETS, WATCHLIST, PERFORMANCE, REBALANCE, SETTINGS }

@Composable
fun MoreScreen(vm: AppViewModel, onOpen: (Sub) -> Unit) {
    val goal by vm.monthlyGoal.collectAsState()
    var editGoal by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        T("More", 24.sp, weight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        Item(Icons.Filled.Public, "Markets", "Indices, currencies, commodities and movers") { onOpen(Sub.MARKETS) }
        Item(Icons.Filled.StarOutline, "Watchlist", "Symbols you follow and price alerts") { onOpen(Sub.WATCHLIST) }
        Item(Icons.AutoMirrored.Filled.ShowChart, "Performance", "Value, daily moves and price charts") { onOpen(Sub.PERFORMANCE) }
        Item(Icons.Filled.Balance, "Rebalancing", "Target weights per account and what to buy or sell") { onOpen(Sub.REBALANCE) }
        Item(Icons.Filled.Flag, "Income goal", if (goal > 0) money(goal).removeSuffix(".00") + " per month" else "Not set") { editGoal = true }
        Item(Icons.Filled.Settings, "Settings", "Wealthsimple keys, quote source, diagnostics") { onOpen(Sub.SETTINGS) }
    }
    if (editGoal) GoalDialog(goal, { editGoal = false }) { vm.setGoal(it); editGoal = false }
}

@Composable
private fun Item(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp)) {
        HorizontalDivider(color = C.line)
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick).padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(icon, null, tint = C.mint)
            Column(Modifier.weight(1f)) {
                T(title, 15.sp, weight = FontWeight.Bold)
                T(subtitle, 12.sp, C.muted)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = C.muted)
        }
    }
}
