package com.yunke.ainote.log

/**
 * 对外错误文案脱敏：把堆栈、本机路径、URL、密钥等细节收敛为简短提示，
 * 详细原因只进运行日志页与系统 logcat。
 */
object Sanitize {
    /** 不直接透出给用户的关键词/模式。 */
    private val dropPatterns = listOf(
        Regex("(?i)Exception|Error|Throwable|at [\\w.$]+\\([^)]*\\)"),
        Regex("(?i)(/[\\w.\\-]+)+"),                 // Unix 路径
        Regex("(?i)[A-Za-z]:\\\\[\\w\\\\.\\-]+"),     // Windows 路径
        Regex("https?://\\S+"),                       // URL
        Regex("(?i)Bearer\\s+\\S+|api[_-]?key[=:]\\S+"),
    )

    /** 生成可直接展示给用户的简短文案；无法识别时回退通用提示。 */
    fun message(t: Throwable?, fallback: String = "操作失败，请移步日志页面查看详情"): String {
        val raw = t?.message?.trim().orEmpty()
        if (raw.isBlank()) return fallback
        var clean = raw
        dropPatterns.forEach { clean = clean.replace(it, "") }
        clean = clean.replace("：：", "：").trim().trim(' ', ':', ';')
        if (clean.isBlank() || clean.length <= 2) return fallback
        // 截断过长提示，避免堆栈尾巴露出。
        return clean.take(60)
    }
}
