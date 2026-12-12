package com.example.controller.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class VirtualKeySpec(
    val label: String,
    val key: String,
    val code: String,
    val keyCode: Int,
    val shiftLabel: String = label,
    val shiftKey: String = key,
    val weight: Float = 1f,
    val accent: Boolean = false
)

private enum class KeyboardTab {
    QWERTY,
    FN_GAME
}

@Composable
fun VirtualKeyboardOverlay(
    accentColor: Color,
    hapticsEnabled: Boolean,
    onTriggerHaptic: () -> Unit,
    onKeyEvent: (isDown: Boolean, key: String, code: String, keyCode: Int, shift: Boolean, ctrl: Boolean, alt: Boolean, meta: Boolean) -> Unit,
    onKeyCombo: (keys: List<VirtualKeySpec>) -> Unit,
    onSendText: (text: String, pressEnter: Boolean) -> Unit,
    onReleaseAllKeys: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableStateOf(KeyboardTab.QWERTY) }
    var showTypeBar by remember { mutableStateOf(false) }
    var textInput by remember { mutableStateOf("") }

    var shiftLatched by remember { mutableStateOf(false) }
    var ctrlLatched by remember { mutableStateOf(false) }
    var altLatched by remember { mutableStateOf(false) }

    var shiftHeld by remember { mutableStateOf(false) }
    var ctrlHeld by remember { mutableStateOf(false) }
    var altHeld by remember { mutableStateOf(false) }

    val isShiftActive = shiftLatched || shiftHeld
    val isCtrlActive = ctrlLatched || ctrlHeld
    val isAltActive = altLatched || altHeld

    val latestShift by rememberUpdatedState(isShiftActive)
    val latestCtrl by rememberUpdatedState(isCtrlActive)
    val latestAlt by rememberUpdatedState(isAltActive)

    DisposableEffect(Unit) {
        onDispose {
            onReleaseAllKeys()
        }
    }

    fun dispatchNormalKey(spec: VirtualKeySpec, isDown: Boolean) {
        val effShift = latestShift
        val effCtrl = latestCtrl
        val effAlt = latestAlt
        val actualKey = if (effShift) spec.shiftKey else spec.key
        onKeyEvent(isDown, actualKey, spec.code, spec.keyCode, effShift, effCtrl, effAlt, false)
        if (!isDown) {
            // Auto-release one-shot latched modifiers after key completes
            if (shiftLatched && !shiftHeld) {
                shiftLatched = false
                onKeyEvent(false, "Shift", "ShiftLeft", 16, false, ctrlHeld || ctrlLatched, altHeld || altLatched, false)
            }
            if (ctrlLatched && !ctrlHeld) {
                ctrlLatched = false
                onKeyEvent(false, "Control", "ControlLeft", 17, shiftHeld || shiftLatched, false, altHeld || altLatched, false)
            }
            if (altLatched && !altHeld) {
                altLatched = false
                onKeyEvent(false, "Alt", "AltLeft", 18, shiftHeld || shiftLatched, ctrlHeld || ctrlLatched, false, false)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xEA0D121A),
            border = BorderStroke(1.dp, Color(0xFF2D3748)),
            modifier = Modifier
                .widthIn(max = 880.dp)
                .fillMaxWidth()
                .testTag("virtual_keyboard_overlay")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Top Toolbar: Mode tabs, Quick Text bar toggle, Close button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Keyboard,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        ToolbarPill(
                            label = "QWERTY",
                            selected = activeTab == KeyboardTab.QWERTY,
                            accentColor = accentColor,
                            onClick = { activeTab = KeyboardTab.QWERTY },
                            testTag = "kb_tab_qwerty"
                        )
                        ToolbarPill(
                            label = "FN / GAME",
                            selected = activeTab == KeyboardTab.FN_GAME,
                            accentColor = accentColor,
                            onClick = { activeTab = KeyboardTab.FN_GAME },
                            testTag = "kb_tab_fn"
                        )
                        ToolbarPill(
                            label = "Type Text",
                            selected = showTypeBar,
                            accentColor = accentColor,
                            onClick = { showTypeBar = !showTypeBar },
                            testTag = "kb_toggle_text_bar"
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ToolbarActionChip(
                            label = "ESC",
                            onClick = {
                                if (hapticsEnabled) onTriggerHaptic()
                                onKeyCombo(listOf(KEY_ESC))
                            }
                        )
                        ToolbarActionChip(
                            label = "ALT+TAB",
                            onClick = {
                                if (hapticsEnabled) onTriggerHaptic()
                                onKeyCombo(listOf(KEY_ALT, KEY_TAB))
                            }
                        )
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF1F2937))
                                .border(1.dp, Color(0xFF374151), RoundedCornerShape(8.dp))
                                .clickable { onDismiss() }
                                .testTag("keyboard_close_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close Keyboard",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Optional Quick Text / System IME Bar (type passwords, emails, or chat into stream)
                AnimatedVisibility(visible = showTypeBar) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF161E2B), RoundedCornerShape(10.dp))
                            .border(1.dp, Color(0xFF334155), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (textInput.isEmpty()) {
                                Text(
                                    text = "Type or paste text to send to game / login...",
                                    color = Color(0xFF64748B),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = textInput,
                                onValueChange = { textInput = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                cursorBrush = SolidColor(accentColor),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(
                                    onSend = {
                                        if (textInput.isNotEmpty()) {
                                            onSendText(textInput, true)
                                            textInput = ""
                                        }
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("kb_text_input")
                            )
                        }

                        Button(
                            onClick = {
                                if (textInput.isNotEmpty()) {
                                    if (hapticsEnabled) onTriggerHaptic()
                                    onSendText(textInput, false)
                                    textInput = ""
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .height(30.dp)
                                .testTag("kb_send_text_button")
                        ) {
                            Text("Type", fontSize = 11.sp, color = Color.White)
                        }

                        Button(
                            onClick = {
                                if (hapticsEnabled) onTriggerHaptic()
                                onSendText(textInput, true)
                                textInput = ""
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .height(30.dp)
                                .testTag("kb_send_enter_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Send,
                                contentDescription = "Send with Enter",
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Send ↵", fontSize = 11.sp, color = Color.White)
                        }
                    }
                }

                if (activeTab == KeyboardTab.QWERTY) {
                    // Row 1: ESC, 1..0, -, =, Backspace
                    KeyRow(height = 34.dp) {
                        QWERTY_ROW_1.forEach { spec ->
                            VirtualKeyCap(
                                label = if (isShiftActive) spec.shiftLabel else spec.label,
                                weight = spec.weight,
                                accentColor = accentColor,
                                isAccent = spec.accent,
                                hapticsEnabled = hapticsEnabled,
                                onTriggerHaptic = onTriggerHaptic,
                                onPressChange = { isDown -> dispatchNormalKey(spec, isDown) }
                            )
                        }
                    }

                    // Row 2: TAB, Q..P, [, ]
                    KeyRow(height = 34.dp) {
                        QWERTY_ROW_2.forEach { spec ->
                            VirtualKeyCap(
                                label = if (isShiftActive) spec.shiftLabel else spec.label,
                                weight = spec.weight,
                                accentColor = accentColor,
                                isAccent = spec.accent,
                                hapticsEnabled = hapticsEnabled,
                                onTriggerHaptic = onTriggerHaptic,
                                onPressChange = { isDown -> dispatchNormalKey(spec, isDown) }
                            )
                        }
                    }

                    // Row 3: SHIFT, A..L, ;, ', ENTER
                    KeyRow(height = 34.dp) {
                        ModifierKeyCap(
                            label = "SHIFT",
                            weight = 1.6f,
                            isActive = isShiftActive,
                            accentColor = accentColor,
                            hapticsEnabled = hapticsEnabled,
                            onTriggerHaptic = onTriggerHaptic,
                            onPressChange = { isDown, wasQuickTap ->
                                if (isDown) {
                                    shiftHeld = true
                                    onKeyEvent(true, "Shift", "ShiftLeft", 16, true, latestCtrl, latestAlt, false)
                                } else {
                                    shiftHeld = false
                                    if (wasQuickTap) {
                                        shiftLatched = !shiftLatched
                                        if (!shiftLatched) {
                                            onKeyEvent(false, "Shift", "ShiftLeft", 16, false, latestCtrl, latestAlt, false)
                                        }
                                    } else {
                                        shiftLatched = false
                                        onKeyEvent(false, "Shift", "ShiftLeft", 16, false, latestCtrl, latestAlt, false)
                                    }
                                }
                            }
                        )
                        QWERTY_ROW_3_MIDDLE.forEach { spec ->
                            VirtualKeyCap(
                                label = if (isShiftActive) spec.shiftLabel else spec.label,
                                weight = spec.weight,
                                accentColor = accentColor,
                                isAccent = spec.accent,
                                hapticsEnabled = hapticsEnabled,
                                onTriggerHaptic = onTriggerHaptic,
                                onPressChange = { isDown -> dispatchNormalKey(spec, isDown) }
                            )
                        }
                        VirtualKeyCap(
                            label = "ENTER",
                            weight = 1.7f,
                            accentColor = accentColor,
                            isAccent = true,
                            hapticsEnabled = hapticsEnabled,
                            onTriggerHaptic = onTriggerHaptic,
                            onPressChange = { isDown -> dispatchNormalKey(KEY_ENTER, isDown) }
                        )
                    }

                    // Row 4: CTRL, Z..M, , . / ↑
                    KeyRow(height = 34.dp) {
                        ModifierKeyCap(
                            label = "CTRL",
                            weight = 1.4f,
                            isActive = isCtrlActive,
                            accentColor = accentColor,
                            hapticsEnabled = hapticsEnabled,
                            onTriggerHaptic = onTriggerHaptic,
                            onPressChange = { isDown, wasQuickTap ->
                                if (isDown) {
                                    ctrlHeld = true
                                    onKeyEvent(true, "Control", "ControlLeft", 17, latestShift, true, latestAlt, false)
                                } else {
                                    ctrlHeld = false
                                    if (wasQuickTap) {
                                        ctrlLatched = !ctrlLatched
                                        if (!ctrlLatched) {
                                            onKeyEvent(false, "Control", "ControlLeft", 17, latestShift, false, latestAlt, false)
                                        }
                                    } else {
                                        ctrlLatched = false
                                        onKeyEvent(false, "Control", "ControlLeft", 17, latestShift, false, latestAlt, false)
                                    }
                                }
                            }
                        )
                        QWERTY_ROW_4_MIDDLE.forEach { spec ->
                            VirtualKeyCap(
                                label = if (isShiftActive) spec.shiftLabel else spec.label,
                                weight = spec.weight,
                                accentColor = accentColor,
                                isAccent = spec.accent,
                                hapticsEnabled = hapticsEnabled,
                                onTriggerHaptic = onTriggerHaptic,
                                onPressChange = { isDown -> dispatchNormalKey(spec, isDown) }
                            )
                        }
                    }

                    // Row 5: ALT, WIN, SPACE, ←, ↓, →
                    KeyRow(height = 36.dp) {
                        ModifierKeyCap(
                            label = "ALT",
                            weight = 1.3f,
                            isActive = isAltActive,
                            accentColor = accentColor,
                            hapticsEnabled = hapticsEnabled,
                            onTriggerHaptic = onTriggerHaptic,
                            onPressChange = { isDown, wasQuickTap ->
                                if (isDown) {
                                    altHeld = true
                                    onKeyEvent(true, "Alt", "AltLeft", 18, latestShift, latestCtrl, true, false)
                                } else {
                                    altHeld = false
                                    if (wasQuickTap) {
                                        altLatched = !altLatched
                                        if (!altLatched) {
                                            onKeyEvent(false, "Alt", "AltLeft", 18, latestShift, latestCtrl, false, false)
                                        }
                                    } else {
                                        altLatched = false
                                        onKeyEvent(false, "Alt", "AltLeft", 18, latestShift, latestCtrl, false, false)
                                    }
                                }
                            }
                        )
                        VirtualKeyCap(
                            label = "WIN",
                            weight = 1.1f,
                            accentColor = accentColor,
                            isAccent = false,
                            hapticsEnabled = hapticsEnabled,
                            onTriggerHaptic = onTriggerHaptic,
                            onPressChange = { isDown ->
                                onKeyEvent(isDown, "Meta", "MetaLeft", 91, latestShift, latestCtrl, latestAlt, isDown)
                            }
                        )
                        VirtualKeyCap(
                            label = "SPACE",
                            weight = 5.4f,
                            accentColor = accentColor,
                            isAccent = false,
                            hapticsEnabled = hapticsEnabled,
                            onTriggerHaptic = onTriggerHaptic,
                            onPressChange = { isDown -> dispatchNormalKey(KEY_SPACE, isDown) }
                        )
                        VirtualKeyCap(
                            label = "←",
                            weight = 1.1f,
                            accentColor = accentColor,
                            isAccent = false,
                            hapticsEnabled = hapticsEnabled,
                            onTriggerHaptic = onTriggerHaptic,
                            onPressChange = { isDown -> dispatchNormalKey(KEY_ARROW_LEFT, isDown) }
                        )
                        VirtualKeyCap(
                            label = "↓",
                            weight = 1.1f,
                            accentColor = accentColor,
                            isAccent = false,
                            hapticsEnabled = hapticsEnabled,
                            onTriggerHaptic = onTriggerHaptic,
                            onPressChange = { isDown -> dispatchNormalKey(KEY_ARROW_DOWN, isDown) }
                        )
                        VirtualKeyCap(
                            label = "→",
                            weight = 1.1f,
                            accentColor = accentColor,
                            isAccent = false,
                            hapticsEnabled = hapticsEnabled,
                            onTriggerHaptic = onTriggerHaptic,
                            onPressChange = { isDown -> dispatchNormalKey(KEY_ARROW_RIGHT, isDown) }
                        )
                    }
                } else {
                    // FN / GAME TAB
                    // Row 1: F1 .. F12
                    KeyRow(height = 34.dp) {
                        FN_ROW_1.forEach { spec ->
                            VirtualKeyCap(
                                label = spec.label,
                                weight = 1f,
                                accentColor = accentColor,
                                isAccent = false,
                                hapticsEnabled = hapticsEnabled,
                                onTriggerHaptic = onTriggerHaptic,
                                onPressChange = { isDown -> dispatchNormalKey(spec, isDown) }
                            )
                        }
                    }

                    // Row 2: PC Shortcuts & Navigation keys
                    KeyRow(height = 34.dp) {
                        MacroKeyCap(
                            label = "ALT+F4",
                            weight = 1.3f,
                            accentColor = Color(0xFFEF4444),
                            hapticsEnabled = hapticsEnabled,
                            onTriggerHaptic = onTriggerHaptic,
                            onClick = { onKeyCombo(listOf(KEY_ALT, FN_ROW_1[3])) }
                        )
                        MacroKeyCap(
                            label = "CTRL+C",
                            weight = 1.2f,
                            accentColor = accentColor,
                            hapticsEnabled = hapticsEnabled,
                            onTriggerHaptic = onTriggerHaptic,
                            onClick = { onKeyCombo(listOf(KEY_CTRL, KEY_C)) }
                        )
                        MacroKeyCap(
                            label = "CTRL+V",
                            weight = 1.2f,
                            accentColor = accentColor,
                            hapticsEnabled = hapticsEnabled,
                            onTriggerHaptic = onTriggerHaptic,
                            onClick = { onKeyCombo(listOf(KEY_CTRL, KEY_V)) }
                        )
                        MacroKeyCap(
                            label = "CTRL+A",
                            weight = 1.2f,
                            accentColor = accentColor,
                            hapticsEnabled = hapticsEnabled,
                            onTriggerHaptic = onTriggerHaptic,
                            onClick = { onKeyCombo(listOf(KEY_CTRL, KEY_A)) }
                        )
                        FN_NAV_ROW.forEach { spec ->
                            VirtualKeyCap(
                                label = spec.label,
                                weight = 1f,
                                accentColor = accentColor,
                                isAccent = false,
                                hapticsEnabled = hapticsEnabled,
                                onTriggerHaptic = onTriggerHaptic,
                                onPressChange = { isDown -> dispatchNormalKey(spec, isDown) }
                            )
                        }
                    }

                    // Row 3: Gaming WASD top row (TAB, Q, W, E, R, I, M, BKSP)
                    KeyRow(height = 38.dp) {
                        GAME_ROW_1.forEach { spec ->
                            VirtualKeyCap(
                                label = spec.label,
                                weight = spec.weight,
                                accentColor = accentColor,
                                isAccent = spec.accent,
                                hapticsEnabled = hapticsEnabled,
                                onTriggerHaptic = onTriggerHaptic,
                                onPressChange = { isDown -> dispatchNormalKey(spec, isDown) }
                            )
                        }
                    }

                    // Row 4: Gaming WASD home row (SHIFT, A, S, D, F, G, SPACE, ENTER)
                    KeyRow(height = 38.dp) {
                        GAME_ROW_2.forEach { spec ->
                            VirtualKeyCap(
                                label = spec.label,
                                weight = spec.weight,
                                accentColor = accentColor,
                                isAccent = spec.accent,
                                hapticsEnabled = hapticsEnabled,
                                onTriggerHaptic = onTriggerHaptic,
                                onPressChange = { isDown -> dispatchNormalKey(spec, isDown) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyRow(
    height: Dp,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(height),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
private fun RowScope.VirtualKeyCap(
    label: String,
    weight: Float,
    accentColor: Color,
    isAccent: Boolean,
    hapticsEnabled: Boolean,
    onTriggerHaptic: () -> Unit,
    onPressChange: (Boolean) -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val latestOnPressChange by rememberUpdatedState(onPressChange)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)
    val latestTriggerHaptic by rememberUpdatedState(onTriggerHaptic)

    val bgColor = when {
        pressed -> accentColor.copy(alpha = 0.85f)
        isAccent -> accentColor.copy(alpha = 0.25f)
        else -> Color(0xFF1E2634)
    }
    val borderColor = when {
        pressed -> Color.White.copy(alpha = 0.85f)
        isAccent -> accentColor.copy(alpha = 0.65f)
        else -> Color(0xFF334155)
    }

    Box(
        modifier = Modifier
            .weight(weight)
            .height(38.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(7.dp))
            .pointerInput(label) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    if (latestHaptics) latestTriggerHaptic()
                    latestOnPressChange(true)
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        pressed = false
                        latestOnPressChange(false)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = if (label.length > 3) 10.sp else 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun RowScope.ModifierKeyCap(
    label: String,
    weight: Float,
    isActive: Boolean,
    accentColor: Color,
    hapticsEnabled: Boolean,
    onTriggerHaptic: () -> Unit,
    onPressChange: (isDown: Boolean, wasQuickTap: Boolean) -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val latestOnPressChange by rememberUpdatedState(onPressChange)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)
    val latestTriggerHaptic by rememberUpdatedState(onTriggerHaptic)

    val bgColor = when {
        pressed -> accentColor.copy(alpha = 0.9f)
        isActive -> accentColor.copy(alpha = 0.45f)
        else -> Color(0xFF1A2230)
    }
    val borderColor = if (isActive || pressed) accentColor else Color(0xFF334155)

    Box(
        modifier = Modifier
            .weight(weight)
            .height(38.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(bgColor)
            .border(if (isActive) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(7.dp))
            .pointerInput(label) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    val downTime = android.os.SystemClock.uptimeMillis()
                    pressed = true
                    if (latestHaptics) latestTriggerHaptic()
                    latestOnPressChange(true, false)
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        val elapsed = android.os.SystemClock.uptimeMillis() - downTime
                        pressed = false
                        latestOnPressChange(false, elapsed < 240L)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun RowScope.MacroKeyCap(
    label: String,
    weight: Float,
    accentColor: Color,
    hapticsEnabled: Boolean,
    onTriggerHaptic: () -> Unit,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .weight(weight)
            .height(38.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(accentColor.copy(alpha = 0.22f))
            .border(1.dp, accentColor.copy(alpha = 0.65f), RoundedCornerShape(7.dp))
            .clickable {
                if (hapticsEnabled) onTriggerHaptic()
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun ToolbarPill(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) accentColor.copy(alpha = 0.3f) else Color(0xFF1F2937))
            .border(
                1.dp,
                if (selected) accentColor else Color(0xFF374151),
                RoundedCornerShape(8.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun ToolbarActionChip(
    label: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF1F2937))
            .border(1.dp, Color(0xFF374151), RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color(0xFFCBD5E1),
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private val KEY_ESC = VirtualKeySpec("ESC", "Escape", "Escape", 27, weight = 1.25f, accent = true)
private val KEY_TAB = VirtualKeySpec("TAB", "Tab", "Tab", 9, weight = 1.35f)
private val KEY_ENTER = VirtualKeySpec("ENTER", "Enter", "Enter", 13, weight = 1.7f, accent = true)
private val KEY_SPACE = VirtualKeySpec("SPACE", " ", "Space", 32, weight = 5.4f)
private val KEY_ALT = VirtualKeySpec("ALT", "Alt", "AltLeft", 18)
private val KEY_CTRL = VirtualKeySpec("CTRL", "Control", "ControlLeft", 17)
private val KEY_SHIFT = VirtualKeySpec("SHIFT", "Shift", "ShiftLeft", 16)
private val KEY_BKSP = VirtualKeySpec("⌫", "Backspace", "Backspace", 8, weight = 1.55f)
private val KEY_ARROW_UP = VirtualKeySpec("↑", "ArrowUp", "ArrowUp", 38, weight = 1.1f)
private val KEY_ARROW_DOWN = VirtualKeySpec("↓", "ArrowDown", "ArrowDown", 40, weight = 1.1f)
private val KEY_ARROW_LEFT = VirtualKeySpec("←", "ArrowLeft", "ArrowLeft", 37, weight = 1.1f)
private val KEY_ARROW_RIGHT = VirtualKeySpec("→", "ArrowRight", "ArrowRight", 39, weight = 1.1f)

private val KEY_A = VirtualKeySpec("a", "a", "KeyA", 65, "A", "A")
private val KEY_C = VirtualKeySpec("c", "c", "KeyC", 67, "C", "C")
private val KEY_V = VirtualKeySpec("v", "v", "KeyV", 86, "V", "V")

private val QWERTY_ROW_1 = listOf(
    KEY_ESC,
    VirtualKeySpec("1", "1", "Digit1", 49, "!", "!"),
    VirtualKeySpec("2", "2", "Digit2", 50, "@", "@"),
    VirtualKeySpec("3", "3", "Digit3", 51, "#", "#"),
    VirtualKeySpec("4", "4", "Digit4", 52, "$", "$"),
    VirtualKeySpec("5", "5", "Digit5", 53, "%", "%"),
    VirtualKeySpec("6", "6", "Digit6", 54, "^", "^"),
    VirtualKeySpec("7", "7", "Digit7", 55, "&", "&"),
    VirtualKeySpec("8", "8", "Digit8", 56, "*", "*"),
    VirtualKeySpec("9", "9", "Digit9", 57, "(", "("),
    VirtualKeySpec("0", "0", "Digit0", 48, ")", ")"),
    VirtualKeySpec("-", "-", "Minus", 189, "_", "_"),
    VirtualKeySpec("=", "=", "Equal", 187, "+", "+"),
    KEY_BKSP
)

private val QWERTY_ROW_2 = listOf(
    KEY_TAB,
    VirtualKeySpec("q", "q", "KeyQ", 81, "Q", "Q"),
    VirtualKeySpec("w", "w", "KeyW", 87, "W", "W"),
    VirtualKeySpec("e", "e", "KeyE", 69, "E", "E"),
    VirtualKeySpec("r", "r", "KeyR", 82, "R", "R"),
    VirtualKeySpec("t", "t", "KeyT", 84, "T", "T"),
    VirtualKeySpec("y", "y", "KeyY", 89, "Y", "Y"),
    VirtualKeySpec("u", "u", "KeyU", 85, "U", "U"),
    VirtualKeySpec("i", "i", "KeyI", 73, "I", "I"),
    VirtualKeySpec("o", "o", "KeyO", 79, "O", "O"),
    VirtualKeySpec("p", "p", "KeyP", 80, "P", "P"),
    VirtualKeySpec("[", "[", "BracketLeft", 219, "{", "{"),
    VirtualKeySpec("]", "]", "BracketRight", 221, "}", "}")
)

private val QWERTY_ROW_3_MIDDLE = listOf(
    KEY_A,
    VirtualKeySpec("s", "s", "KeyS", 83, "S", "S"),
    VirtualKeySpec("d", "d", "KeyD", 68, "D", "D"),
    VirtualKeySpec("f", "f", "KeyF", 70, "F", "F"),
    VirtualKeySpec("g", "g", "KeyG", 71, "G", "G"),
    VirtualKeySpec("h", "h", "KeyH", 72, "H", "H"),
    VirtualKeySpec("j", "j", "KeyJ", 74, "J", "J"),
    VirtualKeySpec("k", "k", "KeyK", 75, "K", "K"),
    VirtualKeySpec("l", "l", "KeyL", 76, "L", "L"),
    VirtualKeySpec(";", ";", "Semicolon", 186, ":", ":"),
    VirtualKeySpec("'", "'", "Quote", 222, "\"", "\"")
)

private val QWERTY_ROW_4_MIDDLE = listOf(
    VirtualKeySpec("z", "z", "KeyZ", 90, "Z", "Z"),
    VirtualKeySpec("x", "x", "KeyX", 88, "X", "X"),
    KEY_C,
    KEY_V,
    VirtualKeySpec("b", "b", "KeyB", 66, "B", "B"),
    VirtualKeySpec("n", "n", "KeyN", 78, "N", "N"),
    VirtualKeySpec("m", "m", "KeyM", 77, "M", "M"),
    VirtualKeySpec(",", ",", "Comma", 188, "<", "<"),
    VirtualKeySpec(".", ".", "Period", 190, ">", ">"),
    VirtualKeySpec("/", "/", "Slash", 191, "?", "?"),
    KEY_ARROW_UP
)

private val FN_ROW_1 = (1..12).map { n ->
    VirtualKeySpec("F$n", "F$n", "F$n", 111 + n)
}

private val FN_NAV_ROW = listOf(
    VirtualKeySpec("DEL", "Delete", "Delete", 46),
    VirtualKeySpec("INS", "Insert", "Insert", 45),
    VirtualKeySpec("HOME", "Home", "Home", 36),
    VirtualKeySpec("END", "End", "End", 35),
    VirtualKeySpec("PGUP", "PageUp", "PageUp", 33),
    VirtualKeySpec("PGDN", "PageDown", "PageDown", 34)
)

private val GAME_ROW_1 = listOf(
    VirtualKeySpec("TAB", "Tab", "Tab", 9, weight = 1.2f),
    VirtualKeySpec("Q", "q", "KeyQ", 81, weight = 1.1f),
    VirtualKeySpec("W", "w", "KeyW", 87, weight = 1.25f, accent = true),
    VirtualKeySpec("E", "e", "KeyE", 69, weight = 1.1f),
    VirtualKeySpec("R", "r", "KeyR", 82, weight = 1.1f),
    VirtualKeySpec("I", "i", "KeyI", 73, weight = 1.0f),
    VirtualKeySpec("M", "m", "KeyM", 77, weight = 1.0f),
    VirtualKeySpec("↑", "ArrowUp", "ArrowUp", 38, weight = 1.1f),
    VirtualKeySpec("⌫", "Backspace", "Backspace", 8, weight = 1.2f)
)

private val GAME_ROW_2 = listOf(
    VirtualKeySpec("SHIFT", "Shift", "ShiftLeft", 16, weight = 1.3f),
    VirtualKeySpec("A", "a", "KeyA", 65, weight = 1.2f, accent = true),
    VirtualKeySpec("S", "s", "KeyS", 83, weight = 1.2f, accent = true),
    VirtualKeySpec("D", "d", "KeyD", 68, weight = 1.2f, accent = true),
    VirtualKeySpec("F", "f", "KeyF", 70, weight = 1.0f),
    VirtualKeySpec("CTRL", "Control", "ControlLeft", 17, weight = 1.15f),
    VirtualKeySpec("SPACE", " ", "Space", 32, weight = 2.0f),
    VirtualKeySpec("←", "ArrowLeft", "ArrowLeft", 37, weight = 1.0f),
    VirtualKeySpec("↓", "ArrowDown", "ArrowDown", 40, weight = 1.0f),
    VirtualKeySpec("→", "ArrowRight", "ArrowRight", 39, weight = 1.0f),
    VirtualKeySpec("ENTER", "Enter", "Enter", 13, weight = 1.35f, accent = true)
)
