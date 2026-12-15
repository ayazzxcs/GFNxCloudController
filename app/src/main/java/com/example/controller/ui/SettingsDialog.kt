package com.example.controller.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.controller.CloudService

@Composable
fun SettingsDialog(
    activeService: CloudService = CloudService.XBOX_CLOUD,
    onSelectService: (CloudService) -> Unit = {},
    gfnPcProfile: String = "chromeos",
    onSelectGfnPcProfile: (String) -> Unit = {},
    pcSpoofDiagnostic: String = "",
    opacity: Float,
    onOpacityChange: (Float) -> Unit,
    hapticsEnabled: Boolean,
    onHapticsToggle: (Boolean) -> Unit,
    overlayVisible: Boolean,
    onOverlayToggle: (Boolean) -> Unit,
    keyboardVisible: Boolean = false,
    onKeyboardToggle: (Boolean) -> Unit = {},
    coolModeEnabled: Boolean = true,
    thermalStatusLabel: String = "Cool",
    onCoolModeToggle: (Boolean) -> Unit = {},
    gfnStickCurveEnabled: Boolean = true,
    onGfnStickCurveToggle: (Boolean) -> Unit = {},
    force60FpsEnabled: Boolean = false,
    onForce60FpsToggle: (Boolean) -> Unit = {},
    motionSmoothingEnabled: Boolean = false,
    onMotionSmoothingToggle: (Boolean) -> Unit = {},
    gfnReflexEnabled: Boolean = true,
    onGfnReflexToggle: (Boolean) -> Unit = {},
    gfnVividEnabled: Boolean = false,
    onGfnVividToggle: (Boolean) -> Unit = {},
    clarityBoostEnabled: Boolean = false,
    onClarityBoostToggle: (Boolean) -> Unit = {},
    showFpsCounter: Boolean = false,
    onShowFpsCounterToggle: (Boolean) -> Unit = {},
    onReloadPage: () -> Unit,
    onGoHome: () -> Unit,
    onClearData: () -> Unit = {},
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22)),
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.92f)
                .padding(vertical = 10.dp)
                .testTag("settings_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 22.dp, vertical = 18.dp)
            ) {
                // Header (Pinned at top so Close button is always accessible)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.SportsEsports,
                            contentDescription = null,
                            tint = Color(0xFF107C10), // Xbox Green
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Controller Settings",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "v${com.example.BuildConfig.VERSION_NAME}",
                            color = Color(0xFF10B981),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("settings_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = Color.White.copy(alpha = 0.7f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Scrollable container enabling sliding down options in landscape & compact screens
                val scrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                ) {
                    val isGfnPcMode = activeService == CloudService.GEFORCE_NOW_PC

                    // Active Platform / Controller Status Banner
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1F2937), RoundedCornerShape(10.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                    Icon(
                        imageVector = if (isGfnPcMode) Icons.Default.DesktopWindows else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (isGfnPcMode) Color(0xFF76B900) else Color(0xFF10B981),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (isGfnPcMode) {
                                if (gfnPcProfile == "chromeos") {
                                    "GeForce NOW PC Mode (ChromeOS Desktop)"
                                } else {
                                    "GeForce NOW PC Mode (Windows 11 Chrome)"
                                }
                            } else {
                                "Xbox 360 Controller (XInput Standard)"
                            },
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = when (activeService) {
                                CloudService.GEFORCE_NOW_PC -> "All PC stores unlocked (Steam, Epic, Xbox) • No controller overlay"
                                CloudService.WARPLAY_CLOUD -> "Desktop Mode + Synthetic Gamepad API active"
                                CloudService.XBOX_CLOUD -> "Synthetic Gamepad API active in WebView"
                            },
                            color = Color(0xFF9CA3AF),
                            fontSize = 11.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Cloud Gaming Platform Switcher (Xbox Cloud, Warplay Cloud, GeForce NOW PC Mode)
                Text(
                    text = "Cloud Gaming Platform",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CloudPlatformCard(
                        title = "Xbox Cloud",
                        subtitle = "xCloud • 1080p",
                        icon = Icons.Default.SportsEsports,
                        accentColor = Color(0xFF107C10),
                        selected = activeService == CloudService.XBOX_CLOUD,
                        onClick = {
                            onDismiss()
                            onSelectService(CloudService.XBOX_CLOUD)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("platform_xbox_button")
                    )
                    CloudPlatformCard(
                        title = "Warplay Cloud",
                        subtitle = "Desktop Mode",
                        icon = Icons.Default.DesktopWindows,
                        accentColor = Color(0xFF0EA5E9),
                        selected = activeService == CloudService.WARPLAY_CLOUD,
                        onClick = {
                            onDismiss()
                            onSelectService(CloudService.WARPLAY_CLOUD)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("platform_warplay_button")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                CloudPlatformCard(
                    title = "GeForce NOW (PC Mode)",
                    subtitle = "ChromeOS / Windows PC • All Game Stores • No Controller",
                    icon = Icons.Default.DesktopWindows,
                    accentColor = Color(0xFF76B900),
                    selected = activeService == CloudService.GEFORCE_NOW_PC,
                    onClick = {
                        onDismiss()
                        onSelectService(CloudService.GEFORCE_NOW_PC)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("platform_gfn_pc_button")
                )

                if (isGfnPcMode) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF131D15),
                        border = BorderStroke(1.dp, Color(0xFF76B900).copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "GeForce NOW PC Browser Identity",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "ChromeOS is recommended on Android because NVIDIA treats Chromebook Chrome as an official PC web client.",
                                color = Color(0xFF9CA3AF),
                                fontSize = 10.sp,
                                lineHeight = 14.sp,
                                modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val isChromeOsSelected = gfnPcProfile == "chromeos"
                                Surface(
                                    onClick = {
                                        onDismiss()
                                        onSelectGfnPcProfile("chromeos")
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isChromeOsSelected) Color(0xFF76B900).copy(alpha = 0.25f) else Color(0xFF1F2937),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isChromeOsSelected) Color(0xFF76B900) else Color(0xFF374151)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("gfn_profile_chromeos_button")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "ChromeOS",
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Recommended",
                                            color = if (isChromeOsSelected) Color(0xFF9EF01A) else Color(0xFF9CA3AF),
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                                Surface(
                                    onClick = {
                                        onDismiss()
                                        onSelectGfnPcProfile("windows")
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (!isChromeOsSelected) Color(0xFF76B900).copy(alpha = 0.25f) else Color(0xFF1F2937),
                                    border = BorderStroke(
                                        1.dp,
                                        if (!isChromeOsSelected) Color(0xFF76B900) else Color(0xFF374151)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("gfn_profile_windows_button")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "Windows 11 PC",
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Desktop Chrome",
                                            color = if (!isChromeOsSelected) Color(0xFF9EF01A) else Color(0xFF9CA3AF),
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                            if (pcSpoofDiagnostic.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = pcSpoofDiagnostic,
                                    color = Color(0xFF86EFAC),
                                    fontSize = 9.sp,
                                    lineHeight = 13.sp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFF0B1220), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                        .testTag("gfn_pc_diagnostic_text")
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Cool Gaming Mode (Anti-Overheating) Card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (coolModeEnabled) Color(0xFF0C2434) else Color(0xFF1F2937),
                    border = BorderStroke(
                        1.dp,
                        if (coolModeEnabled) Color(0xFF38BDF8) else Color(0xFF374151)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.AcUnit,
                                    contentDescription = null,
                                    tint = Color(0xFF38BDF8),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Cool Gaming Mode",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = thermalStatusLabel,
                                    color = if (thermalStatusLabel.contains("Hot") || thermalStatusLabel.contains("Warm")) {
                                        Color(0xFFF59E0B)
                                    } else {
                                        Color(0xFF38BDF8)
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = "Locks 60Hz display, uses zero-copy Hardware Video Overlay & disables heavy GPU shaders to stop phone heating",
                                color = Color(0xFF9CA3AF),
                                fontSize = 11.sp,
                                modifier = Modifier.padding(start = 26.dp, top = 2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = coolModeEnabled,
                            onCheckedChange = onCoolModeToggle,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Color(0xFF0284C7)
                            ),
                            modifier = Modifier.testTag("cool_mode_switch")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (!isGfnPcMode) {
                    // Opacity Slider
                    Text(
                        text = "Overlay Opacity: ${(opacity * 100).toInt()}%",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = opacity,
                        onValueChange = onOpacityChange,
                        valueRange = 0.2f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF107C10),
                            activeTrackColor = Color(0xFF107C10),
                            inactiveTrackColor = Color(0xFF374151)
                        ),
                        modifier = Modifier.testTag("opacity_slider")
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Haptic Feedback Switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Vibration,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Button Haptics & Vibration",
                                color = Color.White,
                                fontSize = 14.sp
                            )
                        }
                        Switch(
                            checked = hapticsEnabled,
                            onCheckedChange = onHapticsToggle,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Color(0xFF107C10)
                            ),
                            modifier = Modifier.testTag("haptics_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Overlay Visibility Switch (Allows hiding when signing in or navigating menus)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Visibility,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Show On-Screen Controller",
                                color = Color.White,
                                fontSize = 14.sp
                            )
                        }
                        Switch(
                            checked = overlayVisible,
                            onCheckedChange = onOverlayToggle,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Color(0xFF107C10)
                            ),
                            modifier = Modifier.testTag("overlay_visibility_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }

                // On-Screen PC Keyboard Switch (QWERTY + FN/Gaming keys + Text Input)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Keyboard,
                                contentDescription = null,
                                tint = Color(0xFF0EA5E9),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Show On-Screen PC Keyboard",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = "QWERTY, WASD, F1–F12, ESC, Alt+Tab & quick text typing for PC games and logins",
                            color = Color(0xFF9CA3AF),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(start = 30.dp, top = 2.dp)
                        )
                    }
                    Switch(
                        checked = keyboardVisible,
                        onCheckedChange = {
                            onKeyboardToggle(it)
                            if (it) onDismiss()
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF0EA5E9)
                        ),
                        modifier = Modifier.testTag("keyboard_visibility_switch")
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (!isGfnPcMode) {
                    // GeForce NOW Reflex Stick Curve Switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = null,
                                    tint = Color(0xFF76B900), // NVIDIA GeForce Green
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "GeForce NOW Reflex Stick Curve",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = "Inner deadzone (0.04) and progressive curve for surgical micro-aiming without drift or lag",
                                color = Color(0xFF9CA3AF),
                                fontSize = 11.sp,
                                modifier = Modifier.padding(start = 26.dp, top = 2.dp)
                            )
                        }
                        Switch(
                            checked = gfnStickCurveEnabled,
                            onCheckedChange = onGfnStickCurveToggle,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Color(0xFF76B900)
                            ),
                            modifier = Modifier.testTag("gfn_stick_curve_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Force 60+ FPS & High Performance Stream Switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "120Hz High Refresh & Ultra Bitrate",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "Optional boost (increases phone heat & battery drain; keep OFF for cool 60Hz / 15 Mbps gaming)",
                            color = Color(0xFF9CA3AF),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(start = 26.dp, top = 2.dp)
                        )
                    }
                    Switch(
                        checked = force60FpsEnabled,
                        onCheckedChange = onForce60FpsToggle,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF107C10)
                        ),
                        modifier = Modifier.testTag("force_60fps_switch")
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 30-to-60 FPS Motion Smoothing & Frame Pacing Switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Speed,
                                contentDescription = null,
                                tint = Color(0xFF10B981), // Emerald
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "30-to-60 FPS Motion Smoothing",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "Hardware-interpolates and frame-paces 30 FPS console titles to smooth 60Hz display cadence",
                            color = Color(0xFF9CA3AF),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(start = 26.dp, top = 2.dp)
                        )
                    }
                    Switch(
                        checked = motionSmoothingEnabled,
                        onCheckedChange = onMotionSmoothingToggle,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF10B981)
                        ),
                        modifier = Modifier.testTag("motion_smoothing_switch")
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Console 30 vs 60 FPS Notice Card
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(16.dp).padding(top = 1.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "🎮 Why do some games run at 30 FPS?",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Games like Forza Horizon, Cyberpunk 2077, Fallout 4, and Starfield default to 30 FPS 'Visuals/Quality' mode on Xbox servers. Open the game's in-game Settings > Video/Graphics and switch to 'Performance Mode' to run natively at 60 FPS. Our stream pipeline and motion smoothing guarantee 60Hz presentation.",
                                color = Color(0xFF94A3B8),
                                fontSize = 10.sp,
                                lineHeight = 14.sp,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // GeForce NOW Reflex Ultra-Low Latency Switch (Zero Jitter Buffer Queueing)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Bolt,
                                contentDescription = null,
                                tint = Color(0xFFF59E0B), // Amber bolt
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "GeForce NOW Reflex (0ms Jitter Buffer)",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "Bypasses WebRTC buffer delay (playoutDelayHint=0, jitterBufferTarget=0) for instant response",
                            color = Color(0xFF9CA3AF),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(start = 26.dp, top = 2.dp)
                        )
                    }
                    Switch(
                        checked = gfnReflexEnabled,
                        onCheckedChange = onGfnReflexToggle,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFFF59E0B)
                        ),
                        modifier = Modifier.testTag("gfn_reflex_switch")
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // GeForce NOW Vivid Mode Switch (Digital Vibrance & Rich Contrast)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Palette,
                                contentDescription = null,
                                tint = Color(0xFFEC4899), // Pink / vibrant accent
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Vivid Colors & Contrast (Uses GPU)",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "Applies live GPU video shader for richer colors (OFF in Cool Mode to keep phone cool)",
                            color = Color(0xFF9CA3AF),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(start = 26.dp, top = 2.dp)
                        )
                    }
                    Switch(
                        checked = gfnVividEnabled,
                        onCheckedChange = onGfnVividToggle,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFFEC4899)
                        ),
                        modifier = Modifier.testTag("gfn_vivid_switch")
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Clarity Boost Switch (Sharpens stream video layer)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = Color(0xFF06B6D4), // Cyan accent
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Clarity Boost Sharpening (Uses GPU)",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "Sharpens video edges with a GPU shader (keep OFF in Cool Mode for lowest temperature)",
                            color = Color(0xFF9CA3AF),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(start = 26.dp, top = 2.dp)
                        )
                    }
                    Switch(
                        checked = clarityBoostEnabled,
                        onCheckedChange = onClarityBoostToggle,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF06B6D4)
                        ),
                        modifier = Modifier.testTag("clarity_boost_switch")
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Show Live Stream FPS Counter Switch (On / Off)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .background(if (showFpsCounter) Color(0xFF10B981) else Color(0xFF4B5563), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "60",
                                    color = if (showFpsCounter) Color.Black else Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Show 60 FPS Stream Badge",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "Toggle on/off the real-time FPS badge on screen (or tap badge to quickly hide)",
                            color = Color(0xFF9CA3AF),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(start = 28.dp, top = 2.dp)
                        )
                    }
                    Switch(
                        checked = showFpsCounter,
                        onCheckedChange = onShowFpsCounterToggle,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF107C10)
                        ),
                        modifier = Modifier.testTag("fps_badge_switch")
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Actions: Reload and Go Home
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onReloadPage()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reload_page_button")
                    ) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reload", color = Color.White)
                    }

                    Button(
                        onClick = {
                            onDismiss()
                            onGoHome()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = when (activeService) {
                                CloudService.WARPLAY_CLOUD -> Color(0xFF0284C7)
                                CloudService.GEFORCE_NOW_PC -> Color(0xFF76B900)
                                CloudService.XBOX_CLOUD -> Color(0xFF107C10)
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_page_button")
                    ) {
                        Icon(imageVector = Icons.Default.Home, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when (activeService) {
                                CloudService.WARPLAY_CLOUD -> "Warplay Home"
                                CloudService.GEFORCE_NOW_PC -> "GFN Home"
                                CloudService.XBOX_CLOUD -> "xCloud Home"
                            },
                            color = Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Reset Login & Clear Cookies (fixes blocked sign-in / lockouts)
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onClearData()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("clear_cookies_button")
                ) {
                    Icon(imageVector = Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Reset Login Session & Clear Cookies", fontSize = 13.sp)
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
}

@Composable
private fun CloudPlatformCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accentColor.copy(alpha = 0.22f) else Color(0xFF1F2937),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accentColor else Color(0xFF374151)
        ),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(
                        if (selected) accentColor else Color(0xFF374151),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    color = if (selected) Color.White.copy(alpha = 0.85f) else Color(0xFF9CA3AF),
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Active",
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
