package com.yunke.ainote.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 到点闹钟接收器：由 [ReminderScheduler] 注册，触发本地通知。 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        val ctx = context ?: return
        val noteId = intent?.getStringExtra(ReminderScheduler.EXTRA_NOTE_ID) ?: return
        val title = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE) ?: ""
        ReminderScheduler.fire(ctx, noteId, title)
    }
}
