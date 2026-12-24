package com.dsh.giteelite.core.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dsh.giteelite.GiteeLiteApp
import com.dsh.giteelite.MainActivity
import com.dsh.giteelite.R
import com.dsh.giteelite.core.model.Parsers
import com.dsh.giteelite.core.model.asObjOrNull
import com.dsh.giteelite.core.network.ApiException
import com.dsh.giteelite.core.network.GiteeApi
import com.dsh.giteelite.core.network.TokenProvider
import kotlinx.serialization.json.JsonObject
import java.util.concurrent.TimeUnit

/**
 * 无 GMS / 无厂商推送凭证环境下的后台通知同步：
 * 使用 WorkManager 周期拉取 Gitee 未读数，通过系统通知渠道提醒。
 * 真正的即时推送仍需 vivo Push / 联盟统一推送凭证；这里作为可用的本地兜底，
 * 仅在用户主动开启“系统通知”后调度，且不采集/上传任何数据。
 */
class NotificationSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? GiteeLiteApp ?: return Result.success()
        val store = app.graph.store
        val settings = store.settings.value
        if (!settings.systemNotificationsEnabled) return Result.success()
        val active = store.account.value ?: return Result.success()
        val token = app.graph.tokenStore.readToken(active.login) ?: return Result.success()
        val api = GiteeApi(tokenProvider = object : TokenProvider {
            override fun currentToken(): String = token
        })
        return try {
            val el = api.getJson("/notifications/count")
            val obj = el.asObjOrNull() ?: return Result.retry()
            val count = Parsers.notificationCount(obj)
            NotificationSync.notifyIfNeeded(applicationContext, store, count.unread)
            Result.success()
        } catch (e: ApiException) {
            if (e.isUnauthorized) Result.success() else Result.retry()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

object NotificationSync {
    const val CHANNEL_ID = "giteelite_notifications"
    const val NOTIFICATION_ID = 4201
    const val EXTRA_OPEN_NOTIFICATIONS = "open_notifications"

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Gitee 未读通知",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = "后台同步发现新的 Gitee 未读通知时提醒"
                    setShowBadge(true)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    fun hasPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    fun notifyIfNeeded(context: Context, store: com.dsh.giteelite.core.data.LocalStore, unread: Int) {
        val last = store.lastNotifiedUnread()
        if (unread <= 0) {
            store.setLastNotifiedUnread(0)
            cancel(context)
            return
        }
        if (last < 0 || unread > last) {
            show(context, unread)
            store.setLastNotifiedUnread(unread)
        }
    }

    fun show(context: Context, unread: Int) {
        if (!hasPermission(context)) return
        ensureChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_NOTIFICATIONS, true)
        }
        val pi = PendingIntent.getActivity(
            context, 1001, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle("Gitee 轻览")
            .setContentText("你有 $unread 条未读通知")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_EMAIL)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification) }
    }

    fun cancel(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID) }
    }
}

object NotificationSyncScheduler {
    const val PERIODIC_WORK = "giteelite_notification_periodic"
    const val ONE_TIME_WORK = "giteelite_notification_now"

    fun apply(context: Context, enabled: Boolean, minutes: Int) {
        val wm = WorkManager.getInstance(context.applicationContext)
        if (!enabled) {
            wm.cancelUniqueWork(PERIODIC_WORK)
            NotificationSync.cancel(context)
            return
        }
        val interval = minutes.coerceIn(15, 240).toLong()
        val request = PeriodicWorkRequestBuilder<NotificationSyncWorker>(interval, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        wm.enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun syncNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<NotificationSyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(ONE_TIME_WORK, ExistingWorkPolicy.REPLACE, request)
    }
}
