package com.example.data.model

enum class SourceType(val displayLabel: String, val badge: String) {
    GITHUB("GitHub Releases", "GH"),
    RSS("RSS / Atom Feed", "RSS"),
    JSON_REPO("JSON Repository", "JSON");

    companion object {
        fun fromString(value: String): SourceType =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: GITHUB
    }
}

enum class OrganizationMode(val title: String, val subtitle: String) {
    BY_MAINTAINER("By Maintainer", "Vault/K11MCH1/driver.zip"),
    BY_ARCH("By GPU Arch", "Vault/Adreno_7xx/driver.zip"),
    FLAT("Flat Folder", "Vault/driver.zip");

    companion object {
        fun fromString(value: String): OrganizationMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: BY_MAINTAINER
    }
}

enum class ThemeMode(val title: String) {
    AMOLED_DARK("OLED Dark"),
    SYSTEM("System"),
    LIGHT("Light");

    companion object {
        fun fromString(value: String): ThemeMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: AMOLED_DARK
    }
}

enum class GpuProfile(
    val title: String,
    val subtitle: String,
    val archFilterTag: String?,
    val recommendedNote: String
) {
    THOR_SD8G2(
        title = "Ayn Thor · Adreno 740",
        subtitle = "Snapdragon 8 Gen 2 (Base / Pro / Max)",
        archFilterTag = "A7xx",
        recommendedNote = "Prioritizes A7xx / A740 unified builds from K11MCH1, MrPurple & StevenMXZ."
    ),
    THOR_LITE_SD865(
        title = "Ayn Thor Lite · Adreno 650",
        subtitle = "Snapdragon 865",
        archFilterTag = "A6xx",
        recommendedNote = "Prioritizes A6xx unified builds compatible with Adreno 650."
    ),
    ELITE_A8XX(
        title = "Adreno 8xx Handheld",
        subtitle = "Snapdragon 8 Elite & newer",
        archFilterTag = "A8xx",
        recommendedNote = "Prioritizes bleeding-edge A8xx builds from whitebelyash & MrPurple."
    ),
    ALL(
        title = "All Adreno GPUs",
        subtitle = "Show A6xx, A7xx & A8xx builds",
        archFilterTag = null,
        recommendedNote = "No architecture filtering applied across feeds."
    );

    companion object {
        fun fromString(value: String): GpuProfile =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: THOR_SD8G2
    }
}

data class UserPreferences(
    val vaultTreeUri: String? = null,
    val vaultDisplayName: String = "",
    val organizationMode: OrganizationMode = OrganizationMode.BY_MAINTAINER,
    val gpuProfile: GpuProfile = GpuProfile.THOR_SD8G2,
    val themeMode: ThemeMode = ThemeMode.AMOLED_DARK,
    val archiveSuperseded: Boolean = true,
    val autoRefreshOnLaunch: Boolean = true,
    val includePrereleases: Boolean = true,
    val lastGlobalSyncMillis: Long = 0L
)

data class ParsedZipMeta(
    val name: String? = null,
    val description: String? = null,
    val author: String? = null,
    val packageVersion: Int? = null,
    val driverVersion: String? = null,
    val minApi: Int? = null,
    val libraryName: String? = null
)

data class UpdateTaskStatus(
    val active: Boolean = false,
    val totalCount: Int = 0,
    val completedCount: Int = 0,
    val currentDriverName: String = "",
    val currentBytesRead: Long = 0L,
    val currentTotalBytes: Long = -1L,
    val failedNames: List<String> = emptyList()
) {
    val currentFraction: Float?
        get() = if (currentTotalBytes > 0L) {
            (currentBytesRead.toFloat() / currentTotalBytes.toFloat()).coerceIn(0f, 1f)
        } else null
}

data class ActiveDownload(
    val releaseId: String,
    val name: String,
    val bytesRead: Long,
    val totalBytes: Long
) {
    val fraction: Float?
        get() = if (totalBytes > 0L) {
            (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else null
}

data class DriverUpdateMatch(
    val installedId: String,
    val installedName: String,
    val installedVersion: String,
    val latestReleaseId: String,
    val latestName: String,
    val latestVersion: String,
    val sourceName: String,
    val downloadUrl: String,
    val assetSizeBytes: Long
)

data class DeviceHardwareInfo(
    val model: String,
    val manufacturer: String,
    val board: String,
    val hardware: String,
    val androidVersion: String,
    val sdkInt: Int,
    val socHint: String
)

enum class AppTab(val label: String) {
    LIBRARY("Library"),
    DISCOVER("Discover"),
    SOURCES("Sources"),
    SETTINGS("Settings")
}
