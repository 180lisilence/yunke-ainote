package com.yunke.ainote.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 开放记忆 bundle（方向九/开放格式 + 墓碑溯源）。
 *
 * 输出自描述 JSON：schema/导出时间/应用标识/校验和/笔记（含治理字段、信任级、衰减分）/
 * 演化关系/墓碑记录（被永久删除条目的最小可验证痕迹，不含正文）。
 * 字段口径与 Room 实体一致，可被外部工具解析；导入时按 schema 做兼容校验。
 */
object MemoryBundle {

    private val dateFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.getDefault())
    const val BUNDLE_SCHEMA = 1

    fun build(
        notes: List<NoteEntity>,
        relations: List<NoteRelationEntity>,
        revisions: List<RevisionEntity>,
    ): String {
        val notesArr = JSONArray()
        notes.forEach { note ->
            notesArr.put(JSONObject().apply {
                put("id", note.id)
                put("title", note.title)
                put("rawText", note.rawText)
                put("cleanedText", note.cleanedText)
                put("summary", note.summary)
                put("tags", note.tags)
                put("people", note.people)
                put("places", note.places)
                put("mood", note.mood)
                put("todo", note.todo)
                put("source", note.source)
                put("type", note.type)
                put("folderId", note.folderId)
                put("isPinned", note.isPinned)
                put("locked", note.locked)
                put("isEncrypted", note.isEncrypted)
                put("itemsJson", note.itemsJson)
                put("blocksJson", note.blocksJson)
                // 治理字段
                put("importance", note.importance)
                put("confidence", note.confidence)
                put("trustLevel", note.trustLevel)
                put("decayScore", note.decayScore)
                put("dismissCount", note.dismissCount)
                put("archived", note.archived)
                put("tombstoned", note.tombstoned)
                put("createdAt", note.createdAt)
                put("updatedAt", note.updatedAt)
                put("deletedAt", note.deletedAt)
            })
        }

        val relArr = JSONArray()
        relations.forEach { rel ->
            relArr.put(JSONObject().apply {
                put("id", rel.id)
                put("sourceId", rel.sourceId)
                put("targetId", rel.targetId)
                put("type", rel.type)
                put("source", rel.source)
                put("confidence", rel.confidence)
                put("resolved", rel.resolved)
                put("createdAt", rel.createdAt)
                put("updatedAt", rel.updatedAt)
            })
        }

        // 墓碑：被永久删除的条目只保留溯源痕迹（id/时间/来源/类型/标题首行），不保留正文。
        val tombArr = JSONArray()
        notes.filter { it.tombstoned }.forEach { t ->
            tombArr.put(JSONObject().apply {
                put("id", t.id)
                put("title", t.title ?: t.rawText.lineFirstOrBlank())
                put("source", t.source)
                put("type", t.type)
                put("createdAt", t.createdAt)
                put("tombstonedAt", t.deletedAt ?: t.updatedAt)
            })
        }

        val revArr = JSONArray()
        revisions.forEach { rev ->
            revArr.put(JSONObject().apply {
                put("id", rev.id)
                put("noteId", rev.noteId)
                put("reason", rev.reason)
                put("createdAt", rev.createdAt)
            })
        }

        val data = JSONObject().apply {
            put("notes", notesArr)
            put("relations", relArr)
            put("tombstones", tombArr)
            put("revisions", revArr)
        }

        val checksum = sha256(data.toString())

        val envelope = JSONObject().apply {
            put("schema", BUNDLE_SCHEMA)
            put("format", "yunke-ainote-memory-bundle")
            put("app", AppConfig.PACKAGE_NAME)
            put("exportedAt", dateFmt.format(Date()))
            put("noteCount", notes.size)
            put("relationCount", relations.size)
            put("tombstoneCount", tombArr.length())
            put("checksum", checksum)
            put("data", data)
        }
        return envelope.toString(2)
    }

    /** 校验 bundle 校验和与 schema，返回 null 表示通过；否则返回错误说明。 */
    fun verify(json: String): String? {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return "无法解析为 JSON"
        val schema = root.optInt("schema", 0)
        if (schema > BUNDLE_SCHEMA) return "bundle 版本过新（schema $schema），请升级应用"
        val data = root.optJSONObject("data") ?: return "缺少 data 段"
        val expected = root.optString("checksum", "")
        if (expected.isNotBlank() && sha256(data.toString()) != expected.lowercase()) {
            return "校验和不一致，文件可能已损坏或被篡改"
        }
        return null
    }

    private fun String.lineFirstOrBlank(): String =
        this.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()

    private fun sha256(text: String): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        return md.digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
