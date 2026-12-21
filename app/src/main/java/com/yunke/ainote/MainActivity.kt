package com.yunke.ainote

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.activity.compose.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yunke.ainote.data.NoteEntity
import com.yunke.ainote.data.NoteType
import com.yunke.ainote.data.toItems
import com.yunke.ainote.settings.SettingsStore
import com.yunke.ainote.ui.CalendarScreen
import com.yunke.ainote.ui.ChatScreen
import com.yunke.ainote.ui.ChatViewModel
import com.yunke.ainote.ui.DocsScreen
import com.yunke.ainote.ui.DuplicatesScreen
import com.yunke.ainote.ui.FolderScreen
import com.yunke.ainote.ui.LockGate
import com.yunke.ainote.ui.LogScreen
import com.yunke.ainote.ui.MindMapScreen
import com.yunke.ainote.ui.NoteEditScreen
import com.yunke.ainote.ui.NoteListScreen
import com.yunke.ainote.ui.NoteViewModel
import com.yunke.ainote.ui.ProfileScreen
import com.yunke.ainote.ui.ReleaseNoticeDialog
import com.yunke.ainote.ui.RelationsScreen
import com.yunke.ainote.ui.ReviewScreen
import com.yunke.ainote.ui.ReviewViewModel
import com.yunke.ainote.ui.SettingsScreen
import com.yunke.ainote.ui.TimelineScreen
import com.yunke.ainote.ui.TodoScreen
import com.yunke.ainote.ui.TrashScreen
import com.yunke.ainote.ui.nav.MainTab
import com.yunke.ainote.ui.nav.Secondary
import com.yunke.ainote.update.UpdateViewModel
import com.yunke.ainote.ui.theme.FontFamilyChoice
import com.yunke.ainote.ui.theme.FontScale
import com.yunke.ainote.ui.theme.ThemeMode
import com.yunke.ainote.ui.theme.YunKeTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon

class MainActivity : ComponentActivity() {

