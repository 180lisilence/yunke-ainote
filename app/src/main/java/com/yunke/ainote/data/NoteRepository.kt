package com.yunke.ainote.data

import com.yunke.ainote.core.config.AppConfig
import com.yunke.ainote.security.Crypto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class NoteRepository(
    private val dao: NoteDao,
    private val reviewDao: ReviewCardDao? = null,
    private val relationDao: NoteRelationDao? = null,
) {

    val notes: Flow<List<NoteEntity>> = dao.observeActive()
    val trash: Flow<List<NoteEntity>> = dao.observeTrash()
    val folders: Flow<List<FolderEntity>> = dao.observeFolders()

    fun notesInFolder(folderId: String?): Flow<List<NoteEntity>> = dao.observeInFolder(folderId)

    suspend fun getById(id: String): NoteEntity? = dao.getById(id)

    /** 关键词检索活跃笔记；无命中时回退最近几条，供模型自行判断。 */
    suspend fun searchNotes(query: String, limit: Int = 7): List<NoteEntity> {
        val q = query.trim()
        if (q.isEmpty()) return dao.recent(limit)
        val escaped = escapeLike(q)
        val hit = dao.search("%$escaped%", limit)
        return hit.ifEmpty { dao.recent(limit) }
    }

    /** 转义 SQLite LIKE 通配符 % _ 与反斜杠，避免被当作模式匹配。 */
    private fun escapeLike(s: String): String =
        s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    /** 新建或更新；更新前把旧正文留一档修订快照。 */
    suspend fun save(rawText: String, existing: NoteEntity?) {
        val now = System.currentTimeMillis()
        if (existing == null) {
            val note = NoteEntity(
                id = UUID.randomUUID().toString(),
                rawText = rawText,
                source = AppConfig.SOURCE_TEXT,
                createdAt = now,
                updatedAt = now,
            )
            dao.upsert(note)
        } else {
            if (existing.rawText != rawText) {
                dao.insertRevision(
                    RevisionEntity(
                        id = UUID.randomUUID().toString(),
                        noteId = existing.id,
                        content = existing.rawText,
                        createdAt = now,
                        reason = AppConfig.REASON_EDIT,
                    ),
                )
            }
            dao.upsert(existing.copy(rawText = rawText, updatedAt = now))
        }
    }

    /** 按内容形态保存：类型 + 标题 + 正文 + 子项 JSON + 归属文件夹 + 提醒时间 + 加锁。 */
    suspend fun saveTyped(
        type: String,
        title: String,
        body: String,
        itemsJson: String?,
        folderId: String?,
        reminderAt: Long?,
        locked: Boolean,
        existing: NoteEntity?,
        blocksJson: String? = null,
    ): String {
        val now = System.currentTimeMillis()
        val safeTitle = title.ifBlank { body.lineFirstOrNull() ?: "无标题" }
        if (existing == null) {
            val noteId = UUID.randomUUID().toString()
            dao.upsert(
                NoteEntity(
                    id = noteId,
                    rawText = body,
                    title = safeTitle,
                    type = type,
                    itemsJson = itemsJson,
                    blocksJson = blocksJson,
                    folderId = folderId,
                    reminderAt = reminderAt,
                    locked = locked,
                    source = AppConfig.SOURCE_TEXT,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            return noteId
        } else {
            if (existing.rawText != body) {
                dao.insertRevision(
                    RevisionEntity(
                        id = UUID.randomUUID().toString(),
                        noteId = existing.id,
                        content = existing.rawText,
                        createdAt = now,
                        reason = AppConfig.REASON_EDIT,
                    ),
                )
            }
            dao.upsert(
                existing.copy(
                    rawText = body,
                    title = safeTitle,
                    type = type,
                    itemsJson = itemsJson,
                    blocksJson = blocksJson,
                    folderId = folderId ?: existing.folderId,
                    reminderAt = reminderAt,
                    locked = locked,
                    updatedAt = now,
                ),
            )
            return existing.id
        }
    }

    suspend fun createFolder(name: String, parentId: String? = null): String {
        val now = System.currentTimeMillis()
        val folder = FolderEntity(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { "未命名文件夹" },
            parentId = parentId,
            createdAt = now,
            updatedAt = now,
        )
        dao.upsertFolder(folder)
        return folder.id
    }

    suspend fun renameFolder(id: String, name: String) {
        val f = dao.getFolder(id) ?: return
        dao.upsertFolder(f.copy(name = name.trim().ifBlank { f.name }, updatedAt = System.currentTimeMillis()))
    }

    /** 删除文件夹：其内笔记移出到未分类（不删笔记）。 */
    suspend fun deleteFolder(id: String) {
        val now = System.currentTimeMillis()
        dao.detachNotes(id, now)
        dao.deleteFolder(id)
    }

    suspend fun countNotesInFolder(folderId: String): Int = dao.countNotesInFolder(folderId)

    suspend fun moveToFolder(noteId: String, folderId: String?) =
        dao.moveToFolder(noteId, folderId, System.currentTimeMillis())

    private fun String.lineFirstOrNull(): String? =
        this.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(20)?.ifBlank { null }

    /**
     * 保存时按 [locked] 决定是否加密：加锁且口令可用时，正文/子项/标题经 AES-GCM 密封，
     * 落库 isEncrypted=true；未加锁或口令不可用时按明文落库。返回笔记 ID。
     */
    suspend fun saveTypedSecured(
        type: String,
        title: String,
        body: String,
        itemsJson: String?,
        folderId: String?,
        reminderAt: Long?,
        locked: Boolean,
        existing: NoteEntity?,
        secret: String?,
        blocksJson: String? = null,
    ): String {
        val wantEncrypt = locked && !secret.isNullOrBlank()
        val now = System.currentTimeMillis()
        val safeTitle = title.ifBlank { body.lineFirstOrNull() ?: "无标题" }

        fun seal(text: String): String =
            if (wantEncrypt) Crypto.encrypt(text, secret!!) else text
        fun sealJson(json: String?): String? =
            if (wantEncrypt && !json.isNullOrBlank()) Crypto.encrypt(json, secret!!) else json

        val rawBody = seal(body)
        val storedTitle = seal(safeTitle)
        val storedItems = sealJson(itemsJson)
        val storedBlocks = sealJson(blocksJson)

        if (existing == null) {
            val noteId = UUID.randomUUID().toString()
            dao.upsert(
                NoteEntity(
                    id = noteId,
                    rawText = rawBody,
                    title = storedTitle,
                    type = type,
                    itemsJson = storedItems,
                    blocksJson = storedBlocks,
                    folderId = folderId,
                    reminderAt = reminderAt,
                    locked = locked,
                    isEncrypted = wantEncrypt,
                    source = AppConfig.SOURCE_TEXT,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            return noteId
        } else {
            if (existing.rawText != rawBody) {
                dao.insertRevision(
                    RevisionEntity(
                        id = UUID.randomUUID().toString(),
                        noteId = existing.id,
                        content = existing.rawText,
                        createdAt = now,
                        reason = AppConfig.REASON_EDIT,
                    ),
                )
            }
            dao.upsert(
                existing.copy(
                    rawText = rawBody,
                    title = storedTitle,
                    type = type,
                    itemsJson = storedItems,
                    blocksJson = storedBlocks,
                    folderId = folderId ?: existing.folderId,
                    reminderAt = reminderAt,
                    locked = locked,
                    isEncrypted = wantEncrypt,
                    updatedAt = now,
                ),
            )
            return existing.id
        }
    }

    /** 解密一条已加密笔记；口令错误或未加密时返回 null。 */
    fun decryptNote(note: NoteEntity, secret: String): NoteEntity? {
        if (!note.isEncrypted || !Crypto.isEncryptedBlob(note.rawText)) return null
        val body = Crypto.decrypt(note.rawText, secret) ?: return null
        val title = note.title?.let { Crypto.decrypt(it, secret) }
        val items = note.itemsJson?.let { Crypto.decrypt(it, secret) }
        val blocks = note.blocksJson?.let { Crypto.decrypt(it, secret) }
        return note.copy(rawText = body, title = title, itemsJson = items, blocksJson = blocks)
    }

    /** AI 从对话中抽取后直接入库：标题 + 正文 + 结构化字段；返回新笔记 ID（重复时复用已有 ID）。 */
    suspend fun saveExtracted(
        title: String,
        content: String,
        tags: String?,
        people: String? = null,
        places: String? = null,
        mood: String? = null,
        todo: String? = null,
        eventDate: String? = null,
    ): String {
        val now = System.currentTimeMillis()
        // 事件日期换算后拼到正文开头；正文已含同日日期（ISO 或中文年月日）时不重复前置。
        val body = when {
            eventDate.isNullOrBlank() -> content
            content.startsWith(eventDate) || content.contains(eventDate) -> content
            Regex("\\d{4}\\s*年\\s*\\d{1,2}\\s*月\\s*\\d{1,2}\\s*日").containsMatchIn(content) -> content
            else -> "$eventDate，$content"
        }
        val safeTitle = title.ifBlank { body.take(20) }

        // 重复检测：标题一致或正文前 30 字一致，视为同一条，不重复入库。
        findDuplicate(safeTitle, body)?.let { return it }

        val note = NoteEntity(
            id = UUID.randomUUID().toString(),
            rawText = body,
            cleanedText = body,
            title = safeTitle,
            summary = body.take(60),
            tags = tags,
            people = people,
            places = places,
            mood = mood,
            todo = todo,
            source = AppConfig.SOURCE_AI,
            createdAt = now,
            updatedAt = now,
        )
        dao.upsert(note)
        return note.id
    }

    /**
     * 把一条 AI 对话回复直接存为笔记。
     * @return 保存成功返回笔记 ID；重复内容返回已有 ID；写库异常返回 null。
     */
    suspend fun saveChatReply(content: String): String? {
        val body = content.trim()
        if (body.isEmpty()) return null
        val now = System.currentTimeMillis()
        val safeTitle = body.lineSequence().firstOrNull { it.isNotBlank() }?.take(20) ?: "对话摘录"

        findDuplicate(safeTitle, body)?.let { return it }

        return runCatching {
            val note = NoteEntity(
                id = UUID.randomUUID().toString(),
                rawText = body,
                cleanedText = body,
                title = safeTitle,
                summary = body.take(60),
                source = AppConfig.SOURCE_AI,
                createdAt = now,
                updatedAt = now,
            )
            dao.upsert(note)
            note.id
        }.getOrNull()
    }

    /** 在近期活动笔记中找标题或正文开头一致的重复项；返回其 ID。 */
    private suspend fun findDuplicate(title: String, body: String): String? {
        val t = title.trim().lowercase()
        val head = body.trim().take(30)
        if (t.isBlank() && head.isBlank()) return null
        return dao.recent(20).firstOrNull { n ->
            val nt = n.title?.trim()?.lowercase().orEmpty()
            (t.isNotBlank() && nt == t) || (head.isNotBlank() && n.rawText.take(30) == head)
        }?.id
    }

    suspend fun delete(id: String) = dao.softDelete(id, System.currentTimeMillis())

    suspend fun restore(id: String) = dao.restore(id, System.currentTimeMillis())

    suspend fun permanentDelete(id: String) {
        reviewDao?.deleteForNote(id)
        relationDao?.deleteForNote(id)
        dao.permanentDelete(id)
    }

    suspend fun togglePin(note: NoteEntity) =
        dao.setPinned(note.id, !note.isPinned, System.currentTimeMillis())

    /** 归档 / 取消归档；归档条目不进默认列表，可在归档区恢复。 */
    suspend fun toggleArchive(note: NoteEntity) {
        dao.setArchived(note.id, !note.archived, System.currentTimeMillis())
    }

    /** 忽略本次推荐：忽略次数 +1，浮现分随之降低。 */
    suspend fun dismissRecommendation(noteId: String) =
        dao.incrementDismiss(noteId, System.currentTimeMillis())

    /**
     * 刷新全量治理衰减分；低于阈值的条目自动归档。
     * 纯规则，不删除任何记录；归档可恢复。
     */
    suspend fun refreshGovernance(decayRate: Float, archiveThreshold: Float) {
        val now = System.currentTimeMillis()
        // 先在内存算完，再批量回写；低价值条目一并置归档，避免逐条往返写库
        val toArchive = mutableListOf<String>()
        dao.exportAll().forEach { note ->
            if (note.archived || note.tombstoned) return@forEach
            val score = GovernanceEngine.decayScore(note, now, decayRate)
            val archive = score < archiveThreshold
            dao.updateGovernanceScore(note.id, score, archive, now)
            if (archive) toArchive.add(note.id)
        }
    }

    /** 更新重要性 / 置信度 / 信任级。 */
    suspend fun updateGovernance(id: String, importance: Float, confidence: Float, trustLevel: String) {
        dao.updateGovernance(id, importance.coerceIn(0f, 1f), confidence.coerceIn(0f, 1f), trustLevel, System.currentTimeMillis())
    }

    /** 永久删除：先写墓碑标记（保留可验证删除记录），再清复习卡与关系。 */
    suspend fun permanentDeleteWithTombstone(id: String) {
        reviewDao?.deleteForNote(id)
        relationDao?.deleteForNote(id)
        dao.markTombstone(id, System.currentTimeMillis())
    }

    // ---- 演化关系 ----

    suspend fun addRelation(sourceId: String, targetId: String, type: String, source: String = NoteRelationEntity.REL_SOURCE_RULE, confidence: Float = 0.5f) {
        if (sourceId == targetId) return
        val now = System.currentTimeMillis()
        relationDao?.upsert(
            NoteRelationEntity(
                id = UUID.randomUUID().toString(),
                sourceId = sourceId,
                targetId = targetId,
                type = type,
                source = source,
                confidence = confidence,
                createdAt = now,
                updatedAt = now,
            ),
        )
    }

    suspend fun confirmRelation(id: String, resolved: Boolean) =
        relationDao?.setResolved(id, resolved, System.currentTimeMillis()) ?: Unit

    suspend fun deleteRelation(id: String) =
        relationDao?.delete(id) ?: Unit

    fun relationsForNote(noteId: String) = relationDao?.observeForNote(noteId)
        ?: kotlinx.coroutines.flow.flowOf(emptyList())

    /** 浮现推荐：久未打开 + 共现 + 置顶打分；忽略次数压低权重；排除归档/墓碑/回收站。 */
    suspend fun recommendNotes(limit: Int = 6): List<NoteEntity> {
        val now = System.currentTimeMillis()
        // 近 7 天笔记的结构化集合，作为共现上下文。
        val weekMs = 7L * 24 * 60 * 60 * 1000
        val recent = dao.exportAll().filter { now - it.updatedAt <= weekMs }
        val ctxTags = recent.flatMap { GovernanceEngine.fieldSets(it).first }.toSet()
        val ctxPeople = recent.flatMap { GovernanceEngine.fieldSets(it).second }.toSet()
        val ctxPlaces = recent.flatMap { GovernanceEngine.fieldSets(it).third }.toSet()
        return dao.exportAll()
            .filter { !it.archived && !it.tombstoned }
            .map { it to GovernanceEngine.recommendationScore(it, now, ctxTags, ctxPeople, ctxPlaces) }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }

    /** 近重复分组：按标题/正文相似度阈值聚成组，仅返回含 ≥2 条的组。 */
    suspend fun nearDuplicateGroups(threshold: Float = 0.55f): List<List<NoteEntity>> {
        val notes = dao.exportAll().filter { !it.archived && !it.tombstoned }
        val groups = mutableListOf<MutableList<NoteEntity>>()
        notes.forEach { note ->
            val match = groups.firstOrNull { g -> g.any { GovernanceEngine.similarity(it, note) >= threshold } }
            if (match == null) groups.add(mutableListOf(note)) else match.add(note)
        }
        return groups.filter { it.size >= 2 }.sortedByDescending { it.size }
    }

    /** 时间流：按 createdAt 升序/降序，供时间线回溯。 */
    suspend fun timelineNotes(descending: Boolean = true): List<NoteEntity> {
        val notes = dao.exportAll()
        return if (descending) notes.sortedByDescending { it.createdAt } else notes.sortedBy { it.createdAt }
    }

    /** 关键词检索（不可信条目按设置排除出问答上下文）。 */
    suspend fun searchNotesWithContext(query: String, limit: Int = 7, excludeUntrusted: Boolean = true): List<NoteEntity> {
        val q = query.trim()
        val base = searchNotes(q, limit)
        return if (excludeUntrusted) base.filter { it.trustLevel != NoteEntity.TRUST_UNTRUSTED } else base
    }

    fun allRelations() = relationDao?.observeAll()
        ?: kotlinx.coroutines.flow.flowOf(emptyList())

    /** 一次性读取全部关系（导出/快照用，不挂订阅）。 */
    suspend fun allRelationsOnce(): List<NoteRelationEntity> =
        relationDao?.getAllOnce() ?: emptyList()

    /** 待办整组勾选/取消：翻转该笔记全部子项的完成态。 */
    suspend fun setTodoAllDone(noteId: String, done: Boolean) {
        val note = dao.getById(noteId) ?: return
        val items = note.itemsJson.toItems().map { it.copy(done = done) }
        dao.upsert(note.copy(itemsJson = items.toItemsJson(), updatedAt = System.currentTimeMillis()))
    }

    fun revisions(noteId: String): Flow<List<RevisionEntity>> = dao.revisionsForNote(noteId)

    /** 导出全量数据（笔记/文件夹/修订/对话）。 */
    suspend fun exportAll(): BackupData {
        return BackupData(
            notes = dao.exportAll(),
            folders = foldersList(),
            revisions = dao.exportRevisions(),
            chatMessages = dao.exportChatMessages(),
        )
    }

    private suspend fun foldersList(): List<FolderEntity> =
        dao.exportFolders()

    /**
     * 导入备份：按文件夹→笔记→修订→对话顺序回填。
     * 冲突策略：同 id 已存在时保留 updatedAt 较新的一条，旧记录不被覆盖；
     * 修订与对话按 REPLACE 回填。返回实际新写入/更新的笔记数。
     */
    suspend fun importBackup(data: BackupData): Int {
        data.folders.forEach { incoming ->
            val existing = dao.getFolder(incoming.id)
            if (existing == null || incoming.updatedAt >= existing.updatedAt) {
                dao.upsertFolder(incoming)
            }
        }
        var imported = 0
        data.notes.forEach { incoming ->
            val existing = dao.getById(incoming.id)
            if (existing == null || incoming.updatedAt >= existing.updatedAt) {
                dao.upsert(incoming)
                imported++
            }
        }
        data.revisions.forEach { dao.importRevision(it) }
        data.chatMessages.forEach { dao.upsertChatMessage(it) }
        return imported
    }

    /**
     * 存量脏数据清洗：归一未知形态、修复非法 itemsJson。
     * 仅修正可识别的异常字段，不删除任何记录；可在启动后调用一次。
     */
    suspend fun cleanDirtyData() {
        dao.exportAll().forEach { note ->
            var changed = false
            var fixed = note
            if (NoteType.fromKey(note.type) == NoteType.NOTE && note.type != NoteType.NOTE.key) {
                fixed = fixed.copy(type = NoteType.NOTE.key); changed = true
            }
            if (!note.itemsJson.isNullOrBlank()) {
                runCatching { org.json.JSONArray(note.itemsJson) }.onFailure {
                    fixed = fixed.copy(itemsJson = null); changed = true
                }
            }
            if (!note.blocksJson.isNullOrBlank()) {
                runCatching { org.json.JSONArray(note.blocksJson) }.onFailure {
                    fixed = fixed.copy(blocksJson = null); changed = true
                }
            }
            if (changed) dao.upsert(fixed)
        }
    }
}

/** 备份数据包，序列化为 JSON 落盘。 */
data class BackupData(
    val notes: List<NoteEntity>,
    val folders: List<FolderEntity>,
    val revisions: List<RevisionEntity>,
    val chatMessages: List<ChatMessageEntity>,
)
