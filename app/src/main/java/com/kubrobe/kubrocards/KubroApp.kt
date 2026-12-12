package com.kubrobe.kubrocards

import android.app.Application
import com.kubrobe.kubrocards.data.SyncWorker

class KubroApp : Application() {
    override fun onCreate() {
        super.onCreate()
        SyncWorker.schedulePeriodic(this)
    }
}
