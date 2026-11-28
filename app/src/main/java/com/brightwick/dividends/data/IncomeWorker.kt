package com.brightwick.dividends.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.brightwick.dividends.MainActivity
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Runs about twice a day in the background:
 *  - notices when a holding's per-share distribution changes (cut or raise);
 *  - reminds you the day before an (estimated) ex-date, for holdings you turned that on for.
 */
class IncomeWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val store = Store(applicationContext)
        val positions = store.positions
        if (positions.isEmpty()) return Result.success()
        val src = YahooProvider()
        val cache = store.divInfo.toMutableMap()
        val unitsById = positions.groupBy { it.ticker.id }.mapValues { (_, l) -> l.sumOf { it.units } }
        val tickers = positions.map { it.ticker }.distinctBy { it.id }
        val muted = store.changeMuted
        val reminders = store.exReminders
        val tomorrow = LocalDate.now().plusDays(1)

        for (t in tickers) {
            val info = runCatching { src.dividendInfo(t.yahoo) }.getOrNull() ?: cache[t.id] ?: continue
            cache[t.id] = info
            val rate = info.last?.amount ?: continue
            val seen = store.lastSeenRate(t.id)
            if (seen != null && seen > 0 && abs(rate - seen) / seen > 0.005 && t.id !in muted) {
                val pct = (rate - seen) / seen * 100
                val verb = if (rate < seen) "cut" else "raised"
                notify(
                    "${t.display} distribution $verb ${String.format(Locale.CANADA, "%.1f%%", abs(pct))}",
                    String.format(Locale.CANADA, "Now %.4f per share (was %.4f). Your forward income has been updated.", rate, seen),
                    ("chg" + t.id).hashCode(),
                )
            }
            store.setLastSeenRate(t.id, rate)

            if (t.id in reminders) {
                val nextEx = info.projectedExDates(tomorrow.plusDays(1)).firstOrNull { it >= tomorrow }
                if (nextEx == tomorrow && store.remindedFor(t.id) != nextEx.toString()) {
                    val est = (unitsById[t.id] ?: 0.0) * rate
                    notify(
                        "${t.display} goes ex-dividend tomorrow (estimated)",
                        String.format(Locale.CANADA, "Hold it at today's close to get about %.2f %s.", est, info.currency ?: ""),
                        ("ex" + t.id).hashCode(),
                    )
                    store.setRemindedFor(t.id, nextEx.toString())
                }
            }
        }
        store.divInfo = cache
        return Result.success()
    }

    private fun notify(title: String, text: String, id: Int) {
        val ctx = applicationContext
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Distribution news", NotificationManager.IMPORTANCE_DEFAULT))
        val tap = PendingIntent.getActivity(ctx, 1, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(tap).setAutoCancel(true).build()
        NotificationManagerCompat.from(ctx).notify(id, n)
    }

    companion object {
        private const val NAME = "income-checks"
        private const val CHANNEL = "distributions"

        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<IncomeWorker>(12, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
