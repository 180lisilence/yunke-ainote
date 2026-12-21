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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yunke.ainote.data.NoteEntity
import com.yunke.ainote.data.NoteRelationEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 演化图谱：列出条目间的取代/补充/印证/冲突关系，可确认裁决或删除。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RelationsScreen(
    notes: List<NoteEntity>,
    onLoad: ((List<NoteRelationEntity>) -> Unit) -> Unit,
    onConfirm: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    onOpen: (NoteEntity) -> Unit,
    onBack: () -> Unit,
) {
    var relations by remember { mutableStateOf<List<NoteRelationEntity>>(emptyList()) }

    LaunchedEffect(Unit) {
        onLoad { relations = it }
    }

    val byId = notes.associateBy { it.id }

    Scaffold(topBar = { TopAppBar(title = { Text("演化图谱") }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Text(
                "记录条目之间的取代、补充、印证与冲突；冲突需你确认裁决",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (relations.isEmpty()) {
                Text("暂无演化关系", Modifier.padding(16.dp))
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(relations, key = { it.id }) { rel ->
                        RelationRow(
                            rel = rel,
                            source = byId[rel.sourceId],
                            target = byId[rel.targetId],
                            onOpen = onOpen,
                            onConfirm = { onConfirm(rel.id, it) },
                            onDelete = { onDelete(rel.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RelationRow(
    rel: NoteRelationEntity,
    source: NoteEntity?,
    target: NoteEntity?,
    onOpen: (NoteEntity) -> Unit,
    onConfirm: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    NoteRelationEntity.label(rel.type),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (rel.resolved) {
                    Text("已确认", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    "置信度 ${"%.0f".format(rel.confidence * 100)}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            RelationEndpoint(source, onOpen)
            Text("↓", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            RelationEndpoint(target, onOpen)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = { onConfirm(true) }) {
                    Icon(Icons.Outlined.Check, contentDescription = "确认")
                }
                IconButton(onClick = { onConfirm(false) }) {
                    Icon(Icons.Outlined.Cancel, contentDescription = "标记未决")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "删除关系")
                }
                Text(
                    formatRelTime(rel.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun RelationEndpoint(note: NoteEntity?, onOpen: (NoteEntity) -> Unit) {
    if (note == null) {
        Text("（已删除条目）", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        Text(
            noteTitle(note),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpen(note) },
        )
    }
}

private fun formatRelTime(ts: Long): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(ts))
