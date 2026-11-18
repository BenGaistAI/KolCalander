# Setting up Grandpa's phone (Samsung)

Do this once, with the phone in your hands. About 20 minutes. Menu names are given in Hebrew
(as they appear on a Hebrew-language Samsung) with English in brackets.

## 1. Before installing

1. **Google account.** Settings → חשבונות וגיבוי (Accounts and backup) → ניהול חשבונות →
   make sure his Google account is signed in.
2. **Shared calendar.** On your computer, open calendar.google.com with *your* account →
   create a calendar (e.g. "סבא") → Settings and sharing → Share with specific people → add
   his Gmail address with **Make changes to events** (or at least *See all event details*).
   Add every family member who will add appointments.
3. On his phone, open the **Google Calendar** app once → menu → Settings → tap the shared
   calendar → turn on **סנכרון (Sync)**. Check that one of the family's events appears.
4. **Internet.** Voice features (asking, saying when to remind, saying "אישרתי") need Wi-Fi or
   mobile data. Reminders themselves work without internet.
5. **Hebrew voice.** Settings → ניהול כללי (General management) → קלט ופלט טקסט ושמע / המרת
   טקסט לדיבור (Text-to-speech) → preferred engine: **Speech Services by Google** → ⚙ →
   התקנת נתוני קול (Install voice data) → עברית (Hebrew) → download.

## 2. Install and run the setup screen

Install the app (see README). It opens on **הגדרת הטלפון (למשפחה)**. Press **תקן** on every item
that isn't ✓ and accept:

| Item | What to choose |
|---|---|
| גישה ליומן (Calendar) | Allow |
| התראות (Notifications) | Allow. Also make sure the "תזכורות" channel is on. |
| מסך מלא (Full-screen) | Turn on "התראות במסך מלא" for KolCalendar (Android 14+ requires this by hand) |
| שעונים מעוררים ותזכורות (Alarms) | Allow (usually already ✓) |
| ללא הגבלת סוללה (Battery) | Allow |
| מיקרופון (Microphone) | Allow → "While using the app" |
| קול בעברית | Should be ✓ after step 1.5 |

Then press **סיום**.

## 3. Samsung battery settings (important!)

Samsung puts apps to sleep on its own, on top of Android's battery rules. A sleeping app can
miss reminders.

1. Settings → טיפול בסוללה ובמכשיר (Battery and device care) → סוללה (Battery) →
   הגבלות שימוש ברקע (Background usage limits):
   - Make sure **KolCalendar** is *not* in "אפליקציות במצב שינה" (Sleeping apps) or
     "אפליקציות בשינה עמוקה" (Deep sleeping apps).
   - Add **KolCalendar** to **"אפליקציות שאף פעם לא במצב שינה"** (Never sleeping apps).
   - Consider turning off "הכנס אפליקציות שאינן בשימוש למצב שינה" (Put unused apps to sleep).
2. Settings → אפליקציות → KolCalendar → סוללה (Battery) → **ללא הגבלה (Unrestricted)**.
3. Settings → אפליקציות → KolCalendar → **turn off "השהה פעילות אפליקציה אם לא בשימוש"**
   (Pause app activity if unused).
4. Don't use "Force stop" on the app: Android then cancels all its alarms until it's opened again.

## 4. Configure the app (family settings)

Open settings: **hold "הגדרות" (bottom corner of the main screen) for 3 seconds.**

1. **יומן משותף:** choose the shared calendar. If it shows ⚠, sync is off (see 1.3).
   "האירועים הקרובים" should list the family's upcoming events.
2. **מתי להזכיר:** default is 1 hour before + at the event time.
3. **סיכום בוקר:** default 8:00.
4. **תזכורות:** repeats every 2 minutes, up to 5 times, until he confirms.
5. **קוד גישה:** set a 4-8 digit PIN so he can't wander into settings by accident.

## 4b. Big button on the home screen (widget)

Long-press an empty spot on the home screen → **ווידג׳טים (Widgets)** → **KolCalendar** → drag
**"KolCalendar – כפתור גדול"** onto the screen. Long-press it → drag the edges to make it as big as you like
(half the screen works well). Tapping it opens the app. You can then remove the small app icon
from the home screen so there is only one, obvious thing to press.

## 5. Test everything (on his phone)

1. **תזכורת ניסיון** → lock the phone → after 15 s the screen lights up, loud Hebrew speech →
   tap anywhere → "תודה. התזכורת אושרה."
2. Test again and say **"אישרתי"** instead of tapping.
3. From *your* phone, add an event to the shared calendar ~65 minutes ahead → within a minute it
   appears under "האירועים הקרובים" → ~5 minutes later: "בעוד שעה יש לך …".
4. **השמע סיכום בוקר לניסיון** → hear today's plan.
5. Main screen → **שאל** → "מה יש לי מחר?".
6. Main screen → **תזכורת חדשה** → "בדיקת דם" → "בעוד שתי דקות" → "כן" → wait for "תזכורת: בדיקת דם".
7. Restart the phone, then repeat test 1 (checks that alarms survive a reboot).

## 6. Day-to-day for the family

- **Add appointments** to the shared calendar from your own phone. Use short, speakable titles:
  "תור לרופא", "ביקור של בן". The title is read aloud as-is.
- **Check the reminders he added by voice**: settings → "תזכורות שהוא הוסיף בקול". Listen to or delete any of them.
- **Volume**: the app raises the *alarm* volume to at least 85% while a reminder speaks and
  restores it afterwards. Media volume affects answers to questions.
- **If reminders stop**: open the setup screen (settings → "בדיקת הרשאות והגדרות טלפון") and
  fix anything that isn't ✓. After Samsung updates, re-check section 3.

## Known limitations

- Hebrew speech recognition needs the internet (Google offers no offline Hebrew model).
- When the phone is unlocked and in use, Android shows a reminder as a banner rather than full
  screen; the speech still plays and tapping the banner opens the full alarm screen.
- Only one shared calendar is read.
