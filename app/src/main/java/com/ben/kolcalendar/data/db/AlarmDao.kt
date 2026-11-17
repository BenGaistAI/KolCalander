package com.ben.kolcalendar.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.ben.kolcalendar.reminders.AlarmKind
import com.ben.kolcalendar.reminders.AlarmStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmDao {

    @Insert
    suspend fun insert(alarm: AlarmEntity): Long

    @Update
    suspend fun update(alarm: AlarmEntity)

    @Query("SELECT * FROM alarms WHERE id = :id")
    suspend fun getById(id: Long): AlarmEntity?

    @Query("SELECT * FROM alarms WHERE `key` = :key")
    suspend fun getByKey(key: String): AlarmEntity?

    @Query("SELECT * FROM alarms WHERE kind = :kind")
    suspend fun getByKind(kind: AlarmKind): List<AlarmEntity>

    @Query("SELECT * FROM alarms WHERE status IN ('SCHEDULED', 'RINGING') ORDER BY triggerAtMillis")
    suspend fun getActive(): List<AlarmEntity>

    @Query("SELECT * FROM alarms WHERE status = 'RINGING' ORDER BY triggerAtMillis")
    suspend fun getRinging(): List<AlarmEntity>

    @Query("SELECT * FROM alarms WHERE status = 'RINGING' ORDER BY triggerAtMillis")
    fun observeRinging(): Flow<List<AlarmEntity>>

    @Query("UPDATE alarms SET spokenText = :text WHERE id = :id")
    suspend fun setSpokenText(id: Long, text: String)

    @Query("UPDATE alarms SET status = :status WHERE id = :id")
    suspend fun setStatus(id: Long, status: AlarmStatus)

    @Query("DELETE FROM alarms WHERE id = :id")
    suspend fun delete(id: Long)

    /** Housekeeping: forget finished alarms after a while. */
    @Query("DELETE FROM alarms WHERE status IN ('DONE', 'MISSED') AND triggerAtMillis < :before")
    suspend fun deleteFinishedBefore(before: Long)
}
