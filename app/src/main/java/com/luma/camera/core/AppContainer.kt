package com.luma.camera.core

import android.content.Context
import androidx.room.Room
import com.luma.camera.settings.SettingsRepository
import com.luma.camera.settings.settingsDataStore
import com.luma.camera.storage.LumaDatabase
import com.luma.camera.storage.MediaRepository
import com.luma.camera.storage.StorageManager

/** Contêiner simples de dependências de longa duração. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val settingsRepository = SettingsRepository(appContext.settingsDataStore)
    val storage = StorageManager(appContext)

    private val database: LumaDatabase =
        Room.databaseBuilder(appContext, LumaDatabase::class.java, "luma.db").build()

    val mediaRepository = MediaRepository(database.mediaDao(), storage, settingsRepository)
}
