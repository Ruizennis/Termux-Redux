package com.termux.redux.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.termux.redux.ReduxPrefs
import com.termux.shared.logger.Logger
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences
import com.termux.shared.termux.settings.preferences.TermuxPreferenceConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReduxSettingsScreen(
    onBack: () -> Unit,
    onOpenLegacySection: (String) -> Unit,
    onThemeChanged: (String, Boolean, String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var themeMode by remember { mutableStateOf(if (ReduxPrefs.themeMode == "oled") "dark" else ReduxPrefs.themeMode) }
    var useOled by remember { mutableStateOf(ReduxPrefs.useOled || ReduxPrefs.themeMode == "oled") }
    var useDynamicColors by remember { mutableStateOf(ReduxPrefs.useDynamicColors) }
    var accentPreset by remember { mutableStateOf(ReduxPrefs.accentPreset) }
    var extraKeyUseMonet by remember { mutableStateOf(ReduxPrefs.extraKeyUseMonet) }
    var extraKeyActiveColor by remember { mutableStateOf(ReduxPrefs.extraKeyActiveColor) }
    var extraKeyBgOnly by remember { mutableStateOf(ReduxPrefs.extraKeyBgOnly) }
    var showFRow by remember { mutableStateOf(ReduxPrefs.showFRow) }

    var expertMode by remember { mutableStateOf(ReduxPrefs.expertMode) }
    var motionBlurEnabled by remember { mutableStateOf(ReduxPrefs.motionBlurEnabled) }
    var motionBlurStrength by remember { mutableFloatStateOf(ReduxPrefs.motionBlurStrength) }
    var motionBlurThreshold by remember { mutableFloatStateOf(ReduxPrefs.motionBlurThreshold) }

    var highlightLinks by remember { mutableStateOf(ReduxPrefs.highlightLinks) }
    var linkColorHex by remember { mutableStateOf(ReduxPrefs.linkColorHex) }

    // Legacy Termux preferences (exact same SharedPreferences store and keys)
    val termuxPrefs = remember { TermuxAppSharedPreferences.build(context, true) }
    var softKeyboardEnabled by remember {
        mutableStateOf(
            termuxPrefs?.isSoftKeyboardEnabled
                ?: TermuxPreferenceConstants.TERMUX_APP.DEFAULT_VALUE_KEY_SOFT_KEYBOARD_ENABLED
        )
    }
    var softKeyboardOnlyIfNoHardware by remember {
        mutableStateOf(
            termuxPrefs?.isSoftKeyboardEnabledOnlyIfNoHardware
                ?: TermuxPreferenceConstants.TERMUX_APP.DEFAULT_VALUE_KEY_SOFT_KEYBOARD_ENABLED_ONLY_IF_NO_HARDWARE
        )
    }
    var terminalMarginAdjustment by remember {
        mutableStateOf(
            termuxPrefs?.isTerminalMarginAdjustmentEnabled
                ?: TermuxPreferenceConstants.TERMUX_APP.DEFAULT_TERMINAL_MARGIN_ADJUSTMENT
        )
    }
    var logLevel by remember { mutableIntStateOf(termuxPrefs?.logLevel ?: Logger.DEFAULT_LOG_LEVEL) }
    var keyLoggingEnabled by remember {
        mutableStateOf(
            termuxPrefs?.isTerminalViewKeyLoggingEnabled
                ?: TermuxPreferenceConstants.TERMUX_APP.DEFAULT_VALUE_TERMINAL_VIEW_KEY_LOGGING_ENABLED
        )
    }
    var pluginErrorNotifications by remember {
        mutableStateOf(
            termuxPrefs?.arePluginErrorNotificationsEnabled(false)
                ?: TermuxPreferenceConstants.TERMUX_APP.DEFAULT_VALUE_PLUGIN_ERROR_NOTIFICATIONS_ENABLED
        )
    }
    var crashReportNotifications by remember {
        mutableStateOf(
            termuxPrefs?.areCrashReportNotificationsEnabled(false)
                ?: TermuxPreferenceConstants.TERMUX_APP.DEFAULT_VALUE_CRASH_REPORT_NOTIFICATIONS_ENABLED
        )
    }

    var bgWallpaperMode by remember { mutableStateOf(ReduxPrefs.bgWallpaperMode) }
    var bgImagePath by remember { mutableStateOf(ReduxPrefs.bgImagePath) }
    var bgOpacity by remember { mutableFloatStateOf(ReduxPrefs.bgOpacity) }
    var bgDim by remember { mutableFloatStateOf(ReduxPrefs.bgDim) }
    var bgBlurDp by remember { mutableFloatStateOf(ReduxPrefs.bgBlurDp) }

    var borderColorHex by remember { mutableStateOf(ReduxPrefs.borderColorHex) }
    var borderAlpha by remember { mutableFloatStateOf(ReduxPrefs.borderAlpha) }
    var borderThicknessDp by remember { mutableFloatStateOf(ReduxPrefs.borderThicknessDp) }

    var hideStatusBar by remember { mutableStateOf(ReduxPrefs.hideStatusBar) }
    var hideNavBar by remember { mutableStateOf(ReduxPrefs.hideNavBar) }
    var doubleBackToExit by remember { mutableStateOf(ReduxPrefs.doubleBackToExit) }
    var apkInstallerMode by remember { mutableStateOf(ReduxPrefs.apkInstallerMode) }
    var apkInstallerPackage by remember { mutableStateOf(ReduxPrefs.apkInstallerPackage) }
    var githubRepo by remember { mutableStateOf(ReduxPrefs.githubRepo) }
    var githubPat by remember { mutableStateOf(ReduxPrefs.githubPat) }
    var updateStatus by remember { mutableStateOf("Checks latest GitHub Release on main") }
    var checkingUpdates by remember { mutableStateOf(false) }

    val fontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    val dir = File(TermuxConstants.TERMUX_DATA_HOME_DIR_PATH).apply { mkdirs() }
                    val out = File(dir, "font.ttf")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(out).use { output -> input.copyTo(output) }
                    }
                    context.sendBroadcast(Intent("com.termux.app.reload_style").setPackage(context.packageName))
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Custom font applied", Toast.LENGTH_SHORT).show()
                    }
                }.onFailure {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Font error: ${it.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    var showColorDialog by remember { mutableStateOf(false) }
    var showFontDialog by remember { mutableStateOf(false) }
    var showSetupWizard by remember { mutableStateOf(false) }
    var showIconDialog by remember { mutableStateOf(false) }
    var selectedIcon by remember { mutableStateOf(ReduxPrefs.selectedAppIcon) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val outFile = File(context.filesDir, "redux_bg_image.png")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output -> input.copyTo(output) }
                }
                ReduxPrefs.save(context) { putString("bg_image_path", outFile.absolutePath) }
                withContext(Dispatchers.Main) {
                    bgImagePath = outFile.absolutePath
                    Toast.makeText(context, "Background image saved", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    var page by remember { mutableStateOf("home") }
    val scrollState = rememberScrollState()
    BackHandler(enabled = page != "home") {
        page = if (page == "logs") "debugging" else "home"
    }

    if (page == "logs") {
        ReduxLogsScreen(onBack = { page = "debugging" })
        return
    }

    val pageTitle = when (page) {
        "appearance" -> "Appearance"
        "mirrors" -> "Mirrors"
        "terminal" -> "Terminal"
        "updates" -> "Updates & GitHub"
        "backup" -> "Backup & Setup"
        "shizuku" -> "Shizuku & rish"
        "debugging" -> "Debugging"
        "about" -> "About & Credits"
        else -> "Settings"
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(pageTitle, fontWeight = FontWeight.Medium) },
                navigationIcon = {
                    IconButton(onClick = { if (page == "home") onBack() else page = "home" }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .scrollMotionBlur(
                    scrollState = scrollState,
                    enabled = motionBlurEnabled,
                    maxBlurDp = motionBlurStrength,
                    velocityThreshold = motionBlurThreshold,
                )
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (page) {
                "home" -> {
                    Text("Basics", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp, top = 4.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        ChromeSettingsRow(Icons.Rounded.Palette, "Appearance", "Theme, icon, background & key color", isFirst = true) { page = "appearance" }
                        ChromeSettingsRow(Icons.Rounded.Speed, "Mirrors", "Repository & speed test") { page = "mirrors" }
                        ChromeSettingsRow(Icons.Rounded.Terminal, "Terminal", "Styling, font & keyboard", isLast = true) { page = "terminal" }
                    }
                    Text("Advanced", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp, top = 12.dp))
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
                            SwitchRow(
                                icon = Icons.Rounded.Science,
                                title = "Expert mode",
                                subtitle = "Show Shizuku, debugging & power-user options",
                                checked = expertMode,
                                onCheckedChange = {
                                    expertMode = it
                                    ReduxPrefs.save(context) { putBoolean("expert_mode", it) }
                                },
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        ChromeSettingsRow(Icons.Rounded.SystemUpdate, "Updates & GitHub", "Repo, PAT, release checks", isFirst = true) { page = "updates" }
                        ChromeSettingsRow(Icons.Rounded.Backup, "Backup & Setup", "Create backup, import & setup wizard") { page = "backup" }
                        AnimatedVisibility(
                            visible = expertMode,
                            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                ChromeSettingsRow(Icons.Rounded.Build, "Shizuku & rish", "Install rish & fix Phantom Process Killer") { page = "shizuku" }
                                ChromeSettingsRow(Icons.Rounded.BugReport, "Debugging", "Logs, logcat level, key logging & crash alerts") { page = "debugging" }
                            }
                        }
                        ChromeSettingsRow(Icons.Rounded.Info, "About & Credits", "Termux Redux & upstream Termux", isLast = true) { page = "about" }
                    }
                }
                "about" -> {
                    ReduxCard(title = "Termux Redux") {
                        Text("Based on the open-source Termux app", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            ChromeSettingsRow(GitHubIcon, "Termux Redux on GitHub", "github.com/Ruizennis/Termux-Redux", isFirst = true) { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/Ruizennis/Termux-Redux"))) }
                            ChromeSettingsRow(GitHubIcon, "Upstream Termux", "github.com/termux/termux-app") { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/termux/termux-app"))) }
                            ChromeSettingsRow(GitHubIcon, "Termux Packages", "github.com/termux/termux-packages") { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/termux/termux-packages"))) }
                            ChromeSettingsRow(Icons.Rounded.Info, "License", "GNU GPL v3.0", isLast = true) { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.gnu.org/licenses/gpl-3.0.html"))) }
                        }
                    }
                }
                "appearance" -> {
            ReduxCard(
                title = "Display & Material You",
                onRevert = {
                    themeMode = "system"
                    useOled = false
                    useDynamicColors = true
                    accentPreset = "teal"
                    hideStatusBar = false
                    hideNavBar = false
                    doubleBackToExit = false
                    ReduxPrefs.save(context) {
                        putString("theme_mode", "system")
                        putBoolean("use_oled", false)
                        putBoolean("use_dynamic_colors", true)
                        putString("accent_preset", "teal")
                        putBoolean("hide_status_bar", false)
                        putBoolean("hide_nav_bar", false)
                        putBoolean("double_back_to_exit", false)
                    }
                    onThemeChanged("system", true, "teal")
                },
            ) {
                Text("Theme", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("system" to "System", "light" to "Light", "dark" to "Dark").forEach { (key, label) ->
                        FilterChip(
                            selected = themeMode == key,
                            onClick = {
                                themeMode = key
                                ReduxPrefs.save(context) { putString("theme_mode", key) }
                                onThemeChanged(themeMode, useDynamicColors, accentPreset)
                            },
                            label = { Text(label) },
                        )
                    }
                }
                SwitchRow(
                    icon = Icons.Rounded.DarkMode,
                    title = "Pure black / OLED",
                    subtitle = "True black in dark mode, pure white in light mode",
                    checked = useOled,
                    onCheckedChange = {
                        useOled = it
                        ReduxPrefs.save(context) { putBoolean("use_oled", it) }
                        ReduxPrefs.load(context)
                        onThemeChanged(if (it && themeMode == "dark") "oled" else themeMode, useDynamicColors, accentPreset)
                    },
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SwitchRow(
                        icon = Icons.Rounded.Palette,
                        title = "Use system colors",
                        subtitle = "Apply Material You dynamic colors",
                        checked = useDynamicColors,
                        onCheckedChange = {
                            useDynamicColors = it
                            ReduxPrefs.save(context) { putBoolean("use_dynamic_colors", it) }
                            onThemeChanged(themeMode, useDynamicColors, accentPreset)
                        },
                    )
                }
                AnimatedVisibility(
                    visible = !useDynamicColors || Build.VERSION.SDK_INT < Build.VERSION_CODES.S,
                    enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Accent color", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AccentPresets.forEach { (key, color) ->
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                        .border(
                                            width = if (accentPreset == key) 3.dp else 0.dp,
                                            color = if (accentPreset == key) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                            shape = CircleShape,
                                        )
                                        .clickable {
                                            accentPreset = key
                                            ReduxPrefs.save(context) { putString("accent_preset", key) }
                                            onThemeChanged(themeMode, useDynamicColors, accentPreset)
                                        }
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                SwitchRow(
                    icon = Icons.Rounded.VisibilityOff,
                    title = "Hide top status bar",
                    checked = hideStatusBar,
                    onCheckedChange = {
                        hideStatusBar = it
                        ReduxPrefs.save(context) { putBoolean("hide_status_bar", it) }
                    },
                )
                SwitchRow(
                    icon = Icons.Rounded.VisibilityOff,
                    title = "Hide bottom navigation bar",
                    checked = hideNavBar,
                    onCheckedChange = {
                        hideNavBar = it
                        ReduxPrefs.save(context) { putBoolean("hide_nav_bar", it) }
                    },
                )
                SwitchRow(
                    icon = Icons.Rounded.ExitToApp,
                    title = "Swipe back twice to exit",
                    subtitle = "Prevent accidentally closing the terminal",
                    checked = doubleBackToExit,
                    onCheckedChange = {
                        doubleBackToExit = it
                        ReduxPrefs.save(context) { putBoolean("double_back_to_exit", it) }
                    },
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ReduxCard(
                    title = "Motion Blur",
                    onRevert = {
                        motionBlurEnabled = false
                        motionBlurStrength = 8f
                        motionBlurThreshold = 1400f
                        ReduxPrefs.save(context) {
                            putBoolean("motion_blur_enabled", false)
                            putFloat("motion_blur_strength", 8f)
                            putFloat("motion_blur_threshold", 1400f)
                        }
                    },
                ) {
                    SwitchRow(
                        icon = Icons.Rounded.BlurOn,
                        title = "Scroll motion blur",
                        subtitle = "Apply vertical blur while fast-scrolling settings (Android 12+)",
                        checked = motionBlurEnabled,
                        onCheckedChange = {
                            motionBlurEnabled = it
                            ReduxPrefs.save(context) { putBoolean("motion_blur_enabled", it) }
                        },
                    )
                    AnimatedVisibility(
                        visible = motionBlurEnabled,
                        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SliderRow("Strength", motionBlurStrength, 2f..20f, "${motionBlurStrength.toInt()} dp") {
                                motionBlurStrength = it
                                ReduxPrefs.save(context) { putFloat("motion_blur_strength", it) }
                            }
                            SliderRow("Velocity threshold", motionBlurThreshold, 400f..3000f, "${motionBlurThreshold.toInt()} px/s") {
                                motionBlurThreshold = it
                                ReduxPrefs.save(context) { putFloat("motion_blur_threshold", it) }
                            }
                        }
                    }
                }
            }

            ReduxCard(
                title = "App Icon",
                onRevert = {
                    selectedIcon = "othala"
                    com.termux.redux.ReduxIconManager.setIcon(context, "othala")
                    Toast.makeText(context, "Icon reset to default", Toast.LENGTH_SHORT).show()
                },
            ) {
                ActionRow(
                    icon = Icons.Rounded.Apps,
                    title = "Launcher icon",
                    subtitle = "Active: ${com.termux.redux.ReduxIconManager.labelFor(selectedIcon)}",
                    onClick = { showIconDialog = true },
                )
            }


            // --- Background Card (terminal only) ---

            ReduxCard(
                title = "Terminal Background",
                onRevert = {
                    if (bgImagePath.isNotEmpty()) File(bgImagePath).delete()
                    bgWallpaperMode = true
                    bgImagePath = ""
                    bgOpacity = 0.85f
                    bgDim = 0.35f
                    bgBlurDp = 0f
                    ReduxPrefs.save(context) {
                        putBoolean("bg_wallpaper_mode", true)
                        putString("bg_image_path", "")
                        putFloat("bg_opacity", 0.85f)
                        putFloat("bg_dim", 0.35f)
                        putFloat("bg_blur_dp", 0f)
                    }
                },
            ) {
                SwitchRow(
                    icon = Icons.Rounded.Wallpaper,
                    title = "Translucent wallpaper mode",
                    subtitle = "Show Android wallpaper behind terminal",
                    checked = bgWallpaperMode,
                    onCheckedChange = {
                        bgWallpaperMode = it
                        ReduxPrefs.save(context) { putBoolean("bg_wallpaper_mode", it) }
                    },
                )
                AnimatedVisibility(
                    visible = bgWallpaperMode,
                    enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    imagePicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                shape = RoundedCornerShape(50),
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Pick image")
                            }
                            if (bgImagePath.isNotEmpty()) {
                                TextButton(onClick = {
                                    File(bgImagePath).delete()
                                    bgImagePath = ""
                                    ReduxPrefs.save(context) { putString("bg_image_path", "") }
                                }) { Text("Clear") }
                            }
                        }
                        SliderRow("Terminal opacity", bgOpacity, 0.1f..1f, "${(bgOpacity * 100).toInt()}%") {
                            bgOpacity = it
                            ReduxPrefs.save(context) { putFloat("bg_opacity", it) }
                        }
                        SliderRow("Dim overlay", bgDim, 0f..0.9f, "${(bgDim * 100).toInt()}%") {
                            bgDim = it
                            ReduxPrefs.save(context) { putFloat("bg_dim", it) }
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            SliderRow("Blur radius", bgBlurDp, 0f..25f, "${bgBlurDp.toInt()} dp") {
                                bgBlurDp = it
                                ReduxPrefs.save(context) { putFloat("bg_blur_dp", it) }
                            }
                        }
                    }
                }
            }

            ReduxCard(
                title = "Active Extra-Key Color",
                onRevert = {
                    extraKeyBgOnly = false
                    extraKeyUseMonet = true
                    extraKeyActiveColor = 0xFF22D3EE.toInt()
                    ReduxPrefs.save(context) {
                        putBoolean("extra_key_bg_only", false)
                        putBoolean("extra_key_use_monet", true)
                        putInt("extra_key_active_color", 0xFF22D3EE.toInt())
                    }
                },
            ) {
                SwitchRow(
                    icon = Icons.Rounded.Highlight,
                    title = "Background pill only",
                    subtitle = "Tint active key pill instead of changing text color",
                    checked = extraKeyBgOnly,
                    onCheckedChange = {
                        extraKeyBgOnly = it
                        ReduxPrefs.save(context) { putBoolean("extra_key_bg_only", it) }
                        ReduxPrefs.load(context)
                    },
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SwitchRow(
                        icon = Icons.Rounded.Palette,
                        title = "Use Material You",
                        subtitle = "Match active Ctrl/Alt/Shift text to wallpaper accent",
                        checked = extraKeyUseMonet,
                        onCheckedChange = {
                            extraKeyUseMonet = it
                            ReduxPrefs.save(context) { putBoolean("extra_key_use_monet", it) }
                            ReduxPrefs.load(context)
                        },
                    )
                }
                val ekColors = listOf(
                    0xFF22D3EE.toInt(),
                    0xFF60A5FA.toInt(),
                    0xFF4ADE80.toInt(),
                    0xFFFBBF24.toInt(),
                    0xFFFB7185.toInt(),
                    0xFFA78BFA.toInt(),
                    0xFFF87171.toInt(),
                    0xFFFFFFFF.toInt(),
                )
                AnimatedVisibility(
                    visible = !extraKeyUseMonet || Build.VERSION.SDK_INT < Build.VERSION_CODES.S,
                    enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                ) {
                    Column {
                        Text(
                            "Highlight color",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ekColors.forEach { argb ->
                                val selected = !extraKeyUseMonet && extraKeyActiveColor == argb
                                Surface(
                                    onClick = {
                                        extraKeyUseMonet = false
                                        extraKeyActiveColor = argb
                                        ReduxPrefs.save(context) {
                                            putBoolean("extra_key_use_monet", false)
                                            putInt("extra_key_active_color", argb)
                                        }
                                        ReduxPrefs.load(context)
                                    },
                                    shape = androidx.compose.foundation.shape.CircleShape,
                                    color = Color(argb),
                                    border = androidx.compose.foundation.BorderStroke(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.25f),
                                    ),
                                    modifier = Modifier.size(30.dp),
                                ) {}
                            }
                        }
                    }
                }
            }

            ReduxCard(
                title = "Clickable Links",
                onRevert = {
                    highlightLinks = true
                    linkColorHex = "#64B5F6"
                    ReduxPrefs.save(context) {
                        putBoolean("highlight_links", true)
                        putString("link_color_hex", "#64B5F6")
                    }
                    com.termux.redux.ReduxLinks.applyPrefs(context)
                },
            ) {
                val presets = listOf(
                    "Light Blue" to "#64B5F6",
                    "Cyan" to "#4DD0E1",
                    "Mint" to "#81C784",
                    "Lavender" to "#B39DDB",
                    "Amber" to "#FFD54F",
                )
                SwitchRow(
                    icon = Icons.Rounded.Palette,
                    title = "Underline clickable URLs",
                    subtitle = "Double-tap any http:// or https:// link to open it",
                    checked = highlightLinks,
                    onCheckedChange = {
                        highlightLinks = it
                        ReduxPrefs.save(context) { putBoolean("highlight_links", it) }
                        com.termux.redux.ReduxLinks.applyPrefs(context)
                    },
                )
                AnimatedVisibility(
                    visible = highlightLinks,
                    enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    ) {
                        presets.forEach { (label, hex) ->
                            FilterChip(
                                selected = linkColorHex.equals(hex, ignoreCase = true),
                                onClick = {
                                    linkColorHex = hex
                                    ReduxPrefs.save(context) { putString("link_color_hex", hex) }
                                    com.termux.redux.ReduxLinks.applyPrefs(context)
                                },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }
                }
                "mirrors" -> {
            ReduxMirrorCard()


                }
                "terminal" -> {
            // --- Styling Card (merged Termux:Styling) ---

            ReduxCard(title = "Terminal Styling") {

                ActionRow(
                    icon = Icons.Rounded.ColorLens,
                    title = "Color scheme",
                    subtitle = "Search and preview built-in themes",
                    onClick = { showColorDialog = true },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        listOf(File(TermuxConstants.TERMUX_HOME_DIR_PATH, ".termux/colors.properties"), File(TermuxConstants.TERMUX_HOME_DIR_PATH, ".config/termux/colors.properties"), File(TermuxConstants.TERMUX_DATA_HOME_DIR_PATH, "colors.properties")).forEach { if (it.exists()) it.delete() }
                        context.sendBroadcast(Intent("com.termux.app.reload_style").setPackage(context.packageName))
                        Toast.makeText(context, "Color scheme reset to default", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset colors")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ActionRow(
                    icon = Icons.Rounded.FontDownload,
                    title = "Terminal font",
                    subtitle = "Default offline; others download on demand",
                    onClick = { showFontDialog = true },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { fontPicker.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/octet-stream", "*/*")) },
                        shape = RoundedCornerShape(50),
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Upload font")
                    }
                    TextButton(onClick = {
                        listOf(File(TermuxConstants.TERMUX_HOME_DIR_PATH, ".termux/font.ttf"), File(TermuxConstants.TERMUX_HOME_DIR_PATH, ".config/termux/font.ttf"), File(TermuxConstants.TERMUX_DATA_HOME_DIR_PATH, "font.ttf")).forEach { if (it.exists()) it.delete() }
                        context.sendBroadcast(Intent("com.termux.app.reload_style").setPackage(context.packageName))
                        Toast.makeText(context, "Font reset to default", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset font")
                    }
                }
            }

            ReduxCard(
                title = "Extra Keys Bar",
                onRevert = {
                    showFRow = false
                    ReduxPrefs.save(context) { putBoolean("show_f_row", false) }
                    context.sendBroadcast(Intent("com.termux.app.reload_style").setPackage(context.packageName))
                },
            ) {
                SwitchRow(
                    icon = Icons.Rounded.Keyboard,
                    title = "Swipeable F1–F12 bar",
                    subtitle = "Swipe the extra keys bar to access F1–F6 and F7–F12",
                    checked = showFRow,
                    onCheckedChange = {
                        showFRow = it
                        ReduxPrefs.save(context) { putBoolean("show_f_row", it) }
                        context.sendBroadcast(Intent("com.termux.app.reload_style").setPackage(context.packageName))
                    },
                )
            }

            ReduxCard(
                title = "Keyboard & View",
                onRevert = {
                    softKeyboardEnabled = TermuxPreferenceConstants.TERMUX_APP.DEFAULT_VALUE_KEY_SOFT_KEYBOARD_ENABLED
                    softKeyboardOnlyIfNoHardware = TermuxPreferenceConstants.TERMUX_APP.DEFAULT_VALUE_KEY_SOFT_KEYBOARD_ENABLED_ONLY_IF_NO_HARDWARE
                    terminalMarginAdjustment = TermuxPreferenceConstants.TERMUX_APP.DEFAULT_TERMINAL_MARGIN_ADJUSTMENT
                    termuxPrefs?.setSoftKeyboardEnabled(softKeyboardEnabled)
                    termuxPrefs?.setSoftKeyboardEnabledOnlyIfNoHardware(softKeyboardOnlyIfNoHardware)
                    termuxPrefs?.setTerminalMarginAdjustment(terminalMarginAdjustment)
                },
            ) {
                SwitchRow(
                    icon = Icons.Rounded.Keyboard,
                    title = "Soft keyboard",
                    subtitle = "Enable the on-screen keyboard in terminal sessions",
                    checked = softKeyboardEnabled,
                    onCheckedChange = {
                        softKeyboardEnabled = it
                        termuxPrefs?.setSoftKeyboardEnabled(it)
                    },
                )
                AnimatedVisibility(
                    visible = softKeyboardEnabled,
                    enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                ) {
                    SwitchRow(
                        icon = Icons.Rounded.KeyboardHide,
                        title = "Only if no hardware keyboard",
                        subtitle = "Hide soft keyboard when a physical keyboard is attached",
                        checked = softKeyboardOnlyIfNoHardware,
                        onCheckedChange = {
                            softKeyboardOnlyIfNoHardware = it
                            termuxPrefs?.setSoftKeyboardEnabledOnlyIfNoHardware(it)
                        },
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                SwitchRow(
                    icon = Icons.Rounded.ViewAgenda,
                    title = "Terminal margin adjustment",
                    subtitle = "Prevent soft keyboard from covering bottom of terminal",
                    checked = terminalMarginAdjustment,
                    onCheckedChange = {
                        terminalMarginAdjustment = it
                        termuxPrefs?.setTerminalMarginAdjustment(it)
                    },
                )
            }

            ReduxCard(
                title = "APK Installer (redux-open)",
                onRevert = {
                    apkInstallerMode = "default"
                    apkInstallerPackage = ""
                    ReduxPrefs.save(context) {
                        putString("apk_installer_mode", "default")
                        putString("apk_installer_package", "")
                    }
                },
            ) {
                Text(
                    "Choose how APKs are installed when opened with redux-open.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                ) {
                    listOf(
                        "default" to "Default",
                        "shizuku" to "Shizuku",
                        "custom" to "Custom app",
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = apkInstallerMode == key,
                            onClick = {
                                apkInstallerMode = key
                                ReduxPrefs.save(context) { putString("apk_installer_mode", key) }
                            },
                            label = { Text(label) },
                        )
                    }
                }
                AnimatedVisibility(
                    visible = apkInstallerMode == "custom",
                    enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                ) {
                    OutlinedTextField(
                        value = apkInstallerPackage,
                        onValueChange = {
                            apkInstallerPackage = it
                            ReduxPrefs.save(context) { putString("apk_installer_package", it.trim()) }
                        },
                        label = { Text("Package name") },
                        placeholder = { Text("e.g. com.rosan.installer.x") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )
                }
                if (apkInstallerMode == "shizuku") {
                    Text(
                        "Streams APK bytes to pm install via rish. Requires Shizuku & rish to be set up under Expert mode.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
                }
                "updates" -> {
            ReduxCard(
                title = "Updates",
                onRevert = {
                    githubRepo = "Ruizennis/Termux-Redux"
                    githubPat = ""
                    updateStatus = "Checks latest GitHub Release on main"
                    ReduxPrefs.save(context) {
                        putString("github_repo", "Ruizennis/Termux-Redux")
                        putString("github_pat", "")
                    }
                },
            ) {
                OutlinedTextField(
                    value = githubRepo,
                    onValueChange = {
                        githubRepo = it
                        ReduxPrefs.save(context) { putString("github_repo", it.trim()) }
                    },
                    label = { Text("GitHub Repo (owner/name)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                )
                OutlinedTextField(
                    value = githubPat,
                    onValueChange = {
                        githubPat = it
                        ReduxPrefs.save(context) { putString("github_pat", it.trim()) }
                    },
                    label = { Text("GitHub PAT (optional for releases)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                )
                Button(
                    onClick = {
                        if (checkingUpdates) return@Button
                        checkingUpdates = true
                        updateStatus = "Checking latest build..."
                        scope.launch {
                            updateStatus = com.termux.redux.ReduxUpdater.downloadAndInstallLatest(context, githubRepo, githubPat) { updateStatus = it }
                            checkingUpdates = false
                        }
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (checkingUpdates) "Checking..." else "Check for Updates", fontWeight = FontWeight.SemiBold)
                }
                Text(
                    text = updateStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }


                }
                "backup" -> {
            ReduxCard(title = "Create Backup") {
                ReduxBackupCard()
            }
            ReduxCard(title = "Setup & Restore") {
                ActionRow(
                    icon = Icons.Rounded.PhonelinkSetup,
                    title = "Import from another Termux",
                    subtitle = "Copy export command & import .tar.gz backup",
                    onClick = { showSetupWizard = true },
                )
            }
                }
                "shizuku" -> {
            ReduxShizukuCard()
                }
                "debugging" -> {
            ReduxCard(
                title = "Logging & Alerts",
                onRevert = {
                    logLevel = Logger.DEFAULT_LOG_LEVEL
                    keyLoggingEnabled = TermuxPreferenceConstants.TERMUX_APP.DEFAULT_VALUE_TERMINAL_VIEW_KEY_LOGGING_ENABLED
                    pluginErrorNotifications = TermuxPreferenceConstants.TERMUX_APP.DEFAULT_VALUE_PLUGIN_ERROR_NOTIFICATIONS_ENABLED
                    crashReportNotifications = TermuxPreferenceConstants.TERMUX_APP.DEFAULT_VALUE_CRASH_REPORT_NOTIFICATIONS_ENABLED
                    termuxPrefs?.setLogLevel(context, logLevel)
                    termuxPrefs?.setTerminalViewKeyLoggingEnabled(keyLoggingEnabled)
                    termuxPrefs?.setPluginErrorNotificationsEnabled(pluginErrorNotifications)
                    termuxPrefs?.setCrashReportNotificationsEnabled(crashReportNotifications)
                },
            ) {
                Text("Logcat log level", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                ) {
                    listOf(
                        Logger.LOG_LEVEL_OFF to "Off",
                        Logger.LOG_LEVEL_NORMAL to "Normal",
                        Logger.LOG_LEVEL_DEBUG to "Debug",
                        Logger.LOG_LEVEL_VERBOSE to "Verbose",
                    ).forEach { (level, label) ->
                        FilterChip(
                            selected = logLevel == level,
                            onClick = {
                                logLevel = level
                                termuxPrefs?.setLogLevel(context, level)
                            },
                            label = { Text(label) },
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                SwitchRow(
                    icon = Icons.Rounded.Keyboard,
                    title = "Terminal key logging",
                    subtitle = "Log key press events to logcat",
                    checked = keyLoggingEnabled,
                    onCheckedChange = {
                        keyLoggingEnabled = it
                        termuxPrefs?.setTerminalViewKeyLoggingEnabled(it)
                    },
                )
                SwitchRow(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "Plugin error notifications",
                    subtitle = "Show toast and notification on plugin errors",
                    checked = pluginErrorNotifications,
                    onCheckedChange = {
                        pluginErrorNotifications = it
                        termuxPrefs?.setPluginErrorNotificationsEnabled(it)
                    },
                )
                SwitchRow(
                    icon = Icons.Rounded.ReportProblem,
                    title = "Crash report notifications",
                    subtitle = "Notify when a crash report is available",
                    checked = crashReportNotifications,
                    onCheckedChange = {
                        crashReportNotifications = it
                        termuxPrefs?.setCrashReportNotificationsEnabled(it)
                    },
                )
            }
            ReduxLogsCard(onOpenLogsScreen = { page = "logs" })
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showIconDialog) {
        AlertDialog(
            onDismissRequest = { showIconDialog = false },
            title = { Text("App icon", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        "Select an icon for this app on the home screen and app drawer.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    com.termux.redux.ReduxIconManager.options.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            rowItems.forEach { opt ->
                                val isSelected = selectedIcon == opt.key
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            selectedIcon = opt.key
                                            com.termux.redux.ReduxIconManager.setIcon(context, opt.key)
                                            showIconDialog = false
                                            Toast.makeText(context, "Icon updated to ${opt.label}", Toast.LENGTH_SHORT).show()
                                        }
                                        .padding(8.dp),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(68.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black)
                                            .border(
                                                width = if (isSelected) 3.dp else 1.dp,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                shape = CircleShape,
                                            ),
                                    ) {
                                        Image(
                                            painter = painterResource(id = opt.fgDrawableRes),
                                            contentDescription = opt.label,
                                            modifier = Modifier.size(62.dp),
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = opt.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showIconDialog = false }) { Text("Cancel") } },
        )
    }

    if (showSetupWizard) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showSetupWizard = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            ReduxSetupScreen(onDone = { showSetupWizard = false })
        }
    }

    if (showColorDialog) {
        AssetPickerDialog(
            title = "Select Color Scheme",
            assetDir = "styling/colors",
            onDismiss = { showColorDialog = false },
            onSelect = { fileName ->
                applyStylingAsset(context, "styling/colors/$fileName", "colors.properties")
                showColorDialog = false
            },
        )
    }
    if (showFontDialog) {
        FontPickerDialog(onDismiss = { showFontDialog = false })
    }
}

@Composable
internal fun ReduxCard(
    title: String,
    onRevert: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 4.dp, bottom = 6.dp, top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (onRevert != null) {
                TextButton(
                    onClick = onRevert,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp),
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Revert", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
    }
}

@Composable
internal fun SwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String = "",
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(valueLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}

@Composable
private fun AssetPickerDialog(
    title: String,
    assetDir: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val allItems = remember(assetDir) {
        (context.assets.list(assetDir) ?: emptyArray())
            .filter { it.endsWith(".properties") || it.endsWith(".ttf") }
            .sorted()
    }
    val filtered = remember(allItems, query) {
        if (query.isBlank()) allItems
        else allItems.filter { it.contains(query, ignoreCase = true) }
    }
    val isColors = assetDir.contains("colors")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(filtered) { fileName ->
                        val label = fileName.substringBeforeLast('.').replace('-', ' ')
                        val swatches = remember(fileName) {
                            if (!isColors) emptyList()
                            else runCatching {
                                val text = context.assets.open("$assetDir/$fileName").bufferedReader().readText()
                                listOf("background", "foreground", "color4", "color2").mapNotNull { key ->
                                    Regex("^$key=(#[0-9a-fA-F]{6})", RegexOption.MULTILINE)
                                        .find(text)?.groupValues?.get(1)
                                        ?.let { Color(AndroidColor.parseColor(it)) }
                                }
                            }.getOrDefault(emptyList())
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelect(fileName) }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (swatches.isNotEmpty()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    swatches.forEach { sw ->
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(sw)
                                                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                            }
                            Text(text = label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

private fun applyStylingAsset(context: Context, assetPath: String, targetName: String) {
    runCatching {
        val dir = File(TermuxConstants.TERMUX_DATA_HOME_DIR_PATH)
        dir.mkdirs()
        val out = File(dir, targetName)
        context.assets.open(assetPath).use { input ->
            FileOutputStream(out).use { output -> input.copyTo(output) }
        }
        context.sendBroadcast(Intent("com.termux.app.reload_style").setPackage(context.packageName))
        Toast.makeText(context, "Applied $targetName", Toast.LENGTH_SHORT).show()
    }.onFailure {
        Toast.makeText(context, "Failed: ${it.message}", Toast.LENGTH_SHORT).show()
    }
}

private const val FONT_RAW_BASE_URL =
    "https://raw.githubusercontent.com/Ruizennis/Termux-Redux/main/styling-fonts/"

private val REMOTE_STYLING_FONTS = listOf(
    "Anonymous-Pro.ttf",
    "Bedstead-Condensed.ttf",
    "CascadiaCode.ttf",
    "Courier-Prime.ttf",
    "D2-Coding.ttf",
    "DejaVu-Sans-Mono.ttf",
    "Fantasque-Sans-Mono.ttf",
    "Fira-Code.ttf",
    "Fira-Mono.ttf",
    "GNU-FreeFont.ttf",
    "Go-Mono.ttf",
    "Hack.ttf",
    "Hermit.ttf",
    "Inconsolata.ttf",
    "Iosevka.ttf",
    "JetBrains-Mono.ttf",
    "Liberation-Mono.ttf",
    "Meslo.ttf",
    "Monofur.ttf",
    "Monoid.ttf",
    "OpenDyslexic.ttf",
    "Roboto-Mono.ttf",
    "Source-Code-Pro.ttf",
    "Terminus.ttf",
    "Ubuntu-Mono.ttf",
    "Victor-Mono.ttf",
)

@Composable
private fun FontPickerDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var downloading by remember { mutableStateOf<String?>(null) }
    val cacheDir = remember { File(TermuxConstants.TERMUX_DATA_HOME_DIR_PATH, "fonts") }
    var cached by remember {
        mutableStateOf(
            (cacheDir.listFiles() ?: emptyArray())
                .filter { it.isFile && it.length() > 0L }
                .map { it.name }
                .toSet()
        )
    }
    val filtered = remember(query) {
        if (query.isBlank()) REMOTE_STYLING_FONTS
        else REMOTE_STYLING_FONTS.filter { it.contains(query, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = { if (downloading == null) onDismiss() },
        title = { Text("Select Font") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp).padding(top = 1.dp),
                        )
                        Text(
                            text = "Since Styling capabilities are bundled in by default, fonts are downloaded on demand to keep the APK light; The default Termux font is always available offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = downloading == null) {
                                    resetToDefaultFont(context)
                                    onDismiss()
                                }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Default (Termux)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("Built-in offline", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    items(filtered) { fileName ->
                        val label = fileName.substringBeforeLast('.').replace('-', ' ')
                        val isCached = fileName in cached
                        val isBusy = downloading == fileName
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = downloading == null) {
                                    downloading = fileName
                                    scope.launch {
                                        val ok = downloadAndApplyFont(context, fileName, cacheDir)
                                        downloading = null
                                        if (ok) {
                                            cached = cached + fileName
                                            onDismiss()
                                        }
                                    }
                                }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(text = label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            when {
                                isBusy -> CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                isCached -> Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = "Cached",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                else -> Icon(
                                    Icons.Rounded.Download,
                                    contentDescription = "Download",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = downloading == null) { Text("Close") }
        },
    )
}

private fun resetToDefaultFont(context: Context) {
    runCatching {
        val fontFile = File(TermuxConstants.TERMUX_DATA_HOME_DIR_PATH, "font.ttf")
        if (fontFile.exists()) fontFile.delete()
        context.sendBroadcast(Intent("com.termux.app.reload_style").setPackage(context.packageName))
        Toast.makeText(context, "Restored default Termux font", Toast.LENGTH_SHORT).show()
    }.onFailure {
        Toast.makeText(context, "Failed: ${it.message}", Toast.LENGTH_SHORT).show()
    }
}

private suspend fun downloadAndApplyFont(context: Context, fileName: String, cacheDir: File): Boolean =
    withContext(Dispatchers.IO) {
        val cachedFile = File(cacheDir, fileName)
        runCatching {
            cacheDir.mkdirs()
            if (!cachedFile.exists() || cachedFile.length() == 0L) {
                val tmp = File(cacheDir, "$fileName.tmp")
                val conn = (URL(FONT_RAW_BASE_URL + fileName).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15000
                    readTimeout = 30000
                }
                val code = conn.responseCode
                if (code !in 200..299) error("HTTP $code")
                conn.inputStream.use { input ->
                    FileOutputStream(tmp).use { output -> input.copyTo(output) }
                }
                if (tmp.length() == 0L) {
                    tmp.delete()
                    error("Empty download")
                }
                if (!tmp.renameTo(cachedFile)) {
                    tmp.copyTo(cachedFile, overwrite = true)
                    tmp.delete()
                }
            }
            val dataDir = File(TermuxConstants.TERMUX_DATA_HOME_DIR_PATH)
            dataDir.mkdirs()
            cachedFile.copyTo(File(dataDir, "font.ttf"), overwrite = true)
            withContext(Dispatchers.Main) {
                context.sendBroadcast(Intent("com.termux.app.reload_style").setPackage(context.packageName))
                Toast.makeText(context, "Applied ${fileName.substringBeforeLast('.')}", Toast.LENGTH_SHORT).show()
            }
            true
        }.getOrElse { err ->
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "Download failed: ${err.message}", Toast.LENGTH_SHORT).show()
            }
            false
        }
    }

private suspend fun checkLatestArtifact(repo: String, pat: String): String = withContext(Dispatchers.IO) {
    if (pat.isBlank()) return@withContext "Add a GitHub PAT first (required to read workflow artifacts)."
    runCatching {
        val url = URL("https://api.github.com/repos/${repo.trim()}/actions/artifacts?per_page=1")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Authorization", "Bearer ${pat.trim()}")
            setRequestProperty("Accept", "application/vnd.github+json")
            connectTimeout = 15000
            readTimeout = 15000
        }
        val code = conn.responseCode
        val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.readText().orEmpty()
        if (code !in 200..299) return@runCatching "GitHub API error ($code)"
        val artifacts = JSONObject(body).optJSONArray("artifacts")
        if (artifacts == null || artifacts.length() == 0) return@runCatching "No artifacts found."
        val latest = artifacts.getJSONObject(0)
        val name = latest.optString("name")
        val updated = latest.optString("updated_at")
        "Latest: $name ($updated)"
    }.getOrElse { "Error: ${it.message}" }
}

@Composable
private fun ChromeSettingsRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    isFirst: Boolean = false,
    isLast: Boolean = false,
    onClick: () -> Unit,
) {
    val topR = if (isFirst) 20.dp else 4.dp
    val botR = if (isLast) 20.dp else 4.dp
    Surface(
        shape = RoundedCornerShape(topStart = topR, topEnd = topR, bottomStart = botR, bottomEnd = botR),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private val GitHubIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "GitHub",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        addPath(
            pathData = androidx.compose.ui.graphics.vector.PathParser()
                .parsePathString("M12,2C6.477,2 2,6.484 2,12.017c0,4.425 2.865,8.18 6.839,9.504c0.5,0.092 0.682,-0.217 0.682,-0.483c0,-0.237 -0.008,-0.868 -0.013,-1.703c-2.782,0.605 -3.369,-1.343 -3.369,-1.343c-0.454,-1.158 -1.11,-1.466 -1.11,-1.466c-0.908,-0.62 0.069,-0.608 0.069,-0.608c1.003,0.07 1.531,1.032 1.531,1.032c0.892,1.53 2.341,1.088 2.91,0.832c0.092,-0.647 0.35,-1.088 0.636,-1.338c-2.22,-0.253 -4.555,-1.113 -4.555,-4.951c0,-1.093 0.39,-1.988 1.029,-2.688c-0.103,-0.253 -0.446,-1.272 0.098,-2.65c0,0 0.84,-0.27 2.75,1.026A9.564,9.564 0 0,1 12,6.844c0.85,0.004 1.705,0.115 2.504,0.337c1.909,-1.296 2.747,-1.027 2.747,-1.027c0.546,1.379 0.202,2.398 0.1,2.651c0.64,0.7 1.028,1.595 1.028,2.688c0,3.848 -2.339,4.695 -4.566,4.943c0.359,0.309 0.678,0.92 0.678,1.855c0,1.338 -0.012,2.419 -0.012,2.747c0,0.268 0.18,0.58 0.688,0.482A10.019,10.019 0 0,0 22,12.017C22,6.484 17.522,2 12,2z")
                .toNodes(),
            fill = androidx.compose.ui.graphics.SolidColor(Color.White),
        )
    }.build()
}
