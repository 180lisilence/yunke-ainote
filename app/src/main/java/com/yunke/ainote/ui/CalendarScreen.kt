package com.yunke.ainote.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yunke.ainote.data.NoteEntity
import com.yunke.ainote.data.NoteType
import com.yunke.ainote.data.toItems
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 日历视图：按提醒时间与创建/更新时间聚合展示近期笔记。
 * 左侧月份导航，右侧列出有提醒或近期更新的条目；无提醒时回退最近更新。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    notes: List<NoteEntity>,
    onOpen: (NoteEntity) -> Unit,
    onBack: () -> Unit,
) {
    val today = Calendar.getInstance()
    var monthOffset by remember { mutableStateOf(0) }

    val monthCal = today.clone() as Calendar
    monthCal.add(Calendar.MONTH, monthOffset)
    val monthYear = SimpleDateFormat("yyyy年 M月", Locale.getDefault()).format(monthCal.time)

    // 有提醒的条目优先；其余按更新时间归入近期。
    val scheduled = notes.filter { it.reminderAt != null && it.deletedAt == null }
        .sortedBy { it.reminderAt!! }
    val recent = notes.filter { it.reminderAt == null && it.deletedAt == null }
        .sortedByDescending { it.updatedAt }
        .take(20)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("日历") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Outlined.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButtonSmall("‹", onClick = { monthOffset-- })
                Text(monthYear, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButtonSmall("›", onClick = { monthOffset++ })
            }

            if (scheduled.isEmpty() && recent.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("暂无安排", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (scheduled.isNotEmpty()) {
                        item {
                            Text("到点提醒", style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary)
                        }
                        items(scheduled, key = { it.id }) { note ->
                            CalendarCard(note, icon = Icons.Outlined.Notifications, onClick = { onOpen(note) })
                        }
                    }
                    if (recent.isNotEmpty()) {
                        item {
                            Text("最近更新", style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        items(recent, key = { it.id }) { note ->
                            CalendarCard(note, icon = Icons.Outlined.CalendarMonth, onClick = { onOpen(note) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarCard(note: NoteEntity, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(noteTitle(note), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text(
                    noteSubtitleShort(note),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                formatDay(note.reminderAt ?: note.updatedAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TextButtonSmall(label: String, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onClick) { Text(label) }
}

private fun noteSubtitleShort(note: NoteEntity): String {
    val items = note.itemsJson.toItems()
    return if (items.isEmpty()) note.rawText else items.joinToString("、") { it.text }
}

private fun formatDay(ts: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(ts))
