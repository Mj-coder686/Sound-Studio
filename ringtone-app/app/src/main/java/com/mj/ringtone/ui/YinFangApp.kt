// OWNER: frontend
package com.mj.ringtone.ui

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.mj.ringtone.contract.RingtoneRepository
import com.mj.ringtone.ui.navigation.YinFangNavHost
import com.mj.ringtone.ui.state.YinFangController

/**
 * 音坊前端唯一入口 Composable
 *
 * 供缪斯在 MainActivity.kt 中直接拼装：
 * - 传入真实 RingtoneRepository 或 MockRingtoneRepository 即可一键切换真假数据
 * - 权限申请、写系统设置跳转、自定义扫描路径均通过回调与外层对接，前端不直接调系统 API
 */
@Composable
fun YinFangApp(
    repository: RingtoneRepository,
    hasMediaPermission: Boolean = true,
    onRequestMediaPermission: () -> Unit = {},
    onOpenWriteSettings: (Intent) -> Unit = {},
    onScanPathsChanged: (List<String>) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val controller = remember(repository) {
        YinFangController(
            repository = repository,
            initialHasPermission = hasMediaPermission,
            scope = scope
        )
    }

    LaunchedEffect(hasMediaPermission) {
        controller.updateMediaPermission(hasMediaPermission)
    }

    YinFangNavHost(
        controller = controller,
        onRequestMediaPermission = onRequestMediaPermission,
        onOpenWriteSettings = onOpenWriteSettings,
        onScanPathsChanged = onScanPathsChanged
    )
}
