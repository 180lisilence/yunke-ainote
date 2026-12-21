package com.yunke.ainote.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yunke.ainote.data.AppConfig
import com.yunke.ainote.data.AppDatabase
import com.yunke.ainote.data.AttachmentEntity
import com.yunke.ainote.data.AttachmentRepository
import com.yunke.ainote.data.BackupData
import com.yunke.ainote.data.ChatMessageEntity
import com.yunke.ainote.data.FolderEntity
import com.yunke.ainote.data.NoteEntity
import com.yunke.ainote.data.NoteRelationEntity
import com.yunke.ainote.data.NoteRepository
import com.yunke.ainote.data.OfflineExporter
import com.yunke.ainote.data.MemoryBundle
import com.yunke.ainote.data.NoteType
import com.yunke.ainote.data.RevisionEntity
import com.yunke.ainote.log.Sanitize
import com.yunke.ainote.security.Crypto
import com.yunke.ainote.settings.SettingsStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class NoteViewModel(app: Application) : AndroidViewModel(app) {
    private lateinit var repository: NoteRepository
    private lateinit var attachmentRepository: AttachmentRepository
    private val store: SettingsStore

    val notes: StateFlow<List<NoteEntity>>
    val trash: StateFlow<List<NoteEntity>>
    val folders: StateFlow<List<FolderEntity>>
    val attachments: StateFlow<List<AttachmentEntity>>

    private val _filteredFolder = MutableStateFlow<String?>(null)
    private lateinit var filteredNotesFlow: kotlinx.coroutines.flow.StateFlow<List<NoteEntity>>
    val filteredNotes: StateFlow<List<NoteEntity>> get() = filteredNotesFlow

    init {
        val db = AppDatabase.getInstance(app)
        store = SettingsStore(app)
        repository = NoteRepository(db.noteDao(), db.reviewCardDao(), db.noteRelationDao())
        attachmentRepository = AttachmentRepository(app, db.attachmentDao())
        filteredNotesFlow = _filteredFolder
            .flatMapLatest { folderId -> repository.notesInFolder(folderId) }
            .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
        notes = repository.notes.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList(),
        )
        trash = repository.trash.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList(),
        )
        folders = repository.folders.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList(),
        )
        attachments = attachmentRepository.attachments.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList(),
        )
        viewModelScope.launch { repository.cleanDirtyData() }
        viewModelScope.launch {
            repository.refreshGovernance(store.decayRate, store.archiveThreshold)
        }
    }

    fun setFolderFilter(folderId: String?) {
        _filteredFolder.value = folderId
    }

    fun save(rawText: String, existing: NoteEntity?) {
        viewModelScope.launch { repository.save(rawText, existing) }
    }

    fun saveTyped(type: String, title: String, body: String, itemsJson: String?, folderId: String?, reminderAt: Long?, locked: Boolean, existing: NoteEntity?, blocksJson: String? = null, onSaved: (String) -> Unit) {
        val secret = store.lockPinPlain()
        viewModelScope.launch {
            onSaved(repository.saveTypedSecured(type, title, body, itemsJson, folderId, reminderAt, locked, existing, secret, blocksJson))
        }
    }

    /** 解密一条已加密笔记；口令不可用或解密失败返回 null。 */
    fun decryptNote(note: NoteEntity): NoteEntity? {
        val secret = store.lockPinPlain() ?: return null
        return repository.decryptNote(note, secret)
    }

    fun createFolder(name: String, parentId: String? = null) {
        viewModelScope.launch { repository.createFolder(name, parentId) }
    }

    fun renameFolder(id: String, name: String) {
        viewModelScope.launch { repository.renameFolder(id, name) }
    }

    fun deleteFolder(id: String) {
        viewModelScope.launch { repository.deleteFolder(id) }
    }

    fun moveToFolder(noteId: String, folderId: String?) {
        viewModelScope.launch { repository.moveToFolder(noteId, folderId) }
    }

    fun delete(id: String) {
        viewModelScope.launch { repository.delete(id) }
    }

    fun restore(id: String) {
        viewModelScope.launch { repository.restore(id) }
    }

    fun permanentDelete(id: String) {
        viewModelScope.launch { repository.permanentDelete(id) }
    }

    fun togglePin(note: NoteEntity) {
        viewModelScope.launch { repository.togglePin(note) }
    }

    fun toggleArchive(note: NoteEntity) {
        viewModelScope.launch { repository.toggleArchive(note) }
    }

    fun dismissRecommendation(noteId: String) {
        viewModelScope.launch { repository.dismissRecommendation(noteId) }
    }

    fun updateGovernance(id: String, importance: Float, confidence: Float, trustLevel: String) {
        viewModelScope.launch { repository.updateGovernance(id, importance, confidence, trustLevel) }
    }

    /** 浮现推荐列表（久未回看 + 共现 + 置顶，忽略反馈降权）。 */
    fun recommendNotes(limit: Int = 6, onDone: (List<NoteEntity>) -> Unit) {
        viewModelScope.launch { onDone(repository.recommendNotes(limit)) }
    }

    /** 近重复分组（每组 ≥2 条，并排看原文）。 */
    fun duplicateGroups(onDone: (List<List<NoteEntity>>) -> Unit) {
        viewModelScope.launch { onDone(repository.nearDuplicateGroups()) }
    }

    /** 时间流列表（按 createdAt）。 */
    fun timelineNotes(descending: Boolean = true, onDone: (List<NoteEntity>) -> Unit) {
        viewModelScope.launch { onDone(repository.timelineNotes(descending)) }
    }

    /** 全部演化关系（图谱视图）。 */
    fun relations(onDone: (List<NoteRelationEntity>) -> Unit) {
        viewModelScope.launch { repository.allRelations().collect { onDone(it) } }
    }

    fun confirmRelation(id: String, resolved: Boolean) {
        viewModelScope.launch { repository.confirmRelation(id, resolved) }
    }

    fun deleteRelation(id: String) {
        viewModelScope.launch { repository.deleteRelation(id) }
    }

    fun setTodoAllDone(noteId: String, done: Boolean) {
        viewModelScope.launch { repository.setTodoAllDone(noteId, done) }
    }

    fun addAttachment(uri: Uri, noteId: String? = null, onDone: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { attachmentRepository.importUri(uri, noteId) }
                .onSuccess { onDone() }
                .onFailure { onError(Sanitize.message(it, "添加附件失败")) }
        }
    }

    fun deleteAttachment(id: String) {
        viewModelScope.launch { attachmentRepository.delete(id) }
    }

    fun revisions(noteId: String): Flow<List<RevisionEntity>> =
        repository.revisions(noteId)

    /**
     * 导出备份。传 [password] 时把整段 JSON 用 AES-GCM 加密，返回自描述密文串；
     * 不传口令则导出明文 JSON（向后兼容旧备份）。
     */
    fun exportBackup(
        password: String? = null,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        viewModelScope.launch {
            runCatching {
                val data = repository.exportAll()
                val payload = org.json.JSONObject().apply {
                    put("notes", org.json.JSONArray(data.notes.map { org.json.JSONObject().apply {
                        put("id", it.id); put("rawText", it.rawText)
                        put("cleanedText", it.cleanedText); put("title", it.title)
                        put("summary", it.summary); put("tags", it.tags)
                        put("people", it.people); put("places", it.places)
                        put("mood", it.mood); put("todo", it.todo)
                        put("source", it.source); put("type", it.type)
                        put("folderId", it.folderId); put("isPinned", it.isPinned)
                        put("sortOrder", it.sortOrder); put("isEncrypted", it.isEncrypted)
                        put("encryptionSalt", it.encryptionSalt); put("itemsJson", it.itemsJson)
                        put("blocksJson", it.blocksJson)
                        put("reminderAt", it.reminderAt)
                        put("locked", it.locked)
                        put("createdAt", it.createdAt); put("updatedAt", it.updatedAt)
                        put("deletedAt", it.deletedAt)
                    } }))
                    put("folders", org.json.JSONArray(data.folders.map { org.json.JSONObject().apply {
                        put("id", it.id); put("name", it.name); put("parentId", it.parentId)
                        put("color", it.color); put("createdAt", it.createdAt); put("updatedAt", it.updatedAt)
                    } }))
                    put("revisions", org.json.JSONArray(data.revisions.map { org.json.JSONObject().apply {
                        put("id", it.id); put("noteId", it.noteId); put("content", it.content)
                        put("createdAt", it.createdAt); put("reason", it.reason)
                    } }))
                    put("chatMessages", org.json.JSONArray(data.chatMessages.map { org.json.JSONObject().apply {
                        put("id", it.id); put("sessionId", it.sessionId); put("role", it.role)
                        put("content", it.content); put("reasoning", it.reasoning)
                        put("refs", it.refs); put("createdAt", it.createdAt)
                    } }))
                }
                val envelope = org.json.JSONObject().apply {
                    put("schema", BACKUP_SCHEMA)
                    put("app", PACKAGE)
                    put("exportedAt", System.currentTimeMillis())
                    put("checksum", sha256(payload.toString()))
                    put("data", payload)
                }
                val plain = envelope.toString(2)
                if (!password.isNullOrBlank()) Crypto.encrypt(plain, password) else plain
            }.onSuccess { onResult(it) }
                .onFailure { onError(Sanitize.message(it, "导出失败")) }
        }
    }

    /**
     * 导入备份。自动识别明文 JSON 与口令加密密文；加密备份需传 [password]。
     */
    fun importBackup(
        json: String,
        password: String? = null,
        onDone: (Int) -> Unit,
        onError: (String) -> Unit,
    ) {
        viewModelScope.launch {
            runCatching {
                val decoded = if (Crypto.isEncryptedBlob(json.trim())) {
                    val pwd = password.orEmpty()
                    Crypto.decrypt(json.trim(), pwd)
                        ?: throw IllegalStateException("备份口令不正确或文件已损坏")
                } else {
                    json
                }
                val root = runCatching { org.json.JSONObject(decoded) }
                    .getOrElse { throw IllegalArgumentException("备份文件已损坏，无法解析") }
                val schema = root.optInt("schema", 1)
                if (schema > BACKUP_SCHEMA) {
                    throw IllegalArgumentException("备份版本过新（schema $schema），请升级应用后再导入")
                }
                val appTag = root.optString("app", "")
                if (appTag.isNotBlank() && appTag != PACKAGE) {
                    throw IllegalArgumentException("备份不属于本应用（$appTag），无法导入")
                }
                val payload = root.optJSONObject("data") ?: root
                val checksum = root.optString("checksum", "")
                if (checksum.isNotBlank() && sha256(payload.toString()) != checksum.lowercase()) {
                    throw IllegalStateException("备份校验和不一致，文件可能已损坏或被篡改")
                }

                val notes = payload.optJSONArray("notes")?.let { arr ->
                    (0 until arr.length()).map { i ->
                        val o = runCatching { arr.getJSONObject(i) }.getOrNull()
                            ?: throw IllegalArgumentException("备份第 ${i + 1} 条笔记格式损坏")
                        NoteEntity(
                            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                            rawText = o.optString("rawText", ""),
                            cleanedText = o.optString("cleanedText").ifBlank { null },
                            title = o.optString("title").ifBlank { null },
                            summary = o.optString("summary").ifBlank { null },
                            tags = o.optString("tags").ifBlank { null },
                            people = o.optString("people").ifBlank { null },
                            places = o.optString("places").ifBlank { null },
                            mood = o.optString("mood").ifBlank { null },
                            todo = o.optString("todo").ifBlank { null },
                            source = o.optString("source", AppConfig.SOURCE_TEXT),
                            type = o.optString("type", NoteType.NOTE.key),
                            folderId = o.optString("folderId").ifBlank { null },
                            isPinned = o.optBoolean("isPinned", false),
                            sortOrder = o.optInt("sortOrder", 0),
                            isEncrypted = o.optBoolean("isEncrypted", false),
                            encryptionSalt = o.optString("encryptionSalt").ifBlank { null },
                            itemsJson = o.optString("itemsJson").ifBlank { null },
                            blocksJson = o.optString("blocksJson").ifBlank { null },
                            reminderAt = if (o.isNull("reminderAt")) null else o.optLong("reminderAt", 0).takeIf { it > 0 },
                            locked = o.optBoolean("locked", false),
                            createdAt = o.optLong("createdAt", 0),
                            updatedAt = o.optLong("updatedAt", 0),
                            deletedAt = if (o.isNull("deletedAt")) null else o.optLong("deletedAt", 0),
                            importance = o.optDouble("importance", 0.5).toFloat(),
                            confidence = o.optDouble("confidence", 0.5).toFloat(),
                            trustLevel = o.optString("trustLevel").ifBlank { NoteEntity.TRUST_IMPORTED },
                            decayScore = o.optDouble("decayScore", 1.0).toFloat(),
                            dismissCount = o.optInt("dismissCount", 0),
                            archived = o.optBoolean("archived", false),
                            tombstoned = o.optBoolean("tombstoned", false),
                        )
                    }
                } ?: emptyList()
                val folders = payload.optJSONArray("folders")?.let { arr ->
                    (0 until arr.length()).mapNotNull { i ->
                        val o = runCatching { arr.getJSONObject(i) }.getOrNull() ?: return@mapNotNull null
                        FolderEntity(
                            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                            name = o.optString("name").ifBlank { "未命名文件夹" },
                            parentId = o.optString("parentId").ifBlank { null },
                            color = o.optString("color").ifBlank { null },
                            createdAt = o.optLong("createdAt", 0), updatedAt = o.optLong("updatedAt", 0),
                        )
                    }
                } ?: emptyList()
                val revisions = payload.optJSONArray("revisions")?.let { arr ->
                    (0 until arr.length()).mapNotNull { i ->
                        val o = runCatching { arr.getJSONObject(i) }.getOrNull() ?: return@mapNotNull null
                        RevisionEntity(
                            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                            noteId = o.optString("noteId"),
                            content = o.optString("content", ""), createdAt = o.optLong("createdAt", 0),
                            reason = o.optString("reason", AppConfig.REASON_EDIT),
                        )
                    }
                } ?: emptyList()
                val chatMessages = payload.optJSONArray("chatMessages")?.let { arr ->
                    (0 until arr.length()).mapNotNull { i ->
                        val o = runCatching { arr.getJSONObject(i) }.getOrNull() ?: return@mapNotNull null
                        ChatMessageEntity(
                            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                            sessionId = o.optString("sessionId", AppConfig.DEFAULT_SESSION_ID),
                            role = o.optString("role", "user"), content = o.optString("content", ""),
                            reasoning = o.optString("reasoning").ifBlank { null },
                            refs = o.optString("refs").ifBlank { null }, createdAt = o.optLong("createdAt", 0),
                        )
                    }
                } ?: emptyList()
                repository.importBackup(BackupData(notes, folders, revisions, chatMessages))
            }.onSuccess { onDone(it) }.onFailure { onError(Sanitize.message(it, "导入失败")) }
        }
    }

    /** 离线单文件导出：Markdown 或自包含 HTML，结果字符串交给界面写文件/分享。 */
    fun exportOffline(format: String, onResult: (String) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val notes = repository.exportAll().notes
                when (format.lowercase()) {
                    "html" -> OfflineExporter.toHtml(notes)
                    else -> OfflineExporter.toMarkdown(notes)
                }
            }.onSuccess { onResult(it) }.onFailure { onError(Sanitize.message(it, "导出失败")) }
        }
    }

    /** 开放记忆 bundle：结构化 JSON，含治理字段、演化关系、墓碑溯源与校验和。 */
    fun exportMemoryBundle(onResult: (String) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val data = repository.exportAll()
                val relations = repository.allRelationsOnce()
                MemoryBundle.build(data.notes, relations, data.revisions)
            }.onSuccess { onResult(it) }.onFailure { onError(Sanitize.message(it, "导出失败")) }
        }
    }

    /** 校验 bundle：返回 null 表示通过；否则返回错误说明。 */
    fun verifyBundle(json: String): String? = MemoryBundle.verify(json)

    private companion object {
        const val BACKUP_SCHEMA = AppConfig.BACKUP_SCHEMA
        const val PACKAGE = AppConfig.PACKAGE_NAME

        fun sha256(text: String): String {
            val md = java.security.MessageDigest.getInstance("SHA-256")
            return md.digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
        }
    }
}
