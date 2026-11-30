package com.tmfrl.marketwidget.work

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.tmfrl.marketwidget.MainActivity
import com.tmfrl.marketwidget.data.CustomRepository
import com.tmfrl.marketwidget.data.Repository
import com.tmfrl.marketwidget.data.SettingsStore
import com.tmfrl.marketwidget.data.writeAtomic
import com.tmfrl.marketwidget.model.alertBasis
import com.tmfrl.marketwidget.model.alertText
import com.tmfrl.marketwidget.model.alertsToFire
import com.tmfrl.marketwidget.model.encodeAlertState
import com.tmfrl.marketwidget.model.formatChangeBadge
import com.tmfrl.marketwidget.model.formatPrice
import com.tmfrl.marketwidget.model.parseAlertState
import com.tmfrl.marketwidget.model.visibleQuotes
import java.io.File

private const val CHANNEL_ID = "price_alerts"

/**
 * 가격 알림(v1.11). 갱신 작업이 끝날 때마다 모든 지표(꺼 둔 것 포함)로 조건을 확인하고, 처음 넘은 알림만 보낸다.
 * 상태는 alert_state.json에 둔다. 알림 권한이 없으면(안드로이드 13+) 보내지 않고 상태만 고친다.
 */
object AlertNotifier {
    fun check(context: Context) {
        val settings = SettingsStore.forContext(context).read()
        if (settings.alerts.none { it.enabled }) return
        val data = Repository.forContext(context).cached() ?: return
        // 꺼 둔 지표에 건 알림도 확인한다
        val quotes = visibleQuotes(data.quotes, CustomRepository.forContext(context).cached(), settings.copy(hidden = emptyList()), data.fear_greed)
            .associateBy { it.id }
        val file = File(context.filesDir, "alert_state.json")
        val state = if (file.exists()) parseAlertState(file.readText()) else emptyMap()
        val (fire, next) = alertsToFire(settings.alerts, quotes, state)
        if (next != state) writeAtomic(file, encodeAlertState(next))
        if (fire.isEmpty() || !canNotify(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "가격 알림", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        fire.forEach { alert ->
            val quote = quotes[alert.quoteId] ?: return@forEach
            val (price, pct) = alertBasis(quote)
            val notification = Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(alertText(alert, quote.name))
                .setContentText("지금 ${formatPrice(price)} ${formatChangeBadge(pct)}")
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            manager.notify(alert.id.hashCode(), notification)
        }
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
}
