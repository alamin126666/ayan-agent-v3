package com.ayan.agent.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Clean Material 3 expandable Thinking card.
 * - Automatically expands smoothly while [isThinkingActive] is true (unless manually closed by user).
 * - Automatically collapses smoothly as soon as [isThinkingActive] finishes (transitions true -> false).
 * - Shows 100% of full thinking steps cleanly when expanded, and can be toggled anytime via the header.
 */
@Composable
fun AgentThinkingShellCard(
    thinkingText: String,
    isStreaming: Boolean,
    isThinkingActive: Boolean = isStreaming,
    initiallyExpanded: Boolean = isStreaming || isThinkingActive,
    keyHint: Any = thinkingText.hashCode(),
    modifier: Modifier = Modifier
) {
    if (thinkingText.isBlank()) return
    val context = LocalContext.current
    var userOverride by remember(keyHint) { mutableStateOf<Boolean?>(null) }
    var expanded by remember(keyHint) { mutableStateOf(initiallyExpanded) }
    var wasThinkingActive by remember(keyHint) { mutableStateOf(isThinkingActive) }
    var copiedThinking by remember(keyHint) { mutableStateOf(false) }

    LaunchedEffect(isThinkingActive) {
        if (isThinkingActive) {
            if (userOverride == null) {
                expanded = true
            }
        } else if (wasThinkingActive) {
            userOverride = null
            expanded = false
        }
        wasThinkingActive = isThinkingActive
    }

    LaunchedEffect(copiedThinking) {
        if (copiedThinking) {
            delay(1500)
            copiedThinking = false
        }
    }

    val lineCount = remember(thinkingText) { thinkingText.lines().size }
    val charCountLabel = remember(thinkingText.length) {
        if (thinkingText.length >= 1000) {
            String.format(java.util.Locale.US, "%.1fk chars", thinkingText.length / 1000f)
        } else {
            "${thinkingText.length} chars"
        }
    }
    val lastPreviewLine = remember(thinkingText) {
        thinkingText.lineSequence()
            .map { it.trim() }
            .lastOrNull { it.isNotEmpty() }
            .orEmpty()
    }

    val borderColor by animateColorAsState(
        targetValue = when {
            isThinkingActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            expanded -> MaterialTheme.colorScheme.primary.copy(alpha = 0.36f)
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        },
        animationSpec = tween(220),
        label = "thinkingCardBorder"
    )
    val containerBg by animateColorAsState(
        targetValue = if (isThinkingActive) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = tween(220),
        label = "thinkingCardBg"
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = 0.85f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            .testTag("chat_thinking_shell_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            DisableSelection {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable {
                            val next = !expanded
                            expanded = next
                            userOverride = next
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("chat_thinking_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isThinkingActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isThinkingActive) {
                            ThinkingWaveDots()
                        } else {
                            Icon(
                                imageVector = Icons.Default.Psychology,
                                contentDescription = "Thinking",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "চিন্তাভাবনা (Thinking)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isThinkingActive) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                } else {
                                    Color(0xFF16A34A).copy(alpha = 0.14f)
                                }
                            ) {
                                Text(
                                    text = if (isThinkingActive) "চলছে…" else "সম্পন্ন",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (isThinkingActive) MaterialTheme.colorScheme.primary else Color(0xFF16A34A),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = if (!expanded && lastPreviewLine.isNotBlank()) {
                                "$lineCount lines • $charCountLabel — $lastPreviewLine"
                            } else {
                                "$lineCount lines • $charCountLabel • ট্যাপ করে ${if (expanded) "বন্ধ করুন" else "সম্পূর্ণ দেখুন"}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Collapse thinking" else "Expand thinking",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(180)) + expandVertically(
                    animationSpec = spring(
                        dampingRatio = 0.85f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ),
                exit = fadeOut(tween(150)) + shrinkVertically(
                    animationSpec = spring(
                        dampingRatio = 0.88f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            ) {
                val contentScroll = rememberScrollState()
                LaunchedEffect(thinkingText.length, isThinkingActive, expanded) {
                    if (isThinkingActive && expanded) {
                        contentScroll.scrollTo(contentScroll.maxValue)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    DisableSelection {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isThinkingActive) "লাইভ থিংকিং চলছে…" else "সম্পূর্ণ থিংকিং ধাপসমূহ",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.8f),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("Thinking Process", thinkingText))
                                        copiedThinking = true
                                    }
                                    .testTag("chat_thinking_copy")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Icon(
                                        imageVector = if (copiedThinking) Icons.Default.Check else Icons.Default.ContentCopy,
                                        contentDescription = "Copy thinking",
                                        tint = if (copiedThinking) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = if (copiedThinking) "Copied" else "Copy",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (copiedThinking) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.48f),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp, max = 560.dp)
                            .testTag("chat_thinking_console")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(contentScroll)
                                .padding(12.dp)
                        ) {
                            SelectionContainer {
                                Text(
                                    text = thinkingText,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 12.5.sp,
                                        lineHeight = 19.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
