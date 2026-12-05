package com.yunke.ainote.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

/** 模板主色：亮绿主按钮与高亮文字。 */
private val NoticeGreen = Color(0xFF2CC97A)
private val NoticeTitle = Color(0xFF1A2233)
private val NoticeBody = Color(0xFF55607A)

/**
 * 首次安装启动时弹出的更新公告弹窗。
 * 样式参照协议概要模板：灰色遮罩 + 居中白色大圆角卡片，标题加粗居中，
 * 正文深灰段落内嵌绿色版本号，底部全宽绿色主按钮与居中文字次按钮。
 *
 * @param versionName 清单拉取到的最新版本名（空则不展示版本行）
 * @param notes 清单拉取到的更新说明（空则走兜底欢迎文案）
 * @param loading 公告内容联网加载中
 * @param onConfirm 知悉并关闭（标记已读，同设备不再弹出）
 * @param onExit 退出应用（不标记已读，下次启动再次提示）
 */
@Composable
fun ReleaseNoticeDialog(
    versionName: String,
    notes: String,
    loading: Boolean,
    onConfirm: () -> Unit,
    onExit: () -> Unit,
) {
    Dialog(onDismissRequest = { }) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = "更新公告",
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = NoticeTitle,
                )

                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (versionName.isNotBlank()) {
                        Text(
                            text = "版本 $versionName",
                            fontWeight = FontWeight.Medium,
                            color = NoticeGreen,
                            fontSize = 15.sp,
                        )
                    }
                    when {
                        loading -> Text(
                            text = "正在获取最新公告…",
                            color = NoticeBody,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                        )
                        notes.isNotBlank() -> Text(
                            text = notes,
                            color = NoticeBody,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                        )
                        else -> Text(
                            text = "欢迎使用云笺。本次更新的详细内容将在联网后展示。",
                            color = NoticeBody,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                        )
                    }
                }

                Button(
                    onClick = onConfirm,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(25.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NoticeGreen,
                        contentColor = Color.White,
                    ),
                ) {
                    Text("知道了", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                }

                TextButton(onClick = onExit) {
                    Text("退出应用", color = NoticeTitle, fontSize = 15.sp)
                }

                Text(
                    text = "云笺",
                    color = NoticeGreen,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
            }
        }
    }
}
