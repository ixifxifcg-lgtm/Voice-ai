package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VoiceTurnDao {
    @Query("SELECT * FROM voice_turns ORDER BY timestamp DESC")
    fun observeAllTurns(): Flow<List<VoiceTurnEntity>>

    @Query("SELECT * FROM voice_turns ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentTurns(limit: Int): List<VoiceTurnEntity>

    @Query("SELECT * FROM voice_turns WHERE userText LIKE '%' || :query || '%' OR assistantText LIKE '%' || :query || '%' ORDER BY timestamp DESC LIMIT 5")
    suspend fun searchTurns(query: String): List<VoiceTurnEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTurn(turn: VoiceTurnEntity): Long

    @Query("DELETE FROM voice_turns WHERE id = :id")
    suspend fun deleteTurnById(id: Long)

    @Query("DELETE FROM voice_turns")
    suspend fun clearAll()
}
