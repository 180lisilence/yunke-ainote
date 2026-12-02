package com.yunke.ainote.log

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 一条运行日志。 */
data class LogEntry(
    val time: String,
    val level: String,
    val tag: String,
    val message: String,
)

/**
 * 轻量内存日志缓冲：详细异常只落在这里与系统 logcat，
 * 界面文案对外脱敏，避免把服务器地址、堆栈等细节直接暴露给用户。
 */
object AppLog {
    private const val MAX = 200
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    @Synchronized
    fun record(level: String, tag: String, message: String, t: Throwable? = null) {
        val full = if (t != null) "$message\n${Log.getStackTraceString(t)}" else message
        val entry = LogEntry(fmt.format(Date()), level, tag, full)
        _entries.value = (_entries.value + entry).takeLast(MAX)
        when (level) {
            "E" -> Log.e(tag, full)
            "W" -> Log.w(tag, full)
            else -> Log.i(tag, full)
        }
    }

    fun e(tag: String, message: String, t: Throwable? = null) = record("E", tag, message, t)
    fun w(tag: String, message: String, t: Throwable? = null) = record("W", tag, message, t)
    fun i(tag: String, message: String) = record("I", tag, message)
}
