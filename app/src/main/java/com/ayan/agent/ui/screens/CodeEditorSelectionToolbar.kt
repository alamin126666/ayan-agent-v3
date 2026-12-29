package com.ayan.agent.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.filled.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.filled.ManageSearch
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ControlPointDuplicate
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlin.math.roundToInt

/**
 * Holds the live anchor rect & callbacks supplied by Compose when a user long-presses
 * or selects text inside the code editor's BasicTextField.
 */
class CodeSelectionMenuState {
    var visible by mutableStateOf(false)
        internal set
    var anchorRect by mutableStateOf(Rect.Zero)
        internal set
    var onCopyRequested by mutableStateOf<(() -> Unit)?>(null)
        internal set
    var onPasteRequested by mutableStateOf<(() -> Unit)?>(null)
        internal set
    var onCutRequested by mutableStateOf<(() -> Unit)?>(null)
        internal set
    var onSelectAllRequested by mutableStateOf<(() -> Unit)?>(null)
        internal set

    fun hide() {
        visible = false
    }
}

/**
 * Custom [TextToolbar] replacing the plain Android Copy/Cut/Paste popup with a
 * VS Code–style developer selection toolbar on long-press / text selection.
 */
class CodeCustomTextToolbar(
    val menuState: CodeSelectionMenuState
) : TextToolbar {
    override val status: TextToolbarStatus
        get() = if (menuState.visible) TextToolbarStatus.Shown else TextToolbarStatus.Hidden

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) {
        menuState.anchorRect = rect
        menuState.onCopyRequested = onCopyRequested
        menuState.onPasteRequested = onPasteRequested
        menuState.onCutRequested = onCutRequested
        menuState.onSelectAllRequested = onSelectAllRequested
        menuState.visible = true
    }

    override fun hide() {
        menuState.visible = false
    }
}

private class SelectionPopupPositionProvider(
    private val anchorRect: Rect,
    private val verticalMarginPx: Int
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val anchorLeft = anchorBounds.left + anchorRect.left.roundToInt()
        val anchorRight = anchorBounds.left + anchorRect.right.roundToInt()
        val anchorTop = anchorBounds.top + anchorRect.top.roundToInt()
        val anchorBottom = anchorBounds.top + anchorRect.bottom.roundToInt()

        val centerX = (anchorLeft + anchorRight) / 2
        val desiredX = centerX - (popupContentSize.width / 2)
        val safeX = desiredX.coerceIn(
            minimumValue = 16,
            maximumValue = (windowSize.width - popupContentSize.width - 16).coerceAtLeast(16)
        )

        val aboveY = anchorTop - popupContentSize.height - verticalMarginPx
        val belowY = anchorBottom + verticalMarginPx
        val safeY = when {
            aboveY >= 24 -> aboveY
            belowY + popupContentSize.height <= windowSize.height - 24 -> belowY
            else -> aboveY.coerceAtLeast(24)
        }
        return IntOffset(safeX, safeY)
    }
}

/**
 * Floating custom native-style selection action bar shown directly above/below
 * long-pressed or selected code. Horizontally scrollable so it fits small/low-DPI phones.
 */
