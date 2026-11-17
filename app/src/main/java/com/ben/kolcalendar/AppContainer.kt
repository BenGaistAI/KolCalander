package com.ben.kolcalendar

import android.content.Context
import com.ben.kolcalendar.data.db.AppDatabase
import com.ben.kolcalendar.data.settings.SettingsRepository
import com.ben.kolcalendar.ui.feedback.Haptics
import com.ben.kolcalendar.voice.Speaker

/**
 * Manual dependency container: the single place where app-wide objects are created.
 * Any class that needs one of these gets it from here (via [KolApp.container]).
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val settings = SettingsRepository(appContext)
    val haptics = Haptics(appContext)
    val speaker: Speaker by lazy { Speaker(appContext) }
    val database: AppDatabase by lazy { AppDatabase.build(appContext) }
}
