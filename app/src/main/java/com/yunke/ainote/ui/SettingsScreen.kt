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
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
    fontFamily: com.yunke.ainote.ui.theme.FontFamilyChoice,
    onFontFamilyChange: (com.yunke.ainote.ui.theme.FontFamilyChoice) -> Unit,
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
    var showPrivacy by remember { mutableStateOf(false) }
    var manifestInput by remember { mutableStateOf(store.customManifestUrl) }
    var modelInput by remember { mutableStateOf(store.customModelUrl) }
    var backupPassword by remember { mutableStateOf("") }
    var encryptBackup by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { updateVm.check() }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        busy = true
        val pwd = backupPassword.trim().takeIf { encryptBackup && it.isNotBlank() }
        noteVm.exportBackup(
            password = pwd,
            onResult = { json ->
                runCatching {
                    contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                }
                busy = false
                status = if (pwd != null) "加密备份已导出" else "备份已导出"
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
        val looksEncrypted = com.yunke.ainote.security.Crypto.isEncryptedBlob(json.trim())
        val pwd = backupPassword.trim().takeIf { looksEncrypted }
        if (looksEncrypted && pwd.isNullOrBlank()) {
            busy = false
            status = "该备份已加密，请在下方填写备份口令后再导入"
            return@rememberLauncherForActivityResult
        }
        noteVm.importBackup(
            json = json,
            password = pwd,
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

    var pendingOfflineFormat by remember { mutableStateOf("md") }

    // 离线单文件导出：Markdown / HTML / 开放记忆 bundle
    val offlineExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        busy = true
        val format = pendingOfflineFormat
        noteVm.exportOffline(format,
            onResult = { text ->
                runCatching { contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } }
                busy = false
                status = when (format) { "html" -> "HTML 离线包已导出"; "bundle" -> "记忆包已导出"; else -> "Markdown 已导出" }
            },
            onError = { busy = false; status = "导出失败：$it" },
        )
    }

    val bundleExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        busy = true
        noteVm.exportMemoryBundle(
            onResult = { json ->
                runCatching { contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) } }
                busy = false
                status = "开放记忆包已导出（含墓碑溯源与校验和）"
            },
            onError = { busy = false; status = "导出失败：$it" },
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

            Text("字体族", style = MaterialTheme.typography.titleMedium)
            com.yunke.ainote.ui.theme.FontFamilyChoice.entries.forEach { item ->
                RowChoice(
                    label = item.label,
                    selected = fontFamily == item,
                    onClick = { onFontFamilyChange(item) },
                )
            }

            Text("安全", style = MaterialTheme.typography.titleMedium)
            var lockEnabled by remember { mutableStateOf(store.lockEnabled) }
            var pinInput by remember { mutableStateOf("") }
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
                        if (it && !store.hasLockPin()) {
                            status = "请先在下方设置密码"
                        }
                    },
                )
                Text("应用锁（进入需验证密码）", style = MaterialTheme.typography.bodyLarge)
            }
            OutlinedTextField(
                value = pinInput,
                onValueChange = { pinInput = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("设置/修改 4–8 位密码") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    if (pinInput.isBlank()) {
                        status = "密码不能为空"
                    } else {
                        store.setLockPin(pinInput)
                        pinInput = ""
                        status = "密码已加密保存"
                    }
                }) { Text("保存密码") }
                TextButton(onClick = {
                    store.setLockPin("")
                    pinInput = ""
                    status = "已清除锁密码"
                }) { Text("清除") }
            }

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
                TextButton(onClick = { showPrivacy = true }) {
                    Text("隐私说明")
                }
            }

            Text("下载端点（高级）", style = MaterialTheme.typography.titleMedium)
            Text(
                "留空使用内置默认与备用镜像；仅在站点迁移或镜像不可达时修改，顺序为自定义优先、默认主站兜底。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = manifestInput,
                onValueChange = { manifestInput = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(com.yunke.ainote.settings.Endpoints.DEFAULT_MANIFEST_URL) },
                singleLine = true,
                label = { Text("更新清单端点") },
            )
            OutlinedTextField(
                value = modelInput,
                onValueChange = { modelInput = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(com.yunke.ainote.settings.Endpoints.DEFAULT_MODEL_URL) },
                singleLine = true,
                label = { Text("模型下载端点") },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    store.customManifestUrl = manifestInput
                    store.customModelUrl = modelInput
                    status = "端点已保存；留空即回退内置默认"
                }) { Text("保存端点") }
                TextButton(onClick = {
                    store.customManifestUrl = ""
                    store.customModelUrl = ""
                    manifestInput = ""
                    modelInput = ""
                    status = "已恢复内置默认端点"
                }) { Text("恢复默认") }
            }

            Text("数据备份", style = MaterialTheme.typography.titleMedium)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Checkbox(
                    checked = encryptBackup,
                    onCheckedChange = { encryptBackup = it },
                )
                Text("加密备份（导出/导入均需口令）", style = MaterialTheme.typography.bodyLarge)
            }
            if (encryptBackup) {
                OutlinedTextField(
                    value = backupPassword,
                    onValueChange = { backupPassword = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("备份口令（至少 4 位）") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    if (encryptBackup && backupPassword.trim().length < 4) {
                        status = "加密备份口令至少 4 位"
                        return@OutlinedButton
                    }
                    val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.getDefault()).format(Date())
                    exportLauncher.launch("yunjian-backup-$stamp.json")
                }) { Text("导出备份") }
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) }) {
                    Text("导入备份")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    pendingOfflineFormat = "md"
                    offlineExporter.launch("yunjian-export.md")
                }) { Text("导出 Markdown") }
                OutlinedButton(onClick = {
                    pendingOfflineFormat = "html"
                    offlineExporter.launch("yunjian-export.html")
                }) { Text("导出 HTML") }
                OutlinedButton(onClick = { bundleExporter.launch("yunjian-memory.json") }) {
                    Text("导出记忆包")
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

    if (showPrivacy) {
        PrivacyDialog(onDismiss = { showPrivacy = false })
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
        is UpdateViewModel.UiState.Checking -> CheckingDialog()
        is UpdateViewModel.UiState.Failed -> UpdateResultDialog(
            message = s.message,
            onDismiss = { updateVm.dismiss() },
        )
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
private fun CheckingDialog() {
    AlertDialog(
        onDismissRequest = { },
        title = { Text("检查更新") },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator()
                Text("正在检查更新…", style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { },
    )
}

@Composable
private fun UpdateResultDialog(message: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("检查更新") },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("知道了") } },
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

@Composable
private fun PrivacyDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("隐私说明") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PrivacySection("信息采集", "笔记标题、正文、条目、文件夹、标签、待办勾选状态，以及应用锁密码、本地设置项。")
                PrivacySection("本地存储", "以上数据默认保存在本机数据库与本地设置中，不上传服务器；应用锁密码经加盐哈希后存储，不保存明文。")
                PrivacySection("AI 对话", "本地模型模式下对话不出本机；仅当你主动填写远端接口地址与密钥时，对话内容才发送到你指定的第三方端点。")
                PrivacySection("权限用途", "悬浮窗用于速记窗；通知用于到点提醒（预留）；存储用于备份导入导出。")
                PrivacySection("删除方式", "删除的笔记先进入最近删除，可清空；可随时导出备份；卸载应用将清除全部本地数据。")
                PrivacySection("其他", "本应用不注册第三方账号，不含支付与广告追踪。")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("知道了") } },
    )
}

@Composable
private fun PrivacySection(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(body, style = MaterialTheme.typography.bodyMedium)
    }
}
