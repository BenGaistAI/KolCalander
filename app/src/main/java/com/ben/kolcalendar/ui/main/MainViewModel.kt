package com.ben.kolcalendar.ui.main

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.ben.kolcalendar.KolApp
import com.ben.kolcalendar.R

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val container = (app as KolApp).container
    private val speaker = container.speaker

    private var welcomed = false

    private fun text(id: Int) = getApplication<Application>().getString(id)

    /**
     * Says how to use the screen once per app launch. Skipped under TalkBack, which
     * already reads the buttons and would otherwise talk over us.
     */
    fun onScreenShown(talkBackOn: Boolean) {
        if (welcomed || talkBackOn) return
        welcomed = true
        speaker.speak(text(R.string.say_welcome))
    }

    fun onAskPressed() {
        // Phase 5: start listening for a question.
        speaker.speak(text(R.string.say_not_ready_yet))
    }

    /** The new-reminder screen speaks its own instructions right away; just cut off the welcome. */
    fun onLeavingForNewReminder() = speaker.stop()

    /** Settings entry is for family; stop talking so it doesn't follow them in. */
    fun onLeavingForSettings() = speaker.stop()
}
