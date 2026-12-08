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
        // 完整堆栈只写系统 logcat；界面内存缓冲保留简短消息与异常类型，避免透出路径/堆栈细节。
        val summary = if (t != null) {
            val reason = t.javaClass.simpleName + (t.message?.let { ": $it" } ?: "")
            "$message（$reason）"
        } else message
        val entry = LogEntry(fmt.format(Date()), level, tag, summary)
        _entries.value = (_entries.value + entry).takeLast(MAX)
        val full = if (t != null) "$message\n${Log.getStackTraceString(t)}" else message
        when (level) {
            "E" -> Log.e(tag, full)
            "W" -> Log.w(tag, full)
            else -> Log.i(tag, full)
        }
    }

    fun e(tag: String, message: String, t: Throwable? = null) = record("E", tag, message, t)
    fun w(tag: String, message: String, t: Throwable? = null) = record("W", tag, message, t)
    fun i(tag: String, message: String) = record("I", tag, message)

    /** 清空界面内存缓冲；系统 logcat 不受影响。 */
    @Synchronized
    fun clear() {
        _entries.value = emptyList()
    }

    /** 把当前缓冲格式化为纯文本，便于整段复制检修。 */
    fun dump(): String = _entries.value.joinToString("\n") {
        "[${it.time}] [${it.level}] ${it.tag}: ${it.message}"
    }
}
