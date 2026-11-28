package com.brightwick.dividends

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.brightwick.dividends.data.AlertWorker
import com.brightwick.dividends.data.AppViewModel
import com.brightwick.dividends.data.IncomeWorker
import com.brightwick.dividends.data.Ticker
import com.brightwick.dividends.ui.AppTheme
import com.brightwick.dividends.ui.C
import com.brightwick.dividends.ui.CalendarScreen
import com.brightwick.dividends.ui.ForecastScreen
import com.brightwick.dividends.ui.HoldingScreen
import com.brightwick.dividends.ui.HoldingsScreen
import com.brightwick.dividends.ui.IncomeScreen
import com.brightwick.dividends.ui.MarketsScreen
import com.brightwick.dividends.ui.MoreScreen
import com.brightwick.dividends.ui.PortfolioScreen
import com.brightwick.dividends.ui.RebalanceScreen
import com.brightwick.dividends.ui.SettingsScreen
import com.brightwick.dividends.ui.Sub
import com.brightwick.dividends.ui.WatchlistScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    private val askNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        if (vm.store.watchlist.any { it.alert != null }) AlertWorker.schedule(this)
        IncomeWorker.schedule(this)

        // Live quotes only refresh while the app is on screen, to save battery and data.
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { vm.runQuotes() } }

        setContent {
            AppTheme {
                var tab by rememberSaveable { mutableStateOf(0) }
                var sub by rememberSaveable { mutableStateOf<Sub?>(null) }
                var detail by rememberSaveable(stateSaver = TickerSaver) { mutableStateOf<Ticker?>(null) }
                val open: (Ticker) -> Unit = { detail = it }
                Scaffold(
                    containerColor = C.bg,
                    bottomBar = {
                        NavigationBar(containerColor = C.nav) {
                            val colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = C.bg, selectedTextColor = C.mint,
                                unselectedIconColor = C.muted, unselectedTextColor = C.muted, indicatorColor = C.mint,
                            )
                            listOf(
                                Triple("Income", Icons.Filled.Paid, 0), Triple("Calendar", Icons.Filled.CalendarMonth, 1),
                                Triple("Holdings", Icons.AutoMirrored.Filled.List, 2), Triple("Forecast", Icons.Filled.BarChart, 3),
                                Triple("More", Icons.Filled.MoreHoriz, 4),
                            ).forEach { (label, icon, i) ->
                                NavigationBarItem(
                                    selected = tab == i && detail == null && (i == 4 || sub == null),
                                    onClick = { tab = i; detail = null; sub = null },
                                    icon = { Icon(icon, contentDescription = null) },
                                    label = { Text(label) }, colors = colors,
                                )
                            }
                        }
                    },
                ) { pad ->
                    Box(Modifier.fillMaxSize().padding(pad)) {
                        val d = detail
                        val s = sub
                        when {
                            d != null -> HoldingScreen(vm, d) { detail = null }
                            s != null -> SubScreen(onBack = { sub = null }) {
                                when (s) {
                                    Sub.MARKETS -> MarketsScreen(vm, open)
                                    Sub.WATCHLIST -> WatchlistScreen(vm, open)
                                    Sub.PERFORMANCE -> PortfolioScreen(vm, onOpen = { detail = it.ticker }, onSettings = { sub = Sub.SETTINGS })
                                    Sub.REBALANCE -> RebalanceScreen(vm, open)
                                    Sub.SETTINGS -> SettingsScreen(vm)
                                }
                            }
                            tab == 0 -> IncomeScreen(vm, open, onCalendar = { tab = 1 }, onSettings = { tab = 4; sub = Sub.SETTINGS })
                            tab == 1 -> CalendarScreen(vm, open)
                            tab == 2 -> HoldingsScreen(vm, open)
                            tab == 3 -> ForecastScreen(vm)
                            else -> MoreScreen(vm) { tab = 4; sub = it }
                        }
                    }
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun SubScreen(onBack: () -> Unit, content: @androidx.compose.runtime.Composable () -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize()) {
        IconButton(onClick = onBack, modifier = Modifier.padding(start = 4.dp, top = 4.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = C.text)
        }
        Box(Modifier.weight(1f)) { content() }
    }
}

private val TickerSaver = Saver<Ticker?, String>(
    save = { it?.toJson()?.toString() ?: "" },
    restore = { s -> if (s.isEmpty()) null else Ticker.fromJson(org.json.JSONObject(s)) },
)
