package com.yunke.ainote.ui

import androidx.compose.foundation.background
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.yunke.ainote.data.NoteEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 时间线情绪回溯：按创建时间纵向排列，按情绪关键词给节点配色。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineScreen(
    onLoad: ((List<NoteEntity>) -> Unit) -> Unit,
    onOpen: (NoteEntity) -> Unit,
    onBack: () -> Unit,
) {
    var notes by remember { mutableStateOf<List<NoteEntity>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        onLoad { result ->
            notes = result
            loading = false
        }
    }

    Scaffold(topBar = { TopAppBar(title = { Text("时间线") }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            MoodLegendRow()
            when {
                loading -> Text("正在整理时间线…", Modifier.padding(16.dp))
                notes.isEmpty() -> Text("还没有笔记", Modifier.padding(16.dp))
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(notes, key = { it.id }) { note ->
                        TimelineRow(note, onClick = { onOpen(note) })
                    }
                }
            }
        }
    }
}

@Composable
private fun MoodLegendRow() {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(
            MoodTone.POSITIVE to "积极",
            MoodTone.NEUTRAL to "平静",
            MoodTone.NEGATIVE to "低落",
            MoodTone.ANXIOUS to "焦虑",
        ).forEach { (tone, label) ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(tone.color))
                Text(label, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun TimelineRow(note: NoteEntity, onClick: () -> Unit) {
    val tone = MoodTone.from(note.mood)
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(12.dp)
                .background(tone.color, shape = androidx.compose.foundation.shape.CircleShape)
                .padding(top = 6.dp),
        )
        Card(
            Modifier
                .weight(1f)
                .clickable { onClick() },
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        noteTitle(note),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    note.mood?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = tone.color)
                    }
                }
                Text(
                    note.rawText.lineFirstOrBlank(),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    formatTimelineTime(note.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private enum class MoodTone(val color: Color) {
    POSITIVE(Color(0xFF4CAF50)),
    NEUTRAL(Color(0xFF9E9E9E)),
    NEGATIVE(Color(0xFF7E57C2)),
    ANXIOUS(Color(0xFFE57373)),
    UNKNOWN(Color(0xFFBDBDBD));

    companion object {
        fun from(mood: String?): MoodTone {
            if (mood.isNullOrBlank()) return UNKNOWN
            val m = mood.lowercase()
            return when {
                listOf("开心", "高兴", "愉快", "兴奋", "满足", "积极", "棒", "好", "喜").any { it in m } -> POSITIVE
                listOf("焦虑", "紧张", "慌", "烦躁", "不安", "压力").any { it in m } -> ANXIOUS
                listOf("低落", "难过", "沮丧", "悲伤", "伤心", "疲惫", "累", "压").any { it in m } -> NEGATIVE
                listOf("平静", "一般", "平淡", "中性", "正常").any { it in m } -> NEUTRAL
                else -> UNKNOWN
            }
        }
    }
}

private fun formatTimelineTime(ts: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(ts))

private fun String.lineFirstOrBlank(): String =
    this.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
