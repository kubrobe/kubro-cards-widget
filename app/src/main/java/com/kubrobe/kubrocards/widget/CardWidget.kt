package com.kubrobe.kubrocards.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontStyle
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.kubrobe.kubrocards.MainActivity
import com.kubrobe.kubrocards.R
import com.kubrobe.kubrocards.core.AppState
import com.kubrobe.kubrocards.core.Card
import com.kubrobe.kubrocards.core.Romanizer
import com.kubrobe.kubrocards.core.Srs
import com.kubrobe.kubrocards.data.Store
import com.kubrobe.kubrocards.data.SyncWorker
import kotlin.math.roundToInt

// Ink-and-paper colors from the Kubro Cards web app
private val INK = Color(0xFF1F2A44)
private val INK_SOFT = Color(0xFF5B6378)
private val MUTED = Color(0xFF8C8A82)
private val PAPER = Color(0xFFF4F1EA)
private val CARD = Color(0xFFFBF9F4)
private val LINE = Color(0xFFE2DCCF)
private val SEAL = Color(0xFFC8553D)
private val WHITE = Color(0xFFFFFFFF)

class CardWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CardWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        SyncWorker.schedulePeriodic(context)
        SyncWorker.scheduleSoon(context)
    }
}

class CardWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(
        setOf(
            DpSize(130.dp, 110.dp),  // small: card and buttons only
            DpSize(220.dp, 140.dp),  // medium: header and romanization
            DpSize(260.dp, 210.dp),  // tall: example sentence
            DpSize(320.dp, 300.dp),  // large: everything, bigger type
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = Store.get(context)
        provideContent {
            val state by store.state.collectAsState()
            WidgetContent(state, store.isSetUp)
        }
    }
}

private fun text(color: Color, size: Int, bold: Boolean = false, align: TextAlign = TextAlign.Start,
                 serif: Boolean = false, italic: Boolean = false) = TextStyle(
    color = ColorProvider(color),
    fontSize = size.sp,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    textAlign = align,
    fontFamily = if (serif) FontFamily.Serif else null,
    fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
)

@Composable
private fun WidgetContent(raw: AppState, setUp: Boolean) {
    val size = LocalSize.current
    val now = System.currentTimeMillis()
    val today = Srs.today(now)
    val state = Srs.normalized(raw, today)
    val card = Srs.current(state)
    val roomy = size.height >= 200.dp
    val big = size.height >= 290.dp && size.width >= 300.dp
    val showHeader = size.height >= 130.dp && size.width >= 200.dp

    Column(
        modifier = GlanceModifier.fillMaxSize().background(PAPER).cornerRadius(22.dp).padding(10.dp),
    ) {
        if (showHeader) {
            Header(state, today, compact = size.width < 260.dp)
            Spacer(GlanceModifier.height(6.dp))
        }
        when {
            !setUp -> Message("Kubro Cards", "Tap to connect your study tracker", actionStartActivity<MainActivity>())
            state.cards.isEmpty() -> Message("Getting your cards…", state.lastError ?: "Tap to sync now", actionRunCallback<SyncAction>())
            card == null -> Done(state, today)
            !state.flipped -> Front(state, card, big, small = !showHeader)
            else -> Back(state, card, roomy, big)
        }
    }
}

@Composable
private fun Header(state: AppState, today: String, compact: Boolean) {
    val (streak, studiedToday) = Srs.streak(state, today)
    val minutes = Srs.minutesToday(state, today).roundToInt()
    val left = Srs.daysToIncheon(state, today)
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = GlanceModifier.size(22.dp).background(SEAL).cornerRadius(6.dp).clickable(actionStartActivity<MainActivity>()),
            contentAlignment = Alignment.Center,
        ) { Text("카", style = text(WHITE, 12, bold = true)) }
        Spacer(GlanceModifier.width(6.dp))
        Text(
            (if (studiedToday) "● " else "○ ") + if (compact) "$streak d" else "$streak-day streak",
            style = text(if (studiedToday) SEAL else MUTED, 12, bold = true),
        )
        Spacer(GlanceModifier.defaultWeight())
        Text(if (compact) "$minutes′" else "$minutes/${state.goal} min", style = text(if (minutes >= state.goal) INK else INK_SOFT, 12, bold = minutes >= state.goal))
        Spacer(GlanceModifier.width(8.dp))
        Text(
            when { left > 0 -> "D-$left"; left == 0 -> "D-day"; else -> "도착!" },
            style = text(INK, 12, bold = true),
        )
    }
}

@Composable
private fun Speak(text: String, what: String, sizeDp: Int = 26) {
    Box(
        modifier = GlanceModifier.size(sizeDp.dp).cornerRadius((sizeDp / 2).dp).clickable(
            actionRunCallback<SpeakAction>(actionParametersOf(SpeakAction.TEXT to text))
        ),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_speaker),
            contentDescription = "Hear $what",
            modifier = GlanceModifier.size((sizeDp - 8).dp),
            colorFilter = ColorFilter.tint(ColorProvider(INK_SOFT)),
        )
    }
}

private fun koSize(ko: String, big: Boolean, small: Boolean): Int {
    val base = when {
        ko.length > 14 -> 20
        ko.length > 9 -> 24
        ko.length > 5 -> 30
        else -> 36
    }
    return when { big -> base + 6; small -> base - 6; else -> base }
}

private fun tag(state: AppState, card: Card): String {
    val deck = if (card.deck == "survival") "Survival" + (if (card.week > 0) " · wk ${card.week}" else "") else "Tracker" + (if (card.topic.isNotBlank()) " · ${card.topic}" else "")
    val isNew = state.progress[card.key] == null
    val left = state.queue.size
    return deck + (if (isNew) " · new" else "") + " · $left left"
}

