package com.yunke.ainote.floatpad

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.ImageButton
import android.widget.Toast
import com.yunke.ainote.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 悬浮速记窗：悬浮窗权限下叠加一个可拖动的输入面板。
 * 保存回调回到本地数据库（通过 [FloatPadBridge]），关闭即销毁服务。
 */
class FloatPadService : Service() {

    private var overlayView: View? = null

    companion object {
        private const val CHANNEL_ID = "ainote_float_pad"
        private const val NOTIF_ID = 2001

        fun start(ctx: Context) {
            val intent = Intent(ctx, FloatPadService::class.java)
            ctx.startForegroundService(intent)
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, FloatPadService::class.java))
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "速记窗", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
    }

    private fun foregroundNotification(): Notification {
        ensureChannel()
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("云笺速记窗")
            .setContentText("速记窗正在运行")
            .setPriority(Notification.PRIORITY_LOW)
            .setOngoing(true)
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        startForeground(NOTIF_ID, foregroundNotification())
        val root = android.widget.FrameLayout(this)
        val container = LayoutInflater.from(this).inflate(R.layout.float_pad, root, false)
        overlayView = container
        val windowManager = getSystemService(WINDOW_SERVICE) as android.view.WindowManager
        val params = android.view.WindowManager.LayoutParams(
            android.view.WindowManager.LayoutParams.WRAP_CONTENT,
            android.view.WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION") android.view.WindowManager.LayoutParams.TYPE_PHONE,
            // 去掉 FLAG_NOT_FOCUSABLE：否则窗口不能获焦，EditText 拉不起输入法。
            // NOT_TOUCH_MODAL 让窗口外触摸仍可穿透到下层；ADJUST_RESIZE 跟随键盘收缩。
            android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        )
        params.softInputMode = android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or
            android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        params.gravity = Gravity.TOP or Gravity.START
        params.x = 40
        params.y = 120
        windowManager.addView(container, params)

        val input = container.findViewById<EditText>(R.id.float_input)
        val closeBtn = container.findViewById<ImageButton>(R.id.float_close)
        val saveBtn = container.findViewById<ImageButton>(R.id.float_save)

        // 点击输入框主动获焦并拉起输入法
        input.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
                imm.showSoftInput(input, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
            }
        }
        input.setOnClickListener {
            input.requestFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
            imm.showSoftInput(input, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
        }

        closeBtn.setOnClickListener { stopSelf() }
        saveBtn.setOnClickListener {
            val text = input.text.toString().trim()
            if (text.isEmpty()) {
                Toast.makeText(this, "先写点内容再保存", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            saveBtn.isEnabled = false
            // 切到 IO 写库，结果回到主线程给明确反馈，成功后再关窗
            CoroutineScope(Dispatchers.IO).launch {
                var ok = false
                FloatPadBridge.onSaveNote(this@FloatPadService, text) { success -> ok = success }
                withContext(Dispatchers.Main) {
                    if (ok) {
                        Toast.makeText(this@FloatPadService, "已保存到速记", Toast.LENGTH_SHORT).show()
                        stopSelf()
                    } else {
                        saveBtn.isEnabled = true
                        Toast.makeText(this@FloatPadService, "保存失败，请重试", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        // 简单拖动：只绑标题栏区域，避免与输入框点击/输入冲突
        val titleBar = container.findViewById<View>(R.id.float_title_bar)
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        titleBar?.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (event.rawX - touchX).toInt()
                    params.y = startY + (event.rawY - touchY).toInt()
                    windowManager.updateViewLayout(container, params)
                    true
                }
                else -> false
            }
        }
    }

    override fun onDestroy() {
        overlayView?.let { v ->
            runCatching {
                val wm = getSystemService(WINDOW_SERVICE) as android.view.WindowManager
                wm.removeView(v)
            }
        }
        overlayView = null
        super.onDestroy()
    }
}
