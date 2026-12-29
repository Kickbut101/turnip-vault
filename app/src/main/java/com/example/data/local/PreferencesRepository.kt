package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.GpuProfile
import com.example.data.model.OrganizationMode
import com.example.data.model.ThemeMode
import com.example.data.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.turnipPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "turnip_vault_prefs"
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val VAULT_TREE_URI = stringPreferencesKey("vault_tree_uri")
        val VAULT_DISPLAY_NAME = stringPreferencesKey("vault_display_name")
        val ORG_MODE = stringPreferencesKey("organization_mode")
        val GPU_PROFILE = stringPreferencesKey("gpu_profile")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ARCHIVE_SUPERSEDED = booleanPreferencesKey("archive_superseded")
        val AUTO_REFRESH = booleanPreferencesKey("auto_refresh_on_launch")
        val INCLUDE_PRERELEASES = booleanPreferencesKey("include_prereleases")
        val LAST_GLOBAL_SYNC = longPreferencesKey("last_global_sync_millis")
    }

    val preferences: Flow<UserPreferences> = context.turnipPrefsDataStore.data.map { prefs ->
        UserPreferences(
            vaultTreeUri = prefs[Keys.VAULT_TREE_URI],
            vaultDisplayName = prefs[Keys.VAULT_DISPLAY_NAME].orEmpty(),
            organizationMode = OrganizationMode.fromString(prefs[Keys.ORG_MODE].orEmpty()),
            gpuProfile = GpuProfile.fromString(prefs[Keys.GPU_PROFILE].orEmpty()),
            themeMode = ThemeMode.fromString(prefs[Keys.THEME_MODE].orEmpty()),
            archiveSuperseded = prefs[Keys.ARCHIVE_SUPERSEDED] ?: true,
            autoRefreshOnLaunch = prefs[Keys.AUTO_REFRESH] ?: true,
            includePrereleases = prefs[Keys.INCLUDE_PRERELEASES] ?: true,
            lastGlobalSyncMillis = prefs[Keys.LAST_GLOBAL_SYNC] ?: 0L
        )
    }

    suspend fun current(): UserPreferences = preferences.first()

    suspend fun setVaultFolder(uri: String?, displayName: String) {
        context.turnipPrefsDataStore.edit { prefs ->
            if (uri.isNullOrBlank()) {
                prefs.remove(Keys.VAULT_TREE_URI)
                prefs[Keys.VAULT_DISPLAY_NAME] = ""
            } else {
                prefs[Keys.VAULT_TREE_URI] = uri
                prefs[Keys.VAULT_DISPLAY_NAME] = displayName
            }
        }
    }

    suspend fun setOrganizationMode(mode: OrganizationMode) {
        context.turnipPrefsDataStore.edit { it[Keys.ORG_MODE] = mode.name }
    }

    suspend fun setGpuProfile(profile: GpuProfile) {
        context.turnipPrefsDataStore.edit { it[Keys.GPU_PROFILE] = profile.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.turnipPrefsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setArchiveSuperseded(enabled: Boolean) {
        context.turnipPrefsDataStore.edit { it[Keys.ARCHIVE_SUPERSEDED] = enabled }
    }

    suspend fun setAutoRefreshOnLaunch(enabled: Boolean) {
        context.turnipPrefsDataStore.edit { it[Keys.AUTO_REFRESH] = enabled }
    }

    suspend fun setIncludePrereleases(enabled: Boolean) {
        context.turnipPrefsDataStore.edit { it[Keys.INCLUDE_PRERELEASES] = enabled }
    }

    suspend fun setLastGlobalSync(timestamp: Long) {
        context.turnipPrefsDataStore.edit { it[Keys.LAST_GLOBAL_SYNC] = timestamp }
    }
}
