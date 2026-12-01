package com.yunke.ainote.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yunke.ainote.update.UpdateViewModel
import com.yunke.ainote.ui.theme.ThemeMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    mode: ThemeMode,
    onModeChange: (ThemeMode) -> Unit,
    fontScale: com.yunke.ainote.ui.theme.FontScale,
    onFontScaleChange: (com.yunke.ainote.ui.theme.FontScale) -> Unit,
    updateVm: UpdateViewModel,
    noteVm: NoteViewModel,
    onBack: (() -> Unit)? = null,
) {
    val updateState by updateVm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val store = remember { com.yunke.ainote.settings.SettingsStore(context) }
    val contentResolver = context.contentResolver
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { updateVm.check() }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        busy = true
        noteVm.exportBackup(
            onResult = { json ->
                runCatching {
                    contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                }
                busy = false
                status = "备份已导出"
            },
            onError = {
                busy = false
                status = "导出失败：$it"
            },
        )
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        busy = true
        val json = contentResolver.openInputStream(uri)?.bufferedReader().use { it?.readText() }
        if (json.isNullOrBlank()) {
            busy = false
            status = "导入文件为空"
            return@rememberLauncherForActivityResult
        }
        noteVm.importBackup(
            json = json,
            onDone = { count ->
                busy = false
                status = "已导入 $count 条笔记"
            },
            onError = {
                busy = false
                status = "导入失败：$it"
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置") },
                navigationIcon = {
                    if (onBack != null) {
                        androidx.compose.material3.IconButton(onClick = onBack) {
                            androidx.compose.material3.Icon(
                                androidx.compose.material.icons.Icons.Outlined.ArrowBack,
                                contentDescription = "返回",
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("外观", style = MaterialTheme.typography.titleMedium)

            ThemeMode.entries.forEach { item ->
                RowChoice(
                    label = labelFor(item),
                    selected = mode == item,
                    onClick = { onModeChange(item) },
                )
            }

            Text("字体大小", style = MaterialTheme.typography.titleMedium)
            com.yunke.ainote.ui.theme.FontScale.entries.forEach { item ->
                RowChoice(
                    label = item.label,
                    selected = fontScale == item,
                    onClick = { onFontScaleChange(item) },
                )
            }

            Text("安全", style = MaterialTheme.typography.titleMedium)
            var lockEnabled by remember { mutableStateOf(store.lockEnabled) }
            var lockPin by remember { mutableStateOf(store.lockPin) }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Checkbox(
                    checked = lockEnabled,
                    onCheckedChange = {
                        lockEnabled = it
                        store.lockEnabled = it
                        if (it && lockPin.isBlank()) {
                            status = "请先在下方设置密码"
                        }
                    },
                )
                Text("应用锁（进入需验证密码）", style = MaterialTheme.typography.bodyLarge)
            }
            OutlinedTextField(
                value = lockPin,
                onValueChange = {
                    lockPin = it
                    store.lockPin = it
                },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("设置/修改 4–8 位密码") },
                singleLine = true,
            )

            Text("快捷入口", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val intent = android.content.Intent(
                        android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:${context.packageName}"),
                    )
                    runCatching { context.startActivity(intent) }
                }) { Text("悬浮窗权限") }
                OutlinedButton(onClick = {
                    if (android.provider.Settings.canDrawOverlays(context)) {
                        com.yunke.ainote.floatpad.FloatPadService.start(context)
                    } else {
                        status = "请先授予悬浮窗权限"
                    }
                }) { Text("打开速记窗") }
            }

            Text("关于", style = MaterialTheme.typography.titleMedium)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("版本", style = MaterialTheme.typography.bodyLarge)
                TextButton(onClick = { updateVm.check(manual = true) }) {
                    Text("检查更新")
                }
            }

            Text("数据备份", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.getDefault()).format(Date())
                    exportLauncher.launch("yunjian-backup-$stamp.json")
                }) { Text("导出备份") }
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) }) {
                    Text("导入备份")
                }
            }
            status?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (busy) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.padding(0.dp))
                    Text("处理中…", style = MaterialTheme.typography.bodyMedium)
                }
            }

            Text(
                "桌面 Widget 见后续批次。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    when (val s = updateState) {
        is UpdateViewModel.UiState.Available -> UpdateDialog(
            versionName = s.info.versionName,
            notes = s.info.notes,
            force = s.info.force,
            onDownload = { updateVm.download() },
            onDismiss = { if (!s.info.force) updateVm.dismiss() },
        )
        is UpdateViewModel.UiState.Downloading -> ProgressDialog(
            progress = s.progress,
            title = "正在下载更新",
        )
        is UpdateViewModel.UiState.Ready -> LaunchedEffect(Unit) { updateVm.install() }
        is UpdateViewModel.UiState.Failed -> Unit
        else -> Unit
    }
}

@Composable
private fun UpdateDialog(
    versionName: String,
    notes: String,
    force: Boolean,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("发现新版本 $versionName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (notes.isNotBlank()) Text(notes, style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = {
            Button(onClick = onDownload) { Text("下载并安装") }
        },
        dismissButton = {
            if (!force) {
                OutlinedButton(onClick = onDismiss) { Text("稍后") }
            }
        },
    )
}

@Composable
private fun ProgressDialog(progress: Int, title: String) {
    AlertDialog(
        onDismissRequest = { },
        title = { Text(title) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(progress = { progress / 100f })
                Text("$progress%", style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { },
    )
}

@Composable
private fun RowChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Row(
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(vertical = 4.dp),
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

private fun labelFor(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> "跟随系统"
    ThemeMode.LIGHT -> "浅色"
    ThemeMode.DARK -> "深色"
}
