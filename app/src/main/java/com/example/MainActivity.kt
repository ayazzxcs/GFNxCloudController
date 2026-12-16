package com.example

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Message
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.ScriptHandler
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.controller.AndroidControllerBridge
import com.example.controller.CloudService
import com.example.controller.ControllerStateManager
import com.example.controller.ui.GFNControllerOverlay
import com.example.controller.ui.SettingsDialog
import com.example.controller.ui.VirtualKeySpec
import com.example.controller.ui.VirtualKeyboardOverlay
import com.example.controller.ui.XboxLogoIcon
import com.example.ui.theme.MyApplicationTheme
import org.json.JSONObject
import java.util.concurrent.Executors
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private val stateManager = ControllerStateManager()
    private var webViewInstance: WebView? = null
    private var injectorScript: String = ""
    private var desktopSpoofScriptTemplate: String = ""
    private val _loadingProgress = mutableIntStateOf(0)
    private val _currentFps = mutableIntStateOf(60)
    private val _canGoBack = mutableStateOf(false)
    private val _thermalStatusLabel = mutableStateOf("Cool")
    private var thermalListener: Any? = null
    private var pcDocumentStartScript: ScriptHandler? = null
    private val _customFullscreenView = mutableStateOf<View?>(null)
    private var customFullscreenCallback: WebChromeClient.CustomViewCallback? = null
    private var lastInjectedUrl: String? = null
    @Volatile
    private var isInjectorConfirmedForPage: Boolean = false
    @Volatile
    private var activeService: CloudService = CloudService.XBOX_CLOUD
    @Volatile
    private var isHapticsEnabledCache: Boolean = true
    private var unbufferedDispatchConfigured: Boolean = false
    private val hapticExecutor = Executors.newSingleThreadExecutor()

    fun setHapticsEnabledCached(enabled: Boolean) {
        isHapticsEnabledCache = enabled
        if (!enabled) {
            cancelVibration()
        }
    }

    companion object {
        const val PREFS_NAME = "gfn_settings"
        const val PREF_ACTIVE_SERVICE = "active_service"
        const val PREF_GFN_PC_PROFILE = "gfn_pc_profile"
        const val GFN_PROFILE_CHROMEOS = "chromeos"
        const val GFN_PROFILE_WINDOWS = "windows"
        const val XBOX_CLOUD_URL = "https://www.xbox.com/play"
        const val WARPLAY_CLOUD_URL = "https://warplay.cloud"
        const val GEFORCE_NOW_URL = "https://play.geforcenow.com"

        // Landscape/Tablet Android Chrome & Edge User Agent for Xbox Cloud Gaming.
        // 1. Matches native Android Linux runtime (no Arkose Labs anti-bot flag or platform mismatch).
        // 2. Stable across all OAuth and Xbox Live endpoints (login.live.com, sisu.xboxlive.com, xbox.com/auth/msa),
        //    preventing Microsoft Identity token-binding mismatch and password verification loops.
        // 3. Includes EdgA to identify as Microsoft Edge for Android and unlocks full 1080p 60 FPS stream pipeline.
        const val CHROME_TABLET_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.200 Safari/537.36 EdgA/131.0.2903.99"

        // Fallback Windows Desktop Chrome User Agent for Desktop-only cloud gaming sites.
        const val DESKTOP_CHROME_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }

    private fun detectChromiumMajorVersion(context: Context): String {
        return try {
            val defaultUa = WebSettings.getDefaultUserAgent(context)
            Regex("""Chrome/(\d+)""").find(defaultUa)?.groupValues?.getOrNull(1) ?: "131"
        } catch (e: Exception) {
            "131"
        }
    }

    fun getGfnPcProfile(): String {
        return getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(PREF_GFN_PC_PROFILE, GFN_PROFILE_CHROMEOS)
            ?.takeIf { it == GFN_PROFILE_CHROMEOS || it == GFN_PROFILE_WINDOWS }
            ?: GFN_PROFILE_CHROMEOS
    }

    private fun buildDesktopChromeUserAgent(chromeMajor: String, profile: String): String {
        return if (profile == GFN_PROFILE_CHROMEOS) {
            "Mozilla/5.0 (X11; CrOS x86_64 14541.0.0) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chromeMajor.0.0.0 Safari/537.36"
        } else {
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chromeMajor.0.0.0 Safari/537.36"
        }
    }

    private fun buildDesktopDocumentStartScript(chromeMajor: String, profile: String): String {
        if (desktopSpoofScriptTemplate.isEmpty()) {
            try {
                desktopSpoofScriptTemplate = assets.open("desktop_pc_spoof.js").bufferedReader().use { it.readText() }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        return desktopSpoofScriptTemplate
            .replace("__CHROME_MAJOR__", chromeMajor)
            .replace("__PC_PROFILE__", profile)
    }

    private fun isThirdPartyAuthUrl(url: String?): Boolean {
        if (url == null) return false
        val lower = url.lowercase()
        val isWarplayHost = lower.contains("warplay.cloud") || lower.contains("warplay.")
        val isGfnHost = lower.contains("play.geforcenow.com")
        return lower.contains("login.live.com") ||
                lower.contains("login.microsoftonline.com") ||
                lower.contains("account.live.com") ||
                lower.contains("account.microsoft.com") ||
                lower.contains("xboxlive.com") ||
                lower.contains("login.nvidia.com") ||
                lower.contains("accounts.nvidia.com") ||
                lower.contains("id.nvidia.com") ||
                lower.contains("auth.nvidia.com") ||
                lower.contains("msauth") ||
                lower.contains("msft") ||
                lower.contains("accounts.google.com") ||
                lower.contains("steamcommunity.com") ||
                lower.contains("store.steampowered.com") ||
                lower.contains("epicgames.com") ||
                lower.contains("ubisoft.com") ||
                lower.contains("battle.net") ||
                lower.contains("ea.com") ||
                lower.contains("gog.com") ||
                lower.contains("discord.com/oauth2") ||
                lower.contains("appleid.apple.com") ||
                lower.contains("oauth") ||
                lower.contains("live.com") ||
                (!isWarplayHost && !isGfnHost && (
                    lower.contains("/auth") ||
                    lower.contains("auth.") ||
                    lower.contains("signin") ||
                    lower.contains("signup")
                ))
    }

    fun applyServiceWebViewSettings(webView: WebView, service: CloudService) {
        val desktop = service.requiresDesktopMode
        val chromeMajor = detectChromiumMajorVersion(webView.context)
        val profile = if (service == CloudService.GEFORCE_NOW_PC) getGfnPcProfile() else GFN_PROFILE_WINDOWS
        val isChromeOs = profile == GFN_PROFILE_CHROMEOS
        val desktopUa = buildDesktopChromeUserAgent(chromeMajor, profile)

        webView.settings.apply {
            userAgentString = if (desktop) desktopUa else CHROME_TABLET_USER_AGENT
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(desktop)
            builtInZoomControls = desktop
            displayZoomControls = false
        }
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.OFF_SCREEN_PRERASTER)) {
                WebSettingsCompat.setOffscreenPreRaster(webView.settings, true)
            }
        } catch (e: Exception) {}

        // Override native Chromium User-Agent Client Hints (Sec-CH-UA-Platform: "Chrome OS" or "Windows", Sec-CH-UA-Mobile: ?0)
        // so GeForce NOW & Warplay servers recognize a supported desktop browser and unlock all PC stores
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
                if (desktop) {
                    val metadata = UserAgentMetadata.Builder()
                        .setPlatform(if (isChromeOs) "Chrome OS" else "Windows")
                        .setPlatformVersion(if (isChromeOs) "14541.0.0" else "15.0.0")
                        .setArchitecture("x86")
                        .setBitness(64)
                        .setMobile(false)
                        .setModel("")
                        .setWow64(false)
                        .setBrandVersionList(
                            listOf(
                                UserAgentMetadata.BrandVersion.Builder()
                                    .setBrand("Google Chrome")
                                    .setMajorVersion(chromeMajor)
                                    .setFullVersion("$chromeMajor.0.0.0")
                                    .build(),
                                UserAgentMetadata.BrandVersion.Builder()
                                    .setBrand("Chromium")
                                    .setMajorVersion(chromeMajor)
                                    .setFullVersion("$chromeMajor.0.0.0")
                                    .build(),
                                UserAgentMetadata.BrandVersion.Builder()
                                    .setBrand("Not_A Brand")
                                    .setMajorVersion("24")
                                    .setFullVersion("24.0.0.0")
                                    .build()
                            )
                        )
                        .build()
                    WebSettingsCompat.setUserAgentMetadata(webView.settings, metadata)
                } else {
                    WebSettingsCompat.setUserAgentMetadata(
                        webView.settings,
                        UserAgentMetadata.Builder().build()
                    )
                }
            }
        } catch (e: Exception) {
            // Safely fall back to JS-level spoofing if device WebView lacks UA metadata feature
        }

        // Strip Android WebView's X-Requested-With package header so GeForce NOW does not detect an embedded WebView
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
                WebSettingsCompat.setRequestedWithHeaderOriginAllowList(webView.settings, emptySet())
            }
        } catch (e: Exception) {
            // Ignore on older WebView builds
        }

        // Inject true document_start desktop spoofing before any page script executes on GFN / Warplay.
        // Using "*" guarantees registration across all Android WebView versions; desktop_pc_spoof.js whitelists hosts at line 1.
        try {
            pcDocumentStartScript?.remove()
            pcDocumentStartScript = null
            if (desktop && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                val script = buildDesktopDocumentStartScript(chromeMajor, profile)
                if (script.isNotEmpty()) {
                    pcDocumentStartScript = WebViewCompat.addDocumentStartJavaScript(
                        webView,
                        script,
                        setOf("*")
                    )
                }
            }
        } catch (e: Exception) {
            // Safely fall back to onPageStarted injection
        }
    }

    fun switchCloudService(service: CloudService) {
        activeService = service
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(PREF_ACTIVE_SERVICE, service.id)
            .apply()
        stateManager.resetAll()
        webViewInstance?.let { wv ->
            wv.stopLoading()
            applyServiceWebViewSettings(wv, service)
            wv.loadUrl(service.homeUrl)
        }
    }

    fun switchGfnPcProfile(profile: String) {
        val cleanProfile = if (profile == GFN_PROFILE_WINDOWS) GFN_PROFILE_WINDOWS else GFN_PROFILE_CHROMEOS
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(PREF_GFN_PC_PROFILE, cleanProfile)
            .apply()
        webViewInstance?.let { wv ->
            wv.stopLoading()
            wv.clearCache(true)
            applyServiceWebViewSettings(wv, CloudService.GEFORCE_NOW_PC)
            wv.loadUrl(GEFORCE_NOW_URL)
        }
    }

    fun setDisplayRefreshRate(highRefresh: Boolean) {
        try {
            val params = window.attributes
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val displayManager = getSystemService(Context.DISPLAY_SERVICE) as? android.hardware.display.DisplayManager
                val currentDisplay = display ?: displayManager?.getDisplay(android.view.Display.DEFAULT_DISPLAY)
                val activeMode = currentDisplay?.mode
                val allModes = currentDisplay?.supportedModes ?: emptyArray()
                val sameResModes = if (activeMode != null) {
                    allModes.filter {
                        it.physicalWidth == activeMode.physicalWidth &&
                            it.physicalHeight == activeMode.physicalHeight
                    }.ifEmpty { allModes.toList() }
                } else {
                    allModes.toList()
                }
                if (highRefresh) {
                    val maxMode = sameResModes.maxByOrNull { it.refreshRate }
                    if (maxMode != null) {
                        params.preferredDisplayModeId = maxMode.modeId
                        params.preferredRefreshRate = maxMode.refreshRate
                    }
                } else {
                    val mode60 = sameResModes
                        .filter { it.refreshRate in 58f..62f }
                        .minByOrNull { kotlin.math.abs(it.refreshRate - 60f) }
                    params.preferredDisplayModeId = mode60?.modeId ?: 0
                    params.preferredRefreshRate = 60f
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                @Suppress("DEPRECATION")
                val currentDisplay = windowManager.defaultDisplay
                val activeMode = currentDisplay?.mode
                @Suppress("DEPRECATION")
                val allModes = currentDisplay?.supportedModes ?: emptyArray()
                val sameResModes = if (activeMode != null) {
                    allModes.filter {
                        it.physicalWidth == activeMode.physicalWidth &&
                            it.physicalHeight == activeMode.physicalHeight
                    }.ifEmpty { allModes.toList() }
                } else {
                    allModes.toList()
                }
                if (highRefresh) {
                    val maxMode = sameResModes.maxByOrNull { it.refreshRate }
                    if (maxMode != null) {
                        params.preferredDisplayModeId = maxMode.modeId
                    }
                } else {
                    val mode60 = sameResModes
                        .filter { it.refreshRate in 58f..62f }
                        .minByOrNull { kotlin.math.abs(it.refreshRate - 60f) }
                    params.preferredDisplayModeId = mode60?.modeId ?: 0
                }
            }
            window.attributes = params
        } catch (e: Exception) {
            // Fallback silently if device does not permit display mode switching
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settingsPrefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        // One-time thermal cooling migration for upgrades from v1.8.x and earlier:
        // Turns off 120Hz lock, GPU video shaders (Vivid/Clarity), and 60Hz FPS callback spam
        // so Samsung Galaxy M56 and similar AMOLED devices stay cool immediately after updating.
        if (!settingsPrefs.getBoolean("thermal_cooling_defaults_v1_9", false)) {
            settingsPrefs.edit()
                .putBoolean("cool_mode", true)
                .putBoolean("force_60fps", false)
                .putBoolean("gfn_vivid", false)
                .putBoolean("clarity_boost", false)
                .putBoolean("motion_smoothing", false)
                .putBoolean("show_fps_counter", false)
                .putBoolean("thermal_cooling_defaults_v1_9", true)
                .apply()
        }

        activeService = CloudService.fromId(settingsPrefs.getString(PREF_ACTIVE_SERVICE, CloudService.XBOX_CLOUD.id))
        isHapticsEnabledCache = settingsPrefs.getBoolean("haptics_enabled", true)
        val initialHighRefresh = settingsPrefs.getBoolean("force_60fps", false)
        setDisplayRefreshRate(initialHighRefresh)
        registerThermalMonitor()
        enableEdgeToEdge()

        // Keep screen on during cloud gameplay & optimize media stream volume routing
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC

        // Hide system bars for immersive landscape gaming
        hideSystemBars()

        // Load JavaScript injector from assets
        try {
            injectorScript = assets.open("controller_injector.js").bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Only verify injection via IPC if not yet confirmed for the current page (prevents main-thread stalls during gameplay)
        var lastWakeTimeMs = 0L
        stateManager.onButtonPressEdge = { _ ->
            if (activeService.injectVirtualGamepad && !isInjectorConfirmedForPage) {
                val now = android.os.SystemClock.uptimeMillis()
                if (now - lastWakeTimeMs >= 350L) {
                    lastWakeTimeMs = now
                    runOnUiThread {
                        webViewInstance?.let { wv ->
                            if (!wv.hasFocus()) {
                                wv.requestFocus()
                            }
                            wv.evaluateJavascript(
                                "window.__GFN_CONTROLLER_INJECTED__ ? (window.onControllerWake && window.onControllerWake(), true) : false;"
                            ) { result ->
                                if (result == "true") {
                                    isInjectorConfirmedForPage = true
                                } else {
                                    injectController(wv, wv.url, force = true)
                                }
                            }
                        }
                    }
                }
            }
        }

        setContent {
            MyApplicationTheme {
                MainScreen(
                    stateManager = stateManager,
                    loadingProgress = _loadingProgress.intValue,
                    fps = _currentFps.intValue,
                    canGoBack = _canGoBack.value,
                    customFullscreenView = _customFullscreenView.value,
                    onExitCustomFullscreen = { exitCustomFullscreenView() },
                    thermalStatusLabel = _thermalStatusLabel.value,
                    onVibrate = { duration, strong, weak -> performVibration(duration, strong, weak) },
                    onHapticClick = { performHapticClick() },
                    getWebView = { getOrCreateWebView(this) }
                )
            }
        }
    }

    private fun registerThermalMonitor() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        try {
            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            val updateStatus: (Int) -> Unit = { status ->
                runOnUiThread {
                    when {
                        status >= PowerManager.THERMAL_STATUS_SEVERE -> {
                            _thermalStatusLabel.value = "Hot • Auto-Cooled"
                            enforceEmergencyCooling()
                        }
                        status == PowerManager.THERMAL_STATUS_MODERATE -> {
                            _thermalStatusLabel.value = "Warm • 60Hz Safe"
                            enforceEmergencyCooling()
                        }
                        status == PowerManager.THERMAL_STATUS_LIGHT -> {
                            _thermalStatusLabel.value = "Mild"
                        }
                        else -> {
                            _thermalStatusLabel.value = "Cool"
                        }
                    }
                }
            }
            updateStatus(powerManager.currentThermalStatus)
            val listener = PowerManager.OnThermalStatusChangedListener { status ->
                updateStatus(status)
            }
            powerManager.addThermalStatusListener(listener)
            thermalListener = listener
        } catch (e: Exception) {
            // Ignore on devices that restrict thermal status callbacks
        }
    }

    private fun enforceEmergencyCooling() {
        setDisplayRefreshRate(false)
        webViewInstance?.evaluateJavascript(
            "window.setClarityBoost && window.setClarityBoost(false); " +
            "window.setGfnVivid && window.setGfnVivid(false); " +
            "window.setMotionSmoothing && window.setMotionSmoothing(false);",
            null
        )
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        webViewInstance?.onResume()
    }

    override fun onPause() {
        stateManager.resetAll()
        releaseAllVirtualKeys()
        super.onPause()
        webViewInstance?.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) {
            stateManager.resetAll()
            releaseAllVirtualKeys()
        } else {
            hideSystemBars()
        }
    }

    fun dispatchVirtualKey(
        isDown: Boolean,
        key: String,
        code: String,
        keyCode: Int,
        shift: Boolean,
        ctrl: Boolean,
        alt: Boolean,
        meta: Boolean
    ) {
        val wv = webViewInstance ?: return
        val qKey = JSONObject.quote(key)
        val qCode = JSONObject.quote(code)
        val js = """
            (function() {
                if (typeof window.dispatchVirtualKey === 'function') {
                    window.dispatchVirtualKey($isDown, $qKey, $qCode, $keyCode, $shift, $ctrl, $alt, $meta);
                    return;
                }
                var target = (document.activeElement && document.activeElement !== document.body)
                    ? document.activeElement
                    : (document.querySelector('canvas') || document.querySelector('video') || document.body || document);
                if (!target) return;
                var type = $isDown ? 'keydown' : 'keyup';
                var ev = new KeyboardEvent(type, {
                    key: $qKey, code: $qCode, keyCode: $keyCode, which: $keyCode,
                    shiftKey: $shift, ctrlKey: $ctrl, altKey: $alt, metaKey: $meta,
                    bubbles: true, cancelable: true, composed: true
                });
                try { Object.defineProperty(ev, 'keyCode', { get: function() { return $keyCode; } }); } catch(e) {}
                try { Object.defineProperty(ev, 'which', { get: function() { return $keyCode; } }); } catch(e) {}
                target.dispatchEvent(ev);
            })();
        """.trimIndent()
        wv.evaluateJavascript(js, null)
    }

    fun dispatchVirtualKeyCombo(keys: List<VirtualKeySpec>) {
        if (keys.isEmpty()) return
        val wv = webViewInstance ?: return
        var shift = false
        var ctrl = false
        var alt = false
        var meta = false
        keys.forEach { k ->
            when (k.code) {
                "ShiftLeft", "ShiftRight" -> shift = true
                "ControlLeft", "ControlRight" -> ctrl = true
                "AltLeft", "AltRight" -> alt = true
                "MetaLeft", "MetaRight" -> meta = true
            }
            dispatchVirtualKey(true, k.key, k.code, k.keyCode, shift, ctrl, alt, meta)
        }
        wv.postDelayed({
            keys.asReversed().forEach { k ->
                dispatchVirtualKey(false, k.key, k.code, k.keyCode, false, false, false, false)
            }
        }, 60L)
    }

    fun typeVirtualText(text: String, pressEnter: Boolean) {
        val wv = webViewInstance ?: return
        val qText = JSONObject.quote(text)
        val js = """
            (function() {
                if (typeof window.typeVirtualText === 'function') {
                    window.typeVirtualText($qText, $pressEnter);
                    return;
                }
                var el = document.activeElement;
                if (el && (el.tagName === 'INPUT' || el.tagName === 'TEXTAREA') && !el.readOnly && !el.disabled) {
                    var proto = el.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
                    var desc = Object.getOwnPropertyDescriptor(proto, 'value');
                    var setter = desc && desc.set ? desc.set.bind(el) : function(v) { el.value = v; };
                    setter((el.value || '') + $qText);
                    el.dispatchEvent(new Event('input', { bubbles: true }));
                    if ($pressEnter && el.form) {
                        try { el.form.requestSubmit ? el.form.requestSubmit() : el.form.submit(); } catch(e) {}
                    }
                }
            })();
        """.trimIndent()
        wv.evaluateJavascript(js, null)
    }

    fun releaseAllVirtualKeys() {
        webViewInstance?.evaluateJavascript(
            "window.releaseAllVirtualKeys && window.releaseAllVirtualKeys();",
            null
        )
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
                val listener = thermalListener as? PowerManager.OnThermalStatusChangedListener
                if (powerManager != null && listener != null) {
                    powerManager.removeThermalStatusListener(listener)
                }
            } catch (e: Exception) {}
            thermalListener = null
        }
        try {
            pcDocumentStartScript?.remove()
            pcDocumentStartScript = null
        } catch (e: Exception) {}
        exitCustomFullscreenView()
        webViewInstance?.destroy()
        webViewInstance = null
        try {
            hapticExecutor.shutdownNow()
        } catch (_: Exception) {}
        super.onDestroy()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    if (!unbufferedDispatchConfigured) {
                        window.decorView.requestUnbufferedDispatch(InputDevice.SOURCE_CLASS_POINTER)
                        unbufferedDispatchConfigured = true
                    }
                } else {
                    window.decorView.requestUnbufferedDispatch(ev)
                }
            } catch (_: Exception) {
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun exitCustomFullscreenView() {
        val fsView = _customFullscreenView.value ?: return
        try {
            (fsView.parent as? ViewGroup)?.removeView(fsView)
        } catch (e: Exception) {}
        _customFullscreenView.value = null
        try {
            customFullscreenCallback?.onCustomViewHidden()
        } catch (e: Exception) {}
        customFullscreenCallback = null
        hideSystemBars()
    }

    private fun hideSystemBars() {
        val windowInsetsController = WindowCompat.getInsetsController(window, window.decorView)
        windowInsetsController.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        windowInsetsController.hide(WindowInsetsCompat.Type.systemBars())
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun getOrCreateWebView(context: Context): WebView {
        if (webViewInstance != null) return webViewInstance!!

        val webView = WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(android.graphics.Color.BLACK)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            }
            isFocusable = true
            isFocusableInTouchMode = true
            requestFocus()

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mediaPlaybackRequiresUserGesture = false
                useWideViewPort = true
                loadWithOverviewMode = true
                allowFileAccess = true
                allowContentAccess = true
                cacheMode = WebSettings.LOAD_DEFAULT
                setSupportMultipleWindows(false)
                javaScriptCanOpenWindowsAutomatically = true
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    safeBrowsingEnabled = false
                }
            }
            applyServiceWebViewSettings(this, activeService)

            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(this, true)
            CookieManager.setAcceptFileSchemeCookies(true)

            // One-time automatic purge of previous corrupted/mismatched auth cookies
            val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            if (!prefs.getBoolean("msa_stable_ua_reset_v1", false)) {
                cookieManager.removeAllCookies(null)
                cookieManager.flush()
                WebStorage.getInstance().deleteAllData()
                prefs.edit().putBoolean("msa_stable_ua_reset_v1", true).apply()
            }
            // One-time HTTP script cache clear (preserves cookies and login sessions)
            if (!prefs.getBoolean("webview_cache_refresh_v2_2", false)) {
                clearCache(true)
                prefs.edit().putBoolean("webview_cache_refresh_v2_2", true).apply()
            }

            // Inject the AndroidControllerBridge to allow synchronous polling and live FPS telemetry from JS
            val bridge = AndroidControllerBridge(
                stateManager = stateManager,
                onVibrateRequested = { duration, strong, weak ->
                    performVibration(duration, strong, weak)
                },
                onFpsUpdated = { fps ->
                    runOnUiThread {
                        _currentFps.intValue = fps
                    }
                },
                isClarityBoostEnabledProvider = {
                    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean("clarity_boost", false)
                },
                isForce60FpsEnabledProvider = {
                    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean("force_60fps", false)
                },
                isFpsCounterEnabledProvider = {
                    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean("show_fps_counter", false)
                },
                isVibrationEnabledProvider = {
                    isHapticsEnabledCache
                },
                onCancelVibrationRequested = {
                    cancelVibration()
                },
                isGfnVividEnabledProvider = {
                    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean("gfn_vivid", false)
                },
                isGfnReflexEnabledProvider = {
                    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean("gfn_reflex", true)
                },
                isMotionSmoothingEnabledProvider = {
                    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean("motion_smoothing", false)
                },
                isDesktopModeRequiredProvider = {
                    activeService.requiresDesktopMode
                },
                isVirtualGamepadEnabledProvider = {
                    activeService.injectVirtualGamepad
                }
            )
            addJavascriptInterface(bridge, "AndroidBridge")

            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest?) {
                    runOnUiThread {
                        try {
                            request?.grant(request.resources)
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                }

                // Native HTML5 Fullscreen support so Chromium WebView sets document.fullscreenEnabled = true
                // Mounted inside MainScreen BELOW the virtual controller & keyboard overlays so controls stay on top!
                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (view == null) {
                        callback?.onCustomViewHidden()
                        return
                    }
                    exitCustomFullscreenView()
                    customFullscreenCallback = callback
                    _customFullscreenView.value = view
                    hideSystemBars()
                }

                override fun onHideCustomView() {
                    exitCustomFullscreenView()
                }

                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    super.onProgressChanged(view, newProgress)
                    _loadingProgress.value = newProgress
                    val minProgress = if (activeService.requiresDesktopMode) 5 else 30
                    if (newProgress >= minProgress && !isThirdPartyAuthUrl(view?.url)) {
                        injectController(view, view?.url)
                    }
                }
            }

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val uri = request?.url ?: return false
                    val scheme = uri.scheme?.lowercase() ?: ""

                    // Allow non-http(s) schemes like msauth:// or intent:// to trigger system apps (e.g. Authenticator)
                    if (scheme != "http" && scheme != "https") {
                        try {
                            val intent = Intent(Intent.ACTION_VIEW, uri)
                            context.startActivity(intent)
                            return true
                        } catch (e: Exception) {
                            return false
                        }
                    }

                    // Flush cookies on navigation so tokens are immediately committed
                    CookieManager.getInstance().flush()
                    return false
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    _loadingProgress.value = 10
                    _canGoBack.value = view?.canGoBack() == true
                    lastInjectedUrl = null
                    isInjectorConfirmedForPage = false
                    CookieManager.getInstance().flush()
                    if (!isThirdPartyAuthUrl(url)) {
                        // Fallback injection only if device WebView did not run document_start script
                        if (activeService == CloudService.GEFORCE_NOW_PC && view != null) {
                            val chromeMajor = detectChromiumMajorVersion(view.context)
                            val script = buildDesktopDocumentStartScript(chromeMajor, getGfnPcProfile())
                            if (script.isNotEmpty()) {
                                view.evaluateJavascript("if (!window.__PC_SPOOF_ACTIVE__) { $script }", null)
                            }
                        }
                        injectController(view, url, force = true)
                    }
                }

                override fun onPageCommitVisible(view: WebView?, url: String?) {
                    super.onPageCommitVisible(view, url)
                    _canGoBack.value = view?.canGoBack() == true
                    if (!isThirdPartyAuthUrl(url)) {
                        injectController(view, url, force = true)
                    }
                }

                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                    super.doUpdateVisitedHistory(view, url, isReload)
                    _canGoBack.value = view?.canGoBack() == true
                    if (!isThirdPartyAuthUrl(url)) {
                        injectController(view, url)
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    _loadingProgress.value = 100
                    _canGoBack.value = view?.canGoBack() == true
                    CookieManager.getInstance().flush()
                    if (!isThirdPartyAuthUrl(url)) {
                        injectController(view, url, force = true)
                    }
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: android.webkit.RenderProcessGoneDetail?
                ): Boolean {
                    android.util.Log.w(
                        "MainActivity",
                        "WebView render process gone (didCrash=${detail?.didCrash()}). Recovering."
                    )
                    return true
                }
            }

            loadUrl(activeService.homeUrl)
        }

        webViewInstance = webView
        return webView
    }

    private fun injectController(view: WebView?, targetUrl: String? = view?.url, force: Boolean = false) {
        val currentUrl = (targetUrl ?: view?.url ?: "").lowercase()
        // NEVER inject controller scripts into third-party login/OAuth pages to prevent anti-bot DOM flags
        if (isThirdPartyAuthUrl(currentUrl)) {
            return
        }
        if (!force && lastInjectedUrl == currentUrl) {
            return
        }
        val shouldInject = when (activeService) {
            CloudService.XBOX_CLOUD -> currentUrl.contains("xbox.com")
            CloudService.WARPLAY_CLOUD -> currentUrl.startsWith("http://") || currentUrl.startsWith("https://")
            CloudService.GEFORCE_NOW_PC -> currentUrl.contains("geforcenow.com")
        }
        if (injectorScript.isNotEmpty() && shouldInject) {
            lastInjectedUrl = currentUrl
            view?.evaluateJavascript(injectorScript) {
                isInjectorConfirmedForPage = true
                val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val isClarity = prefs.getBoolean("clarity_boost", false)
                val isFps = prefs.getBoolean("show_fps_counter", false)
                val isForce60 = prefs.getBoolean("force_60fps", false)
                val isHaptics = prefs.getBoolean("haptics_enabled", true)
                val isGfnVivid = prefs.getBoolean("gfn_vivid", false)
                val isGfnReflex = prefs.getBoolean("gfn_reflex", true)
                val isMotionSmoothing = prefs.getBoolean("motion_smoothing", false)
                view.evaluateJavascript(
                    "window.setClarityBoost && window.setClarityBoost($isClarity); " +
                    "window.setFpsCounterEnabled && window.setFpsCounterEnabled($isFps); " +
                    "window.setForce60Fps && window.setForce60Fps($isForce60); " +
                    "window.setVibrationEnabled && window.setVibrationEnabled($isHaptics); " +
                    "window.setGfnVivid && window.setGfnVivid($isGfnVivid); " +
                    "window.setGfnReflex && window.setGfnReflex($isGfnReflex); " +
                    "window.setMotionSmoothing && window.setMotionSmoothing($isMotionSmoothing);",
                    null
                )
            }
        }
    }

    private fun clearWebData(webView: WebView) {
        try {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            WebStorage.getInstance().deleteAllData()
            webView.clearCache(true)
            webView.clearHistory()
            applyServiceWebViewSettings(webView, activeService)
            webView.loadUrl(activeService.homeUrl)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun performHapticClick() {
        if (!isHapticsEnabledCache) return
        hapticExecutor.execute {
            try {
                val vibrator = getVibrator() ?: return@execute
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(20)
                }
            } catch (_: Exception) {
                // Ignore if device lacks vibrator
            }
        }
    }

    private fun performVibration(durationMs: Long, strongMagnitude: Double, weakMagnitude: Double) {
        if (!isHapticsEnabledCache) return
        val dur = durationMs.coerceIn(10, 1000)
        val amp = ((strongMagnitude + weakMagnitude) / 2.0 * 255.0).toInt().coerceIn(1, 255)
        hapticExecutor.execute {
            try {
                val vibrator = getVibrator() ?: return@execute
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(dur, amp))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(dur)
                }
            } catch (_: Exception) {
                // Ignore
            }
        }
    }

    fun cancelVibration() {
        hapticExecutor.execute {
            try {
                getVibrator()?.cancel()
            } catch (_: Exception) {
                // Ignore
            }
        }
    }

    private fun getVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vibratorManager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
}

