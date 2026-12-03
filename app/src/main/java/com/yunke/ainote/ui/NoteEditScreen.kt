package com.yunke.ainote.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yunke.ainote.data.FolderEntity
import com.yunke.ainote.data.ItemPayload
import com.yunke.ainote.data.NoteEntity
import com.yunke.ainote.data.NoteType
import com.yunke.ainote.data.RevisionEntity
import com.yunke.ainote.data.toItems
import com.yunke.ainote.data.toItemsJson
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
    onSave: (type: String, title: String, body: String, itemsJson: String?, folderId: String?, reminderAt: Long?, locked: Boolean, existing: NoteEntity?) -> Unit,
    onDelete: (String) -> Unit,
) {
    val source = decrypted ?: existing
    var title by remember { mutableStateOf(source?.title ?: "") }
    var body by remember { mutableStateOf(source?.rawText ?: "") }
    var type by remember { mutableStateOf(NoteType.fromKey(source?.type)) }
    var folderId by remember { mutableStateOf(source?.folderId) }
    var folderMenuOpen by remember { mutableStateOf(false) }
    var reminderAt by remember { mutableStateOf(source?.reminderAt) }
    var locked by remember { mutableStateOf(source?.locked ?: false) }
    var showTimePicker by remember { mutableStateOf(false) }
    val items = remember { mutableStateListOf<ItemPayload>().apply { addAll(source?.itemsJson.toItems()) } }
    var typeMenuOpen by remember { mutableStateOf(false) }

    val usesItems = type in itemTypes

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (source == null) "新建${type.label}" else "编辑${type.label}") },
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
                        val cleanItems = if (usesItems) items.filter { it.text.isNotBlank() } else items
                        val itemsJson = if (usesItems) cleanItems.toItemsJson() else null
                        val safeTitle = title.trim().ifBlank {
                            body.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(20)
                                ?: cleanItems.firstOrNull()?.text?.trim()?.take(20)
                                ?: "无标题"
                        }
                        onSave(type.key, safeTitle, body.trim(), itemsJson, folderId, reminderAt, locked, existing)                    }) { Text("保存") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 形态选择
            ExposedDropdownMenuBox(expanded = typeMenuOpen, onExpandedChange = { typeMenuOpen = it }) {
                OutlinedTextField(
                    value = type.label,
                    onValueChange = {},
                    readOnly = true,
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeMenuOpen) },
                    label = { Text("内容形态") },
                )
                DropdownMenu(expanded = typeMenuOpen, onDismissRequest = { typeMenuOpen = false }) {
                    commonTypes.forEach { t ->
                        DropdownMenuItem(
                            text = { Text(t.label) },
                            onClick = { type = t; typeMenuOpen = false },
                        )
                    }
                    androidx.compose.material3.HorizontalDivider()
                    Text(
                        "更多",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    restTypes.forEach { t ->
                        DropdownMenuItem(
                            text = { Text(t.label) },
                            onClick = { type = t; typeMenuOpen = false },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("标题") },
                singleLine = true,
            )

            // 归属文件夹
            ExposedDropdownMenuBox(expanded = folderMenuOpen, onExpandedChange = { folderMenuOpen = it }) {
                val folderName = folders.firstOrNull { it.id == folderId }?.name ?: "未分类"
                OutlinedTextField(
                    value = folderName,
                    onValueChange = {},
                    readOnly = true,
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = folderMenuOpen) },
                    label = { Text("所属文件夹") },
                )
                DropdownMenu(expanded = folderMenuOpen, onDismissRequest = { folderMenuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("未分类") },
                        onClick = { folderId = null; folderMenuOpen = false },
                    )
                    folders.forEach { f ->
                        DropdownMenuItem(
                            text = { Text(f.name) },
                            onClick = { folderId = f.id; folderMenuOpen = false },
                        )
                    }
                }
            }

            if (usesItems) {
                items.forEachIndexed { index, item ->
                    ItemRow(
                        item = item,
                        type = type,
                        onText = { items[index] = item.copy(text = it) },
                        onExtra = { items[index] = item.copy(extra = it) },
                        onToggle = { items[index] = item.copy(done = !item.done) },
                        onDelete = { items.removeAt(index) },
                        onCounter = { delta ->
                            val cur = item.extra?.toIntOrNull() ?: 0
                            items[index] = item.copy(extra = (cur + delta).coerceAtLeast(0).toString())
                        },
                    )
                }
                TextButton(onClick = {
                    val initExtra = when (type) {
                        NoteType.COUNTER -> "0"
                        NoteType.SNIPPETS -> ""
                        else -> null
                    }
                    items.add(ItemPayload(text = "", extra = initExtra))
                }) {
                    Icon(Icons.Outlined.Add, contentDescription = "添加")
                    Text("添加一条")
                }
            } else {
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text(when (type) {
                            NoteType.SNIPPETS -> "粘贴或输入代码…"
                            else -> "今天发生了什么？"
                        })
                    },
                    minLines = 8,
                )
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
private fun ItemRow(
    item: ItemPayload,
    type: NoteType,
    onText: (String) -> Unit,
    onExtra: (String) -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onCounter: (Int) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (type == NoteType.LIST || type == NoteType.SHOPPING ||
            type == NoteType.BOARD || type == NoteType.WORKFLOW || type == NoteType.HABIT
        ) {
            Checkbox(checked = item.done, onCheckedChange = { onToggle() })
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(
                value = item.text,
                onValueChange = onText,
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(when (type) {
                        NoteType.LINKLIST -> "标题"
                        NoteType.COUNTER -> "计数标签"
                        NoteType.PASSWORD -> "标题 / 站名"
                        NoteType.NAMES -> "姓名"
                        NoteType.TIMELINE -> "备注"
                        NoteType.BOARD -> "卡片内容"
                        NoteType.WORKFLOW -> "步骤"
                        NoteType.HABIT -> "习惯名称"
                        NoteType.MAP -> "地点名称"
                        NoteType.NOTEBOOK -> "分节标题"
                        NoteType.CALC -> "算式，如 12*8+3"
                        else -> "条目"
                    })
                },
                singleLine = type != NoteType.BOARD && type != NoteType.WORKFLOW,
            )
            when (type) {
                NoteType.LINKLIST -> OutlinedTextField(
                    value = item.extra ?: "",
                    onValueChange = onExtra,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("https://…") },
                    singleLine = true,
                )
                NoteType.MAP -> OutlinedTextField(
                    value = item.extra ?: "",
                    onValueChange = onExtra,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("地址 / 经纬度 / 链接") },
                    singleLine = true,
                )
                NoteType.SHOPPING -> OutlinedTextField(
                    value = item.extra ?: "",
                    onValueChange = onExtra,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("价格 / 品牌") },
                    singleLine = true,
                )
                NoteType.PASSWORD -> OutlinedTextField(
                    value = item.extra ?: "",
                    onValueChange = onExtra,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("账号 · 密码 · 网址") },
                    singleLine = true,
                )
                NoteType.NAMES -> OutlinedTextField(
                    value = item.extra ?: "",
                    onValueChange = onExtra,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("电话 / 邮箱") },
                    singleLine = true,
                )
                NoteType.TIMELINE -> OutlinedTextField(
                    value = item.extra ?: "",
                    onValueChange = onExtra,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("日期  HH:mm") },
                    singleLine = true,
                )
                NoteType.BOARD -> OutlinedTextField(
                    value = item.extra ?: "",
                    onValueChange = onExtra,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("所属列 / 备注") },
                    singleLine = true,
                )
                NoteType.WORKFLOW -> OutlinedTextField(
                    value = item.extra ?: "",
                    onValueChange = onExtra,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("下一步 / 负责人") },
                    singleLine = true,
                )
                NoteType.HABIT -> OutlinedTextField(
                    value = item.extra ?: "",
                    onValueChange = onExtra,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("频次，如 每天 / 每周 3 次") },
                    singleLine = true,
                )
                NoteType.NOTEBOOK -> OutlinedTextField(
                    value = item.extra ?: "",
                    onValueChange = onExtra,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("分节内容摘要") },
                    singleLine = true,
                )
                NoteType.CALC -> Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = item.extra ?: "",
                        onValueChange = onExtra,
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("结果（点 = 求值）") },
                        singleLine = true,
                    )
                    TextButton(onClick = {
                        val v = evalArithmetic(item.text)
                        onExtra(if (v == null) "无法计算" else formatNumber(v))
                    }) { Text("=") }
                }
                NoteType.SNIPPETS -> OutlinedTextField(
                    value = item.extra ?: "",
                    onValueChange = onExtra,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("语言，如 Kotlin / Python") },
                    singleLine = true,
                )
                NoteType.COUNTER -> Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onCounter(-1) }) { Text("-") }
                    Text(item.extra ?: "0", modifier = Modifier.padding(horizontal = 8.dp))
                    TextButton(onClick = { onCounter(1) }) { Text("+") }
                }
                else -> Unit
            }
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Outlined.Delete, contentDescription = "删除")
        }
    }
}

