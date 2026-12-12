# Kubro Cards widget

A resizable Android home-screen widget for reviewing Korean flashcards without opening anything.
It uses the same cards, spaced repetition and progress as the **Kubro Cards** web app and the
**Korean study tracker** Google Sheet.

- Tap the card to flip it, then **Knew it** or **Didn't** (a missed card comes back after 3 others).
- Back of the card: romanization, meaning, example sentence (Korean and English) when the widget is tall enough.
- Speaker buttons read the word or the example aloud with the phone's Korean text-to-speech voice.
- Header: study streak, minutes today against the daily goal, and days left until landing in Incheon.
- Works offline with the cards it already has; reviews and minutes upload when you're online
  (about 20 seconds after grading, and every hour).
- Resizable: small shows just the card and buttons; bigger sizes add the header, romanization and example.

Stack: Kotlin, Jetpack Glance (widget), Jetpack Compose (setup screen), WorkManager, OkHttp, kotlinx.serialization.
Backend: the existing Kubro Cards Apps Script project (`backend/Code.gs`, `doPost` at the end).

## 1. Backend: a sync link for the app (one time, on the laptop)

The widget can't sign in to Google, so it talks to a second deployment of the Kubro Cards script
that anyone can reach, protected by an app key. Your normal Kubro Cards link doesn't change.

1. Open the **Kubro Cards** project at script.google.com.
2. Replace everything in `Code.gs` with [`backend/Code.gs`](backend/Code.gs) and press Ctrl+S.
3. **Project Settings** (gear) → **Script properties** → **Add script property**:
   name `APP_KEY`, value a long random key (20+ letters and numbers). Save.
4. **Deploy → New deployment** → type **Web app** → Execute as **Me**, Who has access **Anyone** → **Deploy**.
5. Copy the **Web app URL** (ends in `/exec`). That's the sync link.

Keep the sync link and key private: together they can read and change your flashcard progress.

## 2. Build and install (Android Studio on Windows)

1. Android Studio → **File → New → Project from Version Control** → paste
   `https://github.com/kubrobe/kubro-cards-widget` → **Clone**. Trust the project.
2. Wait for **Gradle sync** to finish. If Studio offers to upgrade the Android Gradle Plugin, it's fine to say yes.
3. Phone: **Settings → About phone → Version** tap the build number 7 times, then
   **Settings → Additional settings → Developer options** → turn on **USB debugging**.
   Connect the phone by USB and accept the prompt.
4. Pick the phone in the device list at the top and press **Run ▶**. The app installs and opens.

   No cable? **Build → Build App Bundle(s) / APK(s) → Build APK(s)**, then send
   `app/build/outputs/apk/debug/app-debug.apk` to the phone and open it (allow installs from that app).

### Optional: build it already connected

Add these two lines to `local.properties` in the project folder (it's ignored by git), then build.
The app then starts connected and you can skip pasting on the phone.

```
kubro.syncUrl=https://script.google.com/macros/s/.../exec
kubro.appKey=YOUR_APP_KEY
```

## 3. On the phone

1. In the Kubro Cards app, paste the **sync link** and **app key** and tap **Save and sync**.
   (You can also paste `LINK#key=KEY` into the link box in one go.)
2. Long-press an empty spot on the home screen → **Widgets** → **Kubro Cards** → drag it out.
   Long-press the widget to resize it. Or tap **Add widget now** in the app.
3. Tap **Test voice**. If it says no Korean voice, tap **Get Korean voice** and download Korean in
   *Speech Services by Google* (install it from the store if the phone has none).

### realme (Realme UI) settings that keep it syncing

realme stops background apps aggressively. The widget still works offline, but to keep uploads and
the daily refresh going:

- App info → **Battery usage** → turn on **Allow background activity** (and **Allow auto launch** if shown).
- Settings → Battery → turn off battery optimization for Kubro Cards if that option exists.
- In the recent-apps screen, you can lock Kubro Cards (pull down on its card or tap the menu → Lock).

## How it decides what to show

Same rules as the web app: boxes 0–6 with intervals 0, 1, 3, 7, 14, 30, 60 days. "Knew it" moves a card
up a box; "Didn't" sends it to box 0 and back into today's queue after 3 other cards. Due cards come first
(oldest first), then new cards in sheet order. When nothing is due you can **Review ahead**.
Minutes count from when a card came up (at most 30 s before you flip it) to when you grade it, capped at
90 s per card, and go to the Study log tab as source "Widget".

## Tests

`./gradlew test` runs the unit tests for the spaced repetition and romanization logic.
