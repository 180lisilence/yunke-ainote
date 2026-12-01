package com.yunke.ainote.reminder

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.yunke.ainote.R

/**
 * 提醒调度：AlarmManager 到点触发 [ReminderReceiver] 发本地通知。
 * 通知点击回到主界面；不做后台保活，锁屏/重启后由下次保存重新对齐。
 */
object ReminderScheduler {

    const val CHANNEL_ID = "ainote_reminder"
    const val EXTRA_NOTE_ID = "note_id"
    const val EXTRA_TITLE = "note_title"
    const val EXTRA_NOTIF_ID = "notif_id"

    private fun alarmManager(ctx: Context) =
        ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val exists = nm.getNotificationChannel(CHANNEL_ID)
            if (exists == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "笔记提醒",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply { description = "到点提醒待办与笔记" }
                nm.createNotificationChannel(ch)
            }
        }
    }

    /** 按笔记提醒时间注册/取消闹钟；reminderAt 为 null 表示取消。 */
    fun schedule(ctx: Context, noteId: String, title: String, reminderAt: Long?) {
        ensureChannel(ctx)
        val requestCode = noteId.hashCode()
        val pending = pendingIntent(ctx, noteId, title, requestCode)
        val am = alarmManager(ctx)
        am.cancel(pending)
        if (reminderAt == null || reminderAt <= System.currentTimeMillis()) return
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AlarmManager.RTC_WAKEUP
        } else {
            AlarmManager.RTC_WAKEUP
        }
        am.setExactAndAllowWhileIdle(type, reminderAt, pending)
    }

    fun cancel(ctx: Context, noteId: String) {
        val requestCode = noteId.hashCode()
        val pending = pendingIntent(ctx, noteId, "", requestCode)
        alarmManager(ctx).cancel(pending)
    }

    private fun pendingIntent(
        ctx: Context,
        noteId: String,
        title: String,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(ctx, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_NOTE_ID, noteId)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_NOTIF_ID, noteId.hashCode())
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        return PendingIntent.getBroadcast(ctx, requestCode, intent, flags)
    }

    /** 接收器回调里直接发通知。 */
    fun fire(ctx: Context, noteId: String, title: String) {
        ensureChannel(ctx)
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val content = title.ifBlank { "待办提醒" }
        val builder = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("云笺提醒")
            .setContentText(content)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        nm.notify(noteId.hashCode(), builder.build())
    }
}
