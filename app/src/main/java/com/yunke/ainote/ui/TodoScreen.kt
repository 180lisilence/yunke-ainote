package com.yunke.ainote.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yunke.ainote.data.NoteEntity
import com.yunke.ainote.data.NoteType
import com.yunke.ainote.data.toItems

private val todoTypes = setOf(
    NoteType.LIST, NoteType.SHOPPING, NoteType.BOARD,
    NoteType.WORKFLOW, NoteType.HABIT,
)

/** 待办条目进度；非待办形态返回 null。 */
internal fun todoProgress(note: NoteEntity): Pair<Int, Int>? {
    if (NoteType.fromKey(note.type) !in todoTypes) return null
    val items = note.itemsJson.toItems()
    if (items.isEmpty()) return null
    return items.count { it.done } to items.size
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodoScreen(
    notes: List<NoteEntity>,
    onOpen: (NoteEntity) -> Unit,
    onNew: () -> Unit,
    onToggleAll: (NoteEntity, Boolean) -> Unit,
) {
    val todos = notes.mapNotNull { note ->
        todoProgress(note)?.let { note to it }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("待办") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onNew) {
                Icon(Icons.Outlined.Add, contentDescription = "新建待办")
            }
        },
    ) { padding ->
        if (todos.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(
                        Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text("无待办", style = MaterialTheme.typography.bodyLarge)
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(todos, key = { it.first.id }) { (note, progress) ->
                    val (done, total) = progress
                    Card(Modifier.fillMaxWidth().clickable { onOpen(note) }) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Checkbox(
                                checked = total > 0 && done == total,
                                onCheckedChange = { onToggleAll(note, it) },
                            )
                            Column(Modifier.weight(1f)) {
                                Text(noteTitle(note), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "$done/$total 已完成",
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
