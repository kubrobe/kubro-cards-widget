package com.kubrobe.kubrocards

import android.app.Application
import com.kubrobe.kubrocards.data.SyncWorker

class KubroApp : Application() {
    override fun onCreate() {
        super.onCreate()
        SyncWorker.schedulePeriodic(this)
        // first launch of a build that came already connected: fetch the cards right away
        val store = com.kubrobe.kubrocards.data.Store.get(this)
        if (store.isSetUp && store.state.value.cards.isEmpty()) SyncWorker.scheduleSoon(this)
    }
}
