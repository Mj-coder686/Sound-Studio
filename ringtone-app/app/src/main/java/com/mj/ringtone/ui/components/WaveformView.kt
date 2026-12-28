// OWNER: frontend
package com.mj.ringtone.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.mj.ringtone.ui.theme.YinFangColors
import kotlin.math.abs
import kotlin.math.sin

private enum class DragTarget { NONE, START, END, MOVE_WINDOW }

private val fallbackPeaks: List<Float> by lazy {
    List(96) { i ->
        (0.22 + 0.65 * abs(sin(i * 0.24))).toFloat().coerceIn(0.12f, 0.92f)
    }
}

/**
 * 深色小衬底波形视图
 * - 归一化峰值保证低音量或空峰值时也能清晰绘制波形
 * - 使用 awaitEachGesture 直接消费水平拖拽，彻底避免与 Scroll 容器抢手势
 * - 支持双手柄拖动、选区整体平移、缩放平移与播放指针实时显示
 */
@Composable
fun WaveformTrimView(
    peaks: List<Float>,
    durationMs: Long,
    startMs: Long,
    endMs: Long,
    playheadMs: Long?,
    zoomFactor: Float,
    onSelectionChange: (newStartMs: Long, newEndMs: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val minSelectionMs = minOf(500L, safeDuration)
    val density = LocalDensity.current
    val safeZoom = zoomFactor.coerceIn(1f, 4f)

    val currentStartMs by rememberUpdatedState(startMs)
    val currentEndMs by rememberUpdatedState(endMs)
    val currentOnChange by rememberUpdatedState(onSelectionChange)
    val currentZoom by rememberUpdatedState(safeZoom)

    var panFraction by remember { mutableFloatStateOf(0f) }

    // 归一化峰值，防止静音/微弱音频导致柱条不可见
    val normalizedPeaks = remember(peaks) {
        if (peaks.isEmpty()) {
            fallbackPeaks
        } else {
            val maxPeak = peaks.maxOrNull()?.coerceAtLeast(0.001f) ?: 1f
            val scale = if (maxPeak < 0.35f) (0.85f / maxPeak) else 1f
            peaks.map { (it * scale).coerceIn(0.08f, 1f) }
        }
    }

    val handleHitPx = with(density) { 38.dp.toPx() }
    val handleVisualWidthPx = with(density) { 10.dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(144.dp)
            .systemGestureExclusion()
            .clip(RoundedCornerShape(20.dp))
            .background(YinFangColors.WaveformSurface)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(safeDuration) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val viewW = size.width.toFloat().coerceAtLeast(1f)
                        val totalW = viewW * currentZoom
                        val maxPan = (totalW - viewW).coerceAtLeast(0f)
                        val panPx = (panFraction * maxPan).coerceIn(0f, maxPan)

                        val startX = (currentStartMs.toFloat() / safeDuration) * totalW - panPx
                        val endX = (currentEndMs.toFloat() / safeDuration) * totalW - panPx

                        val distStart = abs(down.position.x - startX)
                        val distEnd = abs(down.position.x - endX)

                        val target = when {
                            distStart <= handleHitPx && distStart <= distEnd -> DragTarget.START
                            distEnd <= handleHitPx -> DragTarget.END
                            down.position.x in startX..endX -> DragTarget.MOVE_WINDOW
                            else -> {
                                // 点击选区外：就近移动起/止手柄
                                if (distStart <= distEnd) DragTarget.START else DragTarget.END
                            }
                        }

                        // 如果点击直接落在选区外，先立即跳到点击位置
                        if (target == DragTarget.START && distStart > handleHitPx) {
                            val targetMs = (((down.position.x + panPx) / totalW) * safeDuration).toLong()
                            val nextStart = targetMs.coerceIn(0L, currentEndMs - minSelectionMs)
                            currentOnChange(nextStart, currentEndMs)
                        } else if (target == DragTarget.END && distEnd > handleHitPx) {
                            val targetMs = (((down.position.x + panPx) / totalW) * safeDuration).toLong()
                            val nextEnd = targetMs.coerceIn(currentStartMs + minSelectionMs, safeDuration)
                            currentOnChange(currentStartMs, nextEnd)
                        }

                        down.consume()

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            val dragDeltaX = change.positionChange().x
                            if (dragDeltaX != 0f) {
                                change.consume()
                                val deltaMs = ((dragDeltaX / totalW) * safeDuration).toLong()
                                when (target) {
                                    DragTarget.START -> {
                                        val nextStart = (currentStartMs + deltaMs)
                                            .coerceIn(0L, currentEndMs - minSelectionMs)
                                        currentOnChange(nextStart, currentEndMs)
                                    }
                                    DragTarget.END -> {
                                        val nextEnd = (currentEndMs + deltaMs)
                                            .coerceIn(currentStartMs + minSelectionMs, safeDuration)
                                        currentOnChange(currentStartMs, nextEnd)
                                    }
                                    DragTarget.MOVE_WINDOW -> {
                                        val span = currentEndMs - currentStartMs
                                        val nextStart = (currentStartMs + deltaMs)
                                            .coerceIn(0L, (safeDuration - span).coerceAtLeast(0L))
                                        currentOnChange(nextStart, nextStart + span)
                                    }
                                    DragTarget.NONE -> Unit
                                }
                            }
                        }
                    }
                }
        ) {
            val viewW = size.width
            val h = size.height
            val centerY = h / 2f
            val totalW = viewW * safeZoom
            val maxPan = (totalW - viewW).coerceAtLeast(0f)

            // 缩放时尽量让选区中心居中可见
            val selectionCenterFraction = ((startMs + endMs) / 2f) / safeDuration.toFloat()
            val desiredPan = (selectionCenterFraction * totalW - viewW / 2f).coerceIn(0f, maxPan)
            panFraction = if (maxPan > 0f) (desiredPan / maxPan) else 0f
            val panPx = desiredPan

            val startFraction = (startMs.toFloat() / safeDuration).coerceIn(0f, 1f)
            val endFraction = (endMs.toFloat() / safeDuration).coerceIn(0f, 1f)
            val startX = startFraction * totalW - panPx
            val endX = endFraction * totalW - panPx

            // 绘制波形柱状条
            val barCount = normalizedPeaks.size.coerceAtLeast(1)
            val step = totalW / barCount
            val barWidth = (step * 0.56f).coerceIn(2.2f, 8f)
            val maxBarHeight = h * 0.78f

            for (i in normalizedPeaks.indices) {
                val x = i * step + (step - barWidth) / 2f - panPx
                if (x + barWidth < 0f || x > viewW) continue
                val amplitude = normalizedPeaks[i]
                val barHeight = (maxBarHeight * amplitude).coerceAtLeast(6f)
                val barCenter = x + barWidth / 2f
                val inSelection = barCenter in startX..endX
                drawRoundRect(
                    color = if (inSelection) {
                        YinFangColors.WaveformSelectedBar
                    } else {
                        YinFangColors.WaveformUnselectedBar
                    },
                    topLeft = Offset(x, centerY - barHeight / 2f),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }

            // 非选区半透明遮罩
            val clampedStartX = startX.coerceIn(0f, viewW)
            val clampedEndX = endX.coerceIn(0f, viewW)
            if (clampedStartX > 0f) {
                drawRect(
                    color = YinFangColors.WaveformOverlayMask,
                    topLeft = Offset.Zero,
                    size = Size(clampedStartX, h)
                )
            }
            if (clampedEndX < viewW) {
                drawRect(
                    color = YinFangColors.WaveformOverlayMask,
                    topLeft = Offset(clampedEndX, 0f),
                    size = Size(viewW - clampedEndX, h)
                )
            }

            // 选区亮色衬底框
            if (clampedEndX > clampedStartX) {
                drawRect(
                    color = YinFangColors.WaveformSelectionTint,
                    topLeft = Offset(clampedStartX, 0f),
                    size = Size(clampedEndX - clampedStartX, h)
                )
                drawLine(
                    color = YinFangColors.WaveformSelectedBar,
                    start = Offset(clampedStartX, 2f),
                    end = Offset(clampedEndX, 2f),
                    strokeWidth = 3f
                )
                drawLine(
                    color = YinFangColors.WaveformSelectedBar,
                    start = Offset(clampedStartX, h - 2f),
                    end = Offset(clampedEndX, h - 2f),
                    strokeWidth = 3f
                )
            }

            // 播放指针
            if (playheadMs != null && playheadMs in 0..safeDuration) {
                val playX = (playheadMs.toFloat() / safeDuration) * totalW - panPx
                if (playX in 0f..viewW) {
                    drawLine(
                        color = YinFangColors.WaveformPlayhead,
                        start = Offset(playX, 0f),
                        end = Offset(playX, h),
                        strokeWidth = 3f
                    )
                    drawCircle(
                        color = YinFangColors.WaveformPlayhead,
                        radius = 5f,
                        center = Offset(playX, 6f)
                    )
                }
            }

            // 左手柄
            if (startX in -handleVisualWidthPx..(viewW + handleVisualWidthPx)) {
                drawTrimHandle(
                    x = startX - handleVisualWidthPx / 2f,
                    height = h,
                    width = handleVisualWidthPx
                )
            }
            // 右手柄
            if (endX in -handleVisualWidthPx..(viewW + handleVisualWidthPx)) {
                drawTrimHandle(
                    x = endX - handleVisualWidthPx / 2f,
                    height = h,
                    width = handleVisualWidthPx
                )
            }
        }
    }
}

