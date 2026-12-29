package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.CloudOff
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.RemoteReleaseEntity
import com.example.data.model.ActiveDownload
import com.example.ui.DiscoverSort
import com.example.ui.VaultUiState
import com.example.ui.components.ArchTagPill
import com.example.ui.components.SearchInputBar
import com.example.ui.components.SectionTitleRow
import com.example.ui.components.TechPill
import com.example.ui.theme.LocalVaultColors
import com.example.ui.util.Formatters

private val archFilterOptions = listOf(null to "All GPUs", "A7xx" to "A7xx / Thor", "A6xx" to "A6xx / Lite", "A8xx" to "A8xx", "Winlator" to "Winlator")

@Composable
fun DiscoverScreen(
    state: VaultUiState,
    isWideLayout: Boolean,
    onRefresh: () -> Unit,
    onQueryChange: (String) -> Unit,
    onArchFilterChange: (String?) -> Unit,
    onSourceFilterChange: (String?) -> Unit,
    onSortChange: (DiscoverSort) -> Unit,
    onReleaseClick: (RemoteReleaseEntity) -> Unit,
    onInstallRelease: (RemoteReleaseEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalVaultColors.current
    val installedReleaseIds = remember(state.installedDrivers) {
        state.installedDrivers.filter { !it.isArchived }.map { it.releaseId }.toSet()
    }
    val installedFileNames = remember(state.installedDrivers) {
        state.installedDrivers.filter { !it.isArchived }.map { it.fileName.lowercase() }.toSet()
    }
    val filtered = remember(
        state.releases,
        state.discoverQuery,
        state.discoverArchFilter,
        state.discoverSourceIdFilter,
        state.discoverSort,
        state.preferences.includePrereleases
    ) {
        val q = state.discoverQuery.trim().lowercase()
        val list = state.releases.filter { rel ->
            val preOk = state.preferences.includePrereleases || !rel.isPrerelease
            val srcOk = state.discoverSourceIdFilter == null || rel.sourceId == state.discoverSourceIdFilter
            val archOk = state.discoverArchFilter == null ||
                rel.archTags.any { it.equals(state.discoverArchFilter, ignoreCase = true) } ||
                (state.discoverArchFilter == "Winlator" && rel.isWinlatorBuild)
            val qOk = q.isEmpty() ||
                rel.title.lowercase().contains(q) ||
                rel.maintainer.lowercase().contains(q) ||
                rel.sourceName.lowercase().contains(q) ||
                rel.releaseTag.lowercase().contains(q) ||
                rel.assetName.lowercase().contains(q)
            preOk && srcOk && archOk && qOk
        }
        when (state.discoverSort) {
            DiscoverSort.NEWEST -> list.sortedByDescending { it.publishedAt }
            DiscoverSort.NAME -> list.sortedBy { it.title.lowercase() }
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
        item(span = { GridItemSpan(columns) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.discover_title),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = stringResource(R.string.discover_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        enabled = !state.isRefreshingSources,
                        modifier = Modifier.testTag("discover_refresh_button")
                    ) {
                        if (state.isRefreshingSources) {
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

                SearchInputBar(
                    value = state.discoverQuery,
                    onValueChange = onQueryChange,
                    placeholder = stringResource(R.string.discover_search_hint),
                    testTag = "discover_search_input"
                )

                // GPU Architecture Filter Chips
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(archFilterOptions) { (key, label) ->
                        FilterChip(
                            selected = state.discoverArchFilter == key,
                            onClick = { onArchFilterChange(key) },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.testTag("discover_arch_${key ?: "all"}")
                        )
                    }
                }

                // Maintainer / Source Filter Chips
                val activeSources = state.sources.filter { it.enabled || it.releaseCount > 0 }
                if (activeSources.size > 1) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = state.discoverSourceIdFilter == null,
                                onClick = { onSourceFilterChange(null) },
                                label = { Text("All Sources", style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ext.cyanContainer,
                                    selectedLabelColor = ext.cyan
                                )
                            )
                        }
                        items(activeSources, key = { it.id }) { src ->
                            FilterChip(
                                selected = state.discoverSourceIdFilter == src.id,
                                onClick = {
                                    onSourceFilterChange(
                                        if (state.discoverSourceIdFilter == src.id) null else src.id
                                    )
                                },
                                label = { Text(src.maintainer, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ext.cyanContainer,
                                    selectedLabelColor = ext.cyan
                                )
                            )
                        }
                    }
                }

                SectionTitleRow(
                    title = "Latest Releases",
                    countText = "${filtered.size}",
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DiscoverSort.entries.forEach { sort ->
                                val selected = state.discoverSort == sort
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSortChange(sort) },
                                    label = { Text(sort.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                )
            }
        }

        if (filtered.isEmpty()) {
            item(span = { GridItemSpan(columns) }) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, ext.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (state.isRefreshingSources) "Fetching driver releases…"
                            else stringResource(R.string.discover_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (state.releases.isEmpty()) {
                                stringResource(R.string.discover_empty_body)
                            } else {
                                "No cached releases match the current search or GPU filter."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        if (state.releases.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    onArchFilterChange(null)
                                    onSourceFilterChange(null)
                                    onQueryChange("")
                                }
                            ) {
                                Text("Clear Filters")
                            }
                        } else {
                            Button(
                                onClick = onRefresh,
                                enabled = !state.isRefreshingSources,
                                modifier = Modifier.testTag("discover_empty_retry_button")
                            ) {
                                Text(stringResource(R.string.action_retry))
                            }
                        }
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { release ->
                val isInstalled = release.id in installedReleaseIds ||
                    (release.assetName.isNotBlank() && release.assetName.lowercase() in installedFileNames)
                val downloadState = state.activeDownloads[release.id]
                RemoteReleaseCard(
                    release = release,
                    isInstalled = isInstalled,
                    downloadState = downloadState,
                    onClick = { onReleaseClick(release) },
                    onInstallClick = { onInstallRelease(release) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RemoteReleaseCard(
    release: RemoteReleaseEntity,
    isInstalled: Boolean,
    downloadState: ActiveDownload?,
    onClick: () -> Unit,
    onInstallClick: () -> Unit
) {
    val ext = LocalVaultColors.current
    val hasDirectZip = release.downloadUrl.isNotBlank()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.border),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("release_card_${release.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TechPill(
                        text = release.maintainer,
                        containerColor = ext.cyanContainer,
                        contentColor = ext.cyan
                    )
                    if (release.versionCodeLabel.isNotBlank()) {
                        TechPill(
                            text = release.versionCodeLabel,
                            containerColor = ext.limeContainer,
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (release.isPrerelease) {
                        TechPill(
                            text = "PRE",
                            containerColor = ext.warningContainer,
                            contentColor = ext.warning
                        )
                    }
                }
                Text(
                    text = Formatters.formatRelativeTime(release.publishedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.subtleText
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = release.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (release.assetName.isNotBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = release.assetName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (downloadState != null) {
                Spacer(modifier = Modifier.height(8.dp))
                val fraction = downloadState.fraction
                if (fraction != null) {
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            }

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
                    release.archTags.take(3).forEach { ArchTagPill(it) }
                    if (release.assetSizeBytes > 0L) {
                        TechPill(
                            text = Formatters.formatBytes(release.assetSizeBytes),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                if (hasDirectZip) {
                    Button(
                        onClick = onInstallClick,
                        enabled = downloadState == null,
                        colors = if (isInstalled) ButtonDefaults.filledTonalButtonColors()
                        else ButtonDefaults.buttonColors(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("install_release_${release.id}")
                    ) {
                        Icon(
                            imageVector = if (isInstalled) Icons.Filled.CheckCircle else Icons.Filled.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            when {
                                downloadState != null -> "…"
                                isInstalled -> stringResource(R.string.action_installed)
                                else -> stringResource(R.string.action_install)
                            }
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = onInstallClick,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Page")
                    }
                }
            }
        }
    }
}
