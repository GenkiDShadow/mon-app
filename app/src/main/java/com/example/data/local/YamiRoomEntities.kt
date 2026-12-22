package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.SyncStatus
import com.google.firebase.Timestamp
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

@Entity(tableName = "cached_conversations")
data class CachedConversationEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val type: String,
    val title: String,
    val description: String?,
    val groupPhotoBase64: String?,
    val inviteCode: String?,
    val aiPersonaId: String?,
    val memberUidsJson: String,
    val adminUidsJson: String,
    val memberNamesJson: String,
    val memberPhotosJson: String,
    val createdBy: String,
    val lastMessageText: String,
    val lastMessageSenderName: String,
    val lastMessageSenderId: String,
    val pinnedByUidsJson: String,
    val archivedByUidsJson: String,
    val unreadCountsJson: String,
    val lastReadAtMsJson: String,
    val lastMessageAtMs: Long,
    val createdAtMs: Long,
    val updatedAtMs: Long,
) {
    fun toDomain(): Conversation = Conversation(
        id = id,
        type = type,
        title = title,
        description = description,
        groupPhotoBase64 = groupPhotoBase64,
        inviteCode = inviteCode,
        aiPersonaId = aiPersonaId,
        memberUids = jsonToStringList(memberUidsJson),
        adminUids = jsonToStringList(adminUidsJson),
        memberNames = jsonToStringMap(memberNamesJson),
        memberPhotos = jsonToStringMap(memberPhotosJson),
        createdBy = createdBy,
        lastMessageText = lastMessageText,
        lastMessageSenderName = lastMessageSenderName,
        lastMessageSenderId = lastMessageSenderId,
        pinnedByUids = jsonToStringList(pinnedByUidsJson),
        archivedByUids = jsonToStringList(archivedByUidsJson),
        unreadCountsByUid = jsonToIntMap(unreadCountsJson),
        lastReadAtMsByUid = jsonToLongMap(lastReadAtMsJson),
        lastMessageAt = msToTimestamp(lastMessageAtMs),
        createdAt = msToTimestamp(createdAtMs),
        updatedAt = msToTimestamp(updatedAtMs),
    )

    companion object {
        fun fromDomain(ownerUid: String, conv: Conversation): CachedConversationEntity =
            CachedConversationEntity(
                id = conv.id,
                ownerUid = ownerUid,
                type = conv.type,
                title = conv.title,
                description = conv.description,
                groupPhotoBase64 = conv.groupPhotoBase64,
                inviteCode = conv.inviteCode,
                aiPersonaId = conv.aiPersonaId,
                memberUidsJson = stringListToJson(conv.memberUids),
                adminUidsJson = stringListToJson(conv.adminUids),
                memberNamesJson = stringMapToJson(conv.memberNames),
                memberPhotosJson = stringMapToJson(conv.memberPhotos),
                createdBy = conv.createdBy,
                lastMessageText = conv.lastMessageText,
                lastMessageSenderName = conv.lastMessageSenderName,
                lastMessageSenderId = conv.lastMessageSenderId,
                pinnedByUidsJson = stringListToJson(conv.pinnedByUids),
                archivedByUidsJson = stringListToJson(conv.archivedByUids),
                unreadCountsJson = intMapToJson(conv.unreadCountsByUid),
                lastReadAtMsJson = longMapToJson(conv.lastReadAtMsByUid),
                lastMessageAtMs = conv.lastMessageAt?.toDate()?.time ?: 0L,
                createdAtMs = conv.createdAt?.toDate()?.time ?: 0L,
                updatedAtMs = conv.updatedAt?.toDate()?.time ?: 0L,
            )
    }
}

