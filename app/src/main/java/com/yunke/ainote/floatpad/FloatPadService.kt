package com.yunke.ainote.floatpad

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import android.widget.Toast
import com.yunke.ainote.R

/**
 * 悬浮速记窗：悬浮窗权限下叠加一个可拖动的输入面板。
 * 保存回调回到本地数据库（通过 [FloatPadBridge]），关闭即销毁服务。
 */
class FloatPadService : Service() {

    private var overlayView: View? = null

    companion object {
        fun start(ctx: Context) {
            val intent = Intent(ctx, FloatPadService::class.java)
            ctx.startForegroundService(intent)
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, FloatPadService::class.java))
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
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
            android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = 40
        params.y = 120
        windowManager.addView(container, params)

        val input = container.findViewById<EditText>(R.id.float_input)
        val closeBtn = container.findViewById<ImageButton>(R.id.float_close)
        val saveBtn = container.findViewById<ImageButton>(R.id.float_save)

        closeBtn.setOnClickListener { stopSelf() }
        saveBtn.setOnClickListener {
            val text = input.text.toString().trim()
            if (text.isNotBlank()) {
                FloatPadBridge.onSaveNote(this, text)
                Toast.makeText(this, "已速记", Toast.LENGTH_SHORT).show()
            }
            stopSelf()
        }

        // 简单拖动
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        container.setOnTouchListener { _, event ->
            when (event.action) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                android.view.MotionEvent.ACTION_MOVE -> {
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
