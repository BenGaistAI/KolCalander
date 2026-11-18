package com.ben.kolcalendar.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [MemoEntity::class, AlarmEntity::class, SilencedEventEntity::class],
    version = 4,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        // v3: memos.text added, memos.audioPath made optional (spoken-text memos).
        AutoMigration(from = 2, to = 3),
        // v4: silenced_events (calendar events he asked not to be reminded about).
        AutoMigration(from = 3, to = 4),
    ],
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun memoDao(): MemoDao
    abstract fun alarmDao(): AlarmDao
    abstract fun silencedEventDao(): SilencedEventDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "yoman.db").build()
    }
}
