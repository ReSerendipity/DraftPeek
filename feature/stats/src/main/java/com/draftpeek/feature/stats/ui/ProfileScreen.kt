/**
 * 文件: ProfileScreen.kt
 * 功能: 统计模块UI - 个人资料/统计/设置主页面
 * 描述: DraftPeek 应用的"我的"页面，整合了以下功能模块：
 *       1. 用户资料展示（头像、用户名、版本号）
 *       2. 统计数据展示（周期选择器、统计卡片网格、年度热力图）
 *       3. 编辑器设置（字体大小、主题、字体、自动换行、行号等）
 *       4. Markdown 预览设置（主题、自定义 CSS）
 *       5. 无障碍设置入口
 *       6. 功能开关（Feature Flags）
 *       7. 网络设置（GitHub 镜像）
 *       8. 反馈功能（带截图附件的邮件反馈）
 *       9. 社交平台链接
 *       10. 应用验证与版本信息
 *       11. 危险操作（清除缓存、重置设置）
 *
 * 页面结构：使用垂直滚动布局，按分区组织设置项，每个分区有 SectionHeader 标识。
 * 创建: 2024
 */
package com.draftpeek.feature.stats.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.draftpeek.core.ui.component.BrandDialog
import com.draftpeek.core.ui.component.BrandFilledButton
import com.draftpeek.core.ui.component.BrandOutlinedButton
import com.draftpeek.core.ui.component.BrandOutlinedTextField
import com.draftpeek.core.ui.component.BrandSettingRow
import com.draftpeek.core.ui.component.BrandTopBar
import com.draftpeek.core.ui.component.LocalToastHost
import com.draftpeek.core.ui.layout.LayoutMode
import com.draftpeek.core.ui.theme.JetBrainsMonoFontFamily
import com.draftpeek.core.ui.theme.LocalDarkTheme
import com.draftpeek.core.ui.theme.PrototypeShapes
import com.draftpeek.core.ui.theme.PrototypeTokens
import com.draftpeek.feature.editor.model.MarkdownTheme
import com.draftpeek.feature.settings.model.AppLanguage
import com.draftpeek.feature.settings.model.AppTheme
import com.draftpeek.feature.settings.viewmodel.SettingsViewModel
import com.draftpeek.feature.stats.R
import com.draftpeek.feature.stats.account.AccountUiState
import com.draftpeek.feature.stats.ui.component.DayDetailDialog
import com.draftpeek.feature.stats.ui.component.GreetingSection
import com.draftpeek.feature.stats.ui.component.PeriodChipRow
import com.draftpeek.feature.stats.ui.component.StatCardGrid
import com.draftpeek.feature.stats.ui.component.YearHeatmapNew
import com.draftpeek.feature.stats.util.AchievementDefinitions
import com.draftpeek.feature.stats.viewmodel.AccountViewModel
import com.draftpeek.feature.stats.viewmodel.StatsMessage
import com.draftpeek.feature.stats.viewmodel.StatsViewModel
import com.draftpeek.feature.stats.viewmodel.ThemeManageViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    layoutMode: LayoutMode = LayoutMode.COMPACT,
    onOpenEditor: () -> Unit = {},
    onFileClick: (String) -> Unit = {},
    onNavigateToHistory: () -> Unit = {},
    onNavigateToSnippets: () -> Unit = {},
    onNavigateToAccessibility: () -> Unit = {},
    onNavigateToAchievements: () -> Unit = {},
    onNavigateToEditorSettings: () -> Unit = {},
    onNavigateToLab: () -> Unit = {},
    onNavigateToAboutSecurity: () -> Unit = {},
    viewModel: StatsViewModel = hiltViewModel(),
    settingsViewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedPeriod by viewModel.selectedPeriod.collectAsStateWithLifecycle()
    val periodStats by viewModel.periodStats.collectAsStateWithLifecycle()
    val firstUseDate by viewModel.firstUseDate.collectAsStateWithLifecycle()
    val unlockedAchievements by viewModel.unlockedAchievements.collectAsStateWithLifecycle()
    val yearActivities by viewModel.yearActivities.collectAsStateWithLifecycle()
    val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
    val themeManageViewModel: ThemeManageViewModel = hiltViewModel()
    val importedThemes by themeManageViewModel.customThemes.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Compose lint LocalContextGetResourceValueCall: use applicationContext in callbacks
    val appContext = context.applicationContext
    val isDark = LocalDarkTheme.current

    // 身份区（设计回函 v3 · 阶段 A）：状态由 AccountViewModel 驱动，五态见 AccountUiState。
    val accountViewModel: AccountViewModel = hiltViewModel()
    val accountState by accountViewModel.uiState.collectAsStateWithLifecycle()
    // 「已同步 · N 分钟前」的相对时间：页面可见时每分钟刷新（设计回函 v3 §3）；
    // 以 accountState 为键 —— 状态变化（含同步完成）时立即重算，避免显示滞后一分钟。
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(accountState) {
        nowMillis = System.currentTimeMillis()
        while (true) {
            delay(60_000L)
            nowMillis = System.currentTimeMillis()
        }
    }
    val showToast = LocalToastHost.current
    val signInComingSoon = stringResource(R.string.account_sign_in_coming_soon)
    // 阶段 B 临时降级（OAuth 注册暂跳过）：同步按钮点击提示「开发中」，不触发真实同步
    val syncComingSoon = stringResource(R.string.account_sync_coming_soon)
    // 阶段 A 的验收开关只在可调试构建暴露（不引入 BuildConfig 依赖）
    val isDebuggable = remember(context) {
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }

    val pageBg = PrototypeTokens.pageBackground
    val fg = PrototypeTokens.fg
    val fgSoft = PrototypeTokens.fgSoft
    val muted = PrototypeTokens.muted
    val border = PrototypeTokens.border

    var showResetDialog by remember { mutableStateOf(false) }
    var showClearCacheDialog by remember { mutableStateOf(false) }
    var showEditNameDialog by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var editNameText by remember { mutableStateOf("") }
    var showMirrorUrlDialog by remember { mutableStateOf(false) }
    var mirrorUrlText by remember { mutableStateOf(settings.githubMirrorUrl) }
    LaunchedEffect(settings.githubMirrorUrl) { mirrorUrlText = settings.githubMirrorUrl }
    var showMarkdownThemeDialog by remember { mutableStateOf(false) }
    var showFeedbackDialog by remember { mutableStateOf(false) }
    var feedbackText by remember { mutableStateOf("") }
    var feedbackScreenshots by remember { mutableStateOf<List<Uri>>(emptyList()) }
    val screenshotPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (uris.isNotEmpty()) {
            feedbackScreenshots = (feedbackScreenshots + uris).distinct().take(5)
        }
    }
    var showThemeManageDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.messageEvent.collect { message ->
            when (message) {
                is StatsMessage.CacheCleared -> {
                    showClearCacheDialog = false
                    Toast.makeText(
                        context,
                        appContext.getString(R.string.profile_cache_cleared),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                is StatsMessage.CacheClearFailed -> {
                    showClearCacheDialog = false
                    Toast.makeText(
                        context,
                        message.error,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    val versionName = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "v1.0.0"
        } catch (_: Exception) {
            "v1.0.0"
        }
    }

    val avatarBitmap = remember(settings.userAvatarUri) {
        if (settings.userAvatarUri.isNotEmpty()) {
            try {
                val uri = Uri.parse(settings.userAvatarUri)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    BitmapFactory.decodeStream(input)?.asImageBitmap()
                }
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
    }

    val pickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            try {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {}
            settingsViewModel.updateUserAvatar(it.toString())
        }
    }

    if (showResetDialog) {
        ConfirmActionDialog(
            title = stringResource(R.string.profile_dialog_reset_title),
            message = stringResource(R.string.profile_dialog_reset_message),
            confirmText = stringResource(R.string.profile_dialog_reset_confirm),
            isDanger = true,
            onConfirm = {
                settingsViewModel.updateFontSize(16)
                settingsViewModel.updateTabWidth(4)
                settingsViewModel.updateLineWrapping(false)
                settingsViewModel.updateShowLineNumbers(true)
                settingsViewModel.updateTheme(AppTheme.SYSTEM)
                settingsViewModel.updateFontFamily("monospace")
                settingsViewModel.updateCodeFontFamilyId("jetbrains_mono")
                settingsViewModel.updateUiFontFamilyId("inter")
                settingsViewModel.updateLanguage(AppLanguage.SYSTEM)
                settingsViewModel.updateAutoSave(false)
                settingsViewModel.updateAutoIndent(true)
                settingsViewModel.updateHighlightCurrentLine(true)
                settingsViewModel.updateShowIndentGuides(false)
                settingsViewModel.updateDefaultEncoding("UTF-8")
                settingsViewModel.updateColorBlindMode(com.draftpeek.core.ui.theme.ColorBlindMode.NONE)
                settingsViewModel.updateHighContrastMode(false)
                settingsViewModel.updateTextScale(1.0f)
                settingsViewModel.updateScreenReaderOptimized(false)
                settingsViewModel.updateVibrationFeedback(false)
                settingsViewModel.updateNonColorIndicators(false)
                settingsViewModel.updateGithubMirrorUrl("")
                settingsViewModel.updateMarkdownThemeName("DEFAULT")
                settingsViewModel.updateCustomMarkdownCss("")
                showResetDialog = false
            },
            onDismiss = { showResetDialog = false }
        )
    }

    if (showClearCacheDialog) {
        ConfirmActionDialog(
            title = stringResource(R.string.profile_dialog_clear_cache_title),
            message = stringResource(R.string.profile_dialog_clear_cache_message),
            confirmText = stringResource(R.string.profile_dialog_clear_cache_confirm),
            isDanger = true,
            onConfirm = { viewModel.clearCache() },
            onDismiss = { showClearCacheDialog = false }
        )
    }

    if (showEditNameDialog) {
        BrandDialog(
            onDismissRequest = { showEditNameDialog = false },
            title = { Text(stringResource(R.string.profile_edit_user_name_title)) },
            content = {
                Column {
                    BrandOutlinedTextField(
                        value = editNameText,
                        onValueChange = { editNameText = it },
                        label = { Text(stringResource(R.string.profile_edit_user_name_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                BrandFilledButton(
                    text = stringResource(R.string.profile_dialog_confirm),
                    onClick = {
                        val newName = editNameText.trim()
                        if (newName.isNotEmpty() && newName.length <= 20) {
                            settingsViewModel.updateUserName(newName)
                        }
                        showEditNameDialog = false
                    }
                )
            },
            dismissButton = {
                BrandOutlinedButton(text = stringResource(R.string.profile_dialog_cancel), onClick = {
                    showEditNameDialog =
                        false
                })
            }
        )
    }

    if (showMirrorUrlDialog) {
        BrandDialog(
            onDismissRequest = { showMirrorUrlDialog = false },
            title = { Text(stringResource(R.string.profile_github_mirror_dialog_title)) },
            content = {
                Column {
                    BrandOutlinedTextField(
                        value = mirrorUrlText,
                        onValueChange = { mirrorUrlText = it },
                        label = { Text(stringResource(R.string.profile_github_mirror_dialog_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                BrandFilledButton(
                    text = stringResource(R.string.profile_dialog_confirm),
                    onClick = {
                        settingsViewModel.updateGithubMirrorUrl(mirrorUrlText.trim())
                        showMirrorUrlDialog = false
                    }
                )
            },
            dismissButton = {
                BrandOutlinedButton(text = stringResource(R.string.profile_dialog_cancel), onClick = {
                    showMirrorUrlDialog =
                        false
                })
            }
        )
    }

    if (showMarkdownThemeDialog) {
        MarkdownThemePickerDialog(
            currentThemeName = settings.markdownThemeName,
            onThemeSelected = { themeName ->
                settingsViewModel.updateMarkdownThemeName(themeName)
            },
            onDismiss = { showMarkdownThemeDialog = false }
        )
    }

    fun sendFeedbackEmail() {
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "message/rfc822"
            putExtra(Intent.EXTRA_EMAIL, arrayOf("f*********@*********"))
            putExtra(Intent.EXTRA_SUBJECT, appContext.getString(R.string.profile_feedback_email_subject))
            val deviceInfo = buildString {
                appendLine("应用版本: $versionName")
                appendLine("Android版本: ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
                appendLine("设备型号: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
                appendLine()
                appendLine("--- 问题描述 ---")
                appendLine()
            }
            val body = deviceInfo + feedbackText
            putExtra(Intent.EXTRA_TEXT, body)
            if (feedbackScreenshots.isNotEmpty()) {
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(feedbackScreenshots))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        try {
            context.startActivity(Intent.createChooser(intent, appContext.getString(R.string.profile_feedback_submit)))
            showFeedbackDialog = false
            feedbackText = ""
            feedbackScreenshots = emptyList()
            Toast.makeText(context, appContext.getString(R.string.profile_feedback_thanks), Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(context, appContext.getString(R.string.profile_feedback_failed), Toast.LENGTH_SHORT).show()
        }
    }

    data class SocialPlatform(
        val name: String,
        val url: String,
        val iconRes: Int?,
        val iconVector: androidx.compose.ui.graphics.vector.ImageVector?,
        val accentColor: Color,
        val packageName: String? = null,
        val appScheme: String? = null
    )

    val socialPlatforms = remember {
        listOf(
            SocialPlatform(
                "GitHub",
                "https://github.com/ReSerendipity",
                R.drawable.ic_social_github,
                null,
                Color(0xFF24292E),
                null,
                null
            ),
            SocialPlatform(
                "魔搭",
                "https://modelscope.cn/profile/ReSerendipity",
                R.drawable.ic_social_modelscope,
                null,
                Color(0xFF624AFF),
                null,
                null
            ),
            SocialPlatform(
                "知乎",
                "https://www.zhihu.com/people/6-50-73-59-83",
                R.drawable.ic_social_zhihu,
                null,
                Color(0xFF0084FF),
                "com.zhihu.android",
                "zhihu://"
            ),
            SocialPlatform(
                "B站",
                "https://space.bilibili.com/499527473",
                R.drawable.ic_social_bilibili,
                null,
                Color(0xFFFB7299),
                "tv.danmaku.bili",
                "bilibili://"
            ),
            SocialPlatform(
                "抖音",
                "https://www.douyin.com/user/MS4wLjABAAAAcEdOoxVlfk3Ulx_usqR-3PHW4xxp6wYzRmsuRI_-fHBigPETTKLsv4fknIpFq6sP",
                R.drawable.ic_social_douyin,
                null,
                Color(0xFF000000),
                "com.ss.android.ugc.aweme",
                "snssdk1128://"
            ),
            SocialPlatform(
                "小红书",
                "https://www.xiaohongshu.com/user/profile/6a606c140000000010000801",
                R.drawable.ic_social_xiaohongshu,
                null,
                Color(0xFFFF2442),
                "com.xingin.xhs",
                null
            ),
            SocialPlatform(
                "快手",
                "https://www.kuaishou.com/profile/3x2sk6hj48i2mhs",
                R.drawable.ic_social_kuaishou,
                null,
                Color(0xFFFF4906),
                "com.smile.gifmaker",
                null
            )
        )
    }

    fun openSocialUrl(platform: SocialPlatform) {
        if (platform.url.isBlank()) {
            Toast.makeText(
                context,
                appContext.getString(R.string.profile_social_coming_soon),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val httpUri = Uri.parse(platform.url)
        val tag = "SocialUrlLauncher"

        fun tryIntent(intent: Intent, strategyName: String): Boolean = try {
            // 不再用 resolveActivity 预判：Android 11+ 包可见性受限时常量返回 null，
            // 直接 startActivity，由系统真正解析；无匹配 Activity 时抛 ActivityNotFoundException
            context.startActivity(intent)
            Log.d(tag, "Successfully opened ${platform.name} via: $strategyName")
            true
        } catch (e: ActivityNotFoundException) {
            Log.w(tag, "Failed to open ${platform.name} via $strategyName: no activity resolved")
            false
        } catch (e: Exception) {
            Log.w(tag, "Failed to open ${platform.name} via $strategyName", e)
            false
        }

        try {
            // 策略1（优先）: 纯 ACTION_VIEW Intent，不指定 package
            // 让 Android 系统 Intent Resolver 根据已安装 APP 的 intent-filter 自动选择：
            // - 如果 APP 注册了该域名的 App Links / Deep Links，会直接跳转到 APP 内对应页面
            // - 如果没有 APP 处理，会让用户选择浏览器或其他APP打开
            // 这是 Android 官方推荐的标准做法，兼容性最好
            val viewIntent = Intent(Intent.ACTION_VIEW, httpUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryIntent(viewIntent, "system VIEW (no package)")) {
                return
            }

            // 策略2: App Scheme（仅作为fallback）
            // 注意：静态 scheme（如 snssdk1128://、bilibili://）通常只能打开 APP，
            // 能否导航到特定内容取决于 scheme 是否包含路径参数
            if (platform.appScheme != null) {
                val schemeIntent = Intent(Intent.ACTION_VIEW, Uri.parse(platform.appScheme)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (platform.packageName != null) {
                        setPackage(platform.packageName)
                    }
                }
                if (tryIntent(schemeIntent, "native scheme (${platform.appScheme})")) {
                    return
                }
            }

            // 策略3: 显式指定 package 的 HTTPS intent（最后尝试）
            // 某些 APP 可能需要显式指定 package 才能捕获 HTTPS 链接
            if (platform.packageName != null) {
                val appHttpIntent = Intent(Intent.ACTION_VIEW, httpUri).apply {
                    setPackage(platform.packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (tryIntent(appHttpIntent, "HTTPS with package (${platform.packageName})")) {
                    return
                }
            }

            // 所有策略都失败，提示用户
            Toast.makeText(
                context,
                appContext.getString(R.string.profile_social_open_failed),
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Log.e(tag, "Unexpected error opening ${platform.name}", e)
            Toast.makeText(
                context,
                appContext.getString(R.string.profile_social_open_failed),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    if (showFeedbackDialog) {
        BrandDialog(
            onDismissRequest = { showFeedbackDialog = false },
            title = { Text(stringResource(R.string.profile_feedback_title)) },
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    BrandOutlinedTextField(
                        value = feedbackText,
                        onValueChange = { feedbackText = it },
                        label = { Text(stringResource(R.string.profile_feedback_description_hint)) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (feedbackScreenshots.isNotEmpty()) {
                        Text(
                            text = stringResource(
                                R.string.profile_feedback_screenshot_attached,
                                feedbackScreenshots.size
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = PrototypeTokens.accent
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            feedbackScreenshots.forEachIndexed { index, uri ->
                                Box {
                                    var bitmap by remember { mutableStateOf<ImageBitmap?>(null) }
                                    LaunchedEffect(uri) {
                                        bitmap = try {
                                            context.contentResolver.openInputStream(uri)?.use {
                                                BitmapFactory.decodeStream(it)?.asImageBitmap()
                                            }
                                        } catch (_: Exception) {
                                            null
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(PrototypeTokens.surface),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        bitmap?.let {
                                            Image(
                                                bitmap = it,
                                                contentDescription = null,
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                        } ?: Icon(
                                            Icons.Filled.Image,
                                            contentDescription = null,
                                            tint = PrototypeTokens.fgSoft,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = 4.dp, y = (-4).dp)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.7f))
                                            .clickable {
                                                feedbackScreenshots =
                                                    feedbackScreenshots.toMutableList().apply { removeAt(index) }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = stringResource(
                                                R.string.profile_feedback_screenshot_remove
                                            ),
                                            tint = Color.White,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    BrandOutlinedButton(
                        onClick = { screenshotPickerLauncher.launch("image/*") },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.profile_feedback_upload_screenshot))
                    }
                    Text(
                        text = stringResource(R.string.profile_feedback_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = muted
                    )
                }
            },
            confirmButton = {
                BrandFilledButton(
                    text = stringResource(R.string.profile_feedback_submit),
                    onClick = { sendFeedbackEmail() }
                )
            },
            dismissButton = {
                BrandOutlinedButton(
                    text = stringResource(R.string.profile_dialog_cancel),
                    onClick = { showFeedbackDialog = false }
                )
            }
        )
    }

    if (showThemeManageDialog) {
        ThemeManageDialog(
            themeManageViewModel = themeManageViewModel,
            currentEditorThemeId = settings.editorThemeId,
            onThemeSelected = { themeId -> settingsViewModel.updateEditorThemeId(themeId) },
            onDismiss = { showThemeManageDialog = false }
        )
    }

    if (uiState.selectedDay != null) {
        val detail = viewModel.getDayDetail(uiState.selectedDay!!)
        if (detail != null) {
            DayDetailDialog(
                detail = detail,
                onDismiss = { viewModel.dismissDayDetail() }
            )
        }
    }

    if (showSignOutDialog) {
        BrandDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text(stringResource(R.string.account_sign_out)) },
            content = { Text(stringResource(R.string.account_sign_out_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        accountViewModel.signOut()
                        showSignOutDialog = false
                    }
                ) {
                    Text(stringResource(R.string.profile_dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text(stringResource(R.string.profile_dialog_cancel))
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            BrandTopBar(
                title = stringResource(R.string.profile_page_title),
                titleStyle = androidx.compose.ui.text.TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    letterSpacing = 1.2.sp,
                    lineHeight = 28.sp
                )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AccountIdentityHeader(
                    state = accountState,
                    nowMillis = nowMillis,
                    versionName = versionName,
                    avatarBitmap = avatarBitmap,
                    localName = settings.userName,
                    onPickAvatar = { pickImageLauncher.launch("image/*") },
                    onEditName = {
                        editNameText = settings.userName
                        showEditNameDialog = true
                    },
                    onSignIn = { showToast(signInComingSoon) },
                    // 阶段 B 临时降级（OAuth 注册暂跳过）：同步相关按钮一律提示「开发中」，
                    // 不调用 accountViewModel.retrySync()/cancelSync()（避免进入无真实引擎的 Syncing 误导态）
                    onSyncNow = { showToast(syncComingSoon) },
                    onRetry = { showToast(syncComingSoon) },
                    onCancelSync = { showToast(syncComingSoon) }
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 设置入口（实施指导书 §2.5 屏 20）：四个独立页面的入口归拢成一组。
            SectionHeader(label = stringResource(R.string.profile_section_settings))

            BrandSettingRow(
                icon = Icons.Filled.Edit,
                label = stringResource(R.string.profile_open_editor_settings),
                onClick = onNavigateToEditorSettings,
                showDivider = true
            )
            BrandSettingRow(
                icon = Icons.Filled.Flag,
                label = stringResource(R.string.profile_open_lab),
                onClick = onNavigateToLab,
                showDivider = true
            )
            BrandSettingRow(
                icon = Icons.Filled.Accessibility,
                label = stringResource(R.string.accessibility_page_title),
                onClick = onNavigateToAccessibility,
                showDivider = true
            )
            BrandSettingRow(
                icon = Icons.Filled.Security,
                label = stringResource(R.string.profile_open_about_security),
                onClick = onNavigateToAboutSecurity,
                showDivider = false
            )

            Spacer(modifier = Modifier.height(8.dp))

            // 数据区（只读）：活跃度与成就仅作展示，不在本页编辑。
            SectionHeader(label = stringResource(R.string.profile_section_stats))

            Spacer(modifier = Modifier.height(4.dp))

            PeriodChipRow(
                selectedPeriod = selectedPeriod,
                onPeriodSelected = { viewModel.selectPeriod(it) }
            )

            Spacer(modifier = Modifier.height(16.dp))

            StatCardGrid(
                stats = periodStats,
                formatDuration = viewModel::formatDuration,
                formatNumber = viewModel::formatNumber
            )

            Spacer(modifier = Modifier.height(20.dp))

            GreetingSection(
                userName = settings.userName,
                daysSinceFirstUse = viewModel.getTotalDaysSinceFirstUse(),
                unlockedAchievements = unlockedAchievements,
                onAchievementClick = onNavigateToAchievements
            )

            Spacer(modifier = Modifier.height(20.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(PrototypeShapes.Card)
                    .background(PrototypeTokens.surface)
                    .border(1.dp, border, PrototypeShapes.Card)
                    .padding(14.dp)
            ) {
                YearHeatmapNew(
                    activities = yearActivities,
                    onDayClick = { date -> viewModel.onDaySelected(date) },
                    isDark = isDark
                )
            }
            BrandSettingRow(
                icon = Icons.Filled.EmojiEvents,
                label = stringResource(R.string.stats_achievements_title),
                value = "${unlockedAchievements.size}/${AchievementDefinitions.allAchievements.size}",
                onClick = onNavigateToAchievements,
                showDivider = false
            )

            Spacer(modifier = Modifier.height(8.dp))

            SectionHeader(label = stringResource(R.string.profile_section_editor))

            BrandSettingRow(
                icon = Icons.Filled.Palette,
                label = stringResource(R.string.profile_setting_theme_manage),
                value = stringResource(R.string.profile_theme_import_count, importedThemes.size),
                onClick = { showThemeManageDialog = true },
                showDivider = true
            )
            val resolvedMarkdownTheme = try {
                MarkdownTheme.valueOf(settings.markdownThemeName)
            } catch (_: Exception) {
                MarkdownTheme.DEFAULT
            }
            BrandSettingRow(
                icon = Icons.Filled.Visibility,
                label = stringResource(R.string.profile_setting_markdown_theme),
                value = stringResource(resolvedMarkdownTheme.displayNameResId),
                onClick = { showMarkdownThemeDialog = true },
                showDivider = false
            )

            Spacer(modifier = Modifier.height(8.dp))

            SectionHeader(label = stringResource(R.string.profile_section_network))

            BrandSettingRow(
                icon = Icons.Filled.Code,
                label = stringResource(R.string.profile_setting_github_mirror),
                value = settings.githubMirrorUrl.ifEmpty {
                    stringResource(R.string.profile_setting_github_mirror_hint)
                },
                onClick = {
                    mirrorUrlText = settings.githubMirrorUrl
                    showMirrorUrlDialog = true
                },
                showDivider = false,
                iconPainter = painterResource(id = R.drawable.ic_social_github)
            )
            Spacer(modifier = Modifier.height(8.dp))

            SectionHeader(label = stringResource(R.string.profile_section_feedback))

            BrandSettingRow(
                icon = Icons.Filled.Feedback,
                label = stringResource(R.string.profile_feedback_title),
                onClick = { showFeedbackDialog = true },
                showDivider = false
            )
            Spacer(modifier = Modifier.height(8.dp))

            SectionHeader(label = stringResource(R.string.profile_section_social))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(PrototypeShapes.Card)
                    .background(PrototypeTokens.surface)
                    .border(1.dp, border, PrototypeShapes.Card)
                    .padding(vertical = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    socialPlatforms.forEach { platform ->
                        SocialPlatformItem(
                            label = platform.name,
                            iconRes = platform.iconRes,
                            iconVector = platform.iconVector,
                            onClick = { openSocialUrl(platform) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            SectionHeader(label = stringResource(R.string.profile_section_danger), isDanger = true)

            BrandSettingRow(
                icon = Icons.Filled.DeleteSweep,
                label = stringResource(R.string.profile_setting_clear_cache),
                onClick = { showClearCacheDialog = true },
                isDanger = true,
                showDivider = true
            )
            BrandSettingRow(
                icon = Icons.Filled.Restore,
                label = stringResource(R.string.profile_setting_reset_settings),
                onClick = { showResetDialog = true },
                isDanger = true,
                showDivider = accountState is AccountUiState.SignedIn
            )
            // 退出登录移入危险区（设计回函 v2 §2）：红色 + 二次确认
            if (accountState is AccountUiState.SignedIn) {
                BrandSettingRow(
                    icon = Icons.AutoMirrored.Filled.Logout,
                    label = stringResource(R.string.account_sign_out),
                    onClick = { showSignOutDialog = true },
                    isDanger = true,
                    showDivider = false
                )
            }

            // 阶段 A 验收开关：只在可调试构建出现，用于轮转身份区五态
            // （账号体系属阶段 B，五态无法自然产生）。阶段 B 落地后应删除。
            if (isDebuggable) {
                Spacer(modifier = Modifier.height(8.dp))

                SectionHeader(label = stringResource(R.string.account_dev_section))

                BrandSettingRow(
                    icon = Icons.Filled.Flag,
                    label = stringResource(R.string.account_dev_simulate),
                    onClick = { accountViewModel.simulateNextState() },
                    showDivider = false
                )
            }

            Spacer(modifier = Modifier.height(32.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.profile_footer_made_with),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = muted,
                    letterSpacing = 0.3.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.profile_footer_for_devs),
                    fontSize = 11.sp,
                    color = muted.copy(alpha = 0.7f),
                    letterSpacing = 0.2.sp
                )
            }
        }
    }
}
