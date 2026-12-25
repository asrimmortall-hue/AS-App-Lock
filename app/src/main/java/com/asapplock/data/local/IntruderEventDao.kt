package com.asapplock.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface IntruderEventDao {
    @Query("SELECT * FROM intruder_events ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<IntruderEventEntity>>

    @Query("SELECT COUNT(*) FROM intruder_events")
    fun observeCount(): Flow<Int>

    @Insert
    suspend fun insert(event: IntruderEventEntity): Long

    @Query("DELETE FROM intruder_events WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM intruder_events")
    suspend fun clearAll()
}
