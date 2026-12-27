package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "voice_turns")
data class VoiceTurnEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val userText: String,
    val assistantText: String,
    val sourceEngine: String,
    val ttftMs: Long,
    val totalMs: Long,
    val isOfflineQueued: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)
