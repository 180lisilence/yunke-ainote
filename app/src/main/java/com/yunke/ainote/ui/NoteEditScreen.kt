package com.yunke.ainote.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yunke.ainote.data.BlockPayload
import com.yunke.ainote.data.BlockType
import com.yunke.ainote.data.CalcEvaluator
import com.yunke.ainote.data.FolderEntity
import com.yunke.ainote.data.ItemPayload
import com.yunke.ainote.data.NoteEntity
import com.yunke.ainote.data.RevisionEntity
import com.yunke.ainote.data.deriveItemsJson
import com.yunke.ainote.data.deriveRawText
import com.yunke.ainote.data.deriveType
import com.yunke.ainote.data.toBlocks
import com.yunke.ainote.data.toBlocksJson
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditScreen(
    existing: NoteEntity?,
    revisions: List<RevisionEntity>,
    folders: List<FolderEntity>,
    /** 已解密后的明文实体（existing 为密文时传入明文版本）；无解密则为 null。 */
    decrypted: NoteEntity? = null,
    onBack: () -> Unit,
    onSave: (type: String, title: String, body: String, itemsJson: String?, blocksJson: String?, folderId: String?, reminderAt: Long?, locked: Boolean, existing: NoteEntity?) -> Unit,
    onDelete: (String) -> Unit,
    /** 选中文字 AI 改写：传入动作与原文，返回改写结果；null 表示模型未就绪或失败。 */
    onAiEdit: (action: String, selection: String, onResult: (String?) -> Unit) -> Unit = { _, _, _ -> },
) {
    val source = decrypted ?: existing
    val isNew = source == null
    var title by remember { mutableStateOf(source?.title ?: "") }
    var folderId by remember { mutableStateOf(source?.folderId) }
    var folderMenuOpen by remember { mutableStateOf(false) }
    var reminderAt by remember { mutableStateOf(source?.reminderAt) }
    var locked by remember { mutableStateOf(source?.locked ?: false) }
    var showTimePicker by remember { mutableStateOf(false) }
    /** 新建时折叠高级选项（文件夹/提醒/加锁/添加块），默认只留标题与大正文框。 */
    var advancedOpen by remember { mutableStateOf(!isNew) }

    val blocks = remember {
        mutableStateListOf<BlockPayload>().apply {
            addAll(source?.toBlocks().orEmpty())
            if (isEmpty()) add(BlockPayload(type = BlockType.TEXT, text = ""))
        }
    }

    fun updateBlock(index: Int, copy: BlockPayload.() -> BlockPayload) {
        blocks[index] = blocks[index].copy().let(copy)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (source == null) "新建笔记" else "编辑笔记") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Outlined.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (source != null) {
                        IconButton(onClick = { onDelete(source.id) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "删除")
                        }
                    }
                    TextButton(onClick = {
                        val body = blocks.deriveRawText()
                        val itemsJson = blocks.deriveItemsJson()
                        val blocksJson = blocks.toBlocksJson()
                        val safeTitle = title.trim().ifBlank {
                            body.lineFirstOrNull()
                                ?: blocks.flatMap { it.items }.firstOrNull()?.text?.trim()?.take(20)
                                ?: "无标题"
                        }
                        onSave(blocks.deriveType(), safeTitle, body.trim(), itemsJson, blocksJson, folderId, reminderAt, locked, existing)
                    }) { Text("保存") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("标题") },
                singleLine = true,
            )

            // 块堆叠区：正文块占满剩余主体高度，框内滚动。
            blocks.forEachIndexed { index, block ->
                when (block.type) {
                    BlockType.TEXT -> TextBlockCard(
                        block = block,
                        canMoveUp = index > 0,
                        canMoveDown = index < blocks.lastIndex,
                        onText = { updateBlock(index) { copy(text = it) } },
                        onMoveUp = { if (index > 0) blocks.add(index - 1, blocks.removeAt(index)) },
                        onMoveDown = { if (index < blocks.lastIndex) blocks.add(index + 1, blocks.removeAt(index)) },
                        onDelete = { blocks.removeAt(index) },
                        onAiEdit = onAiEdit,
                        fillHeight = true,
                    )
                    BlockType.LIST -> ListBlockCard(
                        block = block,
                        canMoveUp = index > 0,
                        canMoveDown = index < blocks.lastIndex,
                        onItems = { updateBlock(index) { copy(items = it) } },
                        onMoveUp = { if (index > 0) blocks.add(index - 1, blocks.removeAt(index)) },
                        onMoveDown = { if (index < blocks.lastIndex) blocks.add(index + 1, blocks.removeAt(index)) },
                        onDelete = { blocks.removeAt(index) },
                    )
                    BlockType.CALC -> CalcBlockCard(
                        block = block,
                        canMoveUp = index > 0,
                        canMoveDown = index < blocks.lastIndex,
                        onItems = { updateBlock(index) { copy(items = it) } },
                        onMoveUp = { if (index > 0) blocks.add(index - 1, blocks.removeAt(index)) },
                        onMoveDown = { if (index < blocks.lastIndex) blocks.add(index + 1, blocks.removeAt(index)) },
                        onDelete = { blocks.removeAt(index) },
                    )
                }
            }

            // 高级选项折叠开关：新建时默认收起，展开后才显示文件夹/提醒/加锁/添加块。
            TextButton(onClick = { advancedOpen = !advancedOpen }) {
                Icon(
                    if (advancedOpen) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(if (advancedOpen) "收起选项" else "更多选项（文件夹 / 提醒 / 加锁 / 清单 / 计算）")
            }

            if (advancedOpen) {
                // 归属文件夹
                ExposedDropdownMenuBox(expanded = folderMenuOpen, onExpandedChange = { folderMenuOpen = it }) {
                    val folderName = folders.firstOrNull { it.id == folderId }?.name ?: "未分类"
                    OutlinedTextField(
                        value = folderName,
                        onValueChange = {},
                        readOnly = true,
                        modifier = Modifier.fillMaxWidth().menuAnchor(),
                        label = { Text("所属文件夹") },
                    )
                    androidx.compose.material3.DropdownMenu(expanded = folderMenuOpen, onDismissRequest = { folderMenuOpen = false }) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("未分类") },
                            onClick = { folderId = null; folderMenuOpen = false },
                        )
                        folders.forEach { f ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(f.name) },
                                onClick = { folderId = f.id; folderMenuOpen = false },
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextButton(onClick = { blocks.add(BlockPayload(type = BlockType.TEXT, text = "")) }) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("正文段")
                    }
                    TextButton(onClick = {
                        blocks.add(BlockPayload(type = BlockType.LIST, items = listOf(ItemPayload(text = ""))))
                    }) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("清单")
                    }
                    TextButton(onClick = {
                        blocks.add(BlockPayload(type = BlockType.CALC, items = listOf(ItemPayload(text = ""))))
                    }) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("计算")
                    }
                }

                // 提醒时间
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("提醒", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        reminderAt?.let { formatTime(it) } ?: "未设置",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { showTimePicker = true }) {
                        Text(if (reminderAt == null) "设置时间" else "修改")
                    }
                    if (reminderAt != null) {
                        TextButton(onClick = { reminderAt = null }) { Text("取消提醒") }
                    }
                }

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Checkbox(checked = locked, onCheckedChange = { locked = it })
                    Text("加锁此笔记", style = MaterialTheme.typography.bodyLarge)
                }
            }

            if (showTimePicker) {
                ReminderDateTimePicker(
                    initial = reminderAt,
                    onConfirm = { reminderAt = it; showTimePicker = false },
                    onDismiss = { showTimePicker = false },
                )
            }

            if (revisions.isNotEmpty()) {
                Text("修订历史（${revisions.size}）", style = MaterialTheme.typography.titleSmall)
                revisions.forEach { rev ->
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(formatTime(rev.createdAt), style = MaterialTheme.typography.labelSmall)
                        Text(rev.content, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun BlockHeader(
    label: String,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onMoveUp, enabled = canMoveUp, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Outlined.ArrowUpward, contentDescription = "上移", modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onMoveDown, enabled = canMoveDown, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Outlined.ArrowDownward, contentDescription = "下移", modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Outlined.Delete, contentDescription = "删除块", modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun TextBlockCard(
    block: BlockPayload,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onText: (String) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
    onAiEdit: (action: String, selection: String, onResult: (String?) -> Unit) -> Unit,
    fillHeight: Boolean = false,
) {
    var selection by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var aiMessage by remember { mutableStateOf<String?>(null) }
    var textFieldState by remember {
        mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(block.text))
    }
    // 外部覆盖正文（如解密回填）时同步到本地输入框。
    LaunchedEffect(block.text) {
        if (textFieldState.text != block.text) {
            textFieldState = androidx.compose.ui.text.input.TextFieldValue(block.text)
        }
    }

    Column(
        Modifier.then(if (fillHeight) Modifier.fillMaxHeight() else Modifier),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BlockHeader("正文段", canMoveUp, canMoveDown, onMoveUp, onMoveDown, onDelete)
        OutlinedTextField(
            value = textFieldState,
            onValueChange = {
                textFieldState = it
                onText(it.text)
                selection = it.selection.let { sel ->
                    if (!sel.collapsed && it.text.isNotBlank()) it.text.substring(sel.start, sel.end) else ""
                }
            },
            modifier = Modifier.fillMaxWidth().weight(1f),
            placeholder = { Text("今天发生了什么？") },
            minLines = 6,
            maxLines = Int.MAX_VALUE,
        )

        // 选中文字 AI 工具条：有选中内容时显示；未选则提示先选中。
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            com.yunke.ainote.ai.TextEditor.Action.entries.forEach { action ->
                TextButton(
                    enabled = !busy && selection.isNotBlank(),
                    onClick = {
                        busy = true
                        aiMessage = null
                        onAiEdit(action.name, selection) { result ->
                            busy = false
                            if (result != null) {
                                val current = textFieldState.text
                                val start = textFieldState.selection.start
                                val end = textFieldState.selection.end
                                val replaced = current.replaceRange(start, end, result)
                                val newState = androidx.compose.ui.text.input.TextFieldValue(
                                    text = replaced,
                                    selection = androidx.compose.ui.text.TextRange(start + result.length),
                                )
                                textFieldState = newState
                                onText(replaced)
                                selection = ""
                            } else {
                                aiMessage = "模型未就绪或改写失败"
                            }
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text(if (busy) "…" else action.label, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        aiMessage?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun ListBlockCard(
    block: BlockPayload,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onItems: (List<ItemPayload>) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
) {
    val items = block.items
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BlockHeader("清单", canMoveUp, canMoveDown, onMoveUp, onMoveDown, onDelete)
        items.forEachIndexed { index, item ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Checkbox(checked = item.done, onCheckedChange = {
                    onItems(items.toMutableList().also { it[index] = item.copy(done = !item.done) })
                })
                OutlinedTextField(
                    value = item.text,
                    onValueChange = { v ->
                        onItems(items.toMutableList().also { it[index] = item.copy(text = v) })
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    placeholder = { Text("条目") },
                )
                IconButton(onClick = { onItems(items.toMutableList().also { it.removeAt(index) }) }) {
                    Icon(Icons.Outlined.Delete, contentDescription = "删除条目")
                }
            }
        }
        TextButton(onClick = { onItems(items + ItemPayload(text = "")) }) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("添加一条")
        }
    }
}

@Composable
private fun CalcBlockCard(
    block: BlockPayload,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onItems: (List<ItemPayload>) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
) {
    val items = block.items
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BlockHeader("计算", canMoveUp, canMoveDown, onMoveUp, onMoveDown, onDelete)
        items.forEachIndexed { index, item ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = item.text,
                    onValueChange = { v ->
                        val result = CalcEvaluator.evaluate(v)
                        onItems(items.toMutableList().also {
                            it[index] = item.copy(text = v, extra = result)
                        })
                    },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("算式，如 12 * (3 + 5)") },
                    singleLine = true,
                )
                Text(
                    item.extra?.let { "= $it" } ?: "—",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (item.extra != null) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                IconButton(onClick = { onItems(items.toMutableList().also { it.removeAt(index) }) }) {
                    Icon(Icons.Outlined.Delete, contentDescription = "删除算式")
                }
            }
        }
        TextButton(onClick = { onItems(items + ItemPayload(text = "")) }) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("添加算式")
        }
    }
}

private fun String.lineFirstOrNull(): String? =
    this.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(20)?.ifBlank { null }

private fun formatTime(ts: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(ts))

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ReminderDateTimePicker(
    initial: Long?,
    onConfirm: (Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    val dateState = androidx.compose.material3.rememberDatePickerState(
        initialSelectedDateMillis = initial ?: System.currentTimeMillis(),
    )
    val timeState = androidx.compose.material3.rememberTimePickerState(
        initialHour = java.util.Calendar.getInstance().apply {
            if (initial != null) timeInMillis = initial
        }.get(java.util.Calendar.HOUR_OF_DAY),
        initialMinute = java.util.Calendar.getInstance().apply {
            if (initial != null) timeInMillis = initial
        }.get(java.util.Calendar.MINUTE),
    )
    var showTime by remember { mutableStateOf(false) }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (showTime) "选择时间" else "选择日期") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!showTime) {
                    DatePicker(state = dateState)
                } else {
                    TimePicker(state = timeState)
                }
            }
        },
        confirmButton = {
            if (!showTime) {
                TextButton(onClick = { showTime = true }) { Text("下一步") }
            } else {
                TextButton(onClick = {
                    val dateMillis = dateState.selectedDateMillis ?: System.currentTimeMillis()
                    val c = java.util.Calendar.getInstance().apply { timeInMillis = dateMillis }
                    c.set(java.util.Calendar.HOUR_OF_DAY, timeState.hour)
                    c.set(java.util.Calendar.MINUTE, timeState.minute)
                    c.set(java.util.Calendar.SECOND, 0)
                    onConfirm(c.timeInMillis)
                }) { Text("确定") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