private val commonTypes = listOf(
    NoteType.NOTE,
    NoteType.LIST,
    NoteType.SHOPPING,
    NoteType.HABIT,
    NoteType.LINKLIST,
)

private val restTypes = NoteType.entries.filter { it !in commonTypes }

private val itemTypes = listOf(
    NoteType.LIST,
    NoteType.SHOPPING,
    NoteType.BOARD,
    NoteType.CALC,
    NoteType.COUNTER,
    NoteType.HABIT,
    NoteType.LINKLIST,
    NoteType.MAP,
    NoteType.NAMES,
    NoteType.NOTEBOOK,
    NoteType.PASSWORD,
    NoteType.SNIPPETS,
    NoteType.TIMELINE,
    NoteType.WORKFLOW,
)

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
            TextButton(onClick = {
                val dateMillis = dateState.selectedDateMillis ?: System.currentTimeMillis()
                val c = java.util.Calendar.getInstance().apply { timeInMillis = dateMillis }
                c.set(java.util.Calendar.HOUR_OF_DAY, timeState.hour)
                c.set(java.util.Calendar.MINUTE, timeState.minute)
                c.set(java.util.Calendar.SECOND, 0)
                onConfirm(c.timeInMillis)
            }) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/** 仅支持 + - * / 括号与小数的安全算式求值；非法返回 null。 */
