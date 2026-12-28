// OWNER: frontend
package com.mj.ringtone.ui.navigation

/**
 * 音坊页面路由
 * 主三屏：LIBRARY（音频库）/ EDITOR（波形剪辑）/ EXPORT（导出）
 * 辅助页：SETTINGS（设置页，不占用底部三标签）
 */
enum class YinFangRoute {
    LIBRARY,
    EDITOR,
    EXPORT,
    SETTINGS
}
