package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.DriverSourceEntity
import com.example.data.local.InstalledDriverEntity
import com.example.data.local.RemoteReleaseEntity
import com.example.data.model.ActiveDownload
import com.example.data.model.AppTab
import com.example.data.model.DeviceHardwareInfo
import com.example.data.model.DriverUpdateMatch
import com.example.data.model.GpuProfile
import com.example.data.model.OrganizationMode
import com.example.data.model.SourceType
import com.example.data.model.ThemeMode
import com.example.data.model.UpdateTaskStatus
import com.example.data.model.UserPreferences
import com.example.data.repository.TurnipRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LibraryFilter(val label: String) {
    ALL("All"),
    UPDATES("Updates"),
    A7XX("A7xx"),
    A6XX("A6xx"),
    A8XX("A8xx"),
    WINLATOR("Winlator"),
    ARCHIVED("Archived")
}

enum class DiscoverSort(val label: String) {
    NEWEST("Newest"),
    NAME("Name")
}

data class VaultUiState(
    val currentTab: AppTab = AppTab.LIBRARY,
    val preferences: UserPreferences = UserPreferences(),
    val hardwareInfo: DeviceHardwareInfo = DeviceHardwareInfo("", "", "", "", "", 0, ""),
    val sources: List<DriverSourceEntity> = emptyList(),
    val releases: List<RemoteReleaseEntity> = emptyList(),
    val installedDrivers: List<InstalledDriverEntity> = emptyList(),
    val availableUpdates: List<DriverUpdateMatch> = emptyList(),
    val activeDownloads: Map<String, ActiveDownload> = emptyMap(),
    val updateTaskStatus: UpdateTaskStatus = UpdateTaskStatus(),
    val isRefreshingSources: Boolean = false,
    val isScanningFolder: Boolean = false,
    val isOrganizing: Boolean = false,
    val libraryQuery: String = "",
    val libraryFilter: LibraryFilter = LibraryFilter.ALL,
    val discoverQuery: String = "",
    val discoverArchFilter: String? = null,
    val discoverSourceIdFilter: String? = null,
    val discoverSort: DiscoverSort = DiscoverSort.NEWEST,
    val showAddSourceDialog: Boolean = false,
    val selectedRelease: RemoteReleaseEntity? = null,
    val selectedInstalled: InstalledDriverEntity? = null,
    val refreshingSourceIds: Set<String> = emptySet()
)

private data class LocalControlsState(
    val currentTab: AppTab = AppTab.LIBRARY,
    val isRefreshingSources: Boolean = false,
    val isScanningFolder: Boolean = false,
    val isOrganizing: Boolean = false,
    val libraryQuery: String = "",
    val libraryFilter: LibraryFilter = LibraryFilter.ALL,
    val discoverQuery: String = "",
    val discoverArchFilter: String? = null,
    val discoverSourceIdFilter: String? = null,
    val discoverSort: DiscoverSort = DiscoverSort.NEWEST,
    val showAddSourceDialog: Boolean = false,
    val selectedRelease: RemoteReleaseEntity? = null,
    val selectedInstalled: InstalledDriverEntity? = null,
    val refreshingSourceIds: Set<String> = emptySet()
)

class MainViewModel(private val repository: TurnipRepository) : ViewModel() {

    private val controls = MutableStateFlow(LocalControlsState())
    private val hardwareInfo = repository.readDeviceHardwareInfo()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    private val _externalIntents = MutableSharedFlow<Intent>(extraBufferCapacity = 4)
    val externalIntents = _externalIntents.asSharedFlow()

    private val dataFlow = combine(
        repository.preferences,
        repository.sources,
        repository.releases,
        repository.installedDrivers,
        repository.availableUpdates
    ) { prefs, sources, releases, installed, updates ->
        DataSnapshot(prefs, sources, releases, installed, updates)
    }

    private val taskFlow = combine(
        repository.activeDownloads,
        repository.updateTaskStatus
    ) { downloads, status -> downloads to status }

