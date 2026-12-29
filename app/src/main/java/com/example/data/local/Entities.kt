package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "driver_sources")
data class DriverSourceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val maintainer: String,
    val url: String,
    val fallbackRssUrl: String = "",
    val type: String, // SourceType.name
    val description: String = "",
    val archHint: String = "A6xx · A7xx",
    val recommendedForThor: Boolean = false,
    val enabled: Boolean = true,
    val isBuiltIn: Boolean = false,
    val lastSyncedAt: Long = 0L,
    val releaseCount: Int = 0,
    val lastError: String? = null,
    val usedFallbackFeed: Boolean = false,
    val sortOrder: Int = 100
)

@Entity(tableName = "remote_releases")
data class RemoteReleaseEntity(
    @PrimaryKey val id: String,
    val sourceId: String,
    val sourceName: String,
    val maintainer: String,
    val trackKey: String,
    val releaseTag: String,
    val title: String,
    val assetName: String,
    val downloadUrl: String,
    val htmlUrl: String,
    val assetSizeBytes: Long = 0L,
    val publishedAt: Long = 0L,
    val changelog: String = "",
    val archTagsCsv: String = "",
    val versionCodeLabel: String = "",
    val isPrerelease: Boolean = false,
    val isWinlatorBuild: Boolean = false,
    val fetchedAt: Long = 0L
) {
    val archTags: List<String>
        get() = archTagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
}

@Entity(tableName = "installed_drivers")
data class InstalledDriverEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val fileName: String,
    val relativeFolder: String = "",
    val documentUri: String = "",
    val sizeBytes: Long = 0L,
    val sha256: String = "",
    val sourceId: String = "",
    val sourceName: String = "",
    val maintainer: String = "Local",
    val trackKey: String = "",
    val versionTag: String = "",
    val releaseId: String = "",
    val archTagsCsv: String = "",
    val driverDescription: String = "",
    val libraryName: String = "",
    val minApi: Int = 0,
    val isWinlatorBuild: Boolean = false,
    val isArchived: Boolean = false,
    val installedAt: Long = 0L,
    val releasePublishedAt: Long = 0L
) {
    val archTags: List<String>
        get() = archTagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
}
