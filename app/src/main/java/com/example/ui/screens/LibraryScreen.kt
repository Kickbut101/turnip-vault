package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.InstalledDriverEntity
import com.example.data.model.DriverUpdateMatch
import com.example.ui.LibraryFilter
import com.example.ui.VaultUiState
import com.example.ui.components.ArchTagPill
import com.example.ui.components.SearchInputBar
import com.example.ui.components.SectionTitleRow
import com.example.ui.components.StatusDot
import com.example.ui.components.TechPill
import com.example.ui.theme.LocalVaultColors
import com.example.ui.util.Formatters

@Composable
fun LibraryScreen(
    state: VaultUiState,
    isWideLayout: Boolean,
    onPickVaultFolder: () -> Unit,
    onScanFolder: () -> Unit,
    onOrganizeFolder: () -> Unit,
    onImportZip: () -> Unit,
    onUpdateAll: () -> Unit,
    onUpdateSingle: (DriverUpdateMatch) -> Unit,
    onRefreshSources: () -> Unit,
    onQueryChange: (String) -> Unit,
    onFilterChange: (LibraryFilter) -> Unit,
    onDriverClick: (InstalledDriverEntity) -> Unit,
    onGoDiscover: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalVaultColors.current
    val updatesByInstalledId = remember(state.availableUpdates) {
        state.availableUpdates.associateBy { it.installedId }
    }
    val activeDrivers = remember(state.installedDrivers) {
        state.installedDrivers.filter { !it.isArchived }
    }
    val filteredDrivers = remember(
        state.installedDrivers,
        state.libraryQuery,
        state.libraryFilter,
        updatesByInstalledId
    ) {
        val q = state.libraryQuery.trim().lowercase()
        state.installedDrivers.filter { d ->
            val matchesFilter = when (state.libraryFilter) {
                LibraryFilter.ALL -> !d.isArchived
                LibraryFilter.UPDATES -> !d.isArchived && updatesByInstalledId.containsKey(d.id)
                LibraryFilter.A7XX -> !d.isArchived && d.archTags.any { it.equals("A7xx", true) }
                LibraryFilter.A6XX -> !d.isArchived && d.archTags.any { it.equals("A6xx", true) }
                LibraryFilter.A8XX -> !d.isArchived && d.archTags.any { it.equals("A8xx", true) }
                LibraryFilter.WINLATOR -> !d.isArchived && d.isWinlatorBuild
                LibraryFilter.ARCHIVED -> d.isArchived
            }
            val matchesQuery = q.isEmpty() ||
                d.displayName.lowercase().contains(q) ||
                d.maintainer.lowercase().contains(q) ||
                d.fileName.lowercase().contains(q) ||
                d.versionTag.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    val columns = if (isWideLayout) 2 else 1

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize()
    ) {
        // Hero Banner Header
        item(span = { GridItemSpan(columns) }) {
            VaultHeroBanner(
                profileTitle = state.preferences.gpuProfile.title,
                installedCount = activeDrivers.size,
                updateCount = state.availableUpdates.size,
                sourceCount = state.sources.count { it.enabled },
                isRefreshing = state.isRefreshingSources,
                onRefresh = onRefreshSources,
                onImportZip = onImportZip
            )
        }

        // One-Click Update All Card (always visible when drivers exist or updating)
        item(span = { GridItemSpan(columns) }) {
            UpdateAllActionCard(
                updateCount = state.availableUpdates.size,
                installedCount = activeDrivers.size,
                lastSyncMillis = state.preferences.lastGlobalSyncMillis,
                taskStatus = state.updateTaskStatus,
                isRefreshing = state.isRefreshingSources,
                onUpdateAll = onUpdateAll,
                onCheckUpdates = onRefreshSources
            )
        }

        // Dedicated Local Folder Card
        item(span = { GridItemSpan(columns) }) {
            VaultFolderCard(
                folderName = state.preferences.vaultDisplayName,
                hasFolder = !state.preferences.vaultTreeUri.isNullOrBlank(),
                orgModeTitle = state.preferences.organizationMode.title,
                isScanning = state.isScanningFolder,
                isOrganizing = state.isOrganizing,
                onPickFolder = onPickVaultFolder,
                onScanFolder = onScanFolder,
                onOrganizeFolder = onOrganizeFolder
            )
        }

        // Search + Filter Row (only when vault has drivers)
        if (state.installedDrivers.isNotEmpty()) {
            item(span = { GridItemSpan(columns) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SearchInputBar(
                        value = state.libraryQuery,
                        onValueChange = onQueryChange,
                        placeholder = stringResource(R.string.library_search_hint),
                        testTag = "library_search_input"
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(LibraryFilter.entries) { filter ->
                            val selected = state.libraryFilter == filter
                            val badge = if (filter == LibraryFilter.UPDATES && state.availableUpdates.isNotEmpty()) {
                                " (${state.availableUpdates.size})"
                            } else ""
                            FilterChip(
                                selected = selected,
                                onClick = { onFilterChange(filter) },
                                label = {
                                    Text(
                                        text = "${filter.label}$badge",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.testTag("library_filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                    SectionTitleRow(
                        title = "Vault Archives",
                        countText = "${filteredDrivers.size}"
                    )
                }
            }
        }

        if (filteredDrivers.isEmpty()) {
            item(span = { GridItemSpan(columns) }) {
                EmptyVaultState(
                    hasDriversAtAll = state.installedDrivers.isNotEmpty(),
                    onGoDiscover = onGoDiscover,
                    onImportZip = onImportZip
                )
            }
        } else {
            items(filteredDrivers, key = { it.id }) { driver ->
                val match = updatesByInstalledId[driver.id]
                InstalledDriverCard(
                    driver = driver,
                    updateMatch = match,
                    isDownloading = state.updateTaskStatus.active &&
                        state.updateTaskStatus.currentDriverName == match?.latestName,
                    onClick = { onDriverClick(driver) },
                    onUpdateClick = if (match != null) {
                        { onUpdateSingle(match) }
                    } else null
                )
            }
        }
    }
}

@Composable
private fun VaultHeroBanner(
    profileTitle: String,
    installedCount: Int,
    updateCount: Int,
    sourceCount: Int,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onImportZip: () -> Unit
) {
    val ext = LocalVaultColors.current
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_handheld_banner)
    } else null

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            AsyncImage(
                model = R.drawable.img_handheld_banner,
                contentDescription = stringResource(R.string.cd_vault_banner),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                            0.55f to MaterialTheme.colorScheme.background.copy(alpha = 0.78f),
                            1f to MaterialTheme.colorScheme.background.copy(alpha = 0.35f)
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = profileTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.library_title),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(
                            onClick = onImportZip,
                            modifier = Modifier.testTag("hero_import_zip_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.UploadFile,
                                contentDescription = stringResource(R.string.cd_import_zip),
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        IconButton(
                            onClick = onRefresh,
                            enabled = !isRefreshing,
                            modifier = Modifier.testTag("hero_refresh_button")
                        ) {
                            if (isRefreshing) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = stringResource(R.string.cd_refresh_sources),
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HeroStatChip(label = "LOCAL", value = "$installedCount")
                    HeroStatChip(
                        label = "UPDATES",
                        value = "$updateCount",
                        highlight = updateCount > 0
                    )
                    HeroStatChip(label = "FEEDS", value = "$sourceCount")
                }
            }
        }
    }
}

@Composable
private fun HeroStatChip(
    label: String,
    value: String,
    highlight: Boolean = false
) {
    val ext = LocalVaultColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (highlight) ext.warningContainer.copy(alpha = 0.92f)
        else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
        border = BorderStroke(
            1.dp,
            if (highlight) ext.warning.copy(alpha = 0.45f) else ext.border
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = if (highlight) ext.warning else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlight) ext.warning.copy(alpha = 0.9f)
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun UpdateAllActionCard(
    updateCount: Int,
    installedCount: Int,
    lastSyncMillis: Long,
    taskStatus: com.example.data.model.UpdateTaskStatus,
    isRefreshing: Boolean,
    onUpdateAll: () -> Unit,
    onCheckUpdates: () -> Unit
) {
    val ext = LocalVaultColors.current
    val hasUpdates = updateCount > 0
    val borderColor = when {
        taskStatus.active -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
        hasUpdates -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        else -> ext.border
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (hasUpdates || taskStatus.active) ext.limeContainer.copy(alpha = 0.55f)
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    StatusDot(
                        color = when {
                            taskStatus.active -> MaterialTheme.colorScheme.primary
                            hasUpdates -> ext.warning
                            else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                        }
                    )
                    Column {
                        Text(
                            text = when {
                                taskStatus.active -> stringResource(
                                    R.string.library_updating_progress,
                                    taskStatus.completedCount + 1,
                                    taskStatus.totalCount
                                )
                                hasUpdates -> stringResource(R.string.library_updates_available, updateCount)
                                installedCount == 0 -> "Ready for one-click updates"
                                else -> stringResource(R.string.library_all_up_to_date)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (taskStatus.active) {
                                taskStatus.currentDriverName
                            } else {
                                "Last checked: ${Formatters.formatRelativeTime(lastSyncMillis)}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                if (hasUpdates && !taskStatus.active) {
                    Button(
                        onClick = onUpdateAll,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("update_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SystemUpdateAlt,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_update_all))
                    }
                } else if (!taskStatus.active) {
                    OutlinedButton(
                        onClick = onCheckUpdates,
                        enabled = !isRefreshing,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("check_updates_button")
                    ) {
                        Text(if (isRefreshing) "Checking…" else "Check")
                    }
                }
            }

            AnimatedVisibility(visible = taskStatus.active) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    val fraction = taskStatus.currentFraction
                    if (fraction != null) {
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultFolderCard(
    folderName: String,
    hasFolder: Boolean,
    orgModeTitle: String,
    isScanning: Boolean,
    isOrganizing: Boolean,
    onPickFolder: () -> Unit,
    onScanFolder: () -> Unit,
    onOrganizeFolder: () -> Unit
) {
    val ext = LocalVaultColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (hasFolder) ext.cyanContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (hasFolder) Icons.Filled.FolderOpen else Icons.Filled.CreateNewFolder,
                            contentDescription = null,
                            tint = if (hasFolder) ext.cyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hasFolder) folderName else stringResource(R.string.library_folder_unset_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (hasFolder) "Layout: $orgModeTitle · SAF local folder"
                        else stringResource(R.string.library_folder_unset_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onPickFolder,
                    colors = if (hasFolder) ButtonDefaults.filledTonalButtonColors()
                    else ButtonDefaults.buttonColors(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("pick_vault_folder_button")
                ) {
                    Text(
                        if (hasFolder) stringResource(R.string.action_change_folder)
                        else stringResource(R.string.action_pick_folder)
                    )
                }
                OutlinedButton(
                    onClick = onScanFolder,
                    enabled = !isScanning,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("scan_vault_button")
                ) {
                    Text(if (isScanning) "Scanning…" else stringResource(R.string.action_scan_folder))
                }
                OutlinedButton(
                    onClick = onOrganizeFolder,
                    enabled = !isOrganizing,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("organize_vault_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DriveFileMove,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isOrganizing) "Sorting…" else stringResource(R.string.action_organize_folder))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InstalledDriverCard(
    driver: InstalledDriverEntity,
    updateMatch: DriverUpdateMatch?,
    isDownloading: Boolean,
    onClick: () -> Unit,
    onUpdateClick: (() -> Unit)?
) {
    val ext = LocalVaultColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (updateMatch != null) ext.warning.copy(alpha = 0.5f) else ext.border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("installed_driver_card_${driver.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    TechPill(
                        text = driver.maintainer,
                        containerColor = ext.cyanContainer,
                        contentColor = ext.cyan
                    )
                    if (driver.versionTag.isNotBlank()) {
                        TechPill(
                            text = driver.versionTag,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                if (updateMatch != null) {
                    TechPill(
                        text = "UPDATE → ${updateMatch.latestVersion}",
                        containerColor = ext.warningContainer,
                        contentColor = ext.warning
                    )
                } else if (!driver.isArchived) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Up to date",
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = driver.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = buildString {
                    if (driver.relativeFolder.isNotBlank()) append("${driver.relativeFolder}/")
                    append(driver.fileName)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    driver.archTags.take(3).forEach { ArchTagPill(it) }
                    TechPill(
                        text = Formatters.formatBytes(driver.sizeBytes),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (onUpdateClick != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onUpdateClick,
                        enabled = !isDownloading,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("driver_update_button_${driver.id}")
                    ) {
                        Text(if (isDownloading) "…" else stringResource(R.string.action_update))
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyVaultState(
    hasDriversAtAll: Boolean,
    onGoDiscover: () -> Unit,
    onImportZip: () -> Unit
) {
    val ext = LocalVaultColors.current
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_vault)
    } else null

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AsyncImage(
                model = R.drawable.img_empty_vault,
                contentDescription = stringResource(R.string.cd_empty_vault_art),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(12.dp))
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = if (hasDriversAtAll) "No matching drivers"
                else stringResource(R.string.library_empty_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (hasDriversAtAll) "Try clearing your search or switching architecture filters."
                else stringResource(R.string.library_empty_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!hasDriversAtAll) {
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onGoDiscover,
                        modifier = Modifier.testTag("empty_go_discover_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Explore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Browse Releases")
                    }
                    OutlinedButton(
                        onClick = onImportZip,
                        modifier = Modifier.testTag("empty_import_zip_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.UploadFile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_import_zip))
                    }
                }
            }
        }
    }
}
