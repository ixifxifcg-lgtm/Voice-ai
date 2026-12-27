package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [VoiceTurnEntity::class], version = 1, exportSchema = false)
abstract class PulseVoiceDatabase : RoomDatabase() {
    abstract fun voiceTurnDao(): VoiceTurnDao

    companion object {
        @Volatile
        private var INSTANCE: PulseVoiceDatabase? = null

        fun getInstance(context: Context): PulseVoiceDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PulseVoiceDatabase::class.java,
                    "pulsevoice_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