    val uiState: StateFlow<VaultUiState> = combine(
        dataFlow,
        taskFlow,
        controls
    ) { data, task, ctrl ->
        VaultUiState(
            currentTab = ctrl.currentTab,
            preferences = data.prefs,
            hardwareInfo = hardwareInfo,
            sources = data.sources,
            releases = data.releases,
            installedDrivers = data.installed,
            availableUpdates = data.updates,
            activeDownloads = task.first,
            updateTaskStatus = task.second,
            isRefreshingSources = ctrl.isRefreshingSources,
            isScanningFolder = ctrl.isScanningFolder,
            isOrganizing = ctrl.isOrganizing,
            libraryQuery = ctrl.libraryQuery,
            libraryFilter = ctrl.libraryFilter,
            discoverQuery = ctrl.discoverQuery,
            discoverArchFilter = ctrl.discoverArchFilter,
            discoverSourceIdFilter = ctrl.discoverSourceIdFilter,
            discoverSort = ctrl.discoverSort,
            showAddSourceDialog = ctrl.showAddSourceDialog,
            selectedRelease = ctrl.selectedRelease,
            selectedInstalled = ctrl.selectedInstalled,
            refreshingSourceIds = ctrl.refreshingSourceIds
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = VaultUiState(hardwareInfo = hardwareInfo)
    )

    init {
        viewModelScope.launch {
            repository.ensureBuiltInSourcesSeeded()
            val prefs = repository.preferences.first()
            // Apply GPU profile default filter on Discover without locking user out
            controls.value = controls.value.copy(discoverArchFilter = prefs.gpuProfile.archFilterTag)
            if (prefs.autoRefreshOnLaunch) {
                val stale = System.currentTimeMillis() - prefs.lastGlobalSyncMillis > 15 * 60_000L
                val existingReleases = repository.releases.first()
                if (stale || existingReleases.isEmpty()) {
                    refreshAllSources(silentIfEmpty = true)
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        controls.value = controls.value.copy(currentTab = tab)
    }

    fun onLibraryQueryChange(query: String) {
        controls.value = controls.value.copy(libraryQuery = query)
    }

    fun onLibraryFilterChange(filter: LibraryFilter) {
        controls.value = controls.value.copy(libraryFilter = filter)
    }

    fun onDiscoverQueryChange(query: String) {
        controls.value = controls.value.copy(discoverQuery = query)
    }

    fun onDiscoverArchFilterChange(arch: String?) {
        controls.value = controls.value.copy(discoverArchFilter = arch)
    }

    fun onDiscoverSourceFilterChange(sourceId: String?) {
        controls.value = controls.value.copy(discoverSourceIdFilter = sourceId)
    }

    fun onDiscoverSortChange(sort: DiscoverSort) {
        controls.value = controls.value.copy(discoverSort = sort)
    }

    fun openAddSourceDialog() {
        controls.value = controls.value.copy(showAddSourceDialog = true)
    }

    fun closeAddSourceDialog() {
        controls.value = controls.value.copy(showAddSourceDialog = false)
    }

    fun openReleaseDetail(release: RemoteReleaseEntity?) {
        controls.value = controls.value.copy(selectedRelease = release)
    }

    fun openInstalledDetail(driver: InstalledDriverEntity?) {
        controls.value = controls.value.copy(selectedInstalled = driver)
    }

    fun refreshAllSources(silentIfEmpty: Boolean = false) {
        if (controls.value.isRefreshingSources) return
        viewModelScope.launch {
            controls.value = controls.value.copy(isRefreshingSources = true)
            val (okCount, releaseCount) = repository.refreshAllEnabledSources()
            controls.value = controls.value.copy(isRefreshingSources = false)
            if (!silentIfEmpty || okCount > 0) {
                val msg = if (okCount > 0) {
                    "Synced $okCount source(s) · $releaseCount releases"
                } else {
                    "Could not reach sources. Check network or try RSS feeds."
                }
                _messages.tryEmit(msg)
            }
        }
    }

    fun refreshSingleSource(source: DriverSourceEntity) {
        if (source.id in controls.value.refreshingSourceIds) return
        viewModelScope.launch {
            controls.value = controls.value.copy(
                refreshingSourceIds = controls.value.refreshingSourceIds + source.id
            )
            val result = repository.refreshSource(source)
            controls.value = controls.value.copy(
                refreshingSourceIds = controls.value.refreshingSourceIds - source.id
            )
            result.fold(
                onSuccess = { count -> _messages.tryEmit("${source.name}: $count releases loaded") },
                onFailure = { err -> _messages.tryEmit("${source.name}: ${err.message ?: "Sync failed"}") }
            )
        }
    }

    fun addCustomSource(
        name: String,
        url: String,
        type: SourceType,
        archHint: String,
        description: String
    ) {
        viewModelScope.launch {
            val result = repository.addCustomSource(name, url, type, archHint, description)
            result.fold(
                onSuccess = { src ->
                    controls.value = controls.value.copy(showAddSourceDialog = false)
                    _messages.tryEmit("Added source '${src.name}'")
                },
                onFailure = { err ->
                    _messages.tryEmit(err.message ?: "Invalid source configuration")
                }
            )
        }
    }

    fun toggleSourceEnabled(source: DriverSourceEntity, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleSourceEnabled(source.id, enabled)
        }
    }

    fun deleteSource(source: DriverSourceEntity) {
        viewModelScope.launch {
            repository.deleteSource(source.id)
            _messages.tryEmit("Removed '${source.name}'")
        }
    }

    fun resetBuiltInSources() {
        viewModelScope.launch {
            repository.resetBuiltInSources()
            _messages.tryEmit("Built-in Turnip sources restored")
        }
    }

    fun onVaultFolderPicked(uri: Uri) {
        viewModelScope.launch {
            val name = repository.bindVaultFolder(uri)
            _messages.tryEmit("Vault folder set: $name")
            scanVaultFolder()
        }
    }

    fun scanVaultFolder() {
        if (controls.value.isScanningFolder) return
        viewModelScope.launch {
            controls.value = controls.value.copy(isScanningFolder = true)
            val result = repository.scanVaultFolder()
            controls.value = controls.value.copy(isScanningFolder = false)
            result.fold(
                onSuccess = { count -> _messages.tryEmit("Found $count driver archive(s) in vault") },
                onFailure = { err -> _messages.tryEmit(err.message ?: "Folder scan failed") }
            )
        }
    }

    fun importLocalZip(uri: Uri) {
        viewModelScope.launch {
            val result = repository.importLocalZip(uri)
            result.fold(
                onSuccess = { driver -> _messages.tryEmit("Imported ${driver.displayName}") },
                onFailure = { err -> _messages.tryEmit(err.message ?: "Import failed") }
            )
        }
    }

    fun organizeVault(mode: OrganizationMode) {
        if (controls.value.isOrganizing) return
        viewModelScope.launch {
            controls.value = controls.value.copy(isOrganizing = true)
            val result = repository.organizeVaultFolder(mode)
            controls.value = controls.value.copy(isOrganizing = false)
            result.fold(
                onSuccess = { moved ->
                    _messages.tryEmit(
                        if (moved > 0) "Organized $moved file(s) (${mode.title})"
                        else "Vault already organized (${mode.title})"
                    )
                },
                onFailure = { err -> _messages.tryEmit(err.message ?: "Organize failed") }
            )
        }
    }

    fun installRelease(release: RemoteReleaseEntity) {
        if (release.downloadUrl.isBlank()) {
            openWebLink(release.htmlUrl)
            return
        }
        viewModelScope.launch {
            val result = repository.installRelease(release)
            result.fold(
                onSuccess = { installed ->
                    _messages.tryEmit("Installed ${installed.displayName}")
                },
                onFailure = { err ->
                    _messages.tryEmit("Install failed: ${err.message ?: "Unknown error"}")
                }
            )
        }
    }

    fun updateSingleDriver(match: DriverUpdateMatch) {
        viewModelScope.launch {
            val result = repository.updateSingleDriver(match)
            result.fold(
                onSuccess = { installed ->
                    _messages.tryEmit("Updated to ${installed.versionTag}")
                },
                onFailure = { err ->
                    _messages.tryEmit("Update failed: ${err.message ?: "Unknown error"}")
                }
            )
        }
    }

    fun updateAllInstalledDrivers() {
        val matches = uiState.value.availableUpdates
        if (matches.isEmpty() || uiState.value.updateTaskStatus.active) return
        viewModelScope.launch {
            val status = repository.updateAllInstalled(matches)
            val msg = if (status.failedNames.isEmpty()) {
                "Updated all ${status.completedCount} driver(s)"
            } else {
                "Updated ${status.completedCount}/${status.totalCount}. Failed: ${status.failedNames.joinToString()}"
            }
            _messages.tryEmit(msg)
        }
    }

    fun deleteInstalledDriver(driver: InstalledDriverEntity, deleteFile: Boolean) {
        viewModelScope.launch {
            repository.deleteInstalledDriver(driver, deleteFile)
            controls.value = controls.value.copy(selectedInstalled = null)
            _messages.tryEmit(if (deleteFile) "Deleted ${driver.fileName}" else "Removed from vault index")
        }
    }

    fun shareDriver(driver: InstalledDriverEntity) {
        val intent = repository.getShareIntent(driver)
        if (intent != null) {
            _externalIntents.tryEmit(Intent.createChooser(intent, "Share driver archive"))
        } else {
            _messages.tryEmit("Pick an external vault folder to share this archive with emulators.")
        }
    }

    fun openWebLink(url: String) {
        if (url.startsWith("https://", ignoreCase = true)) {
            _externalIntents.tryEmit(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    fun setGpuProfile(profile: GpuProfile) {
        viewModelScope.launch {
            repository.setGpuProfile(profile)
            controls.value = controls.value.copy(discoverArchFilter = profile.archFilterTag)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun setArchiveSuperseded(enabled: Boolean) {
        viewModelScope.launch { repository.setArchiveSuperseded(enabled) }
    }

    fun setAutoRefresh(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoRefresh(enabled) }
    }

    fun setIncludePrereleases(enabled: Boolean) {
        viewModelScope.launch { repository.setIncludePrereleases(enabled) }
    }

    fun clearReleaseCache() {
        viewModelScope.launch {
            repository.clearReleaseCache()
            _messages.tryEmit("Release cache cleared")
        }
    }

    private data class DataSnapshot(
        val prefs: UserPreferences,
        val sources: List<DriverSourceEntity>,
        val releases: List<RemoteReleaseEntity>,
        val installed: List<InstalledDriverEntity>,
        val updates: List<DriverUpdateMatch>
    )

    class Factory(private val repository: TurnipRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository) as T
        }
    }
}
