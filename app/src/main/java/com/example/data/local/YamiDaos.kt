package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CachedConversationDao {
    @Query(
        "SELECT * FROM cached_conversations " +
            "WHERE ownerUid = :ownerUid " +
            "ORDER BY lastMessageAtMs DESC, updatedAtMs DESC"
    )
    fun observeConversations(ownerUid: String): Flow<List<CachedConversationEntity>>

    @Query(
        "SELECT * FROM cached_conversations " +
            "WHERE ownerUid = :ownerUid " +
            "ORDER BY lastMessageAtMs DESC, updatedAtMs DESC"
    )
    suspend fun getConversations(ownerUid: String): List<CachedConversationEntity>

    @Query("SELECT * FROM cached_conversations WHERE id = :conversationId AND ownerUid = :ownerUid LIMIT 1")
    suspend fun getById(conversationId: String, ownerUid: String): CachedConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CachedConversationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedConversationEntity>)

    @Query("DELETE FROM cached_conversations WHERE id = :conversationId")
    suspend fun deleteById(conversationId: String)

    @Query("DELETE FROM cached_conversations WHERE ownerUid = :ownerUid AND id NOT IN (:activeIds)")
    suspend fun pruneMissing(ownerUid: String, activeIds: List<String>)

    @Query("DELETE FROM cached_conversations WHERE ownerUid = :ownerUid")
    suspend fun clearAllForUser(ownerUid: String)
}

@Dao
interface CachedMessageDao {
    @Query(
        "SELECT * FROM cached_messages " +
            "WHERE conversationId = :conversationId AND ownerUid = :ownerUid " +
            "ORDER BY createdAtMs ASC"
    )
    fun observeMessages(conversationId: String, ownerUid: String): Flow<List<CachedMessageEntity>>

    @Query(
        "SELECT * FROM cached_messages " +
            "WHERE conversationId = :conversationId AND ownerUid = :ownerUid AND syncStatus != 'SENT' " +
            "ORDER BY createdAtMs ASC"
    )
    suspend fun getOutboxMessages(conversationId: String, ownerUid: String): List<CachedMessageEntity>

    @Query("SELECT * FROM cached_messages WHERE id = :messageId AND ownerUid = :ownerUid LIMIT 1")
    suspend fun getById(messageId: String, ownerUid: String): CachedMessageEntity?

    @Query(
        "SELECT * FROM cached_messages " +
            "WHERE conversationId = :conversationId AND ownerUid = :ownerUid AND syncStatus = 'SENT' " +
            "ORDER BY createdAtMs DESC LIMIT 1"
    )
    suspend fun getLatestMessage(conversationId: String, ownerUid: String): CachedMessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CachedMessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedMessageEntity>)

    @Query("DELETE FROM cached_messages WHERE id = :messageId")
    suspend fun deleteById(messageId: String)

    @Query(
        "DELETE FROM cached_messages " +
            "WHERE conversationId = :conversationId AND ownerUid = :ownerUid " +
            "AND syncStatus = 'SENT' AND id NOT IN (:activeIds)"
    )
    suspend fun pruneSyncedMissing(conversationId: String, ownerUid: String, activeIds: List<String>)

    @Query(
        "DELETE FROM cached_messages " +
            "WHERE conversationId = :conversationId AND ownerUid = :ownerUid AND syncStatus = 'SENT'"
    )
    suspend fun clearSyncedForConversation(conversationId: String, ownerUid: String)

    @Query(
        "SELECT COUNT(*) FROM cached_messages " +
            "WHERE conversationId = :conversationId AND ownerUid = :ownerUid AND syncStatus = 'SENT'"
    )
    suspend fun getSyncedCount(conversationId: String, ownerUid: String): Int
}
