package com.example.data

import android.content.Context
import com.example.data.local.PreferencesRepository
import com.example.data.local.TurnipDatabase
import com.example.data.remote.DriverFeedClient
import com.example.data.repository.TurnipRepository
import com.example.data.storage.VaultFolderManager

class AppContainer(context: Context) {
    private val database = TurnipDatabase.getInstance(context)
    private val preferencesRepository = PreferencesRepository(context)
    private val feedClient = DriverFeedClient()
    private val vaultFolderManager = VaultFolderManager(context)

    val turnipRepository = TurnipRepository(
        dao = database.turnipDao(),
        prefs = preferencesRepository,
        feedClient = feedClient,
        vaultManager = vaultFolderManager
    )
}
