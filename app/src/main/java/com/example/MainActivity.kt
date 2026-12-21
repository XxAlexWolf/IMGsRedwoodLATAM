package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.ThemeMode
import com.example.ui.RedwoodViewModel
import com.example.ui.UiEvent
import com.example.ui.components.ExpressiveFloatingNavBar
import com.example.ui.components.FloatingNavItem
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.stringsFor
import com.example.ui.screens.ExtractorScreen
import com.example.ui.screens.FastbootGuideScreen
import com.example.ui.screens.FilesScreen
import com.example.ui.theme.RedwoodTheme
import com.example.ui.theme.expressiveGroupItemShape
import kotlinx.coroutines.flow.collectLatest

private enum class RedwoodTab(
    val route: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    EXTRACTOR("extractor", Icons.Filled.Bolt, Icons.Outlined.Bolt),
    FILES("files", Icons.Filled.Inventory2, Icons.Outlined.Inventory2),
    FASTBOOT("guides", Icons.Filled.AutoStories, Icons.Outlined.AutoStories);

    fun label(strings: AppStrings): String = when (this) {
        EXTRACTOR -> strings.tabExtractor
        FILES -> strings.tabFiles
        FASTBOOT -> strings.tabFastboot
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RedwoodImgApp(
                onSyncSystemBars = { isDark ->
                    enableEdgeToEdge(
                        statusBarStyle = if (isDark) {
                            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT
                            )
                        },
                        navigationBarStyle = if (isDark) {
                            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT
                            )
                        }
                    )
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RedwoodImgApp(
    onSyncSystemBars: (Boolean) -> Unit = {},
    viewModel: RedwoodViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val savedPacks by viewModel.savedPacks.collectAsStateWithLifecycle()
    val communitySettings by viewModel.communitySettings.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val systemDark = isSystemInDarkTheme()
    val isDarkTheme = when (communitySettings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    DisposableEffect(isDarkTheme) {
        onSyncSystemBars(isDarkTheme)
        onDispose {}
    }

    var currentTab by rememberSaveable { mutableStateOf(RedwoodTab.EXTRACTOR) }
    var showLanguageDialog by remember { mutableStateOf(false) }

    val openRomLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.onRomFileSelected(uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is UiEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(event.text)
                }
                is UiEvent.LaunchIntent -> {
                    runCatching { context.startActivity(event.intent) }
                }
                is UiEvent.CopyToClipboard -> {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText(event.label, event.text))
                }
            }
        }
    }

    BackHandler(enabled = currentTab != RedwoodTab.EXTRACTOR) {
        currentTab = RedwoodTab.EXTRACTOR
    }

    val localizedStrings = remember(communitySettings.language) {
        stringsFor(communitySettings.language)
    }

    CompositionLocalProvider(LocalAppStrings provides localizedStrings) {
        RedwoodTheme(
            darkTheme = isDarkTheme,
            dynamicColor = communitySettings.useDynamicColor
        ) {
            val cs = MaterialTheme.colorScheme
            val s = LocalAppStrings.current
            val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

            val navItems = listOf(
                FloatingNavItem(
                    id = RedwoodTab.EXTRACTOR.route,
                    label = s.tabExtractor,
                    selectedIcon = RedwoodTab.EXTRACTOR.selectedIcon,
                    unselectedIcon = RedwoodTab.EXTRACTOR.unselectedIcon
                ),
                FloatingNavItem(
                    id = RedwoodTab.FILES.route,
                    label = s.tabFiles,
                    selectedIcon = RedwoodTab.FILES.selectedIcon,
                    unselectedIcon = RedwoodTab.FILES.unselectedIcon,
                    badgeCount = savedPacks.size
                ),
                FloatingNavItem(
                    id = RedwoodTab.FASTBOOT.route,
                    label = s.tabFastboot,
                    selectedIcon = RedwoodTab.FASTBOOT.selectedIcon,
                    unselectedIcon = RedwoodTab.FASTBOOT.unselectedIcon
                )
            )

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 600.dp

                Scaffold(
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    containerColor = cs.surface,
                    contentWindowInsets = WindowInsets.statusBars,
                    topBar = {
                        LargeTopAppBar(
                            title = {
                                Text(
                                    text = when (currentTab) {
                                        RedwoodTab.EXTRACTOR -> stringResource(R.string.app_name)
                                        RedwoodTab.FILES -> s.tabFiles
                                        RedwoodTab.FASTBOOT -> s.tabGuidesTopBar
                                    }
                                )
                            },
                            actions = {
                                Surface(
                                    modifier = Modifier
                                        .padding(end = 12.dp)
                                        .heightIn(min = 48.dp)
                                        .clip(CircleShape)
                                        .clickable { showLanguageDialog = true }
                                        .testTag("top_language_button"),
                                    shape = CircleShape,
                                    color = cs.secondaryContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Translate,
                                            contentDescription = s.changeLanguageDesc,
                                            tint = cs.onSecondaryContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = communitySettings.language.shortBadge,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = cs.onSecondaryContainer
                                        )
                                    }
                                }
                            },
                            scrollBehavior = scrollBehavior,
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = cs.surface,
                                scrolledContainerColor = cs.surfaceContainer,
                                titleContentColor = cs.onSurface
                            )
                        )
                    },
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .navigationBarsPadding()
                                .padding(bottom = if (useNavigationRail) 12.dp else 88.dp)
                        )
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            if (useNavigationRail) {
                                NavigationRail(
                                    containerColor = cs.surfaceContainerLow,
                                    modifier = Modifier.navigationBarsPadding()
                                ) {
                                    RedwoodTab.entries.forEach { tab ->
                                        val selected = tab == currentTab
                                        val tabLabel = tab.label(s)
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { currentTab = tab },
                                            modifier = Modifier.testTag("nav_rail_${tab.route}"),
                                            icon = {
                                                TabIconWithBadge(
                                                    tab = tab,
                                                    label = tabLabel,
                                                    selected = selected,
                                                    savedCount = savedPacks.size
                                                )
                                            },
                                            label = { Text(text = tabLabel) }
                                        )
                                    }
                                }
                            }

                            Box(modifier = Modifier.weight(1f)) {
                                Crossfade(
                                    targetState = currentTab,
                                    animationSpec = tween(220),
                                    label = "tab_crossfade"
                                ) { tab ->
                                    when (tab) {
                                        RedwoodTab.EXTRACTOR -> {
                                            ExtractorScreen(
                                                uiState = uiState,
                                                communitySettings = communitySettings,
                                                onPickRomClick = {
                                                    openRomLauncher.launch(
                                                        arrayOf("application/zip", "application/octet-stream", "*/*")
                                                    )
                                                },
                                                onTogglePartition = viewModel::togglePartitionSelection,
                                                onSelectRedwoodThreeOnly = viewModel::selectRedwoodThreeOnly,
                                                onStartExtraction = viewModel::startExtraction,
                                                onCancelExtraction = viewModel::cancelExtraction,
                                                onResetExtractor = viewModel::resetExtractor,
                                                onAutoExportChanged = viewModel::setAutoExportDownloads,
                                                onExportDownloads = viewModel::exportPackToDownloads,
                                                onShareImages = viewModel::sharePackImages,
                                                onShareSingleImage = viewModel::shareSingleImage,
                                                onShareZipPack = viewModel::sharePackAsZip,
                                                onCopySha = viewModel::copyCommand
                                            )
                                        }

                                        RedwoodTab.FILES -> {
                                            FilesScreen(
                                                packs = savedPacks,
                                                language = communitySettings.language,
                                                isBuildingZip = uiState.isBuildingZip,
                                                isExportingDownloads = uiState.isExportingDownloads,
                                                onGoToExtractor = { currentTab = RedwoodTab.EXTRACTOR },
                                                onExportDownloads = viewModel::exportPackToDownloads,
                                                onShareImages = viewModel::sharePackImages,
                                                onShareSingleImage = viewModel::shareSingleImage,
                                                onShareZipPack = viewModel::sharePackAsZip,
                                                onCopySha = viewModel::copyCommand,
                                                onDeletePack = viewModel::deletePack
                                            )
                                        }

                                        RedwoodTab.FASTBOOT -> {
                                            FastbootGuideScreen(
                                                communitySettings = communitySettings,
                                                onSaveCommunitySettings = viewModel::saveCommunitySettings,
                                                onToggleDynamicColor = viewModel::setUseDynamicColor,
                                                onSelectThemeMode = viewModel::setThemeMode,
                                                onSelectLanguage = viewModel::setLanguage
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (!useNavigationRail) {
                            ExpressiveFloatingNavBar(
                                items = navItems,
                                selectedId = currentTab.route,
                                onSelect = { id ->
                                    RedwoodTab.entries.firstOrNull { it.route == id }?.let {
                                        currentTab = it
                                    }
                                },
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }
                    }
                }
            }

            if (showLanguageDialog) {
                LanguagePickerDialog(
                    selectedLanguage = communitySettings.language,
                    onSelect = { lang ->
                        viewModel.setLanguage(lang)
                        showLanguageDialog = false
                    },
                    onDismiss = { showLanguageDialog = false }
                )
            }
        }
    }
}

@Composable
private fun LanguagePickerDialog(
    selectedLanguage: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val s = LocalAppStrings.current
    val entries = AppLanguage.entries

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Translate,
                contentDescription = null,
                tint = cs.primary
            )
        },
        title = { Text(text = s.chooseLanguageTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                entries.forEachIndexed { index, lang ->
                    val isSelected = lang == selectedLanguage
                    val shape = expressiveGroupItemShape(index, entries.size)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .clip(shape)
                            .clickable { onSelect(lang) }
                            .testTag("dialog_lang_${lang.code}"),
                        shape = shape,
                        color = if (isSelected) cs.primaryContainer else cs.surfaceContainerLow
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) cs.primary else cs.surfaceContainerHighest),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = lang.shortBadge,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (isSelected) cs.onPrimary else cs.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = lang.nativeName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isSelected) cs.onPrimaryContainer else cs.onSurface
                                )
                            }
                            if (isSelected) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = s.cancel)
            }
        }
    )
}

@Composable
private fun TabIconWithBadge(
    tab: RedwoodTab,
    label: String,
    selected: Boolean,
    savedCount: Int
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    if (tab == RedwoodTab.FILES && savedCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(text = savedCount.coerceAtMost(99).toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = label)
    }
}
