package com.yunke.ainote.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Description
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.yunke.ainote.llm.BuiltinStatus
import com.yunke.ainote.llm.ModelState
import com.yunke.ainote.remote.RemoteChatClient
import com.yunke.ainote.settings.ChatParams
import com.yunke.ainote.settings.ChannelType
import com.yunke.ainote.settings.Presets
import com.yunke.ainote.settings.RemoteConfig
import com.yunke.ainote.settings.UsageSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    messages: List<ChatMessage>,
    channel: ChannelType,
    onChannelChange: (ChannelType) -> Unit,
    modelState: ModelState,
    models: List<String>,
    currentModel: String?,
    builtinStatus: BuiltinStatus,
    builtinProgress: Float,
    lastError: String?,
    onLoadModel: (String) -> Unit,
    onReleaseModel: () -> Unit,
    onRetryBuiltin: () -> Unit,
    remoteConfig: RemoteConfig,
    onSaveRemoteConfig: (RemoteConfig) -> Unit,
    params: ChatParams,
    onSaveParams: (ChatParams) -> Unit,
    usage: UsageSnapshot,
    onClearUsage: () -> Unit,
    onBack: () -> Unit,
    onSend: (String) -> Unit,
    saveNoteFeedback: Map<String, String> = emptyMap(),
    onSaveReplyToNote: (String, String) -> Unit = { _, _ -> },
    onOpenNote: (com.yunke.ainote.data.NoteEntity) -> Unit = {},
    notes: List<com.yunke.ainote.data.NoteEntity> = emptyList(),
    isSending: Boolean = false,
) {
    var input by rememberSaveable { mutableStateOf("") }
    var showRemoteDialog by rememberSaveable { mutableStateOf(false) }
    var showParamsDialog by rememberSaveable { mutableStateOf(false) }
    var showUsageDialog by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AI 对话 · ${stateLabel(channel, modelState, remoteConfig)}") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(onClick = { showUsageDialog = true }) {
                        Text("用量 ${usage.totalTokens}")
                    }
                    TextButton(onClick = { showParamsDialog = true }) { Text("参数") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            ChannelSwitcher(channel = channel, onChannelChange = onChannelChange)

            when (channel) {
                ChannelType.LOCAL -> LocalModelBar(
                    state = modelState,
                    models = models,
                    currentModel = currentModel,
                    builtinStatus = builtinStatus,
                    builtinProgress = builtinProgress,
                    lastError = lastError,
                    onLoad = onLoadModel,
                    onRelease = onReleaseModel,
                    onRetry = onRetryBuiltin,
                )

                ChannelType.REMOTE -> RemoteBar(
                    cfg = remoteConfig,
                    onSettings = { showRemoteDialog = true },
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).padding(16.dp).imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(messages, key = { it.id }) { msg ->
                    MessageBubble(
                        msg = msg,
                        feedback = saveNoteFeedback[msg.id],
                        onSaveReply = { onSaveReplyToNote(msg.id, msg.content) },
                        refs = msg.refs,
                        notes = notes,
                        onOpenNote = onOpenNote,
                    )
                }
            }
            Row(
                Modifier.padding(12.dp).imePadding(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("问点什么…") },
                    maxLines = 4,
                )
                IconButton(
                    enabled = !isSending && input.isNotBlank(),
                    onClick = {
                        if (input.isNotBlank()) {
                            onSend(input)
                            input = ""
                        }
                    }
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "发送")
                }
            }
        }
    }

    if (showRemoteDialog) {
        RemoteConfigDialog(
            initial = remoteConfig,
            onDismiss = { showRemoteDialog = false },
            onSave = {
                onSaveRemoteConfig(it)
                showRemoteDialog = false
            },
        )
    }

    if (showParamsDialog) {
        ParamsDialog(
            initial = params,
            onDismiss = { showParamsDialog = false },
            onSave = {
                onSaveParams(it)
                showParamsDialog = false
            },
        )
    }

    if (showUsageDialog) {
        UsageDialog(
            usage = usage,
            onDismiss = { showUsageDialog = false },
            onClear = onClearUsage,
        )
    }
}

@Composable
private fun ChannelSwitcher(
    channel: ChannelType,
    onChannelChange: (ChannelType) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ChannelType.values().forEach { c ->
            val selected = channel == c
            Button(
                onClick = { onChannelChange(c) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) {
                Text(if (c == ChannelType.LOCAL) "本地模型" else "云端 API")
            }
        }
    }
}

