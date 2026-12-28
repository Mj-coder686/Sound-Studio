// OWNER: frontend
package com.mj.ringtone.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

private val coverBgColors = listOf(
    Color(0xFFE3EEFF), // 冰蓝
    Color(0xFFE8EAFF), // 雾紫蓝
    Color(0xFFE0F4EE), // 薄荷青雾
    Color(0xFFE8EDF3)  // 冷银灰
)

private val coverIconColors = listOf(
    Color(0xFF1D4ED8),
    Color(0xFF3949AB),
    Color(0xFF0F766E),
    Color(0xFF475569)
)

/**
 * 音频/视频圆角封面缩略图（纯色低饱和冷色系，零 Shader 分配，保障 120Hz 列表滚动）
 */
@Composable
fun CoverThumbnail(
    id: Long,
    isVideo: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    cornerRadius: Dp = 14.dp
) {
    val paletteIndex = abs(id.toInt()) % coverBgColors.size
    val icon = when {
        isVideo -> Icons.Rounded.Videocam
        paletteIndex == 0 -> Icons.Rounded.GraphicEq
        else -> Icons.Rounded.MusicNote
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(coverBgColors[paletteIndex]),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = if (isVideo) "视频提取音频" else "音频",
            tint = coverIconColors[paletteIndex],
            modifier = Modifier.size(size * 0.48f)
        )
    }
}
