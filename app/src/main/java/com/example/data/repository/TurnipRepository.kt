package com.example.data.repository

import android.net.Uri
import android.os.Build
import com.example.data.local.DefaultSources
import com.example.data.local.DriverSourceEntity
import com.example.data.local.InstalledDriverEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.RemoteReleaseEntity
import com.example.data.local.TurnipDao
import com.example.data.model.ActiveDownload
import com.example.data.model.DeviceHardwareInfo
import com.example.data.model.DriverUpdateMatch
import com.example.data.model.GpuProfile
import com.example.data.model.OrganizationMode
import com.example.data.model.SourceType
import com.example.data.model.ThemeMode
import com.example.data.model.UpdateTaskStatus
import com.example.data.model.UserPreferences
import com.example.data.remote.DriverFeedClient
import com.example.data.remote.FeedParsers
import com.example.data.storage.VaultFolderManager
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import java.util.Locale

class TurnipRepository(
    private val dao: TurnipDao,
    private val prefs: PreferencesRepository,
    private val feedClient: DriverFeedClient,
    private val vaultManager: VaultFolderManager
) {
    val sources: Flow<List<DriverSourceEntity>> = dao.observeSources()
    val releases: Flow<List<RemoteReleaseEntity>> = dao.observeReleases()
    val installedDrivers: Flow<List<InstalledDriverEntity>> = dao.observeInstalledDrivers()
    val preferences: Flow<UserPreferences> = prefs.preferences

    private val _activeDownloads = MutableStateFlow<Map<String, ActiveDownload>>(emptyMap())
    val activeDownloads: StateFlow<Map<String, ActiveDownload>> = _activeDownloads.asStateFlow()

    private val _updateTaskStatus = MutableStateFlow(UpdateTaskStatus())
    val updateTaskStatus: StateFlow<UpdateTaskStatus> = _updateTaskStatus.asStateFlow()

    val availableUpdates: Flow<List<DriverUpdateMatch>> = combine(
        installedDrivers,
        releases,
        preferences
    ) { installed, remote, userPrefs ->
        computeAvailableUpdates(installed, remote, userPrefs.includePrereleases)
    }

    suspend fun ensureBuiltInSourcesSeeded() {
        dao.insertSourcesIfAbsent(DefaultSources.builtIn)
    }

    suspend fun resetBuiltInSources() {
        DefaultSources.builtIn.forEach { dao.upsertSource(it) }
    }

    suspend fun refreshAllEnabledSources(): Pair<Int, Int> {
        val enabled = dao.getEnabledSources()
        if (enabled.isEmpty()) return 0 to 0
        var succeeded = 0
        var totalReleases = 0
        coroutineScope {
            val outcomes = enabled.map { src ->
                async { refreshSource(src) }
            }.awaitAll()
            outcomes.forEach { res ->
                res.onSuccess { count ->
                    succeeded++
                    totalReleases += count
                }
            }
        }
        prefs.setLastGlobalSync(System.currentTimeMillis())
        return succeeded to totalReleases
    }

    suspend fun refreshSource(source: DriverSourceEntity): Result<Int> {
        val now = System.currentTimeMillis()
        return feedClient.fetchSource(source).fold(
            onSuccess = { fetchResult ->
                dao.deleteReleasesForSource(source.id)
                if (fetchResult.releases.isNotEmpty()) {
                    dao.upsertReleases(fetchResult.releases)
                }
                dao.updateSourceSyncStatus(
                    id = source.id,
                    syncedAt = now,
                    count = fetchResult.releases.size,
                    error = null,
                    usedFallback = fetchResult.usedFallbackFeed
                )
                Result.success(fetchResult.releases.size)
            },
            onFailure = { error ->
                dao.updateSourceSyncStatus(
                    id = source.id,
                    syncedAt = now,
                    count = source.releaseCount,
                    error = error.message ?: "Sync failed",
                    usedFallback = false
                )
                Result.failure(error)
            }
        )
    }

    suspend fun addCustomSource(
        name: String,
        rawUrl: String,
        type: SourceType,
        archHint: String,
        description: String
    ): Result<DriverSourceEntity> = runCatching {
        val trimmedUrl = rawUrl.trim()
        require(name.isNotBlank()) { "Please enter a source name." }
        val (resolvedUrl, fallbackRss, maintainer) = when (type) {
            SourceType.GITHUB -> {
                val pair = FeedParsers.normalizeGitHubInput(trimmedUrl)
                    ?: error("Enter a valid GitHub repo (owner/repo or https://github.com/owner/repo).")
                Triple(pair.first, pair.second, FeedParsers.extractGitHubMaintainer(pair.first))
            }
            SourceType.RSS, SourceType.JSON_REPO -> {
                require(FeedParsers.isSafeHttpsUrl(trimmedUrl)) { "URL must start with https://." }
                Triple(trimmedUrl, "", FeedParsers.extractGitHubMaintainer(trimmedUrl))
            }
        }
        val id = "custom_${type.name.lowercase(Locale.US)}_${resolvedUrl.hashCode().toUInt().toString(16)}"
        val entity = DriverSourceEntity(
            id = id,
            name = name.trim(),
            maintainer = maintainer,
            url = resolvedUrl,
            fallbackRssUrl = fallbackRss,
            type = type.name,
            description = description.trim().ifBlank { "Custom ${type.displayLabel} source" },
            archHint = archHint.trim().ifBlank { "A6xx · A7xx" },
            recommendedForThor = false,
            enabled = true,
            isBuiltIn = false,
            sortOrder = 200
        )
        dao.upsertSource(entity)
        refreshSource(entity)
        entity
    }

    suspend fun toggleSourceEnabled(sourceId: String, enabled: Boolean) {
        dao.setSourceEnabled(sourceId, enabled)
    }

    suspend fun deleteSource(sourceId: String) {
        dao.deleteReleasesForSource(sourceId)
        dao.deleteSourceById(sourceId)
    }

    suspend fun clearReleaseCache() {
        dao.clearAllReleases()
    }

    suspend fun bindVaultFolder(treeUri: Uri): String {
        val name = vaultManager.persistTreePermission(treeUri)
        prefs.setVaultFolder(treeUri.toString(), name)
        return name
    }

    suspend fun scanVaultFolder(): Result<Int> {
        val userPrefs = prefs.current()
        val existingMap = dao.getAllInstalledDrivers().associateBy { it.id }
        return vaultManager.scanVaultFolder(userPrefs.vaultTreeUri, existingMap).map { scanned ->
            if (scanned.isNotEmpty()) {
                dao.upsertAllInstalled(scanned)
            }
            scanned.size
        }
    }

    suspend fun importLocalZip(sourceUri: Uri): Result<InstalledDriverEntity> {
        val userPrefs = prefs.current()
        return vaultManager.importExternalZip(sourceUri, userPrefs.vaultTreeUri, userPrefs.organizationMode)
            .onSuccess { dao.upsertInstalled(it) }
    }

    suspend fun organizeVaultFolder(mode: OrganizationMode): Result<Int> {
        prefs.setOrganizationMode(mode)
        val userPrefs = prefs.current()
        val drivers = dao.getAllInstalledDrivers().filter { !it.isArchived }
        var moved = 0
        for (driver in drivers) {
            val targetFolder = vaultManager.computeTargetFolder(mode, driver.maintainer, driver.archTags, isArchived = false)
            if (driver.relativeFolder != targetFolder) {
                val res = vaultManager.moveDriverFile(driver, userPrefs.vaultTreeUri, targetFolder)
                res.onSuccess { (newUri, finalFolder) ->
                    dao.updateInstalledLocation(driver.id, false, finalFolder, newUri)
                    moved++
                }
            }
        }
        return Result.success(moved)
    }

    suspend fun installRelease(
        release: RemoteReleaseEntity,
        replacingDriver: InstalledDriverEntity? = null,
        onByteProgress: ((Long, Long) -> Unit)? = null
    ): Result<InstalledDriverEntity> {
        if (!FeedParsers.isSafeHttpsUrl(release.downloadUrl)) {
            return Result.failure(IllegalArgumentException("This release does not include a direct downloadable archive."))
        }
        val userPrefs = prefs.current()
        val fileName = FeedParsers.sanitizeFileName(
            release.assetName.ifBlank { "${release.maintainer}_${release.releaseTag}.zip" }
        )
        val targetFolder = vaultManager.computeTargetFolder(
            mode = userPrefs.organizationMode,
            maintainer = release.maintainer,
            archTags = release.archTags
        )

        var sha256 = ""
        updateActiveDownload(ActiveDownload(release.id, release.title, 0L, release.assetSizeBytes))
        return try {
            val saved = vaultManager.writeDriverFile(userPrefs.vaultTreeUri, targetFolder, fileName) { out ->
                val result = feedClient.downloadToStream(
                    url = release.downloadUrl,
                    outputStream = out
                ) { read, total ->
                    val displayTotal = if (total > 0L) total else release.assetSizeBytes
                    updateActiveDownload(ActiveDownload(release.id, release.title, read, displayTotal))
                    onByteProgress?.invoke(read, displayTotal)
                }.getOrThrow()
                sha256 = result.sha256
            }.getOrThrow()

            // Archive or remove superseded driver when updating
            if (replacingDriver != null && replacingDriver.fileName != saved.fileName) {
                if (userPrefs.archiveSuperseded) {
                    vaultManager.moveDriverFile(replacingDriver, userPrefs.vaultTreeUri, "_Archive")
                        .onSuccess { (newUri, folder) ->
                            dao.updateInstalledLocation(replacingDriver.id, true, folder, newUri)
                        }
                } else {
                    vaultManager.deleteDriverFile(replacingDriver)
                    dao.deleteInstalledById(replacingDriver.id)
                }
            }

            val meta = saved.meta
            val entity = InstalledDriverEntity(
                id = "local::${saved.fileName.lowercase(Locale.US)}",
                displayName = meta?.name?.takeIf { it.isNotBlank() } ?: release.title,
                fileName = saved.fileName,
                relativeFolder = saved.relativeFolder,
                documentUri = saved.uriString,
                sizeBytes = saved.sizeBytes,
                sha256 = sha256,
                sourceId = release.sourceId,
                sourceName = release.sourceName,
                maintainer = release.maintainer,
                trackKey = release.trackKey,
                versionTag = meta?.driverVersion?.takeIf { it.isNotBlank() } ?: release.releaseTag,
                releaseId = release.id,
                archTagsCsv = release.archTagsCsv,
                driverDescription = meta?.description?.takeIf { it.isNotBlank() } ?: release.changelog.take(400),
                libraryName = meta?.libraryName.orEmpty(),
                minApi = meta?.minApi ?: 0,
                isWinlatorBuild = release.isWinlatorBuild,
                isArchived = false,
                installedAt = System.currentTimeMillis(),
                releasePublishedAt = release.publishedAt
            )
            dao.upsertInstalled(entity)
            Result.success(entity)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            removeActiveDownload(release.id)
        }
    }

    suspend fun updateAllInstalled(matches: List<DriverUpdateMatch>): UpdateTaskStatus {
        if (matches.isEmpty()) return UpdateTaskStatus()
        val failed = mutableListOf<String>()
        _updateTaskStatus.value = UpdateTaskStatus(
            active = true,
            totalCount = matches.size,
            completedCount = 0,
            currentDriverName = matches.first().latestName
        )

        matches.forEachIndexed { index, match ->
            val installed = dao.getInstalledById(match.installedId)
            val release = dao.getReleaseById(match.latestReleaseId)
            if (installed == null || release == null) {
                failed.add(match.installedName)
                return@forEachIndexed
            }
            _updateTaskStatus.value = _updateTaskStatus.value.copy(
                completedCount = index,
                currentDriverName = release.title,
                currentBytesRead = 0L,
                currentTotalBytes = release.assetSizeBytes
            )
            val result = installRelease(release, replacingDriver = installed) { read, total ->
                _updateTaskStatus.value = _updateTaskStatus.value.copy(
                    currentBytesRead = read,
                    currentTotalBytes = total
                )
            }
            if (result.isFailure) {
                failed.add(match.installedName)
            }
        }

        val finalStatus = UpdateTaskStatus(
            active = false,
            totalCount = matches.size,
            completedCount = matches.size - failed.size,
            failedNames = failed
        )
        _updateTaskStatus.value = finalStatus
        return finalStatus
    }

    suspend fun updateSingleDriver(match: DriverUpdateMatch): Result<InstalledDriverEntity> {
        val installed = dao.getInstalledById(match.installedId)
            ?: return Result.failure(IllegalStateException("Installed driver record not found."))
        val release = dao.getReleaseById(match.latestReleaseId)
            ?: return Result.failure(IllegalStateException("Target release not found in cache."))
        return installRelease(release, replacingDriver = installed)
    }

    suspend fun deleteInstalledDriver(driver: InstalledDriverEntity, deleteFileFromDisk: Boolean) {
        if (deleteFileFromDisk) {
            vaultManager.deleteDriverFile(driver)
        }
        dao.deleteInstalledById(driver.id)
    }

    fun getShareIntent(driver: InstalledDriverEntity) = vaultManager.buildShareIntent(driver)

    suspend fun setGpuProfile(profile: GpuProfile) = prefs.setGpuProfile(profile)
    suspend fun setThemeMode(mode: ThemeMode) = prefs.setThemeMode(mode)
    suspend fun setArchiveSuperseded(enabled: Boolean) = prefs.setArchiveSuperseded(enabled)
    suspend fun setAutoRefresh(enabled: Boolean) = prefs.setAutoRefreshOnLaunch(enabled)
    suspend fun setIncludePrereleases(enabled: Boolean) = prefs.setIncludePrereleases(enabled)

    fun readDeviceHardwareInfo(): DeviceHardwareInfo {
        val hardware = Build.HARDWARE.orEmpty()
        val board = Build.BOARD.orEmpty()
        val model = Build.MODEL.orEmpty()
        val combined = "$model $board $hardware ${Build.SOC_MODEL}".lowercase(Locale.US)
        val socHint = when {
            combined.contains("thor") && combined.contains("lite") -> "Ayn Thor Lite (Adreno 650)"
            combined.contains("thor") -> "Ayn Thor (Adreno 740)"
            combined.contains("sm8550") || combined.contains("kalama") -> "Snapdragon 8 Gen 2 (Adreno 740)"
            combined.contains("sm8650") || combined.contains("pineapple") -> "Snapdragon 8 Gen 3 (Adreno 750)"
            combined.contains("sm8750") || combined.contains("sun") -> "Snapdragon 8 Elite (Adreno 830)"
            combined.contains("sm8250") || combined.contains("kona") -> "Snapdragon 865 (Adreno 650)"
            combined.contains("sm8475") -> "Snapdragon 8+ Gen 1 (Adreno 730)"
            else -> "Hardware: ${board.ifBlank { hardware }.ifBlank { "Android" }}"
        }
        return DeviceHardwareInfo(
            model = model,
            manufacturer = Build.MANUFACTURER.orEmpty(),
            board = board,
            hardware = hardware,
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            sdkInt = Build.VERSION.SDK_INT,
            socHint = socHint
        )
    }

    private fun computeAvailableUpdates(
        installedList: List<InstalledDriverEntity>,
        remoteList: List<RemoteReleaseEntity>,
        includePrereleases: Boolean
    ): List<DriverUpdateMatch> {
        val activeInstalled = installedList.filter { !it.isArchived }
        if (activeInstalled.isEmpty() || remoteList.isEmpty()) return emptyList()

        val downloadable = remoteList.filter {
            it.downloadUrl.isNotBlank() && (includePrereleases || !it.isPrerelease)
        }
        val latestByTrack = downloadable
            .groupBy { it.trackKey }
            .mapValues { (_, items) ->
                items.maxWithOrNull(
                    compareBy<RemoteReleaseEntity> { it.publishedAt }
                        .thenComparator { a, b -> FeedParsers.compareVersions(a.versionCodeLabel, b.versionCodeLabel) }
                )
            }

        val matches = mutableListOf<DriverUpdateMatch>()
        for (driver in activeInstalled) {
            val candidate = latestByTrack[driver.trackKey] ?: continue
            if (candidate.id == driver.releaseId) continue
            if (candidate.assetName.equals(driver.fileName, ignoreCase = true)) continue

            val isNewerByDate = candidate.publishedAt > 0L &&
                driver.releasePublishedAt > 0L &&
                candidate.publishedAt > driver.releasePublishedAt + 60_000L
            val isNewerByVersion = FeedParsers.compareVersions(candidate.releaseTag, driver.versionTag) > 0 ||
                FeedParsers.compareVersions(candidate.versionCodeLabel, driver.versionTag) > 0
            val matchedUnknownDate = driver.releasePublishedAt == 0L &&
                candidate.releaseTag != driver.versionTag &&
                FeedParsers.compareVersions(candidate.releaseTag, driver.versionTag) >= 0

            if (isNewerByDate || isNewerByVersion || matchedUnknownDate) {
                matches.add(
                    DriverUpdateMatch(
                        installedId = driver.id,
                        installedName = driver.displayName,
                        installedVersion = driver.versionTag.ifBlank { "installed" },
                        latestReleaseId = candidate.id,
                        latestName = candidate.title,
                        latestVersion = candidate.releaseTag.ifBlank { candidate.versionCodeLabel },
                        sourceName = candidate.sourceName,
                        downloadUrl = candidate.downloadUrl,
                        assetSizeBytes = candidate.assetSizeBytes
                    )
                )
            }
        }
        return matches
    }

    private fun updateActiveDownload(download: ActiveDownload) {
        _activeDownloads.value = _activeDownloads.value + (download.releaseId to download)
    }

    private fun removeActiveDownload(releaseId: String) {
        _activeDownloads.value = _activeDownloads.value - releaseId
    }
}
