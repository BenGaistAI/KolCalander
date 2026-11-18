# יומן (KolCalendar)

A voice-first Hebrew calendar and reminder app for an elderly, almost-blind user.
The app comes to him: spoken reminders at the right time, a spoken morning summary, and answers
to spoken questions. Family adds appointments to a shared Google Calendar from their own phones.

- Kotlin, Jetpack Compose, minSdk 26, MVVM, Room, DataStore. No backend, no paid APIs.
- Speech: Android `TextToSpeech` (he-IL) and `SpeechRecognizer` (he-IL).
- Setting up his phone: see **[docs/PHONE_SETUP.md](docs/PHONE_SETUP.md)**.

## Project map

```
app/src/main/java/com/ben/kolcalendar/
  AppContainer.kt        Creates every shared object (manual DI). Start here.
  KolApp.kt              App start: notification channels, reschedule alarms, schedule calendar jobs.
  MainActivity.kt        Screens of the main window (simple enum navigation).

  ui/main/               Grandfather's home screen: "שאל" + "תזכורת חדשה", hidden settings corner.
  ui/memo/               "תזכורת חדשה" conversation (what? → when? → confirm → save; spoken text, not a recording).
  ui/alarm/              Full-screen reminder over the lock screen (tap anywhere / say "אישרתי").
  ui/settings/           Family settings (PIN-protected): calendar, offsets, morning summary, memos.
  ui/setup/              Family permission checklist.
  ui/components/         BigButton: the only button style he sees.
  ui/theme/              Black / #FFFF00 / white palette + contrast-ratio function.

  reminders/             The reminder engine.
    ReminderPlanner      events → alarm times + Hebrew phrases          (pure, tested)
    AlarmPolicies        repeat rule, reboot rule, calendar diff         (pure, tested)
    DaySummary, Answers  day plans, morning summary, question answers    (pure, tested)
    ReminderRepository   the only code that changes alarms (Room + AlarmManager)
    AlarmScheduler       AlarmManager.setAlarmClock wrapper
    AlarmService         rings: full-screen notification, volume boost, speech, repeats
    CalendarSync/Jobs    follow the shared calendar (observer, content-trigger job, hourly job)
    Agenda               calendar events + his memos → answers / morning summary
    Receivers            alarm fired, notification "אישרתי", boot / update / time change

  voice/                 Speech.
    Speaker              Hebrew TTS (normal + alarm-stream instances)
    Listener             Hebrew speech recognition (see the notes at the top of the file)
    HebrewTimeParser     "מחר בעשר בבוקר" → date/time                    (pure, tested)
    QuestionParser       "מה יש לי מחר?" → question                      (pure, tested)
    HebrewTime           13:45 → "ברבע לשתיים"                           (pure, tested)
    HebrewAnswers        כן / לא / אישרתי                                (pure, tested)
    MemoText ("תזכיר לי בדיקת דם" → "בדיקת דם"), AudioPlayer (older recorded memos)

  data/                  Room (alarms, memos), DataStore settings, CalendarContract reader.
```

Rule of thumb: logic that decides *what* happens is pure Kotlin with unit tests; Android classes
only carry it out. Spoken and visible Hebrew text lives in `res/values/strings.xml`, except
phrases built from parts (times, durations), which live in the pure classes above.

## Build, test, install

```
gradlew testDebugUnitTest     # unit tests (parser, planner, policies, answers, contrast)
gradlew lintDebug
gradlew installDebug          # phone connected with USB debugging
```

Debug builds include `DebugListenReceiver` (src/debug only) to exercise speech from adb:

```
adb shell am broadcast -n com.ben.kolcalendar/.debug.DebugListenReceiver --es ask "מה יש לי מחר"
adb shell am broadcast -n com.ben.kolcalendar/.debug.DebugListenReceiver --el max 6000
```

### Release build for his phone
Android Studio → Build → Generate Signed App Bundle / APK → APK → create a keystore (keep it
safe: the same key is needed for every future update) → release. Install with
`adb install -r app-release.apk`. Updates keep all data; alarms are re-registered automatically.

## Design decisions worth knowing

- **setAlarmClock, not setExactAndAllowWhileIdle.** Same permission, but not throttled in Doze
  (setExactAndAllowWhileIdle is limited to ~1 alarm / 9 min there, which breaks 2-minute repeats).
  Side effect: an alarm-clock icon in the status bar.
- **Alarms live in Room.** AlarmManager forgets everything on reboot/update; the table is the source
  of truth for rescheduling and for what to say when an alarm fires in a cold process.
- **Ringing is a foreground service** (mediaPlayback) so it speaks even while the phone is in use;
  the full-screen activity only takes over the screen when the phone is locked or the screen is off.
- **Repeats are real alarms**, so they survive the process being killed.
- **Speech recognition needs the internet for Hebrew.** Google provides no offline Hebrew model;
  never set `EXTRA_PREFER_OFFLINE` (it turns that into an error). Reminders, TTS and tap-to-confirm
  work offline.
- **Morning summary text is built when it rings**, so it includes last-minute calendar changes.
- **A ringing reminder is never cut off by a calendar edit**, but if its event is deleted or moved,
  its remaining repeats are cancelled.
