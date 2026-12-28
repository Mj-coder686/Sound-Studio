# 音坊 · 前端交付说明（ui/ v1）

- **项目名称**：音坊（YinFang）
- **交付范围**：仅 `ui/` 文件夹（全部文件头部均已标注 `// OWNER: frontend`）
- **合同版本**：铃声工坊前后端合同 v1（冻结版）
- **合规声明**：
  - 未修改 `contract/`、`core/`、`MainActivity.kt`
  - 未在 `ui/` 中直接调用 `MediaStore` / `MediaPlayer` / `RingtoneManager` 等系统 API
  - 未新增或修改合同模型字段与接口签名（包名占位为 `com.yinfang.contract.*`，拼装时可按工程根包名统一替换）

## 1. 文件清单

| 文件 | 职责 |
|---|---|
| `ui/YinFangApp.kt` | 前端唯一入口 Composable，接收 `RingtoneRepository` 与权限回调 |
| `ui/theme/Color.kt` | 极简偏白玻璃拟态色板（深海蓝波形衬底、实色深蓝主按钮、无橙色花哨图标） |
| `ui/theme/Type.kt` | 中文排版层级与等宽时间码样式 |
| `ui/theme/Theme.kt` | Material 3 浅色主题与 squircle 超大圆角规范 |
| `ui/components/GlassComponents.kt` | 弥散光晕背景、白色玻璃卡、分段控件、实色深蓝主按钮、胶囊徽标/标签 |
| `ui/components/CoverThumbnail.kt` | 低饱和冷色系圆角渐变封面缩略图（区分音频/视频） |
| `ui/components/FloatingNavCapsule.kt` | 底部悬浮毛玻璃胶囊导航（音频库 / 剪辑 / 导出） |
| `ui/components/StatusCards.kt` | 空库 / 权限未授予 / 文件损坏 / 加载中 统一状态卡片 |
| `ui/components/WaveformView.kt` | 深色波形编辑视图（双手柄拖动、缩放、播放指针）+ 导出屏迷你波形预览 |
| `ui/navigation/YinFangRoute.kt` | 页面路由枚举（LIBRARY / EDITOR / EXPORT / SETTINGS） |
| `ui/navigation/YinFangNavHost.kt` | 三屏导航 + 设置页切换、Snackbar 轻提示、底部胶囊挂载 |
| `ui/state/YinFangUiState.kt` | `@Immutable` UI 状态模型（含手动分组、主题色、扫描路径、导出反馈） |
| `ui/state/YinFangController.kt` | 状态控制器，全部数据与动作均通过 `RingtoneRepository` 调用 |
| `ui/screens/LibraryScreen.kt` | 屏 ① 音频库（全部/音频/收藏、120Hz `itemsIndexed` 懒加载、手动分组筛选与新建/改名/加入） |
| `ui/screens/EditorScreen.kt` | 屏 ② 波形剪辑（深色波形主卡、双手柄跟手拖动、±0.1s 微调、缩放、试听/循环、淡入淡出） |
| `ui/screens/ExportScreen.kt` | 屏 ③ 导出（迷你波形预览、右上角更多菜单、文件名编辑、固定 m4a、铃声/通知音/闹钟、分组） |
| `ui/screens/SettingsScreen.kt` | 设置页（版本号、主题点缀色切换、扫描路径手动指定与重新扫描入口） |
| `ui/mock/MockRingtoneRepository.kt` | Mock 实现，支持前端独立跑通三屏与设置页交互 |

## 2. 使用的合同接口（`RingtoneRepository`）

- 音频库：`scanLibrary(tab)`、`groupByFolder(items)`
- 收藏与分组：`isFavorite(id)`、`toggleFavorite(id)`、`groupNames()`、`createGroup(name)`、`addToGroup(groupName, id)`
- 波形：`waveformPeaks(item, buckets = 200)`
- 试听：`play(item, selection)`、`pause()`、`stop()`、`playbackState`
- 导出与设铃声：`export(request)`、`setAsDefault(uri, type)`、`canWriteSettings()`、`writeSettingsIntent()`

## 3. 缪斯拼装接入示例（`MainActivity.kt`）

```kotlin
YinFangApp(
    repository = if (useMock) MockRingtoneRepository() else realRepository,
    hasMediaPermission = hasAudioOrVideoPermission,
    onRequestMediaPermission = { /* 申请 Android 13+ 音频/视频读取权限 */ },
    onOpenWriteSettings = { intent -> startActivity(intent) },
    onOpenSettings = { /* 打开应用设置页 */ }
)
```

> 说明：如 `contract/` 的 `PlaybackState` 或包名与上述占位不同，只需在 `ui/` 内全局替换 `com.yinfang.contract` 并确认 `androidx.lifecycle:lifecycle-runtime-compose`、`androidx.compose.material:material-icons-extended` 依赖已引入即可。
