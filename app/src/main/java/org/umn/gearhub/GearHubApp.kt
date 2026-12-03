package org.umn.gearhub

import android.app.Application
import org.umn.gearhub.di.AppContainer

class GearHubApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.syncManager.enqueueSync()
    }
}