@Composable
private fun LocalModelBar(
    state: ModelState,
    models: List<String>,
    currentModel: String?,
    builtinStatus: BuiltinStatus,
    builtinProgress: Float,
    lastError: String?,
    onLoad: (String) -> Unit,
    onRelease: () -> Unit,
    onRetry: () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        when (builtinStatus) {
            BuiltinStatus.COPYING -> {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "内置模型下载中 ${(builtinProgress * 100).toInt()}%（首次使用需下载）",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    LinearProgressIndicator(
                        progress = { builtinProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            BuiltinStatus.ERROR -> Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    lastError ?: "未知错误",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                TextButton(onClick = onRetry) { Text("重试") }
            }

            else -> when (state) {
            ModelState.LOADED -> {
                Text(
                    "已加载：${currentModel ?: ""}",
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(onClick = onRelease) { Text("卸载") }
            }

            ModelState.LOADING -> Text("模型加载中…", style = MaterialTheme.typography.bodySmall)

            else -> {
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box {
                        TextButton(onClick = { expanded = true }) {
                            Text(if (models.isEmpty()) "未找到 GGUF 模型" else "选择模型")
                        }
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            if (models.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("models 目录无 .gguf 文件") },
                                    onClick = { expanded = false },
                                )
                            } else {
                                models.forEach { name ->
                                    DropdownMenuItem(
                                        text = { Text(name) },
                                        onClick = {
                                            expanded = false
                                            onLoad(name)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (!lastError.isNullOrBlank()) {
                        Text(
                            lastError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun RemoteBar(
    cfg: RemoteConfig,
    onSettings: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            if (cfg.isReady) "已配置：${cfg.modelName}" else "未配置云端接口",
            style = MaterialTheme.typography.bodySmall,
        )
        TextButton(onClick = onSettings) { Text("设置") }
    }
}

@Composable
private fun RemoteConfigDialog(
    initial: RemoteConfig,
    onDismiss: () -> Unit,
    onSave: (RemoteConfig) -> Unit,
) {
    var base by rememberSaveable { mutableStateOf(initial.baseUrl) }
    var key by rememberSaveable { mutableStateOf(initial.apiKey) }
    var model by rememberSaveable { mutableStateOf(initial.modelName) }
    val valid = base.isNotBlank() && model.isNotBlank()

    val scope = rememberCoroutineScope()
    val client = remember { RemoteChatClient() }
    var probing by rememberSaveable { mutableStateOf(false) }
    var probeError by rememberSaveable { mutableStateOf<String?>(null) }
    var modelList by remember { mutableStateOf<List<String>>(emptyList()) }
    var showPicker by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("云端接口设置") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = base,
                    onValueChange = { base = it },
                    label = { Text("接口地址") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("API Key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("模型名") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        enabled = base.isNotBlank() && !probing,
                        onClick = {
                            probeError = null
                            if (base.isBlank()) {
                                probeError = "请先填写接口地址"
                                return@TextButton
                            }
                            probing = true
                            scope.launch(Dispatchers.IO) {
                                val cfg = RemoteConfig(
                                    baseUrl = base.trim(),
                                    apiKey = key.trim(),
                                    modelName = model.trim(),
                                )
                                runCatching { client.listModels(cfg) }
                                    .onSuccess { list ->
                                        modelList = list
                                        showPicker = true
                                    }
                                    .onFailure { probeError = it.message ?: "检测失败" }
                                probing = false
                            }
                        },
                    ) {
                        Text(if (probing) "检测中…" else "检测模型")
                    }
                }
                probeError?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { onSave(RemoteConfig(base.trim(), key.trim(), model.trim())) },
            ) {
                Text(if (valid) "保存" else "请填写完整")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )

    if (showPicker) {
        ModelPickerDialog(
            models = modelList,
            selected = model,
            onPick = { model = it; showPicker = false },
            onDismiss = { showPicker = false },
        )
    }
}

@Composable
private fun ModelPickerDialog(
    models: List<String>,
    selected: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择模型") },
        text = {
            LazyColumn(Modifier.fillMaxWidth()) {
                items(models) { id ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Checkbox(
                            checked = id == selected,
                            onCheckedChange = { onPick(id) },
                        )
                        Text(id, modifier = Modifier.padding(start = 4.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun MessageBubble(
    msg: ChatMessage,
    feedback: String?,
    onSaveReply: () -> Unit,
    refs: String?,
    notes: List<com.yunke.ainote.data.NoteEntity>,
    onOpenNote: (com.yunke.ainote.data.NoteEntity) -> Unit,
) {
    val isUser = msg.role == "user"
    val pending = msg.role != "user" && msg.content.isBlank()
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Column(horizontalAlignment = if (isUser) Alignment.End else Alignment.Start) {
            val reasoning = msg.reasoning
            if (!reasoning.isNullOrBlank()) {
                var expanded by remember { mutableStateOf(false) }
                Column(Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
                    TextButton(
                        onClick = { expanded = !expanded },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) {
                        Text(
                            if (expanded) "思维过程 ▾" else "思维过程 ▸",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (expanded) {
                        SelectionContainer {
                            Text(
                                reasoning,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp),
                            )
                        }
                    }
                }
            }
            Surface(
                shape = MaterialTheme.shapes.large,
                color = if (isUser) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
            ) {
                SelectionContainer {
                    Text(
                        if (pending) "正在思考…" else msg.content,
                        style = if (pending) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge,
                        color = if (pending) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
            // 助手有效回复：提供明确的“存为笔记”操作与反馈
            if (!isUser && !pending) {
                RefCards(refs = refs, notes = notes, onOpenNote = onOpenNote)
                TextButton(
                    onClick = onSaveReply,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text(
                        "存为笔记",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                feedback?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (it.startsWith("保存失败")) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RefCards(
    refs: String?,
    notes: List<com.yunke.ainote.data.NoteEntity>,
    onOpenNote: (com.yunke.ainote.data.NoteEntity) -> Unit,
) {
    if (refs.isNullOrBlank()) return
    val ids = refs.split(",").map { it.trim() }.filter { it.isNotBlank() }
    val matched = ids.mapNotNull { id -> notes.firstOrNull { it.id == id } }
    if (matched.isEmpty()) return
    Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("依据 ${matched.size} 条笔记", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        matched.forEach { note ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenNote(note) },
            ) {
                Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        Icons.Outlined.Description,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(localNoteTitle(note), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        Text(note.rawText.lineFirstOrBlank(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ParamsDialog(
    initial: ChatParams,
    onDismiss: () -> Unit,
    onSave: (ChatParams) -> Unit,
) {
    var temperature by rememberSaveable { mutableStateOf(initial.temperature) }
    var maxTokens by rememberSaveable { mutableStateOf(initial.maxTokens.toString()) }
    var ctxRounds by rememberSaveable { mutableStateOf(initial.ctxRounds) }
    var stream by rememberSaveable { mutableStateOf(initial.streamEnabled) }
    var presetId by rememberSaveable { mutableStateOf(initial.presetId) }
    var customPrompt by rememberSaveable { mutableStateOf(initial.customPrompt) }
    var presetMenu by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("对话参数") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("发散程度 ${String.format("%.2f", temperature)}")
                Slider(
                    value = temperature,
                    onValueChange = { temperature = it },
                    valueRange = 0f..2f,
                    steps = 39,
                )

                OutlinedTextField(
                    value = maxTokens,
                    onValueChange = { maxTokens = it.filter(Char::isDigit) },
                    label = { Text("最大输出 tokens") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text("携带上下文轮数 $ctxRounds")
                Slider(
                    value = ctxRounds.toFloat(),
                    onValueChange = { ctxRounds = it.toInt() },
                    valueRange = 0f..40f,
                    steps = 39,
                )

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("流式输出")
                    Switch(checked = stream, onCheckedChange = { stream = it })
                }

                Box {
                    TextButton(onClick = { presetMenu = true }) {
                        Text("人格：${Presets.byId(presetId).name}")
                    }
                    DropdownMenu(expanded = presetMenu, onDismissRequest = { presetMenu = false }) {
                        Presets.all.forEach { p ->
                            DropdownMenuItem(
                                text = { Text(p.name) },
                                onClick = { presetId = p.id; presetMenu = false },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = customPrompt,
                    onValueChange = { customPrompt = it },
                    label = { Text("自定义补充提示词（可留空）") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    initial.copy(
                        temperature = temperature,
                        maxTokens = (maxTokens.toIntOrNull() ?: 2048).coerceIn(64, 16384),
                        ctxRounds = ctxRounds.coerceIn(0, 40),
                        streamEnabled = stream,
                        presetId = presetId,
                        customPrompt = customPrompt,
                    ),
                )
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun UsageDialog(
    usage: UsageSnapshot,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("用量统计") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("累计：输入 ${usage.totalPrompt} · 输出 ${usage.totalCompletion} · 合计 ${usage.totalTokens}")
                if (usage.recent.isEmpty()) {
                    Text("暂无最近请求", style = MaterialTheme.typography.bodySmall)
                } else {
                    usage.recent.forEach { r ->
                        Text(
                            "${r.model} · 输入 ${r.promptTokens} / 输出 ${r.completionTokens}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onClear(); onDismiss() }) { Text("清空统计") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

private fun stateLabel(
    channel: ChannelType,
    modelState: ModelState,
    cfg: RemoteConfig,
): String = when (channel) {
    ChannelType.LOCAL -> when (modelState) {
        ModelState.IDLE -> "本地 · 未加载"
        ModelState.LOADING -> "本地 · 加载中"
        ModelState.LOADED -> "本地 · 已加载"
        ModelState.ERROR -> "本地 · 加载失败"
    }

    ChannelType.REMOTE -> if (cfg.isReady) "云端 · 已配置" else "云端 · 未配置"
}

private fun String.lineFirstOrBlank(): String =
    this.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()

private fun localNoteTitle(note: com.yunke.ainote.data.NoteEntity): String =
    noteTitle(note)
