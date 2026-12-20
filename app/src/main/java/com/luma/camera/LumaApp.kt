package com.luma.camera

import android.app.Application
import com.luma.camera.core.AppContainer

/** Aplicação do Luma: mantém o contêiner de dependências (injeção manual, sem frameworks). */
class LumaApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
