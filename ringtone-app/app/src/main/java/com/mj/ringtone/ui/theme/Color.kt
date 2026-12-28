// OWNER: frontend
package com.mj.ringtone.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 音坊 · 极简偏白玻璃拟态色板
 *
 * 设计原则：
 * - 近纯白底 + 极淡低饱和弥散光晕
 * - 深色仅用于波形小衬底
 * - 主操作按钮使用实色深蓝（非玻璃）
 * - 克制配色，禁用橙色花哨图标
 */
object YinFangColors {
    // 背景与弥散光晕
    val CanvasWhite = Color(0xFFF7F9FC)
    val PureWhite = Color(0xFFFFFFFF)
    val HaloIceBlue = Color(0xFFE4EEFF)
    val HaloSoftLavender = Color(0xFFECEAF8)
    val HaloMistMint = Color(0xFFE3F4F0)

    // 玻璃分层
    val GlassCard = Color(0xC7FFFFFF)          // ~78% 白，清亮悬浮层
    val GlassCardStrong = Color(0xE6FFFFFF)    // ~90% 白，胶囊导航/弹窗
    val GlassTrack = Color(0xFFEAEFF6)         // 灰玻璃底层（分段轨道、次级标签）
    val GlassBorderLight = Color(0xF0FFFFFF)   // 细亮白边缘光
    val GlassBorderSubtle = Color(0x140F2342)  // 极淡冷灰描边
    val GlassShadow = Color(0x14102A43)        // 柔和浅投影

    // 主色（实色深蓝，非玻璃）
    val PrimaryDeepBlue = Color(0xFF103E92)
    val PrimaryDeepBluePressed = Color(0xFF0A2B68)
    val PrimaryAccent = Color(0xFF2B6EF2)
    val PrimarySoftTint = Color(0xFFE7EFFD)

    // 文本层级
    val TextPrimary = Color(0xFF0F172A)
    val TextSecondary = Color(0xFF4F5E76)
    val TextTertiary = Color(0xFF8C9AB0)
    val TextOnPrimary = Color(0xFFFFFFFF)

    // 波形深色小衬底（全应用唯一深色区域，贴近深海藏蓝）
    val WaveformSurface = Color(0xFF0C172D)
    val WaveformSurfaceElevated = Color(0xFF142442)
    val WaveformUnselectedBar = Color(0xFF3E5278)
    val WaveformSelectedBar = Color(0xFF7CB2FF)
    val WaveformPlayhead = Color(0xFFFFFFFF)
    val WaveformOverlayMask = Color(0x88070F1F)
    val WaveformSelectionTint = Color(0x362B6EF2)
    val WaveformHandle = Color(0xFFEAF2FF)
    val WaveformHandleGrip = Color(0xFF103E92)

    // 语义状态色（低饱和克制系）
    val FavoriteActive = Color(0xFF1E4E9C)
    val SuccessBg = Color(0xFFEAF7F1)
    val SuccessFg = Color(0xFF0F6E4A)
    val ErrorBg = Color(0xFFFDEEEE)
    val ErrorFg = Color(0xFFB42318)
    val WarningBg = Color(0xFFEFF4FC)
    val WarningFg = Color(0xFF1D4ED8)
    val VideoBadgeBg = Color(0xFFE2E8F0)
    val VideoBadgeFg = Color(0xFF1E293B)
    val AudioBadgeBg = Color(0xFFE8F0FE)
    val AudioBadgeFg = Color(0xFF123F8A)
}

/**
 * 可选主题点缀色（保持偏白极简克制风格，无橙色花哨色）
 */
enum class YinFangAccentPreset(
    val displayName: String,
    val primaryDeep: Color,
    val softTint: Color
) {
    DEEP_BLUE("深海蓝", Color(0xFF103E92), Color(0xFFE7EFFD)),
    STAR_INDIGO("星夜靛", Color(0xFF283593), Color(0xFFEAECFA)),
    CELADON_TEAL("青瓷绿", Color(0xFF0F5E59), Color(0xFFE4F4F2)),
    GRAPHITE("石墨灰", Color(0xFF263238), Color(0xFFECEFF1))
}