    private val vm: NoteViewModel by viewModels()
    private val chatVm: ChatViewModel by viewModels()
    private val reviewVm: ReviewViewModel by viewModels()
    private val updateVm: UpdateViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.yunke.ainote.widget.WidgetStore.refreshAsync(this)
        SettingsStore(baseContext).purgeLegacyPin()
        setContent {
            val store = remember { SettingsStore(baseContext) }
            var themeMode by rememberSaveable {
                mutableStateOf(runCatching { ThemeMode.valueOf(store.themeMode) }.getOrDefault(ThemeMode.SYSTEM))
            }
            var fontScale by rememberSaveable {
                mutableStateOf(FontScale.fromName(store.fontScale))
            }
            var fontFamily by rememberSaveable {
                mutableStateOf(FontFamilyChoice.fromName(store.fontFamily))
            }
            YunKeTheme(mode = themeMode, fontScale = fontScale, fontFamily = fontFamily) {
                var tab by remember { mutableStateOf(MainTab.Notes) }
                val secondaryStack = remember { mutableStateListOf<Secondary>() }
                val secondary = secondaryStack.lastOrNull()
                val openSecondary: (Secondary) -> Unit = { target ->
                    if (secondaryStack.lastOrNull() != target) secondaryStack.add(target)
                }
                val popSecondary: () -> Unit = {
                    if (secondaryStack.isNotEmpty()) secondaryStack.removeAt(secondaryStack.lastIndex)
                }
                var autoSync by rememberSaveable { mutableStateOf(store.autoSync) }
                var syncOnCellular by rememberSaveable { mutableStateOf(store.syncOnCellular) }
                var editingNew by remember { mutableStateOf(false) }
                var editTarget by remember { mutableStateOf<NoteEntity?>(null) }
                var openedFolder by remember { mutableStateOf<String?>(null) }
                var unlocked by remember { mutableStateOf(!store.lockEnabled || !store.hasLockPin()) }

                var showNotice by rememberSaveable { mutableStateOf(!store.releaseNoticeShown) }
                val noticeState by updateVm.notice.collectAsStateWithLifecycle()
                LaunchedEffect(showNotice) {
                    if (showNotice) updateVm.loadNotice()
                }

                val notes by vm.notes.collectAsStateWithLifecycle()
                val filteredNotes by vm.filteredNotes.collectAsStateWithLifecycle()
                val folders by vm.folders.collectAsStateWithLifecycle()
                val trash by vm.trash.collectAsStateWithLifecycle()
                val attachments by vm.attachments.collectAsStateWithLifecycle()
                val chatMessages by chatVm.messages.collectAsStateWithLifecycle()
                val saveNoteFeedback by chatVm.saveNoteFeedback.collectAsStateWithLifecycle()
                val modelState by chatVm.modelState.collectAsStateWithLifecycle()
                val models by chatVm.models.collectAsStateWithLifecycle()
                val currentModel by chatVm.currentModel.collectAsStateWithLifecycle()
                val channel by chatVm.channel.collectAsStateWithLifecycle()
                val remoteConfig by chatVm.remoteConfig.collectAsStateWithLifecycle()
                val chatParams by chatVm.params.collectAsStateWithLifecycle()
                val usage by chatVm.usage.collectAsStateWithLifecycle()
                val builtinStatus by chatVm.builtinStatus.collectAsStateWithLifecycle()
                val builtinProgress by chatVm.builtinProgress.collectAsStateWithLifecycle()
                val lastError by chatVm.lastError.collectAsStateWithLifecycle()
                val isSending by chatVm.isSending.collectAsStateWithLifecycle()
                val reviewDue by reviewVm.due.collectAsStateWithLifecycle()
                val reviewActive by reviewVm.active.collectAsStateWithLifecycle()

                if (!unlocked) {
                    LockGate(onVerify = { store.verifyLockPin(it) }, onUnlocked = { unlocked = true })
                    return@YunKeTheme
                }

                BackHandler(enabled = secondaryStack.isNotEmpty()) { popSecondary() }

                Scaffold(                    bottomBar = {
                        if (secondary == null) {
                            NavigationBar {
                                MainTab.entries.forEach { item ->
                                    NavigationBarItem(
                                        selected = tab == item,
                                        onClick = {
                                            tab = item
                                            secondaryStack.clear()
                                        },
                                        label = { Text(item.label) },
                                        icon = { Icon(iconFor(item), contentDescription = item.label) },
                                    )
                                }
                            }
                        }
                    },
                ) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        when (secondary) {
                            null -> when (tab) {
                                MainTab.Notes -> NoteListScreen(
                                    notes = if (openedFolder == null) notes else filteredNotes,
                                    folderName = folders.firstOrNull { it.id == openedFolder }?.name,
                                    onBackFromFolder = {
                                        openedFolder = null
                                        vm.setFolderFilter(null)
                                    },
                                    onNew = {
                                        editingNew = true
                                        editTarget = null
                                    },
                                    onOpen = {
                                        editingNew = false
                                        editTarget = it
                                    },
                                    onDelete = { vm.delete(it) },
                                    onOpenChat = { openSecondary(Secondary.Chat) },
                                )

                                MainTab.Todo -> TodoScreen(
                                    notes = notes,
                                    onOpen = {
                                        editingNew = false
                                        editTarget = it
                                    },
                                    onNew = {
                                        editingNew = true
                                        editTarget = null
                                    },
                                    onToggleAll = { note, done -> vm.setTodoAllDone(note.id, done) },
                                )

                                MainTab.Mind -> MindMapScreen(
                                    notes = notes,
                                    decrypt = { vm.decryptNote(it) },
                                    onOpenNote = {
                                        editingNew = false
                                        editTarget = it
                                    },
                                )

                                MainTab.Docs -> DocsScreen(
                                    attachments = attachments,
                                    onAddUri = { uri ->
                                        vm.addAttachment(
                                            uri,
                                            onDone = { },
                                            onError = { msg ->
                                                android.widget.Toast.makeText(
                                                    this@MainActivity, msg, android.widget.Toast.LENGTH_SHORT,
                                                ).show()
                                            },
                                        )
                                    },
                                    onDelete = { vm.deleteAttachment(it.id) },
                                )

                                MainTab.Profile -> ProfileScreen(
                                    noteCount = notes.size,
                                    todoCount = pendingTodoCount(notes),
                                    docCount = attachments.size,
                                    autoSync = autoSync,
                                    onAutoSyncChange = {
                                        autoSync = it
                                        store.autoSync = it
                                    },
                                    syncOnCellular = syncOnCellular,
                                    onSyncCellularChange = {
                                        syncOnCellular = it
                                        store.syncOnCellular = it
                                    },
                                    onOpenSecondary = { openSecondary(it) },
                                )
                            }

                            Secondary.Chat -> ChatScreen(
                                messages = chatMessages,
                                channel = channel,
                                onChannelChange = { chatVm.setChannel(it) },
                                modelState = modelState,
                                models = models,
                                currentModel = currentModel,
                                builtinStatus = builtinStatus,
                                builtinProgress = builtinProgress,
                                lastError = lastError,
                                onLoadModel = { chatVm.loadModel(it) },
                                onReleaseModel = { chatVm.releaseModel() },
                                onRetryBuiltin = { chatVm.retryBuiltin() },
                                remoteConfig = remoteConfig,
                                onSaveRemoteConfig = { chatVm.saveRemoteConfig(it) },
                                params = chatParams,
                                onSaveParams = { chatVm.saveChatParams(it) },
                                usage = usage,
                                onClearUsage = { chatVm.clearUsage() },
                                onBack = { popSecondary() },
                                onSend = { chatVm.send(it) },
                                saveNoteFeedback = saveNoteFeedback,
                                onSaveReplyToNote = { id, content -> chatVm.saveReplyToNote(id, content) },
                                onOpenNote = {
                                    editingNew = false
                                    editTarget = it
                                },
                                notes = notes,
                                isSending = isSending,
                            )

                            Secondary.Review -> ReviewScreen(
                                due = reviewDue,
                                active = reviewActive,
                                notes = notes,
                                decrypt = { vm.decryptNote(it) },
                                onOpenNote = {
                                    editingNew = false
                                    editTarget = it
                                },
                                onReview = { id, rating -> reviewVm.review(id, rating) },
                                onDelete = { reviewVm.delete(it) },
                                onGenerateAll = {
                                    reviewVm.generateFromNotes(notes) { added ->
                                        android.widget.Toast.makeText(
                                            this@MainActivity,
                                            if (added > 0) "已生成 $added 张复习卡" else "没有可成卡的新要点",
                                            android.widget.Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                },
                                onBack = { popSecondary() },
                            )

                            Secondary.Folders -> FolderScreen(                                folders = folders,
                                notes = notes,
                                onCreate = { vm.createFolder(it) },
                                onRename = { id, name -> vm.renameFolder(id, name) },
                                onDelete = { vm.deleteFolder(it) },
                                onOpenNotes = { folderId ->
                                    openedFolder = folderId
                                    vm.setFolderFilter(folderId)
                                    secondaryStack.clear()
                                    tab = MainTab.Notes
                                },
                                onBack = { popSecondary() },
                            )

                            Secondary.Calendar -> CalendarScreen(
                                notes = notes,
                                onOpen = {
                                    editingNew = false
                                    editTarget = it
                                },
                                onBack = { popSecondary() },
                            )

                            Secondary.Timeline -> TimelineScreen(
                                onLoad = { done -> vm.timelineNotes(true, done) },
                                onOpen = {
                                    editingNew = false
                                    editTarget = it
                                },
                                onBack = { popSecondary() },
                            )

                            Secondary.Duplicates -> DuplicatesScreen(
                                onLoad = { done -> vm.duplicateGroups(done) },
                                onOpen = {
                                    editingNew = false
                                    editTarget = it
                                },
                                onBack = { popSecondary() },
                            )

                            Secondary.Relations -> RelationsScreen(
                                notes = notes,
                                onLoad = { done -> vm.relations(done) },
                                onConfirm = { id, resolved -> vm.confirmRelation(id, resolved) },
                                onDelete = { vm.deleteRelation(it) },
                                onOpen = {
                                    editingNew = false
                                    editTarget = it
                                },
                                onBack = { popSecondary() },
                            )

                            Secondary.Trash -> TrashScreen(
                                trash = trash,
                                onRestore = { vm.restore(it) },
                                onPurge = { vm.permanentDelete(it) },
                                onBack = { popSecondary() },
                            )

                            Secondary.Settings -> SettingsScreen(
                                mode = themeMode,
                                onModeChange = {
                                    themeMode = it
                                    store.themeMode = it.name
                                },
                                fontScale = fontScale,
                                onFontScaleChange = {
                                    fontScale = it
                                    store.fontScale = it.name
                                },
                                fontFamily = fontFamily,
                                onFontFamilyChange = {
                                    fontFamily = it
                                    store.fontFamily = it.name
                                },
                                updateVm = updateVm,
                                noteVm = vm,
                                onBack = { popSecondary() },
                            )

                            Secondary.Logs -> LogScreen(onBack = { popSecondary() })
                        }
                    }
                }

                if (editingNew || editTarget != null) {
                    BackHandler(enabled = true) {
                        editingNew = false
                        editTarget = null
                    }
                    val note = editTarget
                    val decrypted = note?.let { if (it.isEncrypted) vm.decryptNote(it) else it }
                    val lockedBlocked = note != null && note.isEncrypted && decrypted == null
                    val revs = if (note != null) {
                        vm.revisions(note.id)
                            .collectAsStateWithLifecycle(initialValue = emptyList()).value
                    } else {
                        emptyList()
                    }
                    if (lockedBlocked) {
                        LockGate(
                            title = "解锁此加密笔记",
                            onVerify = { store.verifyLockPin(it) },
                            onUnlocked = {
                                val plain = note?.let { vm.decryptNote(it) }
                                editTarget = plain ?: note
                            },
                            onBack = {
                                editingNew = false
                                editTarget = null
                            },
                        )
                    } else {
                    NoteEditScreen(
                        existing = note,
                        decrypted = decrypted,
                        revisions = revs,
                        folders = folders,
                        onBack = {
                            editingNew = false
                            editTarget = null
                        },
                        onSave = { type, title, body, itemsJson, blocksJson, folderId, reminderAt, locked, existing ->
                            vm.saveTyped(type, title, body, itemsJson, folderId, reminderAt, locked, existing, blocksJson) { noteId ->
                                com.yunke.ainote.reminder.ReminderScheduler.schedule(
                                    this@MainActivity, noteId, title, reminderAt,
                                )
                                editingNew = false
                                editTarget = null
                            }
                        },
                        onDelete = {
                            com.yunke.ainote.reminder.ReminderScheduler.cancel(this@MainActivity, it)
                            vm.delete(it)
                            editingNew = false
                            editTarget = null
                        },
                        onAiEdit = { action, selection, onResult ->
                            kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                                val result = runCatching {
                                    val act = com.yunke.ainote.ai.TextEditor.Action.valueOf(action)
                                    com.yunke.ainote.ai.TextEditor.run(selection, act) { prompt -> chatVm.completeOnce(prompt) }
                                }.getOrNull()
                                onResult(result)
                            }
                        },
                    )
                    }
                }

                if (showNotice) {
                    val ready = noticeState as? UpdateViewModel.NoticeState.Ready
                    ReleaseNoticeDialog(
                        versionName = ready?.versionName ?: "",
                        notes = ready?.notes ?: "",
                        loading = noticeState is UpdateViewModel.NoticeState.Loading,
                        onConfirm = {
                            store.releaseNoticeShown = true
                            showNotice = false
                        },
                        onExit = { finishAffinity() },
                    )
                }
            }
        }
    }

    private fun iconFor(tab: MainTab) = when (tab) {
        MainTab.Notes -> Icons.Outlined.List
        MainTab.Todo -> Icons.Outlined.CheckCircle
        MainTab.Mind -> Icons.Outlined.Hub
        MainTab.Docs -> Icons.Outlined.Description
        MainTab.Profile -> Icons.Outlined.Person
    }

    private fun pendingTodoCount(list: List<NoteEntity>): Int {
        val todoTypes = setOf(
            NoteType.LIST, NoteType.SHOPPING, NoteType.BOARD,
            NoteType.WORKFLOW, NoteType.HABIT,
        )
        return list.sumOf { note ->
            if (NoteType.fromKey(note.type) !in todoTypes) 0
            else note.itemsJson.toItems().let { items -> items.size - items.count { it.done } }
        }
    }
}
