package com.yunke.ainote.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 离线单文件导出：不依赖网络与外部资源。
 * - Markdown：纯文本，便于二次归档与导入其他工具。
 * - HTML：内联样式，双击即可在浏览器阅读，含标题/元信息/正文。
 */
object OfflineExporter {

    private val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

    fun toMarkdown(notes: List<NoteEntity>): String {
        val sb = StringBuilder()
        sb.appendLine("# 云笺离线导出")
        sb.appendLine()
        sb.appendLine("导出时间：${dateFmt.format(Date())}　共 ${notes.size} 篇")
        sb.appendLine()
        notes.forEachIndexed { index, note ->
            sb.appendLine("## ${index + 1}. ${noteTitle(note)}")
            sb.appendLine()
            metaLine("类型", NoteType.fromKey(note.type).label, sb)
            note.mood?.takeIf { it.isNotBlank() }?.let { metaLine("情绪", it, sb) }
            note.tags?.takeIf { it.isNotBlank() }?.let { metaLine("标签", it, sb) }
            note.people?.takeIf { it.isNotBlank() }?.let { metaLine("人物", it, sb) }
            note.places?.takeIf { it.isNotBlank() }?.let { metaLine("地点", it, sb) }
            sb.appendLine("创建：${dateFmt.format(Date(note.createdAt))}　更新：${dateFmt.format(Date(note.updatedAt))}")
            sb.appendLine()
            sb.appendLine(note.cleanedText ?: note.rawText)
            sb.appendLine()
            val items = note.itemsJson.toItems()
            if (items.isNotEmpty()) {
                sb.appendLine("### 条目")
                items.forEach { item ->
                    val mark = if (item.done) "- [x]" else "- [ ]"
                    val extra = item.extra?.let { "（$it）" }.orEmpty()
                    sb.appendLine("$mark ${item.text}$extra")
                }
                sb.appendLine()
            }
            sb.appendLine("---")
            sb.appendLine()
        }
        return sb.toString()
    }

    fun toHtml(notes: List<NoteEntity>): String {
        val sb = StringBuilder()
        sb.appendLine("<!doctype html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">")
        sb.appendLine("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
        sb.appendLine("<title>云笺离线导出</title>")
        sb.appendLine("<style>")
        sb.appendLine("body{font-family:-apple-system,\"Microsoft YaHei\",sans-serif;max-width:760px;margin:0 auto;padding:24px;line-height:1.7;color:#222;background:#fafafa}")
        sb.appendLine("h1{font-size:22px} h2{font-size:18px;margin-top:32px;border-bottom:1px solid #e5e5e5;padding-bottom:6px}")
        sb.appendLine(".meta{color:#666;font-size:12px;margin:4px 0}.body{white-space:pre-wrap;margin:12px 0}")
        sb.appendLine("ul{padding-left:18px}li{margin:4px 0}")
        sb.appendLine("</style></head><body>")
        sb.appendLine("<h1>云笺离线导出</h1>")
        sb.appendLine("<p class=\"meta\">导出时间：${dateFmt.format(Date())}　共 ${notes.size} 篇</p>")
        notes.forEachIndexed { index, note ->
            sb.appendLine("<section>")
            sb.appendLine("<h2>${index + 1}. ${escapeHtml(noteTitle(note))}</h2>")
            val meta = buildList {
                add("类型：${escapeHtml(NoteType.fromKey(note.type).label)}")
                note.mood?.takeIf { it.isNotBlank() }?.let { add("情绪：${escapeHtml(it)}") }
                note.tags?.takeIf { it.isNotBlank() }?.let { add("标签：${escapeHtml(it)}") }
                note.people?.takeIf { it.isNotBlank() }?.let { add("人物：${escapeHtml(it)}") }
                note.places?.takeIf { it.isNotBlank() }?.let { add("地点：${escapeHtml(it)}") }
                add("创建：${dateFmt.format(Date(note.createdAt))}")
            }
            sb.appendLine("<p class=\"meta\">${meta.joinToString("　")}</p>")
            sb.appendLine("<div class=\"body\">${escapeHtml(note.cleanedText ?: note.rawText)}</div>")
            val items = note.itemsJson.toItems()
            if (items.isNotEmpty()) {
                sb.appendLine("<ul>")
                items.forEach { item ->
                    val mark = if (item.done) "☑" else "☐"
                    val extra = item.extra?.let { "（${escapeHtml(it)}）" }.orEmpty()
                    sb.appendLine("<li>$mark ${escapeHtml(item.text)}$extra</li>")
                }
                sb.appendLine("</ul>")
            }
            sb.appendLine("</section>")
        }
        sb.appendLine("</body></html>")
        return sb.toString()
    }

    private fun metaLine(label: String, value: String, sb: StringBuilder) {
        sb.appendLine("- **$label**：$value")
    }

    private fun noteTitle(note: NoteEntity): String {
        note.title?.let { if (it.isNotBlank()) return it }
        val first = note.rawText.lineFirstOrBlank()
        return if (first.length > 24) first.take(24) else first.ifBlank { "无标题" }
    }

    private fun String.lineFirstOrBlank(): String =
        this.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()

    private fun escapeHtml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
