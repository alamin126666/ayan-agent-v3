package com.ayan.agent.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class CommandIconKind {
    READ_FILE,
    WRITE_FILE,
    EDIT_FILE,
    DELETE_FILE,
    SEARCH,
    LIST_FOLDER,
    WEB_SEARCH,
    BROWSER,
    GITHUB,
    BACKUP,
    TERMINAL_CMD,
    TODO,
    SKILL,
    ASK_USER,
    GENERIC
}

enum class CommandVisualStatus {
    RUNNING,
    SUCCESS,
    FAILED
}

fun classifyCommandIconKind(toolName: String, title: String = ""): CommandIconKind {
    val n = toolName.trim().lowercase()
    val t = title.trim().lowercase()
    return when {
        n.contains("restore_backup") || n.contains("backup_source") ||
            n.contains("list_backups") || n.contains("read_backup") -> CommandIconKind.BACKUP
        n.startsWith("github_") -> CommandIconKind.GITHUB
        n.startsWith("browser_") -> CommandIconKind.BROWSER
        n == "web_search" || n == "web_fetch" -> CommandIconKind.WEB_SEARCH
        n == "read_file" -> CommandIconKind.READ_FILE
        n == "write_file" -> CommandIconKind.WRITE_FILE
        n == "edit_file" -> CommandIconKind.EDIT_FILE
        n == "delete_file" -> CommandIconKind.DELETE_FILE
        n == "search_files" || n == "glob_files" || n == "glob" -> CommandIconKind.SEARCH
        n == "list_files" -> CommandIconKind.LIST_FOLDER
        n == "todo_write" -> CommandIconKind.TODO
        n == "read_skill" || n == "read_skills" -> CommandIconKind.SKILL
        n == "ask_user" -> CommandIconKind.ASK_USER
        n == "run_command" || t.contains("command") || t.contains("apktool") || t.contains("gradle") -> CommandIconKind.TERMINAL_CMD
        else -> CommandIconKind.GENERIC
    }
}

/**
 * Distinct 60fps hardware-accelerated animated command icon per tool category,
 * giving smooth Lottie-style motion when running and clean M3 status badges on completion.
 */
@Composable
fun AnimatedCommandIcon(
    toolName: String,
    title: String = "",
    status: CommandVisualStatus,
    containerSize: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    val kind = classifyCommandIconKind(toolName, title)
    val accent = when (status) {
        CommandVisualStatus.RUNNING -> when (kind) {
            CommandIconKind.READ_FILE -> Color(0xFF38BDF8)
            CommandIconKind.WRITE_FILE -> Color(0xFF34D399)
            CommandIconKind.EDIT_FILE -> Color(0xFFA78BFA)
            CommandIconKind.DELETE_FILE -> Color(0xFFF87171)
            CommandIconKind.SEARCH -> Color(0xFFFBBF24)
            CommandIconKind.LIST_FOLDER -> Color(0xFF60A5FA)
            CommandIconKind.WEB_SEARCH -> Color(0xFF2DD4BF)
            CommandIconKind.BROWSER -> Color(0xFF4ADE80)
            CommandIconKind.GITHUB -> Color(0xFFC084FC)
            CommandIconKind.BACKUP -> Color(0xFFF59E0B)
            CommandIconKind.TERMINAL_CMD -> Color(0xFF818CF8)
            CommandIconKind.TODO -> Color(0xFF22D3EE)
            CommandIconKind.SKILL -> Color(0xFFD97757)
            CommandIconKind.ASK_USER -> Color(0xFFF472B6)
            CommandIconKind.GENERIC -> MaterialTheme.colorScheme.primary
        }
        CommandVisualStatus.SUCCESS -> MaterialTheme.colorScheme.primary
        CommandVisualStatus.FAILED -> MaterialTheme.colorScheme.error
    }

    val boxBg = when (status) {
        CommandVisualStatus.RUNNING -> accent.copy(alpha = 0.14f)
        CommandVisualStatus.SUCCESS -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
        CommandVisualStatus.FAILED -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
    }
    val boxBorder = accent.copy(alpha = if (status == CommandVisualStatus.RUNNING) 0.45f else 0.28f)

    val popScale by animateFloatAsState(
        targetValue = if (status == CommandVisualStatus.RUNNING) 1f else 0.98f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "cmdIconPop"
    )

    Box(
        modifier = modifier
            .size(containerSize)
            .graphicsLayer {
                scaleX = popScale
                scaleY = popScale
            }
            .clip(RoundedCornerShape(11.dp))
            .background(boxBg)
            .border(1.dp, boxBorder, RoundedCornerShape(11.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (status == CommandVisualStatus.RUNNING) {
            RunningVectorGlyph(kind = kind, accent = accent, iconSize = containerSize * 0.58f)
        } else if (status == CommandVisualStatus.FAILED) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Command failed",
                tint = accent,
                modifier = Modifier.size(containerSize * 0.52f)
            )
        } else {
            CompletedGlyphWithBadge(kind = kind, accent = accent, iconSize = containerSize * 0.54f)
        }
    }
}

