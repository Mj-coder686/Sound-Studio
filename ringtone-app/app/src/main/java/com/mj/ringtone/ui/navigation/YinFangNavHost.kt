// OWNER: frontend
package com.mj.ringtone.ui.navigation

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mj.ringtone.ui.components.DiffuseLightBackground
import com.mj.ringtone.ui.components.FloatingNavCapsule
import com.mj.ringtone.ui.screens.EditorScreen
import com.mj.ringtone.ui.screens.ExportScreen
import com.mj.ringtone.ui.screens.LibraryScreen
import com.mj.ringtone.ui.screens.SettingsScreen
import com.mj.ringtone.ui.state.YinFangController
import com.mj.ringtone.ui.theme.YinFangColors
import com.mj.ringtone.ui.theme.YinFangTheme

/**
 * 音坊三屏导航容器 + 设置页 + 悬浮毛玻璃胶囊底栏 + 轻提示
 */
@Composable
fun YinFangNavHost(
    controller: YinFangController,
    onRequestMediaPermission: () -> Unit,
    onOpenWriteSettings: (Intent) -> Unit,
    onScanPathsChanged: (List<String>) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by controller.uiState.collectAsStateWithLifecycle()
    var currentRoute by remember { mutableStateOf(YinFangRoute.LIBRARY) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.toastMessage) {
        val message = state.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        controller.consumeToast()
    }

    // 全面屏左右滑返回拦截：按页面层级逐级返回，避免误退应用
    BackHandler(
        enabled = currentRoute != YinFangRoute.LIBRARY ||
            state.searchQuery.isNotEmpty() ||
            state.selectedGroupFilter != null
    ) {
        when (currentRoute) {
            YinFangRoute.EDITOR -> {
                controller.stopPlayback()
                currentRoute = YinFangRoute.LIBRARY
            }
            YinFangRoute.EXPORT -> {
                controller.stopPlayback()
                currentRoute = YinFangRoute.EDITOR
            }
            YinFangRoute.SETTINGS -> {
                currentRoute = YinFangRoute.LIBRARY
            }
            YinFangRoute.LIBRARY -> {
                if (state.searchQuery.isNotEmpty()) {
                    controller.updateSearchQuery("")
                } else if (state.selectedGroupFilter != null) {
                    controller.selectGroupFilter(null)
                }
            }
        }
    }

    YinFangTheme(accentPreset = state.accentPreset) {
        DiffuseLightBackground(modifier = modifier) {
            Box(modifier = Modifier.fillMaxSize()) {
                Crossfade(
                    targetState = currentRoute,
                    label = "yinfang_screen_transition"
                ) { route ->
                    when (route) {
                        YinFangRoute.LIBRARY -> LibraryScreen(
                            state = state,
                            onTabSelected = controller::selectTab,
                            onSearchQueryChange = controller::updateSearchQuery,
                            onSelectGroupFilter = controller::selectGroupFilter,
                            onItemClick = { item ->
                                controller.selectItemForEditing(item)
                                currentRoute = YinFangRoute.EDITOR
                            },
                            onToggleFavorite = controller::toggleFavorite,
                            onCreateGroup = controller::createGroup,
                            onRenameGroup = controller::renameGroup,
                            onAddItemToGroup = controller::addItemToGroup,
                            onRequestMediaPermission = onRequestMediaPermission,
                            onRetryScan = { controller.loadLibrary(state.currentTab) },
                            onOpenSettings = {
                                controller.stopPlayback()
                                currentRoute = YinFangRoute.SETTINGS
                            }
                        )

                        YinFangRoute.EDITOR -> EditorScreen(
                            state = state,
                            onBack = {
                                controller.stopPlayback()
                                currentRoute = YinFangRoute.LIBRARY
                            },
                            onSelectionChange = controller::updateSelection,
                            onNudgeStart = controller::nudgeStart,
                            onNudgeEnd = controller::nudgeEnd,
                            onTogglePlay = controller::togglePlaySelection,
                            onToggleLoop = controller::toggleLoopPreview,
                            onFadeInToggle = controller::setFadeInEnabled,
                            onFadeOutToggle = controller::setFadeOutEnabled,
                            onFadeDurationSelect = controller::setFadeDuration,
                            onZoomChange = controller::setZoomFactor,
                            onNextToExport = {
                                controller.stopPlayback()
                                currentRoute = YinFangRoute.EXPORT
                            },
                            onPickAudio = { currentRoute = YinFangRoute.LIBRARY }
                        )

                        YinFangRoute.EXPORT -> ExportScreen(
                            state = state,
                            onBack = {
                                controller.stopPlayback()
                                currentRoute = YinFangRoute.EDITOR
                            },
                            onFileNameChange = controller::updateExportFileName,
                            onExportModeSelect = controller::selectExportMode,
                            onGroupSelect = controller::selectExportGroup,
                            onTogglePlay = controller::togglePlaySelection,
                            onExportAndSet = controller::exportAndSetAsDefault,
                            onOpenWriteSettings = {
                                onOpenWriteSettings(controller.writeSettingsIntent())
                            },
                            onPickAudio = { currentRoute = YinFangRoute.LIBRARY }
                        )

                        YinFangRoute.SETTINGS -> SettingsScreen(
                            state = state,
                            onBack = { currentRoute = YinFangRoute.LIBRARY },
                            onSelectAccent = controller::selectAccentPreset,
                            onAddScanPath = { path ->
                                val ok = controller.addScanPath(path)
                                if (ok) onScanPathsChanged(controller.uiState.value.scanPaths)
                                ok
                            },
                            onRemoveScanPath = { path ->
                                controller.removeScanPath(path)
                                onScanPathsChanged(controller.uiState.value.scanPaths)
                            },
                            onResetScanPaths = {
                                controller.resetScanPaths()
                                onScanPathsChanged(controller.uiState.value.scanPaths)
                            },
                            onRescanNow = {
                                onScanPathsChanged(state.scanPaths)
                                controller.loadLibrary(state.currentTab)
                                currentRoute = YinFangRoute.LIBRARY
                            }
                        )
                    }
                }

                // 悬浮轻提示
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(
                            bottom = if (currentRoute == YinFangRoute.SETTINGS) 24.dp else 96.dp,
                            start = 20.dp,
                            end = 20.dp
                        )
                ) { data ->
                    Snackbar(
                        snackbarData = data,
                        shape = RoundedCornerShape(16.dp),
                        containerColor = YinFangColors.WaveformSurface,
                        contentColor = YinFangColors.PureWhite
                    )
                }

                // 底部悬浮毛玻璃胶囊导航（仅三屏主界面显示）
                if (currentRoute != YinFangRoute.SETTINGS) {
                    FloatingNavCapsule(
                        currentRoute = currentRoute,
                        onNavigate = { target ->
                            if (target != currentRoute) {
                                controller.stopPlayback()
                                currentRoute = target
                            }
                        },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
    }
}
