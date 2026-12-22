package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CachedConversationEntity::class,
        CachedMessageEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class YamiDatabase : RoomDatabase() {
    abstract fun conversationDao(): CachedConversationDao
    abstract fun messageDao(): CachedMessageDao

    companion object {
        @Volatile
        private var INSTANCE: YamiDatabase? = null

        fun getInstance(context: Context): YamiDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    YamiDatabase::class.java,
                    "yami_local_cache.db",
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
