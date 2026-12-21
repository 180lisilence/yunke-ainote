package com.yunke.ainote.ai

/**
 * 编辑器选中文字的本地/云端 AI 操作工具条。
 *
 * 每个动作产出一段改写文本；提示词固定、只回正文，不夹带解释或引号。
 * llm 回调复用当前通道（本地 GGUF 或云端 OpenAI 兼容）。
 */
object TextEditor {

    enum class Action(val label: String, val instruction: String) {
        POLISH(
            "润色",
            "把下面这段文字改得通顺、自然、条理清晰，保留原意和关键信息；不要扩写成长段，不要添加解释、标题或引号。",
        ),
        FORMAT(
            "规整",
            "把下面这段文字整理成规范书面语：修正口语重复、缺漏和语病，分段合理；只输出整理后的正文。",
        ),
        EXPAND(
            "扩写",
            "在不偏离原意的前提下，把下面这段内容补充得更完整、具体，适当展开细节；只输出扩写后的正文。",
        ),
        COMPACT(
            "精简",
            "把下面这段文字压缩成要点，保留核心信息，去掉冗余；用短句列出；只输出精简后的正文。",
        ),
        SUMMARY(
            "摘要",
            "用一两句话概括下面这段文字的核心内容；只输出摘要。",
        ),
        TRANSLATE(
            "翻译",
            "把下面这段文字翻译成另一种主要语言（中译英、英译中按原文自动判断）；只输出译文，不要保留解释。",
        ),
    }

    /**
     * @param selection 用户选中的原文；空白时返回 null。
     * @param action 选中后执行的动作。
     * @param llm 一次补全调用：入参完整提示词，返回模型文本。
     * @return 清洗后的改写文本；模型失败或无内容时返回 null。
     */
    fun run(selection: String, action: Action, llm: (String) -> String): String? {
        val text = selection.trim()
        if (text.isEmpty()) return null
        val prompt = buildString {
            appendLine(action.instruction)
            appendLine()
            appendLine("【原文】")
            appendLine(text)
            appendLine()
            appendLine("【处理后】")
        }
        val resp = runCatching { llm(prompt) }.getOrNull() ?: return null
        val cleaned = cleanResponse(resp)
        return cleaned.ifBlank { null }
    }

    /** 去掉模型常见的包装：前后引号、markdown 代码块、序号前缀、解释性尾句。 */
    private fun cleanResponse(raw: String): String {
        var s = raw.trim()
        if (s.startsWith("```")) {
            s = s.lines().drop(1).dropLast(1).joinToString("\n").trim()
        }
        s = s.trim().trim('"', '“', '”', '\'', '`')
        // 去掉“好的/以下是…”这类起手句
        s = s.lineSequence().filterNot { line ->
            val l = line.trim()
            l.startsWith("好的") || l.startsWith("以下是") || l.startsWith("这是")
        }.joinToString("\n").trim()
        return s
    }
}