internal fun evalArithmetic(expr: String): Double? {
    val s = expr.trim().replace(" ", "")
    if (s.isEmpty()) return null
    val allowed = s.all { it.isDigit() || it in "+-*/()." }
    if (!allowed) return null
    val parser = CalcParser(s)
    return runCatching {
        val result = parser.parseExpr()
        if (parser.pos != s.length) throw IllegalArgumentException("trailing")
        result
    }.getOrNull()
}

private class CalcParser(private val s: String) {
    var pos = 0
    fun parseExpr(): Double {
        var left = parseTerm()
        while (pos < s.length && s[pos] in "+-") {
            val op = s[pos++]; val right = parseTerm()
            left = if (op == '+') left + right else left - right
        }
        return left
    }
    fun parseTerm(): Double {
        var left = parseFactor()
        while (pos < s.length && s[pos] in "*/") {
            val op = s[pos++]; val right = parseFactor()
            left = if (op == '*') left * right else left / right
        }
        return left
    }
    fun parseFactor(): Double {
        if (s[pos] == '(') {
            pos++; val v = parseExpr()
            if (pos < s.length && s[pos] == ')') pos++
            return v
        }
        val start = pos
        while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
        if (start == pos) throw IllegalArgumentException("bad")
        return s.substring(start, pos).toDouble()
    }
}

internal fun formatNumber(v: Double): String {
    if (v == v.toLong().toDouble()) return v.toLong().toString()
    return String.format(Locale.ROOT, "%.4f", v).trimEnd('0').trimEnd('.')
}
