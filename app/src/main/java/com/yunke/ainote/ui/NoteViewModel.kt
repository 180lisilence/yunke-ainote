package com.yunke.ainote.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yunke.ainote.data.AppDatabase
import com.yunke.ainote.data.BackupData
import com.yunke.ainote.data.ChatMessageEntity
import com.yunke.ainote.data.FolderEntity
import com.yunke.ainote.data.NoteEntity
import com.yunke.ainote.data.NoteRepository
import com.yunke.ainote.data.NoteType
import com.yunke.ainote.data.RevisionEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class NoteViewModel(app: Application) : AndroidViewModel(app) {
    private lateinit var repository: NoteRepository

    val notes: StateFlow<List<NoteEntity>>
    val trash: StateFlow<List<NoteEntity>>
    val folders: StateFlow<List<FolderEntity>>

    private val _filteredFolder = MutableStateFlow<String?>(null)
    private lateinit var filteredNotesFlow: kotlinx.coroutines.flow.StateFlow<List<NoteEntity>>
    val filteredNotes: StateFlow<List<NoteEntity>> get() = filteredNotesFlow

    init {
        val db = AppDatabase.getInstance(app)
        repository = NoteRepository(db.noteDao())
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
    }

    fun setFolderFilter(folderId: String?) {
        _filteredFolder.value = folderId
    }

    fun save(rawText: String, existing: NoteEntity?) {
        viewModelScope.launch { repository.save(rawText, existing) }
    }

    fun saveTyped(type: String, title: String, body: String, itemsJson: String?, folderId: String?, reminderAt: Long?, locked: Boolean, existing: NoteEntity?, onSaved: (String) -> Unit) {
        viewModelScope.launch { onSaved(repository.saveTyped(type, title, body, itemsJson, folderId, reminderAt, locked, existing)) }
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

    fun revisions(noteId: String): Flow<List<RevisionEntity>> =
        repository.revisions(noteId)

    fun exportBackup(onResult: (String) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val data = repository.exportAll()
                org.json.JSONObject().apply {
                    put("schema", 1)
                    put("exportedAt", System.currentTimeMillis())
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
                        put("content", it.content); put("refs", it.refs); put("createdAt", it.createdAt)
                    } }))
                }.toString(2)
            }.onSuccess { onResult(it) }.onFailure { onError(it.message ?: "导出失败") }
        }
    }

    fun importBackup(json: String, onDone: (Int) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val root = org.json.JSONObject(json)
                val notes = root.getJSONArray("notes").let { arr ->
                    (0 until arr.length()).map { i ->
                        val o = arr.getJSONObject(i)
                        NoteEntity(
                            id = o.getString("id"), rawText = o.getString("rawText"),
                            cleanedText = o.optString("cleanedText").ifBlank { null },
                            title = o.optString("title").ifBlank { null },
                            summary = o.optString("summary").ifBlank { null },
                            tags = o.optString("tags").ifBlank { null },
                            people = o.optString("people").ifBlank { null },
                            places = o.optString("places").ifBlank { null },
                            mood = o.optString("mood").ifBlank { null },
                            todo = o.optString("todo").ifBlank { null },
                            source = o.optString("source", "text"),
                            type = o.optString("type", NoteType.NOTE.key),
                            folderId = o.optString("folderId").ifBlank { null },
                            isPinned = o.optBoolean("isPinned", false),
                            sortOrder = o.optInt("sortOrder", 0),
                            isEncrypted = o.optBoolean("isEncrypted", false),
                            encryptionSalt = o.optString("encryptionSalt").ifBlank { null },
                            itemsJson = o.optString("itemsJson").ifBlank { null },
                            reminderAt = if (o.isNull("reminderAt")) null else o.optLong("reminderAt", 0).takeIf { it > 0 },
                            locked = o.optBoolean("locked", false),
                            createdAt = o.optLong("createdAt", 0),
                            updatedAt = o.optLong("updatedAt", 0),
                            deletedAt = if (o.isNull("deletedAt")) null else o.optLong("deletedAt", 0),
                        )
                    }
                }
                val folders = root.getJSONArray("folders").let { arr ->
                    (0 until arr.length()).map { i ->
                        val o = arr.getJSONObject(i)
                        FolderEntity(
                            id = o.getString("id"), name = o.getString("name"),
                            parentId = o.optString("parentId").ifBlank { null },
                            color = o.optString("color").ifBlank { null },
                            createdAt = o.optLong("createdAt", 0), updatedAt = o.optLong("updatedAt", 0),
                        )
                    }
                }
                val revisions = root.getJSONArray("revisions").let { arr ->
                    (0 until arr.length()).map { i ->
                        val o = arr.getJSONObject(i)
                        RevisionEntity(
                            id = o.getString("id"), noteId = o.getString("noteId"),
                            content = o.getString("content"), createdAt = o.optLong("createdAt", 0),
                            reason = o.optString("reason", "edit"),
                        )
                    }
                }
                val chatMessages = root.getJSONArray("chatMessages").let { arr ->
                    (0 until arr.length()).map { i ->
                        val o = arr.getJSONObject(i)
                        ChatMessageEntity(
                            id = o.getString("id"), sessionId = o.getString("sessionId"),
                            role = o.getString("role"), content = o.getString("content"),
                            refs = o.optString("refs").ifBlank { null }, createdAt = o.optLong("createdAt", 0),
                        )
                    }
                }
                repository.importBackup(BackupData(notes, folders, revisions, chatMessages))
                notes.size
            }.onSuccess { onDone(it) }.onFailure { onError(it.message ?: "导入失败") }
        }
    }
}
