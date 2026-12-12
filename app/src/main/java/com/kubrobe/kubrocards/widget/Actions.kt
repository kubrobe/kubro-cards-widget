package com.kubrobe.kubrocards.widget

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import com.kubrobe.kubrocards.core.Srs
import com.kubrobe.kubrocards.data.Speaker
import com.kubrobe.kubrocards.data.Store
import com.kubrobe.kubrocards.data.SyncWorker

/** Tap on the card: show the answer, or go back to the front. */
class FlipAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Store.get(context).update { Srs.flip(it, System.currentTimeMillis()) }
        CardWidget().updateAll(context)
    }
}

/** "Knew it" / "Didn't". */
class GradeAction : ActionCallback {
    companion object { val KNEW = ActionParameters.Key<Boolean>("knew") }

    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val knew = parameters[KNEW] ?: return
        val store = Store.get(context)
        store.update { Srs.grade(it, knew, System.currentTimeMillis()) }
        CardWidget().updateAll(context)
        SyncWorker.scheduleSoon(context)
    }
}

/** Speaker button: read the word or the example aloud. */
class SpeakAction : ActionCallback {
    companion object { val TEXT = ActionParameters.Key<String>("text") }

    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val text = parameters[TEXT] ?: return
        when (Speaker.speak(context, text)) {
            Speaker.Result.NO_KOREAN_VOICE -> toast(context, "No Korean voice yet. Open Kubro Cards and tap “Get Korean voice”.")
            Speaker.Result.NO_ENGINE -> toast(context, "Text-to-speech isn't available. Open Kubro Cards for help.")
            Speaker.Result.SPOKEN -> Unit
        }
    }
}

/** "Review ahead" when nothing is due. */
class AheadAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Store.get(context).update { Srs.reviewAhead(it, System.currentTimeMillis()) }
        CardWidget().updateAll(context)
    }
}

/** Sync now. */
class SyncAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        toast(context, "Syncing with your tracker…")
        val ok = SyncWorker.syncNow(context)
        if (!ok) {
            toast(context, Store.get(context).state.value.lastError ?: "Couldn't sync. I'll try again when you're online.")
            SyncWorker.scheduleSoon(context)
        }
    }
}

internal fun toast(context: Context, message: String) {
    Handler(Looper.getMainLooper()).post { Toast.makeText(context.applicationContext, message, Toast.LENGTH_LONG).show() }
}
