// OWNER: frontend
package com.mj.ringtone.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mj.ringtone.ui.theme.YinFangColors

/**
 * 浅色弥散光晕背景层（使用 drawWithCache 缓存渐变对象，保证 120Hz 滚动零分配）
 */
@Composable
fun DiffuseLightBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val radial = Brush.radialGradient(
                    colors = listOf(YinFangColors.HaloIceBlue, Color.Transparent),
                    radius = size.maxDimension * 0.65f
                )
                val vertical = Brush.verticalGradient(
                    colors = listOf(
                        YinFangColors.PureWhite.copy(alpha = 0.65f),
                        YinFangColors.HaloSoftLavender.copy(alpha = 0.45f),
                        YinFangColors.HaloMistMint.copy(alpha = 0.38f),
                        YinFangColors.PureWhite.copy(alpha = 0.85f)
                    )
                )
                onDrawBehind {
                    drawRect(YinFangColors.CanvasWhite)
                    drawRect(radial)
                    drawRect(vertical)
                }
            },
        content = content
    )
}

/**
 * 白色玻璃卡片：清亮通透、细亮白边缘光、柔和浅投影、squircle 大圆角
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    backgroundColor: Color = YinFangColors.GlassCard,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    elevation: Dp = 10.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = YinFangColors.GlassShadow,
            spotColor = YinFangColors.GlassShadow
        ),
        shape = shape,
        color = backgroundColor,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    YinFangColors.GlassBorderLight,
                    YinFangColors.GlassBorderSubtle
                )
            )
        )
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

/**
 * 灰玻璃底层分段控件（Segmented Control）
 * 底层灰玻璃轨道 + 悬浮清亮白选中胶囊
 */
@Composable
fun <T> GlassSegmentedControl(
    items: List<T>,
    selectedItem: T,
    labelProvider: (T) -> String,
    onItemSelected: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val trackShape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(trackShape)
            .background(YinFangColors.GlassTrack.copy(alpha = 0.88f))
            .border(1.dp, YinFangColors.GlassBorderLight.copy(alpha = 0.7f), trackShape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEach { item ->
            val isSelected = item == selectedItem
            val bgColor by animateColorAsState(
                targetValue = if (isSelected) YinFangColors.PureWhite else Color.Transparent,
                label = "segment_bg"
            )
            val textColor by animateColorAsState(
                targetValue = if (isSelected) YinFangColors.TextPrimary else YinFangColors.TextSecondary,
                label = "segment_text"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .then(
                        if (isSelected) {
                            Modifier.shadow(
                                elevation = 4.dp,
                                shape = RoundedCornerShape(14.dp),
                                ambientColor = YinFangColors.GlassShadow,
                                spotColor = YinFangColors.GlassShadow
                            )
                        } else {
                            Modifier
                        }
                    )
                    .clip(RoundedCornerShape(14.dp))
                    .background(bgColor)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onItemSelected(item) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = labelProvider(item),
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * 实色深蓝主操作按钮（严禁使用玻璃拟态）
 */
@Composable
fun PrimaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingContent: (@Composable () -> Unit)? = null
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .shadow(
                elevation = if (enabled) 8.dp else 0.dp,
                shape = RoundedCornerShape(20.dp),
                ambientColor = primaryColor.copy(alpha = 0.25f),
                spotColor = primaryColor.copy(alpha = 0.25f)
            ),
        enabled = enabled && !loading,
        shape = RoundedCornerShape(20.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = primaryColor,
            contentColor = YinFangColors.TextOnPrimary,
            disabledContainerColor = primaryColor.copy(alpha = 0.35f),
            disabledContentColor = YinFangColors.TextOnPrimary.copy(alpha = 0.8f)
        ),
        contentPadding = PaddingValues(horizontal = 20.dp)
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.2.dp,
                color = YinFangColors.TextOnPrimary
            )
            Spacer(modifier = Modifier.width(10.dp))
        } else if (leadingContent != null) {
            leadingContent()
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.2.sp
        )
    }
}

/**
 * 信息徽标胶囊（格式、视频标记、已选时长等）
 */
@Composable
fun InfoBadge(
    text: String,
    modifier: Modifier = Modifier,
    backgroundColor: Color = YinFangColors.GlassTrack,
    textColor: Color = YinFangColors.TextSecondary
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(backgroundColor)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = textColor,
            maxLines = 1
        )
    }
}

/**
 * 浅色次级胶囊按钮（用于微调、淡入淡出档位等）
 */
@Composable
fun GlassChipButton(
    text: String,
    selected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val bg by animateColorAsState(
        targetValue = if (selected) primaryColor else YinFangColors.GlassTrack.copy(alpha = 0.9f),
        label = "chip_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) YinFangColors.PureWhite else YinFangColors.TextPrimary,
        label = "chip_fg"
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(
                width = 1.dp,
                color = if (selected) Color.Transparent else YinFangColors.GlassBorderLight.copy(alpha = 0.8f),
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
            maxLines = 1
        )
    }
}
