package com.yunke.ainote.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Note
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yunke.ainote.data.NoteEntity
import com.yunke.ainote.data.ReviewCardEntity
import com.yunke.ainote.data.ReviewRating
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    due: List<ReviewCardEntity>,
    active: List<ReviewCardEntity>,
    notes: List<NoteEntity>,
    decrypt: (NoteEntity) -> NoteEntity?,
    onOpenNote: (NoteEntity) -> Unit,
    onReview: (String, ReviewRating) -> Unit,
    onDelete: (String) -> Unit,
    onGenerateAll: () -> Unit,
    onBack: () -> Unit,
) {
    var index by remember { mutableStateOf(0) }
    var flipped by remember { mutableStateOf(false) }
    val queue = due
    val current = queue.getOrNull(index.coerceIn(0, queue.lastIndex.coerceAtLeast(0)))

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("复习卡片") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, contentDescription = "返回") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(20.dp))
                        Text("今日到期 ${queue.size} 张 · 共 ${active.size} 张", style = MaterialTheme.typography.bodyMedium)
                    }
                    TextButton(onClick = onGenerateAll) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("从笔记生成")
                    }
                }
            }

            if (current == null) {
                item {
                    Box(
                        Modifier.fillMaxWidth().height(220.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(
                                Icons.Outlined.Note,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text("暂无到期卡片", style = MaterialTheme.typography.titleMedium)
                            Text("从笔记要点、待办和子项生成复习卡，本地安排复习节奏", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedButton(onClick = onGenerateAll) { Text("从现有笔记生成卡片") }
                        }
                    }
                }
            } else {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                if (flipped) "背面" else "正面",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                if (flipped) current.back else current.front,
                                style = MaterialTheme.typography.titleLarge,
                            )
                            if (flipped) {
                                val note = notes.firstOrNull { it.id == current.noteId }
                                note?.let {
                                    val plain = if (it.isEncrypted) decrypt(it) else it
                                    Row(
                                        Modifier.clickable { onOpenNote(it) },
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text("回链：${plain?.title ?: "原笔记"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                Text(
                                    "下次到期 ${formatDue(current.dueAt)} · 稳定度 ${formatStability(current.stability)} 天",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                item {
                    if (!flipped) {
                        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { flipped = true }) {
                            Text("查看答案")
                        }
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            RatingButton("忘记", Modifier.weight(1f)) { onReview(current.id, ReviewRating.AGAIN); flipped = false }
                            RatingButton("模糊", Modifier.weight(1f)) { onReview(current.id, ReviewRating.HARD); flipped = false }
                            RatingButton("认识", Modifier.weight(1f)) { onReview(current.id, ReviewRating.GOOD); flipped = false }
                        }
                    }
                }
            }

            if (active.isNotEmpty()) {
                item {
                    Text("全部卡片", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                }
                items(active, key = { it.id }) { card ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(card.front, style = MaterialTheme.typography.bodyLarge)
                                val note = notes.firstOrNull { it.id == card.noteId }
                                Text(
                                    note?.let { (if (it.isEncrypted) decrypt(it) else it)?.title ?: "原笔记" } ?: "已删除笔记",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { onDelete(card.id) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "删除卡片", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RatingButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun formatDue(ts: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(ts))

private fun formatStability(days: Float): String =
    if (days <= 0f) "--" else String.format(Locale.getDefault(), "%.1f", days)
