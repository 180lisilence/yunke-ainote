package com.yunke.ainote.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yunke.ainote.data.NoteEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 跨篇近重复体检：把标题/正文相似度高的笔记分组并排展示，便于合并或去重。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuplicatesScreen(
    onLoad: ((List<List<NoteEntity>>) -> Unit) -> Unit,
    onOpen: (NoteEntity) -> Unit,
    onBack: () -> Unit,
) {
    var groups by remember { mutableStateOf<List<List<NoteEntity>>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        onLoad { result ->
            groups = result
            loading = false
        }
    }

    Scaffold(topBar = { TopAppBar(title = { Text("重复体检") }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Text(
                "按标题与正文相似度自动分组，点卡片打开原文对照",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            when {
                loading -> Text("正在比对…", Modifier.padding(16.dp))
                groups.isEmpty() -> Text("没有发现高度重复的笔记", Modifier.padding(16.dp))
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    groups.forEachIndexed { idx, group ->
                        item {
                            Text(
                                "第 ${idx + 1} 组 · ${group.size} 篇",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        items(group, key = { it.id }) { note ->
                            Card(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp)
                                    .clickable { onOpen(note) },
                            ) {
                                Column(Modifier.padding(16.dp)) {
                                    Text(
                                        noteTitle(note),
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                    )
                                    Text(
                                        note.rawText.lineFirstOrBlank(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        formatDupTime(note.updatedAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatDupTime(ts: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(ts))

private fun String.lineFirstOrBlank(): String =
    this.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
