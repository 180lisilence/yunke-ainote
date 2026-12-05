package com.yunke.ainote.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * 笔记块类型。MVP 先支持两种可向下堆叠的块：
 * - [TEXT] 正文段：一段多行文本；
 * - [LIST] 清单：一组带完成态 / 备注的子项。
 */
enum class BlockType { TEXT, LIST }

/**
 * 笔记块。一篇笔记由若干块纵向堆叠而成；块与块独立编辑、增删、排序。
 * 旧版单形态字段（rawText / itemsJson / type）由块派生回写，兼容既有读取链路。
 */
data class BlockPayload(
    val id: String = UUID.randomUUID().toString(),
    val type: BlockType,
    val text: String = "",
    val items: List<ItemPayload> = emptyList(),
)

fun List<BlockPayload>.toBlocksJson(): String {
    val arr = JSONArray()
    forEach { b ->
        val o = JSONObject()
        o.put("id", b.id)
        o.put("type", b.type.name)
        o.put("text", b.text)
        val itemsArr = JSONArray()
        b.items.forEach { it ->
            itemsArr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("text", it.text)
                    .put("extra", it.extra)
                    .put("done", it.done)
                    .put("order", it.order),
            )
        }
        o.put("items", itemsArr)
        arr.put(o)
    }
    return arr.toString()
}

fun String?.toBlocks(): List<BlockPayload> {
    if (this.isNullOrBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(this)
        (0 until arr.length()).map { idx ->
            val o = arr.getJSONObject(idx)
            val itemsArr = o.optJSONArray("items")
            val items = (0 until (itemsArr?.length() ?: 0)).map { i ->
                val io = itemsArr!!.getJSONObject(i)
                ItemPayload(
                    id = io.optString("id", UUID.randomUUID().toString()),
                    text = io.optString("text", ""),
                    extra = if (io.isNull("extra")) null else io.optString("extra"),
                    done = io.optBoolean("done", false),
                    order = io.optInt("order", i),
                )
            }
            BlockPayload(
                id = o.optString("id", UUID.randomUUID().toString()),
                type = runCatching { BlockType.valueOf(o.optString("type", "TEXT")) }
                    .getOrDefault(BlockType.TEXT),
                text = o.optString("text", ""),
                items = items,
            )
        }
    }.getOrDefault(emptyList())
}

/** 从笔记读取块：优先块 JSON；旧数据由正文 / 子项归一合成。 */
fun NoteEntity.toBlocks(): List<BlockPayload> {
    blocksJson.toBlocks().takeIf { it.isNotEmpty() }?.let { return it }
    val out = mutableListOf<BlockPayload>()
    val body = cleanedText?.ifBlank { null } ?: rawText
    if (!body.isNullOrBlank()) out += BlockPayload(type = BlockType.TEXT, text = body)
    val items = itemsJson.toItems()
    if (items.isNotEmpty()) out += BlockPayload(type = BlockType.LIST, items = items)
    return out
}

/** 由块派生正文（TEXT 块换行拼接），供旧读取链路（列表摘要 / 导图 / 对话 / 复习卡）使用。 */
fun List<BlockPayload>.deriveRawText(): String =
    filter { it.type == BlockType.TEXT }.joinToString("\n") { it.text }.trim()

/** 由块派生子项 JSON（合并所有 LIST 块子项，丢弃纯空白子项）。 */
fun List<BlockPayload>.deriveItemsJson(): String? {
    val items = filter { it.type == BlockType.LIST }
        .flatMap { it.items }
        .filter { it.text.isNotBlank() }
    return items.takeIf { it.isNotEmpty() }?.toItemsJson()
}

/** 由块派生整篇主形态：含清单块记 LIST，否则 NOTE。 */
fun List<BlockPayload>.deriveType(): String =
    if (any { it.type == BlockType.LIST }) NoteType.LIST.key else NoteType.NOTE.key
