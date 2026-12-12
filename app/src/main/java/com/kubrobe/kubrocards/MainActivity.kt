package com.kubrobe.kubrocards

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kubrobe.kubrocards.core.Srs
import com.kubrobe.kubrocards.data.Speaker
import com.kubrobe.kubrocards.data.Store
import com.kubrobe.kubrocards.data.SyncWorker
import com.kubrobe.kubrocards.widget.CardWidget
import com.kubrobe.kubrocards.widget.CardWidgetReceiver
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val Ink = Color(0xFF1F2A44)
private val InkSoft = Color(0xFF5B6378)
private val Paper = Color(0xFFF4F1EA)
private val CardBg = Color(0xFFFBF9F4)
private val Seal = Color(0xFFC8553D)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Ink, secondary = Seal, background = Paper, surface = CardBg)) {
                Box(Modifier.fillMaxSize().background(Paper).safeDrawingPadding()) { Home() }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardBg),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title.uppercase(), color = InkSoft, fontSize = 12.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Home() {
    val context = LocalContext.current
    val store = remember { Store.get(context) }
    val state by store.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf(store.syncUrl) }
    var key by remember { mutableStateOf(store.appKey) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    val today = Srs.today()

    fun sync() {
        busy = true; note = null
        scope.launch {
            val ok = SyncWorker.syncNow(context)
            busy = false
            note = if (ok) "Synced ✓" else null
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).background(Seal, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                Text("카", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Kubro Cards", fontSize = 26.sp, fontFamily = FontFamily.Serif, color = Ink)
                Text("Korean flashcards on your home screen", fontSize = 13.sp, color = InkSoft)
            }
        }

        // ---------- today ----------
        if (state.cards.isNotEmpty()) {
            val c = Srs.counts(state, today)
            val (streak, _) = Srs.streak(state, today)
            val mins = Srs.minutesToday(state, today).roundToInt()
            val left = Srs.daysToIncheon(state, today)
            Section("Today") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Stat("${c.due + c.fresh}", "to review")
                    Stat("$streak", "day streak")
                    Stat("$mins/${state.goal}", "minutes")
                    Stat(if (left > 0) "D-$left" else "D-day", "Incheon")
                }
            }
        }

        // ---------- tracker connection ----------
        Section("Your tracker") {
            if (!store.isSetUp) {
                Text(
                    "Paste the sync link and app key for your Kubro Cards tracker. The README in the GitHub repo shows where they come from.",
                    color = Ink, fontSize = 14.sp,
                )
            }
            OutlinedTextField(
                value = url,
                onValueChange = { v ->
                    // also accepts "link#key" pasted in one go
                    val i = v.indexOf("#key=")
                    if (i > 0) { url = v.substring(0, i).trim(); key = v.substring(i + 5).trim() } else url = v.trim()
                },
                label = { Text("Sync link (ends in /exec)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = key, onValueChange = { key = it.trim() },
                label = { Text("App key") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { store.syncUrl = url; store.appKey = key; sync() },
                    enabled = !busy && url.startsWith("https://") && key.isNotBlank(),
                ) { Text(if (busy) "Syncing…" else "Save and sync") }
            }
            val status = when {
                note != null -> note!!
                state.lastError != null -> "Last try failed: ${state.lastError}"
                state.lastSyncAt > 0 -> "Last synced " + DateUtils.getRelativeTimeSpanString(state.lastSyncAt) + " · ${state.cards.size} cards" +
                    (if (state.pendingReviews.isNotEmpty()) " · ${state.pendingReviews.size} reviews waiting to upload" else "")
                else -> "Not synced yet"
            }
            Text(status, color = if (state.lastError != null && note == null) Seal else InkSoft, fontSize = 13.sp)
        }

        // ---------- deck ----------
        Section("Deck on the widget") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("all" to "All", "tracker" to "My tracker", "survival" to "Survival").forEach { (id, label) ->
                    FilterChip(
                        selected = state.deck == id,
                        onClick = {
                            scope.launch {
                                store.update { it.copy(deck = id, queueDay = "") }
                                CardWidget().updateAll(context)
                            }
                        },
                        label = { Text(label) },
                    )
                }
            }
        }

        // ---------- widget ----------
        Section("Home-screen widget") {
            Text(
                "Long-press an empty spot on your home screen, tap Widgets, find Kubro Cards and drag it out. Long-press it again to resize.",
                color = Ink, fontSize = 14.sp,
            )
            val mgr = AppWidgetManager.getInstance(context)
            if (mgr.isRequestPinAppWidgetSupported) {
                OutlinedButton(onClick = {
                    mgr.requestPinAppWidget(ComponentName(context, CardWidgetReceiver::class.java), null, null)
                }) { Text("Add widget now") }
            }
        }

        // ---------- voice ----------
        Section("Korean voice") {
            Text("The speaker button uses your phone's text-to-speech. Google's Korean voice sounds best.", color = Ink, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    scope.launch {
                        note = when (Speaker.speak(context, "안녕하세요. 만나서 반가워요.")) {
                            Speaker.Result.SPOKEN -> null
                            Speaker.Result.NO_KOREAN_VOICE -> "No Korean voice yet: tap “Get Korean voice”."
                            Speaker.Result.NO_ENGINE -> "No text-to-speech app found: install “Speech Services by Google” from the store."
                        }
                    }
                }) { Text("Test voice") }
                OutlinedButton(onClick = { openSafely(context, Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) }) { Text("Get Korean voice") }
            }
            OutlinedButton(onClick = { openSafely(context, Intent("com.android.settings.TTS_SETTINGS")) }) { Text("Text-to-speech settings") }
        }

        // ---------- realme ----------
        Section("Keep it syncing (realme)") {
            Text(
                "realme can stop apps in the background, which pauses syncing. In App info, open Battery usage and turn on " +
                    "“Allow background activity” (and “Allow auto launch” if you see it). The widget still works offline and " +
                    "uploads your reviews the next time it can.",
                color = Ink, fontSize = 14.sp,
            )
            OutlinedButton(onClick = {
                openSafely(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)))
            }) { Text("Open App info") }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
        Text(label, fontSize = 12.sp, color = InkSoft)
    }
}

private fun openSafely(context: Context, intent: Intent) {
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
