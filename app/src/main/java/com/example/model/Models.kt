package com.example.model

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class ConversationType {
    DIRECT,
    GROUP,
    AI;

    companion object {
        fun fromRaw(raw: String?): ConversationType =
            entries.firstOrNull { it.name == raw } ?: DIRECT
    }
}

enum class SenderType {
    USER,
    AI;

    companion object {
        fun fromRaw(raw: String?): SenderType =
            entries.firstOrNull { it.name == raw } ?: USER
    }
}

enum class AttachmentType {
    NONE,
    IMAGE,
    VIDEO,
    AUDIO,
    STICKER;

    companion object {
        fun fromRaw(raw: String?): AttachmentType =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class CallType {
    AUDIO,
    VIDEO;

    companion object {
        fun fromRaw(raw: String?): CallType =
            entries.firstOrNull { it.name == raw } ?: AUDIO
    }
}

enum class CallStatus {
    RINGING,
    ACCEPTED,
    ENDED,
    DECLINED;

    companion object {
        fun fromRaw(raw: String?): CallStatus =
            entries.firstOrNull { it.name == raw } ?: ENDED
    }
}

enum class FriendRequestStatus {
    PENDING,
    ACCEPTED,
    DECLINED;

    companion object {
        fun fromRaw(raw: String?): FriendRequestStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class SyncStatus {
    SENDING,
    SENT,
    FAILED;

    companion object {
        fun fromRaw(raw: String?): SyncStatus =
            entries.firstOrNull { it.name == raw } ?: SENT
    }
}

@Keep
@IgnoreExtraProperties
data class UserDirectoryEntry(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val firstName: String? = null,
    val lastName: String? = null,
    val searchName: String = "",
    val handle: String = "",
    val photoUrl: String? = null,
    val photoBase64: String? = null,
    val bio: String? = null,
    val statusText: String? = null,
    val discoverable: Boolean = true,
    val sekaiSetupCompleted: Boolean = false,
    val phoneVerified: Boolean = false,
    @get:PropertyName("isOnline")
    @set:PropertyName("isOnline")
    var isOnline: Boolean = false,
    val lastSeenMs: Long = 0L,
    val showOnlineStatus: Boolean = true,
    val readReceiptsEnabled: Boolean = true,
    val friendUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun isEffectivelyOnline(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!showOnlineStatus || !isOnline || lastSeenMs <= 0L) return false
        return (nowMs - lastSeenMs) <= 180_000L
    }
}

@Keep
@IgnoreExtraProperties
data class FriendRequest(
    @DocumentId val id: String = "",
    val fromUid: String = "",
    val fromName: String = "",
    val fromHandle: String = "",
    val fromPhotoUrl: String? = null,
    val fromPhotoBase64: String? = null,
    val toUid: String = "",
    val toName: String = "",
    val toHandle: String = "",
    val memberUids: List<String> = emptyList(),
    val status: String = FriendRequestStatus.PENDING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedStatus: FriendRequestStatus
        get() = FriendRequestStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class StickerItem(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val name: String = "",
    val shape: String = "CIRCLE",
    val imageBase64: String = "",
    val sourceAuthorName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val type: String = ConversationType.DIRECT.name,
    val title: String = "",
    val description: String? = null,
    val groupPhotoBase64: String? = null,
    val inviteCode: String? = null,
    val aiPersonaId: String? = null,
    val memberUids: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    val memberNames: Map<String, String> = emptyMap(),
    val memberPhotos: Map<String, String> = emptyMap(),
    val createdBy: String = "",
    val lastMessageText: String = "",
    val lastMessageSenderName: String = "",
    val lastMessageSenderId: String = "",
    val pinnedByUids: List<String> = emptyList(),
    val archivedByUids: List<String> = emptyList(),
    val unreadCountsByUid: Map<String, Int> = emptyMap(),
    val lastReadAtMsByUid: Map<String, Long> = emptyMap(),
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedType: ConversationType
        get() = ConversationType.fromRaw(type)

    fun isAdmin(uid: String): Boolean =
        createdBy == uid || uid in adminUids

    fun isPinnedFor(uid: String): Boolean = uid in pinnedByUids

    fun isArchivedFor(uid: String): Boolean = uid in archivedByUids

    fun unreadCountFor(uid: String): Int = (unreadCountsByUid[uid] ?: 0).coerceAtLeast(0)

    fun formattedUnreadCountFor(uid: String): String = formatUnreadBadge(unreadCountFor(uid))

    fun peerUidFor(currentUserId: String): String =
        memberUids.firstOrNull { it != currentUserId } ?: currentUserId

    fun displayTitleFor(currentUserId: String): String {
        return when (parsedType) {
            ConversationType.DIRECT -> {
                val peerUid = peerUidFor(currentUserId)
                if (memberUids.size <= 1) "Messages enregistrés"
                else memberNames[peerUid]?.takeIf { it.isNotBlank() } ?: title.ifBlank { "Discussion" }
            }
            ConversationType.GROUP, ConversationType.AI -> title.ifBlank { "Conversation" }
        }
    }

    fun peerPhotoFor(currentUserId: String): String? {
        if (parsedType != ConversationType.DIRECT) return null
        val peerUid = peerUidFor(currentUserId)
        return memberPhotos[peerUid]?.takeIf { it.isNotBlank() }
    }
}

const val MAX_UNREAD_BADGE_COUNT = 500

fun formatUnreadBadge(count: Int): String =
    when {
        count <= 0 -> "0"
        count > MAX_UNREAD_BADGE_COUNT -> "${MAX_UNREAD_BADGE_COUNT}+"
        else -> count.toString()
    }

fun Conversation.isBlockedDirectPeer(currentUserId: String, blockedUids: Set<String>): Boolean =
    blockedUids.isNotEmpty() &&
        parsedType == ConversationType.DIRECT &&
        memberUids.size >= 2 &&
        peerUidFor(currentUserId) in blockedUids

fun computeTotalUnreadCount(
    conversations: List<Conversation>,
    currentUserId: String,
    blockedUids: Set<String> = emptySet(),
): Int = conversations
    .asSequence()
    .filter {
        it.parsedType != ConversationType.AI &&
            !it.isArchivedFor(currentUserId) &&
            !it.isBlockedDirectPeer(currentUserId, blockedUids)
    }
    .sumOf { it.unreadCountFor(currentUserId).coerceAtLeast(0) }

@Keep
@IgnoreExtraProperties
data class GroupInviteEntry(
    @DocumentId val id: String = "",
    val inviteCode: String = "",
    val conversationId: String = "",
    val title: String = "",
    val groupPhotoBase64: String? = null,
    val memberCount: Int = 1,
    val createdBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderType: String = SenderType.USER.name,
    val text: String = "",
    val attachmentType: String = AttachmentType.NONE.name,
    val attachmentName: String? = null,
    val attachmentSizeBytes: Long? = null,
    val imageBase64: String? = null,
    val audioBase64: String? = null,
    val audioDurationMs: Long? = null,
    val videoThumbnailBase64: String? = null,
    val localMediaUri: String? = null,
    val stickerId: String? = null,
    val stickerBase64: String? = null,
    val mentionedUids: List<String> = emptyList(),
    val replyToMessageId: String? = null,
    val replyToPreview: String? = null,
    val replyToSenderName: String? = null,
    val reactions: Map<String, List<String>> = emptyMap(),
    val readByUids: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @get:Exclude val isPendingSync: Boolean = false,
    @get:Exclude val localId: String = "",
    @get:Exclude val syncStatus: SyncStatus = SyncStatus.SENT,
    @get:Exclude val failureReason: String? = null,
) {
    val parsedSenderType: SenderType
        get() = SenderType.fromRaw(senderType)

    val parsedAttachmentType: AttachmentType
        get() = when {
            attachmentType != AttachmentType.NONE.name -> AttachmentType.fromRaw(attachmentType)
            !stickerBase64.isNullOrBlank() -> AttachmentType.STICKER
            !audioBase64.isNullOrBlank() -> AttachmentType.AUDIO
            !videoThumbnailBase64.isNullOrBlank() -> AttachmentType.VIDEO
            !imageBase64.isNullOrBlank() -> AttachmentType.IMAGE
            else -> AttachmentType.NONE
        }
}

@Keep
@IgnoreExtraProperties
data class SekaiPost(
    @DocumentId val id: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val authorHandle: String = "",
    val authorPhotoUrl: String? = null,
    val authorPhotoBase64: String? = null,
    val text: String = "",
    val visibility: String = "PUBLIC",
    val attachmentType: String = AttachmentType.NONE.name,
    val attachmentName: String? = null,
    val attachmentSizeBytes: Long? = null,
    val imageBase64: String? = null,
    val videoThumbnailBase64: String? = null,
    val localMediaUri: String? = null,
    val videoChunkCount: Int = 0,
    val stickerId: String? = null,
    val stickerBase64: String? = null,
    val mentionedUids: List<String> = emptyList(),
    val likedByUids: List<String> = emptyList(),
    val commentsCount: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedAttachmentType: AttachmentType
        get() = AttachmentType.fromRaw(attachmentType)
}

@Keep
@IgnoreExtraProperties
data class SekaiVideoChunk(
    @DocumentId val id: String = "",
    val postId: String = "",
    val authorUid: String = "",
    val index: Int = 0,
    val dataBase64: String = "",
    val visibility: String = "PUBLIC",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SekaiComment(
    @DocumentId val id: String = "",
    val postId: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val authorType: String = SenderType.USER.name,
    val text: String = "",
    val parentCommentId: String? = null,
    val replyToAuthorName: String? = null,
    val visibility: String = "PUBLIC",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

enum class GameType(val label: String, val subtitle: String) {
    LUDO("Ludo Royal", "Plateau tactile 2 à 4 joueurs"),
    CHESS("Échecs", "2 joueurs, Passe-et-Joue ou IA Locale"),
    UNDERCOVER("Undercover", "Trouvez l'imposteur parmi vos amis"),
    TIC_TAC_TOE("Morpion Rapide", "Duel éclair 3×3, 4×4 ou 5×5"),
    TRUTH_OR_DARE("Action ou Vérité", "Défis et questions intégrés par thèmes");

    companion object {
        fun fromRaw(raw: String?): GameType =
            entries.firstOrNull { it.name == raw } ?: LUDO
    }
}

enum class GameStatus {
    LOBBY,
    PLAYING,
    FINISHED;

    companion object {
        fun fromRaw(raw: String?): GameStatus =
            entries.firstOrNull { it.name == raw } ?: LOBBY
    }
}

@Keep
@IgnoreExtraProperties
data class GroupGame(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val gameType: String = GameType.LUDO.name,
    val status: String = GameStatus.LOBBY.name,
    val hostUid: String = "",
    val memberUids: List<String> = emptyList(),
    val playerUids: List<String> = emptyList(),
    val playerNames: Map<String, String> = emptyMap(),
    val currentTurnIndex: Int = 0,
    val stateJson: String = "{}",
    val winnerName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedGameType: GameType get() = GameType.fromRaw(gameType)
    val parsedStatus: GameStatus get() = GameStatus.fromRaw(status)
    fun currentTurnUid(): String? =
        if (playerUids.isEmpty()) null else playerUids[currentTurnIndex.mod(playerUids.size)]
}

@Keep
@IgnoreExtraProperties
data class StatusViewEntry(
    val uid: String = "",
    val displayName: String = "",
    val handle: String = "",
    val viewedAtMs: Long = 0L,
)

@Keep
@IgnoreExtraProperties
data class FriendStatus(
    @DocumentId val id: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val authorHandle: String = "",
    val authorPhotoUrl: String? = null,
    val authorPhotoBase64: String? = null,
    val text: String = "",
    val backgroundHex: String = "#1D6FE8",
    val imageBase64: String? = null,
    val allowedViewerUids: List<String> = emptyList(),
    val viewerUids: List<String> = emptyList(),
    val viewerRecords: Map<String, StatusViewEntry> = emptyMap(),
    val likedByUids: List<String> = emptyList(),
    val expiresAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val id: String = "",
    val callerUid: String = "",
    val callerName: String = "",
    val callerPhoto: String? = null,
    val calleeUid: String = "",
    val calleeName: String = "",
    val calleePhoto: String? = null,
    val conversationId: String = "",
    val conversationTitle: String = "",
    @get:PropertyName("isGroupCall")
    @set:PropertyName("isGroupCall")
    var isGroupCall: Boolean = false,
    val callType: String = CallType.AUDIO.name,
    val status: String = CallStatus.RINGING.name,
    val offerSdp: String? = null,
    val answerSdp: String? = null,
    val memberUids: List<String> = emptyList(),
    val joinedUids: List<String> = emptyList(),
    val selfMutedUids: List<String> = emptyList(),
    val hostMutedUids: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedCallType: CallType get() = CallType.fromRaw(callType)
    val parsedStatus: CallStatus get() = CallStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class GroupCallMeshSignal(
    @DocumentId val id: String = "",
    val fromUid: String = "",
    val toUid: String = "",
    val signalType: String = "OFFER",
    val payload: String = "",
    val sdpMid: String = "",
    val sdpMLineIndex: Int = 0,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class IceCandidateRecord(
    @DocumentId val id: String = "",
    val sdpMid: String = "",
    val sdpMLineIndex: Int = 0,
    val candidate: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class AiPersona(
    val id: String,
    val name: String,
    val role: String,
    val greeting: String,
    val systemPrompt: String,
    @DrawableRes val avatarRes: Int,
)

object AiPersonas {
    const val YAMI_TAG_UID = "ai_yami"

    val all: List<AiPersona> = listOf(
        AiPersona(
            id = "yami",
            name = "Yami IA",
            role = "Assistant polyvalent",
            greeting = "Bonjour ! Comment puis-je vous aider aujourd'hui ?",
            systemPrompt = "Tu es Yami IA dans l'application Yami. Réponds en français de façon directe, concise, naturelle et utile.",
            avatarRes = R.drawable.img_ai_yami_avatar_1797039277752,
        ),
        AiPersona(
            id = "muse",
            name = "Muse Créative",
            role = "Écriture & idées",
            greeting = "Bonjour ! Sur quel texte ou quelle idée travaillons-nous ?",
            systemPrompt = "Tu es Muse Créative dans l'application Yami. Aide les utilisateurs en français avec des idées claires et des messages soignés, sans phrases superflues.",
            avatarRes = R.drawable.img_ai_muse_avatar_1797039278150,
        ),
        AiPersona(
            id = "vision",
            name = "Optic Vision",
            role = "Analyse photo",
            greeting = "Envoyez une image pour l'analyser.",
            systemPrompt = "Tu es Optic Vision dans l'application Yami. Analyse les photos avec précision et clarté en français.",
            avatarRes = R.drawable.img_ai_vision_avatar_1797039278445,
        ),
    )

    fun findById(id: String?): AiPersona? = all.firstOrNull { it.id == id }
}

enum class SuggestionCategory(val label: String) {
    FONCTIONNALITE("Fonctionnalité"),
    DESIGN("Design & UI"),
    JEU("Mini-jeux"),
    PERFORMANCE("Performance"),
    AUTRE("Autre");

    companion object {
        fun fromRaw(raw: String?): SuggestionCategory =
            entries.firstOrNull { it.name == raw } ?: FONCTIONNALITE
    }
}

@Keep
@IgnoreExtraProperties
data class AppSuggestion(
    @DocumentId val id: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val authorEmail: String? = null,
    val title: String = "",
    val description: String = "",
    val category: String = SuggestionCategory.FONCTIONNALITE.name,
    val selectedForUpdate: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedCategory: SuggestionCategory
        get() = SuggestionCategory.fromRaw(category)
}

