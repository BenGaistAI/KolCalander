package com.ben.kolcalendar.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MemoDao {

    @Insert
    suspend fun insert(memo: MemoEntity): Long

    @Query("SELECT * FROM memos WHERE id = :id")
    suspend fun getById(id: Long): MemoEntity?

    /** Memos that still need to fire or be confirmed. */
    @Query("SELECT * FROM memos WHERE done = 0 ORDER BY triggerAtMillis")
    suspend fun getPending(): List<MemoEntity>

    @Query("SELECT * FROM memos ORDER BY triggerAtMillis")
    fun observeAll(): Flow<List<MemoEntity>>

    @Query("SELECT * FROM memos")
    suspend fun getAll(): List<MemoEntity>

    @Query("UPDATE memos SET done = 1 WHERE id = :id")
    suspend fun markDone(id: Long)

    @Query("UPDATE memos SET triggerAtMillis = :triggerAtMillis, spokenWhen = :spokenWhen, done = 0 WHERE id = :id")
    suspend fun reschedule(id: Long, triggerAtMillis: Long, spokenWhen: String)

    @Query("DELETE FROM memos WHERE id = :id")
    suspend fun delete(id: Long)
}
