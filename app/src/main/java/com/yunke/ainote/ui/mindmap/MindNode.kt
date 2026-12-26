package com.yunke.ainote.ui.mindmap

import com.yunke.ainote.data.NoteEntity
import com.yunke.ainote.data.toItems
import java.util.UUID

/**
 * 思维导图节点树。MVP 为规则骨架直出，后续可由 LLM 按同一结构契约展开。
 *
 * @param noteId 回链的原笔记 id；中心节点与可溯源子节点携带。
 * @param color 所属 L2 分支色（十六进制）；中心节点为空。
 */
data class MindNode(
    val id: String,
    val label: String,
    val noteId: String? = null,
    val color: String? = null,
    val children: List<MindNode> = emptyList(),
)

/** 从单篇笔记规则直出导图骨架；不调用模型，零额外推理延迟。 */
object MindMapBuilder {

    /** L2 分支色板，低饱和，子树继承。 */
    private val palette = listOf(
        "6C8CFF", "4FA88E", "E8A45C", "C97BB8",
        "7BB3C9", "9BBF6A", "D98B8B",
    )

    private const val MAX_BRANCH = 7
    private const val MAX_LEAF = 5
    private const val MAX_LABEL = 24

    fun fromNote(note: NoteEntity): MindNode {
        val title = note.title?.trim().orEmpty().ifBlank {
            note.cleanedText?.lineSequence()?.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        }.ifBlank {
            note.rawText.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        }.ifBlank { "无标题" }

        val branches = mutableListOf<MindNode>()
        var colorIdx = 0

        fun branch(name: String, leaves: List<String>): MindNode? {
            val items = leaves.filter { it.isNotBlank() }.distinct().take(MAX_LEAF)
            if (items.isEmpty()) return null
            val color = palette[colorIdx % palette.size]
            colorIdx++
            return MindNode(
                id = UUID.randomUUID().toString(),
                label = name,
                noteId = note.id,
                color = color,
                children = items.map { leaf ->
                    MindNode(
                        id = UUID.randomUUID().toString(),
                        label = leaf.take(MAX_LABEL),
                        noteId = note.id,
                        color = color,
                    )
                },
            )
        }

        split(note.tags)?.let { branch("标签", it)?.let(branches::add) }
        split(note.people)?.let { branch("人物", it)?.let(branches::add) }
        split(note.places)?.let { branch("地点", it)?.let(branches::add) }
        split(note.mood)?.let { branch("情绪", it)?.let(branches::add) }
        split(note.todo)?.let { branch("待办", it)?.let(branches::add) }

        val body = note.cleanedText?.ifBlank { null } ?: note.rawText
        branch("要点", splitSentences(body))?.let(branches::add)

        val itemLeaves = note.itemsJson.toItems().map { item ->
            listOfNotNull(item.text.ifBlank { null }, item.extra?.ifBlank { null })
                .joinToString("：")
        }
        branch("子项", itemLeaves)?.let(branches::add)

        return MindNode(
            id = note.id,
            label = title.take(20),
            noteId = note.id,
            children = branches.take(MAX_BRANCH),
        )
    }

    /** 按中英文逗号 / 顿号 / 分号 / 斜杠拆分标签类字段。 */
    private fun split(raw: String?): List<String>? =
        raw?.split(Regex("[，,、;；/]+"))
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?.distinct()
            ?.takeIf { it.isNotEmpty() }

    /** 正文按句读 / 换行切出要点短句。 */
    private fun splitSentences(text: String?): List<String> {
        val t = text?.trim().orEmpty()
        if (t.isBlank()) return emptyList()
        return t.split(Regex("[。！？；\n]"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .take(MAX_LEAF)
    }
}
