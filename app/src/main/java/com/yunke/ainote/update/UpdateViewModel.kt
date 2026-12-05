package com.yunke.ainote.update

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import com.yunke.ainote.log.AppLog
import java.io.File

/**
 * 全局更新状态：供设置页与启动后检查读取。
 * 下载在后台协程完成，完成后由界面拉起安装器。
 */
class UpdateViewModel(app: Application) : AndroidViewModel(app) {

    private val checker = UpdateChecker(app)

    sealed interface UiState {
        data object Idle : UiState
        data object Checking : UiState
        data class Available(val info: UpdateInfo) : UiState
        data class Downloading(val progress: Int) : UiState
        data class Ready(val info: UpdateInfo, val apk: File) : UiState
        data class Failed(val message: String) : UiState
    }

    private val _state = MutableStateFlow<UiState>(UiState.Idle)
    val state: StateFlow<UiState> = _state

    /** 首次启动更新公告状态：与更新下载流程隔离，互不干扰。 */
    sealed interface NoticeState {
        data object Idle : NoticeState
        data object Loading : NoticeState
        data class Ready(val versionName: String, val notes: String) : NoticeState
        data object Unavailable : NoticeState
    }

    private val _notice = MutableStateFlow<NoticeState>(NoticeState.Idle)
    val notice: StateFlow<NoticeState> = _notice

    /** 启动后拉取最新公告；失败置 Unavailable，界面用兜底文案。 */
    fun loadNotice() {
        if (_notice.value is NoticeState.Loading) return
        _notice.value = NoticeState.Loading
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching { checker.fetchNotice() }
            val notice = result.getOrNull()
            _notice.value = when {
                result.isFailure -> NoticeState.Unavailable
                notice != null -> NoticeState.Ready(notice.versionName, notice.notes)
                else -> NoticeState.Unavailable
            }
        }
    }

    /** 进入设置页或启动后调用；重复点击手动检查。 */
    fun check(manual: Boolean = false) {
        if (_state.value is UiState.Checking || _state.value is UiState.Downloading) return
        _state.value = UiState.Checking
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching { checker.check() }
            when {
                result.isSuccess -> {
                    val info = result.getOrNull()
                    when {
                        info != null -> _state.value = UiState.Available(info)
                        manual -> _state.value = UiState.Failed("当前已是最新版本")
                        else -> _state.value = UiState.Idle
                    }
                }
                else -> {
                    AppLog.e("Update", "更新检查失败", result.exceptionOrNull())
                    if (manual) _state.value = UiState.Failed("更新检查失败：网络或清单不可用")
                    else _state.value = UiState.Idle
                }
            }
        }
    }

    fun download() {
        val avail = (_state.value as? UiState.Available) ?: return
        _state.value = UiState.Downloading(0)
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                checker.download(avail.info) { p ->
                    _state.value = UiState.Downloading(p)
                }
            }.onSuccess { apk ->
                _state.value = UiState.Ready(avail.info, apk)
            }.onFailure { e ->
                AppLog.e("Update", "更新包下载失败", e)
                _state.value = UiState.Failed("下载失败，请移步至日志页面查看详情")
            }
        }
    }

    fun install() {
        val ready = (_state.value as? UiState.Ready) ?: return
        checker.install(ready.apk)
    }

    fun dismiss() {
        _state.value = UiState.Idle
    }
}

