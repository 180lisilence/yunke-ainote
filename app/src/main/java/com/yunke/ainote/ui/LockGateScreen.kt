package com.yunke.ainote.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 应用锁解锁门：开启后进入主界面前先验证本地密码。
 * 校验由调用方通过 [onVerify] 完成（加盐哈希比对）。
 */
@Composable
fun LockGate(
    onVerify: (String) -> Boolean,
    onUnlocked: () -> Unit,
    title: String = "云笺已锁定",
    onBack: (() -> Unit)? = null,
) {
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = input,
            onValueChange = {
                input = it
                error = false
            },
            modifier = Modifier.padding(top = 16.dp),
            placeholder = { Text("输入密码") },
            singleLine = true,
        )
        if (error) {
            Text("密码不正确", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        TextButton(onClick = {
            if (onVerify(input)) onUnlocked() else error = true
        }) { Text("解锁") }
        if (onBack != null) {
            TextButton(onClick = onBack) { Text("返回") }
        }
    }
}