@Composable
fun CodeFloatingSelectionToolbarHost(
    menuState: CodeSelectionMenuState,
    palette: CodePalette,
    selectionLength: Int,
    onFallbackCopy: () -> Unit,
    onFallbackCut: () -> Unit,
    onFallbackPaste: () -> Unit,
    onFallbackSelectAll: () -> Unit,
    onFindSelected: () -> Unit,
    onReplaceSelected: () -> Unit,
    onWorkspaceSearchSelected: () -> Unit,
    onToggleComment: () -> Unit,
    onDuplicate: () -> Unit,
    onIndent: () -> Unit,
    onOutdent: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit
) {
    if (!menuState.visible) return

    val positionProvider = remember(menuState.anchorRect) {
        SelectionPopupPositionProvider(anchorRect = menuState.anchorRect, verticalMarginPx = 22)
    }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = { menuState.hide() },
        properties = PopupProperties(
            focusable = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        AnimatedVisibility(
            visible = menuState.visible,
            enter = scaleIn(
                spring(dampingRatio = 0.8f, stiffness = 480f),
                initialScale = 0.92f,
                transformOrigin = TransformOrigin(0.5f, 1f)
            ) + fadeIn(),
            exit = scaleOut(targetScale = 0.92f) + fadeOut()
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.tabBarBg,
                tonalElevation = 8.dp,
                modifier = Modifier
                    .widthIn(max = 344.dp)
                    .shadow(elevation = 10.dp, shape = RoundedCornerShape(14.dp))
                    .border(1.dp, palette.statusBarBg.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .testTag("editor_floating_selection_toolbar")
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (selectionLength > 0 || menuState.onCopyRequested != null) {
                        FloatingActionBtn(
                            icon = Icons.Default.ContentCopy,
                            label = "Copy",
                            palette = palette,
                            accented = selectionLength > 0,
                            testTag = "sel_action_copy"
                        ) {
                            menuState.onCopyRequested?.invoke() ?: onFallbackCopy()
                            menuState.hide()
                        }
                    }
                    if (selectionLength > 0 || menuState.onCutRequested != null) {
                        FloatingActionBtn(
                            icon = Icons.Default.ContentCut,
                            label = "Cut",
                            palette = palette,
                            accented = false,
                            testTag = "sel_action_cut"
                        ) {
                            menuState.onCutRequested?.invoke() ?: onFallbackCut()
                            menuState.hide()
                        }
                    }
                    FloatingActionBtn(
                        icon = Icons.Default.ContentPaste,
                        label = "Paste",
                        palette = palette,
                        accented = false,
                        testTag = "sel_action_paste"
                    ) {
                        menuState.onPasteRequested?.invoke() ?: onFallbackPaste()
                        menuState.hide()
                    }
                    FloatingActionBtn(
                        icon = Icons.Default.SelectAll,
                        label = "All",
                        palette = palette,
                        accented = false,
                        testTag = "sel_action_select_all"
                    ) {
                        menuState.onSelectAllRequested?.invoke() ?: onFallbackSelectAll()
                    }

                    FloatingToolbarDivider(palette)

                    FloatingActionBtn(
                        icon = Icons.Default.Search,
                        label = "Find",
                        palette = palette,
                        accented = true,
                        testTag = "sel_action_find"
                    ) {
                        onFindSelected()
                        menuState.hide()
                    }
                    FloatingActionBtn(
                        icon = Icons.Default.FindReplace,
                        label = "Replace",
                        palette = palette,
                        accented = false,
                        testTag = "sel_action_replace"
                    ) {
                        onReplaceSelected()
                        menuState.hide()
                    }
                    FloatingActionBtn(
                        icon = Icons.AutoMirrored.Filled.ManageSearch,
                        label = "Global",
                        palette = palette,
                        accented = false,
                        testTag = "sel_action_ws_search"
                    ) {
                        onWorkspaceSearchSelected()
                        menuState.hide()
                    }

                    FloatingToolbarDivider(palette)

                    FloatingActionBtn(
                        icon = Icons.Default.Code,
                        label = "//",
                        palette = palette,
                        accented = false,
                        testTag = "sel_action_comment"
                    ) {
                        onToggleComment()
                        menuState.hide()
                    }
                    FloatingActionBtn(
                        icon = Icons.Default.ControlPointDuplicate,
                        label = "Dup",
                        palette = palette,
                        accented = false,
                        testTag = "sel_action_duplicate"
                    ) {
                        onDuplicate()
                        menuState.hide()
                    }
                    FloatingActionBtn(
                        icon = Icons.AutoMirrored.Filled.FormatIndentDecrease,
                        label = "Out",
                        palette = palette,
                        accented = false,
                        testTag = "sel_action_outdent"
                    ) {
                        onOutdent()
                    }
                    FloatingActionBtn(
                        icon = Icons.AutoMirrored.Filled.FormatIndentIncrease,
                        label = "In",
                        palette = palette,
                        accented = false,
                        testTag = "sel_action_indent"
                    ) {
                        onIndent()
                    }

                    FloatingToolbarDivider(palette)

                    FloatingActionBtn(
                        icon = Icons.AutoMirrored.Filled.Undo,
                        label = "Undo",
                        palette = palette,
                        accented = false,
                        testTag = "sel_action_undo"
                    ) {
                        onUndo()
                    }
                    FloatingActionBtn(
                        icon = Icons.AutoMirrored.Filled.Redo,
                        label = "Redo",
                        palette = palette,
                        accented = false,
                        testTag = "sel_action_redo"
                    ) {
                        onRedo()
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingToolbarDivider(palette: CodePalette) {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(24.dp)
            .background(palette.divider)
    )
}

@Composable
private fun FloatingActionBtn(
    icon: ImageVector,
    label: String,
    palette: CodePalette,
    accented: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (accented) palette.statusBarBg.copy(alpha = 0.2f) else palette.sidebarBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (accented) palette.statusBarBg else palette.text,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = if (accented) FontWeight.Bold else FontWeight.Medium,
            color = if (accented) palette.statusBarBg else palette.text,
            maxLines = 1
        )
    }
}
