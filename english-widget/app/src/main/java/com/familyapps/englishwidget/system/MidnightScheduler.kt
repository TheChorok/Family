package com.familyapps.englishwidget.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.familyapps.englishwidget.store
import family.english.core.nextSeoulMidnight
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * 한국 시간 자정이 지나면 위젯을 새 날짜로 갱신.
 * 정확 알람 권한을 쓰지 않으므로 몇 분 늦을 수 있음. 그래도 위젯을 누르는 순간 날짜를 다시 계산하므로 동작은 정확함.
 */
object MidnightScheduler {
    private const val REQUEST_CODE = 1001

    fun schedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val at = nextSeoulMidnight(Instant.now()).toEpochMilli() + 30_000 // 자정 30초 뒤
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pendingIntent(context))
    }

    private fun pendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, MidnightReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}

internal val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/** 정산 + 오늘 문제 배정 + 위젯 갱신 후 다음 자정 예약 */
private fun BroadcastReceiver.refreshAsync(context: Context) {
    val pending = goAsync()
    receiverScope.launch {
        try {
            context.store.refresh()
            context.store.refreshWidgets()
        } finally {
            MidnightScheduler.schedule(context)
            pending.finish()
        }
    }
}

class MidnightReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = refreshAsync(context)
}

/** 재부팅, 시간·시간대 변경, 앱 업데이트 */
class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = refreshAsync(context)
}