@Entity(tableName = "cached_messages")
data class CachedMessageEntity(
    @PrimaryKey val id: String,
    val localId: String,
    val ownerUid: String,
    val conversationId: String,
    val senderId: String,
    val senderName: String,
    val senderType: String,
    val text: String,
    val attachmentType: String,
    val attachmentName: String?,
    val attachmentSizeBytes: Long?,
    val imageBase64: String?,
    val audioBase64: String?,
    val audioDurationMs: Long?,
    val videoThumbnailBase64: String?,
    val localMediaUri: String?,
    val stickerId: String?,
    val stickerBase64: String?,
    val mentionedUidsJson: String,
    val replyToMessageId: String?,
    val replyToPreview: String?,
    val replyToSenderName: String?,
    val reactionsJson: String,
    val readByUidsJson: String,
    val memberUidsJson: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val isPendingSync: Boolean,
    val syncStatus: String,
    val failureReason: String?,
) {
    fun toDomain(): ChatMessage = ChatMessage(
        id = id,
        conversationId = conversationId,
        senderId = senderId,
        senderName = senderName,
        senderType = senderType,
        text = text,
        attachmentType = attachmentType,
        attachmentName = attachmentName,
        attachmentSizeBytes = attachmentSizeBytes,
        imageBase64 = imageBase64,
        audioBase64 = audioBase64,
        audioDurationMs = audioDurationMs,
        videoThumbnailBase64 = videoThumbnailBase64,
        localMediaUri = localMediaUri,
        stickerId = stickerId,
        stickerBase64 = stickerBase64,
        mentionedUids = jsonToStringList(mentionedUidsJson),
        replyToMessageId = replyToMessageId,
        replyToPreview = replyToPreview,
        replyToSenderName = replyToSenderName,
        reactions = jsonToReactionsMap(reactionsJson),
        readByUids = jsonToStringList(readByUidsJson),
        memberUids = jsonToStringList(memberUidsJson),
        createdAt = msToTimestamp(createdAtMs),
        updatedAt = msToTimestamp(updatedAtMs),
        isPendingSync = isPendingSync,
        localId = localId,
        syncStatus = SyncStatus.fromRaw(syncStatus),
        failureReason = failureReason,
    )

    companion object {
        fun fromDomain(ownerUid: String, msg: ChatMessage): CachedMessageEntity {
            val nowMs = System.currentTimeMillis()
            return CachedMessageEntity(
                id = msg.id.ifBlank { msg.localId },
                localId = msg.localId,
                ownerUid = ownerUid,
                conversationId = msg.conversationId,
                senderId = msg.senderId,
                senderName = msg.senderName,
                senderType = msg.senderType,
                text = msg.text,
                attachmentType = msg.attachmentType,
                attachmentName = msg.attachmentName,
                attachmentSizeBytes = msg.attachmentSizeBytes,
                imageBase64 = msg.imageBase64,
                audioBase64 = msg.audioBase64,
                audioDurationMs = msg.audioDurationMs,
                videoThumbnailBase64 = msg.videoThumbnailBase64,
                localMediaUri = msg.localMediaUri,
                stickerId = msg.stickerId,
                stickerBase64 = msg.stickerBase64,
                mentionedUidsJson = stringListToJson(msg.mentionedUids),
                replyToMessageId = msg.replyToMessageId,
                replyToPreview = msg.replyToPreview,
                replyToSenderName = msg.replyToSenderName,
                reactionsJson = reactionsMapToJson(msg.reactions),
                readByUidsJson = stringListToJson(msg.readByUids),
                memberUidsJson = stringListToJson(msg.memberUids),
                createdAtMs = msg.createdAt?.toDate()?.time ?: nowMs,
                updatedAtMs = msg.updatedAt?.toDate()?.time ?: nowMs,
                isPendingSync = msg.isPendingSync,
                syncStatus = msg.syncStatus.name,
                failureReason = msg.failureReason,
            )
        }
    }
}

private fun msToTimestamp(ms: Long): Timestamp? =
    if (ms > 0L) Timestamp(Date(ms)) else null

private fun stringListToJson(list: List<String>): String =
    JSONArray(list).toString()

private fun jsonToStringList(raw: String): List<String> = runCatching {
    val arr = JSONArray(raw)
    List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotEmpty() }
}.getOrDefault(emptyList())

private fun stringMapToJson(map: Map<String, String>): String =
    JSONObject(map as Map<*, *>).toString()

private fun jsonToStringMap(raw: String): Map<String, String> = runCatching {
    val obj = JSONObject(raw)
    buildMap {
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            put(k, obj.optString(k))
        }
    }
}.getOrDefault(emptyMap())

private fun intMapToJson(map: Map<String, Int>): String =
    JSONObject(map as Map<*, *>).toString()

private fun jsonToIntMap(raw: String): Map<String, Int> = runCatching {
    val obj = JSONObject(raw)
    buildMap {
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            put(k, obj.optInt(k, 0))
        }
    }
}.getOrDefault(emptyMap())

private fun longMapToJson(map: Map<String, Long>): String =
    JSONObject(map as Map<*, *>).toString()

private fun jsonToLongMap(raw: String): Map<String, Long> = runCatching {
    val obj = JSONObject(raw)
    buildMap {
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            put(k, obj.optLong(k, 0L))
        }
    }
}.getOrDefault(emptyMap())

private fun reactionsMapToJson(map: Map<String, List<String>>): String {
    val obj = JSONObject()
    map.forEach { (k, v) -> obj.put(k, JSONArray(v)) }
    return obj.toString()
}

private fun jsonToReactionsMap(raw: String): Map<String, List<String>> = runCatching {
    val obj = JSONObject(raw)
    buildMap {
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val arr = obj.optJSONArray(k) ?: continue
            put(k, List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotEmpty() })
        }
    }
}.getOrDefault(emptyMap())
