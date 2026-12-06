package com.example.lumora.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lumora.model.AiAssistantPhase
import com.example.lumora.model.AiGuidanceState
import com.example.lumora.model.FramingDirection
import com.example.ui.theme.LumoraBlack
import com.example.ui.theme.LumoraGreen
import com.example.ui.theme.LumoraSilver
import com.example.ui.theme.LumoraWhite
import com.example.ui.theme.LumoraYellow

@Composable
fun RuleOfThirdsGridOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val stroke = 0.8.dp.toPx()
        val lineColor = Color.White.copy(alpha = 0.24f)
        val x1 = size.width / 3f
        val x2 = size.width * 2f / 3f
        val y1 = size.height / 3f
        val y2 = size.height * 2f / 3f

        drawLine(lineColor, Offset(x1, 0f), Offset(x1, size.height), stroke)
        drawLine(lineColor, Offset(x2, 0f), Offset(x2, size.height), stroke)
        drawLine(lineColor, Offset(0f, y1), Offset(size.width, y1), stroke)
        drawLine(lineColor, Offset(0f, y2), Offset(size.width, y2), stroke)
    }
}

@Composable
fun LevelIndicatorOverlay(
    rollDegrees: Float,
    isLevel: Boolean,
    modifier: Modifier = Modifier
) {
    val animatedRoll by animateFloatAsState(
        targetValue = -rollDegrees.coerceIn(-35f, 35f),
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "levelRoll"
    )
    val guideColor = if (isLevel) LumoraYellow else Color.White.copy(alpha = 0.65f)

    Canvas(modifier = modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val halfGap = 18.dp.toPx()
        val wingLength = 34.dp.toPx()
        val stroke = if (isLevel) 2.2.dp.toPx() else 1.4.dp.toPx()

        // Fixed horizontal reference ticks
        drawLine(
            color = Color.White.copy(alpha = 0.30f),
            start = Offset(cx - halfGap - wingLength - 10.dp.toPx(), cy),
            end = Offset(cx - halfGap - wingLength, cy),
            strokeWidth = 1.2.dp.toPx()
        )
        drawLine(
            color = Color.White.copy(alpha = 0.30f),
            start = Offset(cx + halfGap + wingLength, cy),
            end = Offset(cx + halfGap + wingLength + 10.dp.toPx(), cy),
            strokeWidth = 1.2.dp.toPx()
        )

        rotate(degrees = animatedRoll, pivot = Offset(cx, cy)) {
            if (isLevel) {
                drawLine(
                    color = guideColor,
                    start = Offset(cx - halfGap - wingLength, cy),
                    end = Offset(cx + halfGap + wingLength, cy),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            } else {
                drawLine(
                    color = guideColor,
                    start = Offset(cx - halfGap - wingLength, cy),
                    end = Offset(cx - halfGap, cy),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = guideColor,
                    start = Offset(cx + halfGap, cy),
                    end = Offset(cx + halfGap + wingLength, cy),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
fun AiTargetingOverlay(
    guidance: AiGuidanceState,
    modifier: Modifier = Modifier
) {
    val target = guidance.targetSubject
    val animLeft by animateFloatAsState(
        targetValue = target?.normalizedBox?.left ?: 0.25f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "targetLeft"
    )
    val animTop by animateFloatAsState(
        targetValue = target?.normalizedBox?.top ?: 0.28f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "targetTop"
    )
    val animRight by animateFloatAsState(
        targetValue = target?.normalizedBox?.right ?: 0.75f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "targetRight"
    )
    val animBottom by animateFloatAsState(
        targetValue = target?.normalizedBox?.bottom ?: 0.72f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "targetBottom"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "scanSweep")
    val scanY by infiniteTransition.animateFloat(
        initialValue = 0.15f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scanLineY"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        if (guidance.phase == AiAssistantPhase.SCANNING || guidance.isGeminiAnalyzing) {
            val yPos = size.height * scanY
            drawLine(
                color = LumoraYellow.copy(alpha = 0.55f),
                start = Offset(size.width * 0.08f, yPos),
                end = Offset(size.width * 0.92f, yPos),
                strokeWidth = 1.5.dp.toPx()
            )
        }

        if (target != null) {
            val l = (animLeft * size.width).coerceIn(12f, size.width - 60f)
            val t = (animTop * size.height).coerceIn(12f, size.height - 60f)
            val r = (animRight * size.width).coerceIn(l + 48f, size.width - 12f)
            val b = (animBottom * size.height).coerceIn(t + 48f, size.height - 12f)

            val boxColor = if (guidance.direction == FramingDirection.OPTIMAL) {
                LumoraYellow
            } else {
                LumoraYellow.copy(alpha = 0.86f)
            }
            val corner = 18.dp.toPx().coerceAtMost((r - l) * 0.28f).coerceAtMost((b - t) * 0.28f)
            val strokeW = 2.dp.toPx()

            // Subtle outline rectangle
            drawRect(
                color = boxColor.copy(alpha = 0.18f),
                topLeft = Offset(l, t),
                size = androidx.compose.ui.geometry.Size(r - l, b - t),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.8.dp.toPx())
            )

            // 4 crisp targeting corner brackets
            // Top-Left
            drawLine(boxColor, Offset(l, t), Offset(l + corner, t), strokeW, StrokeCap.Round)
            drawLine(boxColor, Offset(l, t), Offset(l, t + corner), strokeW, StrokeCap.Round)
            // Top-Right
            drawLine(boxColor, Offset(r - corner, t), Offset(r, t), strokeW, StrokeCap.Round)
            drawLine(boxColor, Offset(r, t), Offset(r, t + corner), strokeW, StrokeCap.Round)
            // Bottom-Left
            drawLine(boxColor, Offset(l, b - corner), Offset(l, b), strokeW, StrokeCap.Round)
            drawLine(boxColor, Offset(l, b), Offset(l + corner, b), strokeW, StrokeCap.Round)
            // Bottom-Right
            drawLine(boxColor, Offset(r - corner, b), Offset(r, b), strokeW, StrokeCap.Round)
            drawLine(boxColor, Offset(r, b - corner), Offset(r, b), strokeW, StrokeCap.Round)

            // Horizontal alignment guide through subject center
            val cy = (t + b) / 2f
            val cx = (l + r) / 2f
            drawLine(
                color = boxColor.copy(alpha = 0.45f),
                start = Offset(cx - 16.dp.toPx(), cy),
                end = Offset(cx + 16.dp.toPx(), cy),
                strokeWidth = 1.dp.toPx()
            )
        }
    }
}

@Composable
fun AiGuidanceHudPill(
    guidance: AiGuidanceState,
    showInstructionText: Boolean,
    onApplySuggestedZoom: (Float) -> Unit,
    onOpenAiSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(horizontal = 16.dp)
    ) {
        // Scene tag + Gemini status
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                color = Color(0xB3111317),
                shape = CircleShape,
                border = BorderStroke(0.75.dp, Color(0x33FACC15))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(
                                color = if (guidance.isGeminiAnalyzing) LumoraYellow else LumoraGreen,
                                shape = CircleShape
                            )
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = guidance.sceneLabel.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp
                        ),
                        color = LumoraYellow,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!guidance.isGeminiConnected) {
                Surface(
                    color = Color(0x99111317),
                    shape = CircleShape,
                    border = BorderStroke(0.6.dp, Color(0x28FFFFFF)),
                    modifier = Modifier
                        .clickable { onOpenAiSettings() }
                        .testTag("link_gemini_chip")
                ) {
                    Text(
                        text = "On-Device • Link Google Gemini",
                        style = MaterialTheme.typography.labelSmall,
                        color = LumoraSilver,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showInstructionText && guidance.instructionText.isNotBlank(),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = Color(0xCC0D0F12),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (guidance.direction == FramingDirection.OPTIMAL) {
                            LumoraYellow
                        } else {
                            Color(0x2BFFFFFF)
                        }
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        val icon = when (guidance.direction) {
                            FramingDirection.LEFT -> Icons.AutoMirrored.Filled.ArrowBack
                            FramingDirection.RIGHT -> Icons.AutoMirrored.Filled.ArrowForward
                            FramingDirection.UP -> Icons.Default.ArrowUpward
                            FramingDirection.DOWN -> Icons.Default.ArrowDownward
                            FramingDirection.CLOSER -> Icons.Default.ZoomIn
                            FramingDirection.BACK -> Icons.Default.ZoomOut
                            FramingDirection.STEADY -> Icons.Default.CenterFocusStrong
                            FramingDirection.OPTIMAL -> Icons.Default.CheckCircle
                            FramingDirection.NONE -> Icons.Default.AutoAwesome
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = "Framing cue",
                            tint = if (guidance.direction == FramingDirection.OPTIMAL) LumoraYellow else LumoraWhite,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = guidance.instructionText,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = if (guidance.direction == FramingDirection.OPTIMAL) LumoraYellow else LumoraWhite,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        val recZoom = guidance.suggestedZoom
                        if (recZoom != null) {
                            Spacer(modifier = Modifier.width(10.dp))
                            Surface(
                                color = LumoraYellow,
                                shape = CircleShape,
                                modifier = Modifier
                                    .clickable { onApplySuggestedZoom(recZoom) }
                                    .testTag("apply_suggested_zoom_button")
                            ) {
                                Text(
                                    text = "${recZoom}x",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = LumoraBlack,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (guidance.phase != AiAssistantPhase.IDLE) {
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { guidance.steadinessScore },
                modifier = Modifier
                    .width(130.dp)
                    .height(3.dp),
                color = if (guidance.steadinessScore >= 0.78f) LumoraYellow else Color.White.copy(alpha = 0.7f),
                trackColor = Color.White.copy(alpha = 0.2f)
            )
        }
    }
}
