package com.yunke.ainote.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.yunke.ainote.data.NoteEntity
import com.yunke.ainote.ui.mindmap.LayoutNode
import com.yunke.ainote.ui.mindmap.MindLayout
import com.yunke.ainote.ui.mindmap.MindLayoutEngine
import com.yunke.ainote.ui.mindmap.MindMapBuilder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 思维导图页：先在列表里选一篇笔记，规则骨架直出水平树；
 * 双指缩放、拖动平移，点击节点回链原笔记。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MindMapScreen(
    notes: List<NoteEntity>,
    decrypt: (NoteEntity) -> NoteEntity?,
    onOpenNote: (NoteEntity) -> Unit,
) {
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = notes.firstOrNull { it.id == selectedId }

    // 画布态拦截系统返回：先退回选笔记列表，不直接退出 App
    BackHandler(enabled = selected != null) { selectedId = null }

    if (selected == null) {
        NotePicker(notes = notes, decrypt = decrypt, onPick = { selectedId = it.id })
        return
    }

    val decrypted = decrypt(selected) ?: selected
    MindMapCanvas(note = decrypted, onOpenNote = { onOpenNote(decrypted) }, onBack = { selectedId = null })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotePicker(
    notes: List<NoteEntity>,
    decrypt: (NoteEntity) -> NoteEntity?,
    onPick: (NoteEntity) -> Unit,
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("思维导图") }) },
    ) { padding ->
        if (notes.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        Icons.Outlined.Hub,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text("暂无笔记可生成导图", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "先在「笔记」页写几条，回来即可一图概览",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(notes, key = { it.id }) { note ->
                    val opened = decrypt(note)
                    val locked = note.isEncrypted && opened == null
                    Card(
                        Modifier.fillMaxWidth().clickable(enabled = !locked) { onPick(note) },
                    ) {
                        Row(
                            Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    opened?.title?.takeIf { it.isNotBlank() }
                                        ?: opened?.cleanedText?.lineSequence()?.firstOrNull()?.trim()
                                        ?: if (locked) "已加密笔记" else "无标题",
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    formatTime(note.updatedAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (locked) {
                                Icon(Icons.Outlined.Lock, contentDescription = "已加密", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                Icon(Icons.Outlined.Hub, contentDescription = "生成导图", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MindMapCanvas(
    note: NoteEntity,
    onOpenNote: () -> Unit,
    onBack: () -> Unit,
) {
    val root = remember(note.id, note.updatedAt) { MindMapBuilder.fromNote(note) }
    val density = LocalDensity.current
    val nodeHeight = with(density) { 40.dp.toPx() }
    val hGap = with(density) { 64.dp.toPx() }
    val vGap = with(density) { 16.dp.toPx() }
    val widthOf: (Int) -> Float = { depth ->
        with(density) {
            (if (depth == 0) 150.dp else if (depth == 1) 130.dp else 110.dp).toPx()
        }
    }
    val layout = remember(root) { MindLayoutEngine.layout(root, widthOf, nodeHeight, hGap, vGap) }

    var scale by remember { mutableStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val transformableState = rememberTransformableState { zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(0.5f, 2.5f)
        pan += panChange
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(root.label) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Outlined.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .transformable(transformableState),
        ) {
            Box(
                Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = pan.x
                    translationY = pan.y
                },
            ) {
                // 连线层
                Canvas(Modifier.fillMaxSize()) {
                    layout.edges.forEach { edge ->
                        val from = edge.from
                        val to = edge.to
                        val x1 = from.x + from.width
                        val y1 = from.y + from.height / 2
                        val x2 = to.x
                        val y2 = to.y + to.height / 2
                        val cx = (x1 + x2) / 2f
                        val path = Path().apply {
                            moveTo(x1, y1)
                            cubicTo(cx, y1, cx, y2, x2, y2)
                        }
                        drawPath(
                            path,
                            color = branchColor(to.node.color),
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                }
                // 节点层
                layout.nodes.forEach { laid ->
                    MindNodeBox(laid, onOpenNote)
                }
            }
        }
    }
}

@Composable
private fun MindNodeBox(laid: LayoutNode, onClick: () -> Unit) {
    val bg = if (laid.depth == 0) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        branchColor(laid.node.color).copy(alpha = 0.18f)
    }
    val fg = if (laid.depth == 0) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Box(
        Modifier
            .offset { IntOffset(laid.x.roundToInt(), laid.y.roundToInt()) }
            .size(
                with(LocalDensity.current) { laid.width.toDp() },
                with(LocalDensity.current) { laid.height.toDp() },
            )
            .clickable(onClick = onClick)
            .background(bg, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            laid.node.label,
            color = fg,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun branchColor(hex: String?): Color = hex?.let {
    runCatching { Color(android.graphics.Color.parseColor("#$it")) }.getOrNull()
} ?: Color(0xFF8FA3FF)

private fun formatTime(ts: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(ts))
