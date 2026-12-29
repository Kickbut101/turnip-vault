package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DriverSourceEntity
import com.example.data.model.SourceType
import com.example.ui.VaultUiState
import com.example.ui.components.SectionTitleRow
import com.example.ui.components.StatusDot
import com.example.ui.components.TechPill
import com.example.ui.theme.LocalVaultColors
import com.example.ui.util.Formatters

@Composable
fun SourcesScreen(
    state: VaultUiState,
    isWideLayout: Boolean,
    onAddSource: () -> Unit,
    onRefreshAll: () -> Unit,
    onRefreshSource: (DriverSourceEntity) -> Unit,
    onToggleSource: (DriverSourceEntity, Boolean) -> Unit,
    onDeleteSource: (DriverSourceEntity) -> Unit,
    onResetDefaults: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalVaultColors.current
    val columns = if (isWideLayout) 2 else 1
    val builtInCount = state.sources.count { it.isBuiltIn }
    val customCount = state.sources.count { !it.isBuiltIn }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(span = { GridItemSpan(columns) }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.sources_title),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = stringResource(R.string.sources_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = onRefreshAll,
                            enabled = !state.isRefreshingSources,
                            modifier = Modifier.testTag("sources_refresh_all_button")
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
                }

                // Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onAddSource,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_source_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_add_source))
                    }
                    OutlinedButton(
                        onClick = onResetDefaults,
                        modifier = Modifier.testTag("reset_sources_button")
                    ) {
                        Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_reset_defaults))
                    }
                }

                // Info summary bar
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ext.limeContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "GitHub sources auto-fall back to Atom RSS feeds if the GitHub API rate-limits. Supports GitHub repos, RSS/Atom, and JSON driver indexes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                SectionTitleRow(
                    title = "Tracked Feeds",
                    countText = "$builtInCount built-in · $customCount custom"
                )
            }
        }

        items(state.sources, key = { it.id }) { source ->
            SourceCard(
                source = source,
                isRefreshing = source.id in state.refreshingSourceIds,
                onRefresh = { onRefreshSource(source) },
                onToggle = { enabled -> onToggleSource(source, enabled) },
                onDelete = { onDeleteSource(source) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourceCard(
    source: DriverSourceEntity,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val ext = LocalVaultColors.current
    val sourceType = SourceType.fromString(source.type)
    val typeColors = when (sourceType) {
        SourceType.GITHUB -> ext.limeContainer to MaterialTheme.colorScheme.primary
        SourceType.RSS -> ext.cyanContainer to ext.cyan
        SourceType.JSON_REPO -> ext.warningContainer to ext.warning
    }
    val statusColor = when {
        !source.enabled -> ext.subtleText
        source.lastError != null -> MaterialTheme.colorScheme.error
        source.usedFallbackFeed -> ext.warning
        source.lastSyncedAt > 0L -> MaterialTheme.colorScheme.primary
        else -> ext.cyan
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (source.enabled) ext.border else ext.border.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("source_card_${source.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    StatusDot(color = statusColor)
                    TechPill(
                        text = sourceType.badge,
                        containerColor = typeColors.first,
                        contentColor = typeColors.second
                    )
                    if (source.recommendedForThor) {
                        TechPill(
                            text = "THOR PICK",
                            containerColor = ext.limeContainer,
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (source.usedFallbackFeed) {
                        TechPill(
                            text = "ATOM FALLBACK",
                            containerColor = ext.warningContainer,
                            contentColor = ext.warning
                        )
                    }
                }
                val toggleDesc = stringResource(R.string.cd_toggle_source)
                Switch(
                    checked = source.enabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier
                        .semantics { contentDescription = toggleDesc }
                        .testTag("source_toggle_${source.id}")
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = source.name,
                style = MaterialTheme.typography.titleMedium,
                color = if (source.enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (source.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = source.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TechPill(
                    text = source.archHint,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TechPill(
                    text = "${source.releaseCount} releases",
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TechPill(
                    text = "Synced ${Formatters.formatRelativeTime(source.lastSyncedAt)}",
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = ext.subtleText
                )
            }

            if (source.lastError != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Error: ${source.lastError}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!source.isBuiltIn) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("source_delete_${source.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.cd_delete_item),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
                OutlinedButton(
                    onClick = onRefresh,
                    enabled = !isRefreshing,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("source_refresh_${source.id}")
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Syncing…")
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Sync")
                    }
                }
            }
        }
    }
}
