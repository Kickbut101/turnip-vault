package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TurnipDao {

    // Sources
    @Query("SELECT * FROM driver_sources ORDER BY sortOrder ASC, name ASC")
    fun observeSources(): Flow<List<DriverSourceEntity>>

    @Query("SELECT * FROM driver_sources ORDER BY sortOrder ASC, name ASC")
    suspend fun getAllSources(): List<DriverSourceEntity>

    @Query("SELECT * FROM driver_sources WHERE enabled = 1 ORDER BY sortOrder ASC, name ASC")
    suspend fun getEnabledSources(): List<DriverSourceEntity>

    @Query("SELECT COUNT(*) FROM driver_sources")
    suspend fun countSources(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSource(source: DriverSourceEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSourcesIfAbsent(sources: List<DriverSourceEntity>)

    @Update
    suspend fun updateSource(source: DriverSourceEntity)

    @Query("UPDATE driver_sources SET enabled = :enabled WHERE id = :id")
    suspend fun setSourceEnabled(id: String, enabled: Boolean)

    @Query("DELETE FROM driver_sources WHERE id = :id")
    suspend fun deleteSourceById(id: String)

    @Query("UPDATE driver_sources SET lastSyncedAt = :syncedAt, releaseCount = :count, lastError = :error, usedFallbackFeed = :usedFallback WHERE id = :id")
    suspend fun updateSourceSyncStatus(
        id: String,
        syncedAt: Long,
        count: Int,
        error: String?,
        usedFallback: Boolean
    )

    // Remote Releases
    @Query("SELECT * FROM remote_releases ORDER BY publishedAt DESC, fetchedAt DESC")
    fun observeReleases(): Flow<List<RemoteReleaseEntity>>

    @Query("SELECT * FROM remote_releases WHERE sourceId = :sourceId ORDER BY publishedAt DESC")
    suspend fun getReleasesForSource(sourceId: String): List<RemoteReleaseEntity>

    @Query("SELECT * FROM remote_releases WHERE id = :id LIMIT 1")
    suspend fun getReleaseById(id: String): RemoteReleaseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReleases(releases: List<RemoteReleaseEntity>)

    @Query("DELETE FROM remote_releases WHERE sourceId = :sourceId")
    suspend fun deleteReleasesForSource(sourceId: String)

    @Query("DELETE FROM remote_releases")
    suspend fun clearAllReleases()

    // Installed Drivers
    @Query("SELECT * FROM installed_drivers ORDER BY isArchived ASC, installedAt DESC")
    fun observeInstalledDrivers(): Flow<List<InstalledDriverEntity>>

    @Query("SELECT * FROM installed_drivers")
    suspend fun getAllInstalledDrivers(): List<InstalledDriverEntity>

    @Query("SELECT * FROM installed_drivers WHERE id = :id LIMIT 1")
    suspend fun getInstalledById(id: String): InstalledDriverEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInstalled(driver: InstalledDriverEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllInstalled(drivers: List<InstalledDriverEntity>)

    @Query("DELETE FROM installed_drivers WHERE id = :id")
    suspend fun deleteInstalledById(id: String)

    @Query("UPDATE installed_drivers SET isArchived = :archived, relativeFolder = :relativeFolder, documentUri = :documentUri WHERE id = :id")
    suspend fun updateInstalledLocation(id: String, archived: Boolean, relativeFolder: String, documentUri: String)
}