@Composable
fun MainScreen(
    stateManager: ControllerStateManager,
    loadingProgress: Int = 0,
    fps: Int = 60,
    canGoBack: Boolean = false,
    customFullscreenView: View? = null,
    onExitCustomFullscreen: () -> Unit = {},
    thermalStatusLabel: String = "Cool",
    onVibrate: (Long, Double, Double) -> Unit,
    onHapticClick: () -> Unit,
    getWebView: () -> WebView
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE) }

    var activeService by remember {
        mutableStateOf(
            CloudService.fromId(
                prefs.getString(MainActivity.PREF_ACTIVE_SERVICE, CloudService.XBOX_CLOUD.id)
            )
        )
    }
    var gfnPcProfile by remember {
        mutableStateOf(
            prefs.getString(MainActivity.PREF_GFN_PC_PROFILE, MainActivity.GFN_PROFILE_CHROMEOS)
                ?: MainActivity.GFN_PROFILE_CHROMEOS
        )
    }
    var pcSpoofDiagnostic by remember { mutableStateOf("") }
    var overlayOpacity by remember { mutableFloatStateOf(prefs.getFloat("overlay_opacity", 0.9f)) }
    var hapticsEnabled by remember { mutableStateOf(prefs.getBoolean("haptics_enabled", true)) }
    var isOverlayVisible by remember { mutableStateOf(!activeService.hideControllerByDefault) }
    var isKeyboardVisible by remember { mutableStateOf(false) }
    var coolModeEnabled by remember { mutableStateOf(prefs.getBoolean("cool_mode", true)) }
    var force60FpsEnabled by remember { mutableStateOf(prefs.getBoolean("force_60fps", false)) }
    var motionSmoothingEnabled by remember { mutableStateOf(prefs.getBoolean("motion_smoothing", false)) }
    var clarityBoostEnabled by remember { mutableStateOf(prefs.getBoolean("clarity_boost", false)) }
    var showFpsCounter by remember { mutableStateOf(prefs.getBoolean("show_fps_counter", false)) }
    var gfnVividEnabled by remember { mutableStateOf(prefs.getBoolean("gfn_vivid", false)) }
    var gfnReflexEnabled by remember { mutableStateOf(prefs.getBoolean("gfn_reflex", true)) }
    var gfnStickCurveEnabled by remember { mutableStateOf(prefs.getBoolean("gfn_stick_curve", true)) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    val webView = remember { getWebView() }

    LaunchedEffect(showSettingsDialog, activeService) {
        if (showSettingsDialog && activeService == CloudService.GEFORCE_NOW_PC) {
            webView.evaluateJavascript(
                "(function(){ return (typeof window.__getPcSpoofDiagnostics === 'function') ? window.__getPcSpoofDiagnostics() : ('Spoof inactive | UA=' + navigator.userAgent.slice(0, 60)); })()"
            ) { raw ->
                val cleaned = raw?.trim()?.removeSurrounding("\"")
                    ?.replace("\\\"", "\"")
                    ?.replace("\\\\", "\\")
                    ?: ""
                pcSpoofDiagnostic = cleaned
            }
        }
    }

    BackHandler(enabled = (customFullscreenView != null) || showSettingsDialog || isKeyboardVisible || canGoBack) {
        when {
            customFullscreenView != null -> onExitCustomFullscreen()
            showSettingsDialog -> showSettingsDialog = false
            isKeyboardVisible -> isKeyboardVisible = false
            webView.canGoBack() -> webView.goBack()
        }
    }

    // Sync Clarity Boost toggle to WebView
    LaunchedEffect(clarityBoostEnabled) {
        webView.evaluateJavascript("window.setClarityBoost && window.setClarityBoost($clarityBoostEnabled);", null)
    }

    // Sync GeForce NOW Vivid Mode toggle to WebView
    LaunchedEffect(gfnVividEnabled) {
        webView.evaluateJavascript("window.setGfnVivid && window.setGfnVivid($gfnVividEnabled);", null)
    }

    // Sync GeForce NOW Reflex Ultra-Low Latency toggle to WebView
    LaunchedEffect(gfnReflexEnabled) {
        webView.evaluateJavascript("window.setGfnReflex && window.setGfnReflex($gfnReflexEnabled);", null)
    }

    // Sync 30-to-60 FPS Motion Smoothing toggle to WebView
    LaunchedEffect(motionSmoothingEnabled) {
        webView.evaluateJavascript("window.setMotionSmoothing && window.setMotionSmoothing($motionSmoothingEnabled);", null)
    }

    // Sync FPS counter toggle to WebView
    LaunchedEffect(showFpsCounter) {
        webView.evaluateJavascript("window.setFpsCounterEnabled && window.setFpsCounterEnabled($showFpsCounter);", null)
    }

    // Sync Force 60+ FPS toggle to WebView
    LaunchedEffect(force60FpsEnabled) {
        webView.evaluateJavascript("window.setForce60Fps && window.setForce60Fps($force60FpsEnabled);", null)
    }

    // Sync Vibration toggle to cached activity flag, WebView, and cancel vibration immediately when turned off
    LaunchedEffect(hapticsEnabled) {
        (context as? MainActivity)?.setHapticsEnabledCached(hapticsEnabled)
        webView.evaluateJavascript("window.setVibrationEnabled && window.setVibrationEnabled($hapticsEnabled);", null)
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // Layer 1: Cloud Gaming WebView (Underneath)
        AndroidView(
            factory = {
                webView.apply {
                    (parent as? android.view.ViewGroup)?.removeView(this)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("xcloud_webview")
        )

        // Layer 1.5: Native HTML5 Fullscreen Video Container (above WebView, BELOW Controller & Keyboard)
        if (customFullscreenView != null) {
            AndroidView(
                factory = { ctx ->
                    android.widget.FrameLayout(ctx).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { container ->
                    if (container.childCount != 1 || container.getChildAt(0) !== customFullscreenView) {
                        container.removeAllViews()
                        (customFullscreenView.parent as? ViewGroup)?.removeView(customFullscreenView)
                        container.addView(
                            customFullscreenView,
                            ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("custom_fullscreen_container")
            )
        }

        // Loading overlay while web content initializes
        if (loadingProgress in 1..95) {
            val isWarplay = activeService == CloudService.WARPLAY_CLOUD
            val isGfnPc = activeService == CloudService.GEFORCE_NOW_PC
            val accentColor = when (activeService) {
                CloudService.WARPLAY_CLOUD -> Color(0xFF0EA5E9)
                CloudService.GEFORCE_NOW_PC -> Color(0xFF76B900)
                CloudService.XBOX_CLOUD -> Color(0xFF107C10)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.75f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (isWarplay || isGfnPc) {
                        Icon(
                            imageVector = Icons.Default.DesktopWindows,
                            contentDescription = activeService.displayName,
                            tint = accentColor,
                            modifier = Modifier.size(48.dp)
                        )
                    } else {
                        XboxLogoIcon(size = 48.dp)
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = when (activeService) {
                            CloudService.WARPLAY_CLOUD -> "Connecting to Warplay Cloud (Desktop Mode)... $loadingProgress%"
                            CloudService.GEFORCE_NOW_PC -> "Connecting to GeForce NOW (PC Mode)... $loadingProgress%"
                            CloudService.XBOX_CLOUD -> "Connecting to Xbox Cloud Gaming... $loadingProgress%"
                        },
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { loadingProgress / 100f },
                        color = accentColor,
                        trackColor = Color(0xFF27272A),
                        modifier = Modifier
                            .width(220.dp)
                            .height(4.dp)
                    )
                }
            }
        }

        // Layer 2: GeForce NOW-style On-Screen Xbox Controller Overlay (enabled on xCloud, Warplay, and GeForce NOW PC Mode)
        if (isOverlayVisible) {
            GFNControllerOverlay(
                stateManager = stateManager,
                opacity = overlayOpacity,
                hapticFeedbackEnabled = hapticsEnabled,
                gfnStickCurve = gfnStickCurveEnabled,
                fps = fps,
                showFps = showFpsCounter,
                onToggleFps = {
                    showFpsCounter = !showFpsCounter
                    prefs.edit().putBoolean("show_fps_counter", showFpsCounter).apply()
                },
                onTriggerHaptic = onHapticClick,
                onOpenSettings = { showSettingsDialog = true },
                modifier = Modifier.testTag("gfn_controller_overlay")
            )
        } else {
            // Floating Restore, Keyboard & Settings Buttons when controller overlay is manually hidden
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FloatingActionButton(
                    onClick = { showSettingsDialog = true },
                    containerColor = Color(0x991E293B),
                    contentColor = Color.White,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("hidden_overlay_settings_fab")
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings"
                    )
                }

                FloatingActionButton(
                    onClick = { isKeyboardVisible = !isKeyboardVisible },
                    containerColor = if (isKeyboardVisible) Color(0xCC0EA5E9) else Color(0x991E293B),
                    contentColor = Color.White,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("toggle_keyboard_fab")
                ) {
                    Icon(
                        imageVector = Icons.Default.Keyboard,
                        contentDescription = "Toggle PC Keyboard"
                    )
                }

                FloatingActionButton(
                    onClick = { isOverlayVisible = true },
                    containerColor = when (activeService) {
                        CloudService.WARPLAY_CLOUD -> Color(0x990284C7)
                        CloudService.GEFORCE_NOW_PC -> Color(0x9976B900)
                        CloudService.XBOX_CLOUD -> Color(0x99107C10)
                    },
                    contentColor = Color.White,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("show_controller_fab")
                ) {
                    Icon(
                        imageVector = Icons.Default.SportsEsports,
                        contentDescription = "Show Controller"
                    )
                }
            }
        }

        // Layer 2.5: Virtual PC Gaming Keyboard Overlay (Bottom Docked)
        if (isKeyboardVisible) {
            val keyboardAccent = when (activeService) {
                CloudService.WARPLAY_CLOUD -> Color(0xFF0EA5E9)
                CloudService.GEFORCE_NOW_PC -> Color(0xFF76B900)
                CloudService.XBOX_CLOUD -> Color(0xFF107C10)
            }
            VirtualKeyboardOverlay(
                accentColor = keyboardAccent,
                hapticsEnabled = hapticsEnabled,
                onTriggerHaptic = onHapticClick,
                onKeyEvent = { isDown, key, code, keyCode, shift, ctrl, alt, meta ->
                    (context as? MainActivity)?.dispatchVirtualKey(
                        isDown, key, code, keyCode, shift, ctrl, alt, meta
                    )
                },
                onKeyCombo = { keys ->
                    (context as? MainActivity)?.dispatchVirtualKeyCombo(keys)
                },
                onSendText = { text, pressEnter ->
                    (context as? MainActivity)?.typeVirtualText(text, pressEnter)
                },
                onReleaseAllKeys = {
                    (context as? MainActivity)?.releaseAllVirtualKeys()
                },
                onDismiss = { isKeyboardVisible = false },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        // Layer 3: Settings Modal
        if (showSettingsDialog) {
            SettingsDialog(
                activeService = activeService,
                onSelectService = { selected ->
                    activeService = selected
                    isOverlayVisible = !selected.hideControllerByDefault
                    (context as? MainActivity)?.switchCloudService(selected)
                },
                gfnPcProfile = gfnPcProfile,
                onSelectGfnPcProfile = { selectedProfile ->
                    gfnPcProfile = selectedProfile
                    (context as? MainActivity)?.switchGfnPcProfile(selectedProfile)
                },
                pcSpoofDiagnostic = pcSpoofDiagnostic,
                opacity = overlayOpacity,
                onOpacityChange = {
                    overlayOpacity = it
                    prefs.edit().putFloat("overlay_opacity", it).apply()
                },
                hapticsEnabled = hapticsEnabled,
                onHapticsToggle = {
                    hapticsEnabled = it
                    prefs.edit().putBoolean("haptics_enabled", it).apply()
                    (context as? MainActivity)?.setHapticsEnabledCached(it)
                },
                overlayVisible = isOverlayVisible,
                onOverlayToggle = { isOverlayVisible = it },
                keyboardVisible = isKeyboardVisible,
                onKeyboardToggle = { isKeyboardVisible = it },
                coolModeEnabled = coolModeEnabled,
                thermalStatusLabel = thermalStatusLabel,
                onCoolModeToggle = { enabled ->
                    coolModeEnabled = enabled
                    prefs.edit().putBoolean("cool_mode", enabled).apply()
                    if (enabled) {
                        // Immediately lock 60Hz and turn off all GPU video shaders to stop overheating
                        force60FpsEnabled = false
                        gfnVividEnabled = false
                        clarityBoostEnabled = false
                        motionSmoothingEnabled = false
                        showFpsCounter = false
                        prefs.edit()
                            .putBoolean("force_60fps", false)
                            .putBoolean("gfn_vivid", false)
                            .putBoolean("clarity_boost", false)
                            .putBoolean("motion_smoothing", false)
                            .putBoolean("show_fps_counter", false)
                            .apply()
                        (context as? MainActivity)?.setDisplayRefreshRate(false)
                    }
                },
                gfnStickCurveEnabled = gfnStickCurveEnabled,
                onGfnStickCurveToggle = {
                    gfnStickCurveEnabled = it
                    prefs.edit().putBoolean("gfn_stick_curve", it).apply()
                },
                force60FpsEnabled = force60FpsEnabled,
                onForce60FpsToggle = {
                    force60FpsEnabled = it
                    if (it) {
                        coolModeEnabled = false
                        prefs.edit().putBoolean("cool_mode", false).apply()
                    }
                    prefs.edit().putBoolean("force_60fps", it).apply()
                    (context as? MainActivity)?.setDisplayRefreshRate(it)
                },
                motionSmoothingEnabled = motionSmoothingEnabled,
                onMotionSmoothingToggle = {
                    motionSmoothingEnabled = it
                    if (it) {
                        coolModeEnabled = false
                        prefs.edit().putBoolean("cool_mode", false).apply()
                    }
                    prefs.edit().putBoolean("motion_smoothing", it).apply()
                },
                gfnReflexEnabled = gfnReflexEnabled,
                onGfnReflexToggle = {
                    gfnReflexEnabled = it
                    prefs.edit().putBoolean("gfn_reflex", it).apply()
                },
                gfnVividEnabled = gfnVividEnabled,
                onGfnVividToggle = {
                    gfnVividEnabled = it
                    if (it) {
                        coolModeEnabled = false
                        prefs.edit().putBoolean("cool_mode", false).apply()
                    }
                    prefs.edit().putBoolean("gfn_vivid", it).apply()
                },
                clarityBoostEnabled = clarityBoostEnabled,
                onClarityBoostToggle = {
                    clarityBoostEnabled = it
                    if (it) {
                        coolModeEnabled = false
                        prefs.edit().putBoolean("cool_mode", false).apply()
                    }
                    prefs.edit().putBoolean("clarity_boost", it).apply()
                },
                showFpsCounter = showFpsCounter,
                onShowFpsCounterToggle = {
                    showFpsCounter = it
                    prefs.edit().putBoolean("show_fps_counter", it).apply()
                },
                onReloadPage = { webView.reload() },
                onGoHome = {
                    (context as? MainActivity)?.applyServiceWebViewSettings(webView, activeService)
                    webView.loadUrl(activeService.homeUrl)
                },
                onClearData = {
                    try {
                        CookieManager.getInstance().removeAllCookies(null)
                        CookieManager.getInstance().flush()
                        WebStorage.getInstance().deleteAllData()
                        webView.clearCache(true)
                        webView.clearHistory()
                        (context as? MainActivity)?.applyServiceWebViewSettings(webView, activeService)
                        webView.loadUrl(activeService.homeUrl)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                },
                onDismiss = {
                    showSettingsDialog = false
                    webView.requestFocus()
                    webView.evaluateJavascript(
                        "try { window.dispatchEvent(new FocusEvent('focus')); } catch(e) { window.dispatchEvent(new Event('focus')); }",
                        null
                    )
                }
            )
        }
    }
}

/**
 * Kept for test backward-compatibility with GreetingScreenshotTest
 */
@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    Text(text = "Hello $name!", modifier = modifier)
}