private fun DrawScope.drawTrimHandle(
    x: Float,
    height: Float,
    width: Float
) {
    val clampedX = x.coerceIn(0f, (size.width - width).coerceAtLeast(0f))
    drawRoundRect(
        color = YinFangColors.WaveformHandle,
        topLeft = Offset(clampedX, 0f),
        size = Size(width, height),
        cornerRadius = CornerRadius(width / 2f, width / 2f)
    )
    val gripW = (width * 0.28f).coerceAtLeast(2f)
    val gripH = height * 0.28f
    drawRoundRect(
        color = YinFangColors.WaveformHandleGrip,
        topLeft = Offset(clampedX + (width - gripW) / 2f, (height - gripH) / 2f),
        size = Size(gripW, gripH),
        cornerRadius = CornerRadius(gripW / 2f, gripW / 2f)
    )
}

/**
 * 导出屏迷你深色波形预览条（只读）
 */
@Composable
fun MiniWaveformPreview(
    peaks: List<Float>,
    durationMs: Long,
    startMs: Long,
    endMs: Long,
    modifier: Modifier = Modifier
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val startFraction = (startMs.toFloat() / safeDuration).coerceIn(0f, 1f)
    val endFraction = (endMs.toFloat() / safeDuration).coerceIn(0f, 1f)
    val displayPeaks = remember(peaks) {
        if (peaks.isEmpty()) fallbackPeaks.take(48) else peaks
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(YinFangColors.WaveformSurface)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val centerY = h / 2f
            val startX = startFraction * w
            val endX = endFraction * w

            val barCount = displayPeaks.size.coerceAtLeast(1)
            val step = w / barCount
            val barWidth = (step * 0.52f).coerceIn(1.5f, 5f)
            val maxBarHeight = h * 0.82f

            for (i in displayPeaks.indices) {
                val amp = displayPeaks[i].coerceIn(0.08f, 1f)
                val bh = maxBarHeight * amp
                val x = i * step + (step - barWidth) / 2f
                val inSelection = (x + barWidth / 2f) in startX..endX
                drawRoundRect(
                    color = if (inSelection) {
                        YinFangColors.WaveformSelectedBar
                    } else {
                        YinFangColors.WaveformUnselectedBar
                    },
                    topLeft = Offset(x, centerY - bh / 2f),
                    size = Size(barWidth, bh),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }

            drawRect(
                color = YinFangColors.WaveformSelectionTint,
                topLeft = Offset(startX, 0f),
                size = Size((endX - startX).coerceAtLeast(1f), h)
            )
            drawRoundRect(
                color = YinFangColors.WaveformSelectedBar,
                topLeft = Offset((startX - 2f).coerceAtLeast(0f), 0f),
                size = Size(4f, h),
                cornerRadius = CornerRadius(2f, 2f)
            )
            drawRoundRect(
                color = YinFangColors.WaveformSelectedBar,
                topLeft = Offset((endX - 2f).coerceIn(0f, (w - 4f).coerceAtLeast(0f)), 0f),
                size = Size(4f, h),
                cornerRadius = CornerRadius(2f, 2f)
            )
        }
    }
}

/**
 * 格式化毫秒为 00:12.5（剪辑屏专用）
 */
fun formatTimeWithTenth(ms: Long): String {
    val clamped = ms.coerceAtLeast(0L)
    val totalSeconds = clamped / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val tenths = (clamped % 1000L) / 100L
    return "%02d:%02d.%d".format(minutes, seconds, tenths)
}

/**
 * 格式化时长秒数（如 30.0 秒）
 */
fun formatDurationSeconds(ms: Long): String {
    val tenths = (ms.coerceAtLeast(0L) / 100L)
    return "${tenths / 10}.${tenths % 10} 秒"
}
