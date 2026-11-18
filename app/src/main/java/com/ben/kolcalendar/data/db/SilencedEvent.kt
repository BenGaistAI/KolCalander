package com.ben.kolcalendar.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * A shared-calendar event occurrence he asked not to be reminded about ("לא להזכיר לי יותר").
 * The event itself stays in the family's calendar; only his phone ignores it.
 */
@Entity(tableName = "silenced_events", primaryKeys = ["eventId", "beginMillis"])
data class SilencedEventEntity(
    val eventId: Long,
    val beginMillis: Long,
    /** For the family's list in settings. */
    val title: String,
    val silencedAtMillis: Long,
)

@Dao
interface SilencedEventDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: SilencedEventEntity)

    @Query("DELETE FROM silenced_events WHERE eventId = :eventId AND beginMillis = :beginMillis")
    suspend fun delete(eventId: Long, beginMillis: Long)

    @Query("SELECT * FROM silenced_events")
    suspend fun getAll(): List<SilencedEventEntity>

    @Query("SELECT * FROM silenced_events ORDER BY beginMillis")
    fun observeAll(): Flow<List<SilencedEventEntity>>

    /** Housekeeping: forget silenced events that are long over. */
    @Query("DELETE FROM silenced_events WHERE beginMillis < :before")
    suspend fun deleteBefore(before: Long)
}