@Composable
private fun Front(state: AppState, card: Card, big: Boolean, small: Boolean) {
    Box(
        modifier = GlanceModifier.fillMaxSize().background(CARD).cornerRadius(16.dp).clickable(actionRunCallback<FlipAction>()),
    ) {
        Column(
            modifier = GlanceModifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!small) Text(tag(state, card), style = text(MUTED, 11, align = TextAlign.Center), maxLines = 1)
            Spacer(GlanceModifier.defaultWeight())
            Text(card.ko, style = text(INK, koSize(card.ko, big, small), bold = true, align = TextAlign.Center), maxLines = 2)
            Spacer(GlanceModifier.defaultWeight())
            Text(if (small) "Tap to flip" else "Say it out loud, then tap to flip", style = text(MUTED, 11, align = TextAlign.Center), maxLines = 1)
        }
        Box(modifier = GlanceModifier.fillMaxSize().padding(4.dp), contentAlignment = Alignment.TopEnd) {
            Speak(card.ko, card.ko)
        }
    }
}

@Composable
private fun Back(state: AppState, card: Card, roomy: Boolean, big: Boolean) {
    val small = LocalSize.current.height < 140.dp
    Column(modifier = GlanceModifier.fillMaxSize()) {
        Box(
            modifier = GlanceModifier.fillMaxWidth().defaultWeight().background(CARD).cornerRadius(16.dp)
                .clickable(actionRunCallback<FlipAction>()),
        ) {
            Column(
                modifier = GlanceModifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(card.ko, style = text(INK, if (big) 24 else if (small) 16 else 20, bold = true), maxLines = 1)
                        if (!small) Text(Romanizer.romanize(card.ko), style = text(INK_SOFT, if (big) 14 else 12, italic = true), maxLines = 1)
                    }
                    Speak(card.ko, card.ko)
                }
                Spacer(GlanceModifier.height(if (small) 2.dp else 4.dp))
                Text(card.en, style = text(SEAL, if (big) 20 else if (small) 14 else 16, bold = true, serif = true), maxLines = if (roomy) 2 else 1)
                if (roomy && card.ex.isNotBlank()) {
                    Spacer(GlanceModifier.height(6.dp))
                    Box(modifier = GlanceModifier.fillMaxWidth().height(1.dp).background(LINE)) {}
                    Spacer(GlanceModifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            Text(card.ex, style = text(INK, if (big) 15 else 13), maxLines = 2)
                            if (card.exEn.isNotBlank()) Text(card.exEn, style = text(INK_SOFT, if (big) 13 else 11), maxLines = 2)
                        }
                        Speak(card.ex, "the example", 24)
                    }
                }
            }
        }
        Spacer(GlanceModifier.height(6.dp))
        val days = Srs.nextInterval(state, card)
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            GradeButton("Didn't", "again soon", knew = false, filled = false, showSub = !small)
            Spacer(GlanceModifier.width(6.dp))
            GradeButton("Knew it", "back in $days day" + (if (days == 1) "" else "s"), knew = true, filled = true, showSub = !small)
        }
    }
}

@Composable
private fun androidx.glance.layout.RowScope.GradeButton(label: String, sub: String, knew: Boolean, filled: Boolean, showSub: Boolean) {
    Box(
        modifier = GlanceModifier.defaultWeight().height(if (showSub) 46.dp else 38.dp)
            .background(if (filled) INK else SEAL)
            .cornerRadius(12.dp)
            .clickable(actionRunCallback<GradeAction>(actionParametersOf(GradeAction.KNEW to knew))),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = text(WHITE, 14, bold = true, align = TextAlign.Center))
            if (showSub) Text(sub, style = text(Color(0xCCFFFFFF), 10, align = TextAlign.Center))
        }
    }
}

@Composable
private fun Done(state: AppState, today: String) {
    val c = Srs.counts(state, today)
    Box(
        modifier = GlanceModifier.fillMaxSize().background(CARD).cornerRadius(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = GlanceModifier.padding(8.dp)) {
            Text("오늘 끝! · Done for today", style = text(INK, 16, bold = true, align = TextAlign.Center), maxLines = 1)
            Text(
                if (c.tomorrow > 0) "${c.tomorrow} card" + (if (c.tomorrow == 1) "" else "s") + " come back tomorrow" else "Nothing due right now",
                style = text(INK_SOFT, 12, align = TextAlign.Center), maxLines = 1,
            )
            Spacer(GlanceModifier.height(8.dp))
            Row {
                Pill("Review ahead", actionRunCallback<AheadAction>())
                Spacer(GlanceModifier.width(6.dp))
                Pill("Sync", actionRunCallback<SyncAction>())
            }
        }
    }
}

@Composable
private fun Pill(label: String, action: Action) {
    Box(
        modifier = GlanceModifier.height(32.dp).background(INK).cornerRadius(16.dp).padding(horizontal = 12.dp).clickable(action),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = text(WHITE, 12, bold = true)) }
}

@Composable
private fun Message(title: String, sub: String, action: Action) {
    Box(
        modifier = GlanceModifier.fillMaxSize().background(CARD).cornerRadius(16.dp).clickable(action),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = GlanceModifier.padding(8.dp)) {
            Text(title, style = text(INK, 16, bold = true, align = TextAlign.Center, serif = true))
            Spacer(GlanceModifier.height(4.dp))
            Text(sub, style = text(INK_SOFT, 12, align = TextAlign.Center), maxLines = 3)
        }
    }
}