@Composable
private fun RunningVectorGlyph(
    kind: CommandIconKind,
    accent: Color,
    iconSize: Dp
) {
    val infinite = rememberInfiniteTransition(label = "cmdMotion_${kind.name}")
    val linear by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "linear"
    )
    val bounce by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 820, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bounce"
    )

    Canvas(modifier = Modifier.size(iconSize)) {
        val w = size.width
        val h = size.height
        val strokeW = (w * 0.11f).coerceAtLeast(1.8f)

        when (kind) {
            CommandIconKind.READ_FILE -> {
                // Page outline + animated scanning beam down the lines
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(w * 0.18f, h * 0.08f),
                    size = Size(w * 0.64f, h * 0.84f),
                    cornerRadius = CornerRadius(w * 0.1f, w * 0.1f),
                    style = Stroke(width = strokeW)
                )
                val lineOffsets = listOf(0.32f, 0.52f, 0.72f)
                lineOffsets.forEachIndexed { idx, fracY ->
                    val alpha = if (((linear * 3f).toInt() % 3) == idx) 1f else 0.35f
                    drawLine(
                        color = accent.copy(alpha = alpha),
                        start = Offset(w * 0.31f, h * fracY),
                        end = Offset(w * (0.69f - idx * 0.06f), h * fracY),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                }
                val scanY = h * (0.20f + 0.60f * bounce)
                drawLine(
                    color = accent,
                    start = Offset(w * 0.14f, scanY),
                    end = Offset(w * 0.86f, scanY),
                    strokeWidth = strokeW * 0.9f,
                    cap = StrokeCap.Round
                )
            }

            CommandIconKind.WRITE_FILE -> {
                // Document + oscillating pen nib sketching a glowing line
                drawRoundRect(
                    color = accent.copy(alpha = 0.55f),
                    topLeft = Offset(w * 0.16f, h * 0.14f),
                    size = Size(w * 0.58f, h * 0.76f),
                    cornerRadius = CornerRadius(w * 0.1f, w * 0.1f),
                    style = Stroke(width = strokeW)
                )
                val drawLen = 0.25f + 0.34f * bounce
                drawLine(
                    color = accent,
                    start = Offset(w * 0.27f, h * 0.66f),
                    end = Offset(w * (0.27f + drawLen), h * 0.66f),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
                val penX = w * (0.48f + 0.28f * bounce)
                val penY = h * (0.58f - 0.12f * sin(linear * 2f * PI.toFloat()))
                drawLine(
                    color = accent,
                    start = Offset(penX, penY),
                    end = Offset(penX + w * 0.22f, penY - h * 0.34f),
                    strokeWidth = strokeW * 1.25f,
                    cap = StrokeCap.Round
                )
            }

            CommandIconKind.EDIT_FILE -> {
                // Left/right code chevrons breathing + pulsing diff bar
                val spread = w * (0.06f * bounce)
                val left = Path().apply {
                    moveTo(w * 0.36f - spread, h * 0.26f)
                    lineTo(w * 0.14f - spread * 0.4f, h * 0.50f)
                    lineTo(w * 0.36f - spread, h * 0.74f)
                }
                val right = Path().apply {
                    moveTo(w * 0.64f + spread, h * 0.26f)
                    lineTo(w * 0.86f + spread * 0.4f, h * 0.50f)
                    lineTo(w * 0.64f + spread, h * 0.74f)
                }
                drawPath(left, color = accent, style = Stroke(strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(right, color = accent, style = Stroke(strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawLine(
                    color = accent.copy(alpha = 0.4f + 0.6f * bounce),
                    start = Offset(w * 0.56f, h * 0.20f),
                    end = Offset(w * 0.44f, h * 0.80f),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
            }

            CommandIconKind.DELETE_FILE -> {
                val pulseRadius = w * (0.22f + 0.18f * bounce)
                drawCircle(
                    color = accent.copy(alpha = 1f - bounce * 0.6f),
                    radius = pulseRadius,
                    style = Stroke(width = strokeW)
                )
                drawLine(
                    color = accent,
                    start = Offset(w * 0.30f, h * 0.30f),
                    end = Offset(w * 0.70f, h * 0.70f),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = accent,
                    start = Offset(w * 0.70f, h * 0.30f),
                    end = Offset(w * 0.30f, h * 0.70f),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
            }

            CommandIconKind.SEARCH -> {
                // Magnifying lens orbiting subtly like scanning files
                val angle = linear * 2f * PI.toFloat()
                val ox = cos(angle) * w * 0.08f
                val oy = sin(angle) * h * 0.08f
                val cx = w * 0.43f + ox
                val cy = h * 0.43f + oy
                drawCircle(
                    color = accent,
                    radius = w * 0.24f,
                    center = Offset(cx, cy),
                    style = Stroke(width = strokeW)
                )
                drawLine(
                    color = accent,
                    start = Offset(cx + w * 0.17f, cy + h * 0.17f),
                    end = Offset(w * 0.84f, h * 0.84f),
                    strokeWidth = strokeW * 1.15f,
                    cap = StrokeCap.Round
                )
            }

            CommandIconKind.LIST_FOLDER -> {
                // Folder silhouette + pulsing drawer lines
                val tabPath = Path().apply {
                    moveTo(w * 0.12f, h * 0.28f)
                    lineTo(w * 0.12f, h * 0.20f)
                    lineTo(w * 0.42f, h * 0.20f)
                    lineTo(w * 0.50f, h * 0.30f)
                    lineTo(w * 0.88f, h * 0.30f)
                    lineTo(w * 0.88f, h * 0.80f)
                    lineTo(w * 0.12f, h * 0.80f)
                    close()
                }
                drawPath(tabPath, color = accent, style = Stroke(strokeW, join = StrokeJoin.Round))
                val barW = w * (0.28f + 0.26f * bounce)
                drawLine(
                    color = accent,
                    start = Offset(w * 0.26f, h * 0.56f),
                    end = Offset(w * 0.26f + barW, h * 0.56f),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
            }

            CommandIconKind.WEB_SEARCH -> {
                // Globe + expanding sonar pulse ring
                drawCircle(
                    color = accent,
                    radius = w * 0.30f,
                    center = Offset(w * 0.5f, h * 0.5f),
                    style = Stroke(width = strokeW)
                )
                drawOval(
                    color = accent.copy(alpha = 0.72f),
                    topLeft = Offset(w * 0.36f, h * 0.20f),
                    size = Size(w * 0.28f, h * 0.60f),
                    style = Stroke(width = strokeW * 0.8f)
                )
                drawCircle(
                    color = accent.copy(alpha = (1f - linear).coerceIn(0f, 1f) * 0.85f),
                    radius = w * (0.30f + 0.18f * linear),
                    center = Offset(w * 0.5f, h * 0.5f),
                    style = Stroke(width = strokeW * 0.85f)
                )
            }

            CommandIconKind.BROWSER -> {
                // Chrome-like 3-arc wheel rotating smoothly + inner pulse dot
                rotate(degrees = linear * 360f, pivot = center) {
                    drawArc(
                        color = accent,
                        startAngle = 0f,
                        sweepAngle = 95f,
                        useCenter = false,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                        topLeft = Offset(w * 0.14f, h * 0.14f),
                        size = Size(w * 0.72f, h * 0.72f)
                    )
                    drawArc(
                        color = accent.copy(alpha = 0.7f),
                        startAngle = 120f,
                        sweepAngle = 95f,
                        useCenter = false,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                        topLeft = Offset(w * 0.14f, h * 0.14f),
                        size = Size(w * 0.72f, h * 0.72f)
                    )
                    drawArc(
                        color = accent.copy(alpha = 0.45f),
                        startAngle = 240f,
                        sweepAngle = 95f,
                        useCenter = false,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                        topLeft = Offset(w * 0.14f, h * 0.14f),
                        size = Size(w * 0.72f, h * 0.72f)
                    )
                }
                drawCircle(
                    color = accent,
                    radius = w * (0.11f + 0.05f * bounce),
                    center = center
                )
            }

            CommandIconKind.GITHUB -> {
                // Branch nodes + animated flowing commit packet along curve
                drawLine(
                    color = accent.copy(alpha = 0.65f),
                    start = Offset(w * 0.30f, h * 0.22f),
                    end = Offset(w * 0.30f, h * 0.78f),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
                val branchPath = Path().apply {
                    moveTo(w * 0.30f, h * 0.62f)
                    cubicTo(w * 0.34f, h * 0.42f, w * 0.68f, h * 0.56f, w * 0.70f, h * 0.32f)
                }
                drawPath(branchPath, color = accent, style = Stroke(strokeW, cap = StrokeCap.Round))
                drawCircle(color = accent, radius = w * 0.10f, center = Offset(w * 0.30f, h * 0.22f))
                drawCircle(color = accent, radius = w * 0.10f, center = Offset(w * 0.30f, h * 0.78f))
                drawCircle(
                    color = accent,
                    radius = w * (0.10f + 0.05f * bounce),
                    center = Offset(w * 0.70f, h * 0.30f)
                )
            }

            CommandIconKind.BACKUP -> {
                // Rewind/history circular sweep rotating counter-clockwise + shield dot
                rotate(degrees = -linear * 360f, pivot = center) {
                    drawArc(
                        color = accent,
                        startAngle = 25f,
                        sweepAngle = 270f,
                        useCenter = false,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                        topLeft = Offset(w * 0.16f, h * 0.16f),
                        size = Size(w * 0.68f, h * 0.68f)
                    )
                }
                drawCircle(
                    color = accent,
                    radius = w * (0.12f + 0.06f * bounce),
                    center = center
                )
            }

            CommandIconKind.TERMINAL_CMD -> {
                // >_ with blinking terminal cursor block
                val chevron = Path().apply {
                    moveTo(w * 0.18f, h * 0.28f)
                    lineTo(w * 0.44f, h * 0.50f)
                    lineTo(w * 0.18f, h * 0.72f)
                }
                drawPath(chevron, color = accent, style = Stroke(strokeW * 1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                val cursorAlpha = if (bounce > 0.35f) 1f else 0.18f
                drawLine(
                    color = accent.copy(alpha = cursorAlpha),
                    start = Offset(w * 0.52f, h * 0.70f),
                    end = Offset(w * 0.84f, h * 0.70f),
                    strokeWidth = strokeW * 1.25f,
                    cap = StrokeCap.Round
                )
            }

            CommandIconKind.TODO -> {
                // Three checklist rows animating progressively
                val activeRow = (linear * 3f).toInt() % 3
                listOf(0.26f, 0.50f, 0.74f).forEachIndexed { idx, y ->
                    val filled = idx <= activeRow
                    drawCircle(
                        color = accent.copy(alpha = if (filled) 1f else 0.35f),
                        radius = w * 0.07f,
                        center = Offset(w * 0.22f, h * y)
                    )
                    drawLine(
                        color = accent.copy(alpha = if (filled) 0.95f else 0.35f),
                        start = Offset(w * 0.38f, h * y),
                        end = Offset(w * 0.84f, h * y),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                }
            }

            CommandIconKind.SKILL -> {
                // 4-point sparkle pulsing + orbiting companion star
                val scale = 0.72f + 0.28f * bounce
                val s = w * 0.34f * scale
                val cx = w * 0.46f
                val cy = h * 0.52f
                val star = Path().apply {
                    moveTo(cx, cy - s)
                    quadraticTo(cx, cy, cx + s, cy)
                    quadraticTo(cx, cy, cx, cy + s)
                    quadraticTo(cx, cy, cx - s, cy)
                    quadraticTo(cx, cy, cx, cy - s)
                    close()
                }
                drawPath(star, color = accent)
                drawCircle(
                    color = accent.copy(alpha = 0.85f),
                    radius = w * (0.06f + 0.04f * (1f - bounce)),
                    center = Offset(w * 0.78f, h * 0.24f)
                )
            }

            CommandIconKind.ASK_USER -> {
                // Chat bubble + 3 bouncing dots
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(w * 0.14f, h * 0.20f),
                    size = Size(w * 0.72f, h * 0.54f),
                    cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
                    style = Stroke(width = strokeW)
                )
                listOf(0.34f, 0.50f, 0.66f).forEachIndexed { i, x ->
                    val phase = ((linear + i * 0.25f) % 1f)
                    val dy = sin(phase * 2f * PI.toFloat()) * h * 0.06f
                    drawCircle(
                        color = accent,
                        radius = w * 0.055f,
                        center = Offset(w * x, h * 0.47f - dy)
                    )
                }
            }

            CommandIconKind.GENERIC -> {
                rotate(degrees = linear * 360f, pivot = center) {
                    drawArc(
                        color = accent,
                        startAngle = 0f,
                        sweepAngle = 240f,
                        useCenter = false,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                        topLeft = Offset(w * 0.16f, h * 0.16f),
                        size = Size(w * 0.68f, h * 0.68f)
                    )
                }
                drawCircle(
                    color = accent,
                    radius = w * (0.10f + 0.05f * bounce),
                    center = center
                )
            }
        }
    }
}

@Composable
private fun CompletedGlyphWithBadge(
    kind: CommandIconKind,
    accent: Color,
    iconSize: Dp
) {
    Box(
        modifier = Modifier.size(iconSize),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.Check,
            contentDescription = "${kind.name} complete",
            tint = accent,
            modifier = Modifier.size(iconSize * 0.88f)
        )
    }
}
