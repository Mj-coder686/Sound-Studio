// OWNER: frontend
package com.mj.ringtone.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mj.ringtone.ui.navigation.YinFangRoute
import com.mj.ringtone.ui.theme.YinFangColors

private data class NavTabItem(
    val route: YinFangRoute,
    val label: String,
    val icon: ImageVector
)

private val navTabs = listOf(
    NavTabItem(YinFangRoute.LIBRARY, "音频库", Icons.Rounded.LibraryMusic),
    NavTabItem(YinFangRoute.EDITOR, "剪辑", Icons.Rounded.GraphicEq),
    NavTabItem(YinFangRoute.EXPORT, "导出", Icons.Rounded.IosShare)
)

/**
 * 底部悬浮毛玻璃胶囊导航（三标签：音频库 / 剪辑 / 导出）
 */
@Composable
fun FloatingNavCapsule(
    currentRoute: YinFangRoute,
    onNavigate: (YinFangRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .shadow(
                    elevation = 6.dp,
                    shape = CircleShape,
                    ambientColor = YinFangColors.GlassShadow.copy(alpha = 0.12f),
                    spotColor = YinFangColors.GlassShadow.copy(alpha = 0.12f)
                )
                .clip(CircleShape)
                .background(YinFangColors.GlassCardStrong)
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            YinFangColors.GlassBorderLight,
                            YinFangColors.GlassBorderSubtle
                        )
                    ),
                    shape = CircleShape
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            navTabs.forEach { tab ->
                val selected = currentRoute == tab.route
                val primaryColor = MaterialTheme.colorScheme.primary
                val primaryContainer = MaterialTheme.colorScheme.primaryContainer
                val containerColor by animateColorAsState(
                    targetValue = if (selected) primaryContainer else Color.Transparent,
                    label = "nav_tab_bg"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (selected) primaryColor else YinFangColors.TextSecondary,
                    label = "nav_tab_fg"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(CircleShape)
                        .background(containerColor)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onNavigate(tab.route) },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = contentColor,
                            modifier = Modifier.size(21.dp)
                        )
                        Text(
                            text = tab.label,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = contentColor
                        )
                    }
                }
            }
        }
    }
}
