package com.example

import android.content.ActivityNotFoundException
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.RssFeed
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppTab
import com.example.ui.MainViewModel
import com.example.ui.components.AddSourceDialog
import com.example.ui.components.InstalledDriverDetailSheet
import com.example.ui.components.ReleaseDetailSheet
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SourcesScreen
import com.example.ui.theme.TurnipVaultTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        val app = application as TurnipVaultApp
        MainViewModel.Factory(app.container.turnipRepository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            TurnipVaultTheme(themeMode = state.preferences.themeMode) {
                TurnipVaultRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun TurnipVaultRoot(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    // Zero-permission SAF folder picker for the user's dedicated local driver folder
    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.onVaultFolderPicked(uri)
        }
    }

    // Zero-permission SAF document picker to import local driver zip archives
    val zipImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importLocalZip(uri)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.externalIntents.collect { intent ->
            try {
                context.startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                snackbarHostState.showSnackbar("No app available to open this link.")
            }
        }
    }

    // Return to Library tab on Back press from secondary tabs
    BackHandler(enabled = state.currentTab != AppTab.LIBRARY) {
        viewModel.selectTab(AppTab.LIBRARY)
    }

    val navItems = remember {
        listOf(
            NavItem(AppTab.LIBRARY, Icons.Filled.FolderSpecial, Icons.Outlined.FolderSpecial),
            NavItem(AppTab.DISCOVER, Icons.Filled.Explore, Icons.Outlined.Explore),
            NavItem(AppTab.SOURCES, Icons.Filled.RssFeed, Icons.Outlined.RssFeed),
            NavItem(AppTab.SETTINGS, Icons.Filled.Settings, Icons.Outlined.Settings)
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideLayout = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isWideLayout) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        navItems.forEach { item ->
                            val selected = state.currentTab == item.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    NavTabIcon(
                                        item = item,
                                        selected = selected,
                                        badgeCount = if (item.tab == AppTab.LIBRARY) state.availableUpdates.size else 0
                                    )
                                },
                                label = { Text(item.tab.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("nav_tab_${item.tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideLayout) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        navItems.forEach { item ->
                            val selected = state.currentTab == item.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    NavTabIcon(
                                        item = item,
                                        selected = selected,
                                        badgeCount = if (item.tab == AppTab.LIBRARY) state.availableUpdates.size else 0
                                    )
                                },
                                label = { Text(item.tab.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("rail_tab_${item.tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (state.currentTab) {
                        AppTab.LIBRARY -> LibraryScreen(
                            state = state,
                            isWideLayout = isWideLayout,
                            onPickVaultFolder = { folderPickerLauncher.launch(null) },
                            onScanFolder = viewModel::scanVaultFolder,
                            onOrganizeFolder = { viewModel.organizeVault(state.preferences.organizationMode) },
                            onImportZip = {
                                zipImportLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                            },
                            onUpdateAll = viewModel::updateAllInstalledDrivers,
                            onUpdateSingle = viewModel::updateSingleDriver,
                            onRefreshSources = { viewModel.refreshAllSources() },
                            onQueryChange = viewModel::onLibraryQueryChange,
                            onFilterChange = viewModel::onLibraryFilterChange,
                            onDriverClick = viewModel::openInstalledDetail,
                            onGoDiscover = { viewModel.selectTab(AppTab.DISCOVER) }
                        )
                        AppTab.DISCOVER -> DiscoverScreen(
                            state = state,
                            isWideLayout = isWideLayout,
                            onRefresh = { viewModel.refreshAllSources() },
                            onQueryChange = viewModel::onDiscoverQueryChange,
                            onArchFilterChange = viewModel::onDiscoverArchFilterChange,
                            onSourceFilterChange = viewModel::onDiscoverSourceFilterChange,
                            onSortChange = viewModel::onDiscoverSortChange,
                            onReleaseClick = viewModel::openReleaseDetail,
                            onInstallRelease = viewModel::installRelease
                        )
                        AppTab.SOURCES -> SourcesScreen(
                            state = state,
                            isWideLayout = isWideLayout,
                            onAddSource = viewModel::openAddSourceDialog,
                            onRefreshAll = { viewModel.refreshAllSources() },
                            onRefreshSource = viewModel::refreshSingleSource,
                            onToggleSource = viewModel::toggleSourceEnabled,
                            onDeleteSource = viewModel::deleteSource,
                            onResetDefaults = viewModel::resetBuiltInSources
                        )
                        AppTab.SETTINGS -> SettingsScreen(
                            state = state,
                            onPickVaultFolder = { folderPickerLauncher.launch(null) },
                            onSelectOrgMode = viewModel::organizeVault,
                            onSelectGpuProfile = viewModel::setGpuProfile,
                            onSelectThemeMode = viewModel::setThemeMode,
                            onToggleArchiveSuperseded = viewModel::setArchiveSuperseded,
                            onToggleAutoRefresh = viewModel::setAutoRefresh,
                            onToggleIncludePrereleases = viewModel::setIncludePrereleases,
                            onClearCache = viewModel::clearReleaseCache
                        )
                    }
                }
            }
        }
    }

    // Modal Sheets & Dialogs
    state.selectedRelease?.let { release ->
        val isInstalled = state.installedDrivers.any {
            !it.isArchived && (it.releaseId == release.id ||
                (release.assetName.isNotBlank() && it.fileName.equals(release.assetName, ignoreCase = true)))
        }
        ReleaseDetailSheet(
            release = release,
            isInstalled = isInstalled,
            downloadState = state.activeDownloads[release.id],
            onDismiss = { viewModel.openReleaseDetail(null) },
            onInstall = { viewModel.installRelease(release) },
            onOpenReleasePage = { viewModel.openWebLink(release.htmlUrl) }
        )
    }

    state.selectedInstalled?.let { driver ->
        val match = state.availableUpdates.firstOrNull { it.installedId == driver.id }
        InstalledDriverDetailSheet(
            driver = driver,
            updateVersion = match?.latestVersion,
            onDismiss = { viewModel.openInstalledDetail(null) },
            onUpdate = match?.let { m ->
                {
                    viewModel.updateSingleDriver(m)
                    viewModel.openInstalledDetail(null)
                }
            },
            onShare = { viewModel.shareDriver(driver) },
            onDelete = { deleteFile -> viewModel.deleteInstalledDriver(driver, deleteFile) }
        )
    }

    if (state.showAddSourceDialog) {
        AddSourceDialog(
            onDismiss = viewModel::closeAddSourceDialog,
            onAdd = viewModel::addCustomSource
        )
    }
}

private data class NavItem(
    val tab: AppTab,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
private fun NavTabIcon(
    item: NavItem,
    selected: Boolean,
    badgeCount: Int
) {
    val icon = if (selected) item.selectedIcon else item.unselectedIcon
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge { Text(badgeCount.coerceAtMost(99).toString()) }
            }
        ) {
            Icon(imageVector = icon, contentDescription = item.tab.label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = item.tab.label)
    }
}
