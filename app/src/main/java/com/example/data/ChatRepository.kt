package com.example.data

import android.content.Context
import java.util.Date
import com.example.R
import com.example.core.NetworkMonitor
import com.example.core.OperationType
import com.example.core.QuotaGuard
import com.example.core.handleFirestoreError
import com.example.data.local.CachedConversationEntity
import com.example.data.local.CachedMessageEntity
import com.example.data.local.YamiDatabase
import com.example.model.AiPersona
import com.example.model.AiPersonas
import com.example.model.AttachmentType
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.ConversationType
import com.example.model.FriendRequest
import com.example.model.FriendRequestStatus
import com.example.model.GroupInviteEntry
import com.example.model.SenderType
import com.example.model.SyncStatus
import com.example.model.UserDirectoryEntry
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

data class OutgoingAttachment(
    val type: AttachmentType = AttachmentType.NONE,
    val name: String? = null,
    val sizeBytes: Long? = null,
    val imageBase64: String? = null,
    val audioBase64: String? = null,
    val audioDurationMs: Long? = null,
    val videoThumbnailBase64: String? = null,
    val localMediaUri: String? = null,
    val stickerId: String? = null,
    val stickerBase64: String? = null,
)

data class PaginatedMessages(
    val messages: List<ChatMessage>,
    val totalCount: Int,
    val hasMore: Boolean,
)

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val appContext: Context? = null,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        Firebase.auth,
        context.applicationContext,
    )

    private val resolvedContext: Context?
        get() = appContext ?: runCatching { auth.app.applicationContext }.getOrNull()

    private val localDb: YamiDatabase? by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        resolvedContext?.let { YamiDatabase.getInstance(it) }
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Connexion Google requise.")

    suspend fun syncCurrentUserProfile(): Result<UserDirectoryEntry> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Non authentifié"))
        val user = auth.currentUser!!
        val rawName = user.displayName?.trim()?.takeIf { it.isNotEmpty() }
            ?: user.email?.substringBefore("@")?.takeIf { it.isNotEmpty() }
            ?: "Utilisateur Yami"
        val displayName = rawName.take(80)
        val searchName = displayName.lowercase().take(80)
        val sanitizedHandleBase = searchName
            .replace(Regex("[^a-z0-9_]"), "")
            .take(24)
            .ifEmpty { "yami" }
        val handle = "@${sanitizedHandleBase}_${uid.takeLast(4)}".take(40)
        val photoUrl = user.photoUrl?.toString()?.take(500)
        val email = user.email?.take(160)

        val privatePath = "users/$uid"
        val dirPath = "user_directory/$uid"

        return try {
            val privateRef = db.collection("users").document(uid)
            val privateSnap = runCatching { privateRef.get().await() }
                .getOrElse { privateRef.get(Source.CACHE).await() }
            if (!privateSnap.exists()) {
                val createPrivate = mapOf(
                    "uid" to uid,
                    "email" to email,
                    "displayName" to displayName,
                    "photoUrl" to photoUrl,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                privateRef.set(createPrivate).await()
            } else {
                val updatePrivate = mapOf(
                    "email" to email,
                    "displayName" to displayName,
                    "photoUrl" to photoUrl,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                privateRef.update(updatePrivate).await()
            }

            val dirRef = db.collection("user_directory").document(uid)
            val dirSnap = runCatching { dirRef.get().await() }
                .getOrElse { dirRef.get(Source.CACHE).await() }
            val nowMs = System.currentTimeMillis()
            val onlineNow = resolvedContext?.let { NetworkMonitor.isOnline(it) } ?: true
            if (!dirSnap.exists()) {
                val createDir = mapOf(
                    "uid" to uid,
                    "displayName" to displayName,
                    "searchName" to searchName,
                    "handle" to handle,
                    "photoUrl" to photoUrl,
                    "bio" to "Disponible sur Yami",
                    "discoverable" to true,
                    "sekaiSetupCompleted" to false,
                    "phoneVerified" to false,
                    "isOnline" to onlineNow,
                    "lastSeenMs" to nowMs,
                    "showOnlineStatus" to true,
                    "readReceiptsEnabled" to true,
                    "friendUids" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                dirRef.set(createDir).await()
            } else {
                val setupDone = dirSnap.getBoolean("sekaiSetupCompleted") == true
                val updateDir = if (setupDone) {
                    mapOf(
                        "discoverable" to (dirSnap.getBoolean("discoverable") ?: true),
                        "isOnline" to onlineNow,
                        "lastSeenMs" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                } else {
                    mapOf(
                        "displayName" to displayName,
                        "searchName" to searchName,
                        "photoUrl" to photoUrl,
                        "discoverable" to true,
                        "isOnline" to onlineNow,
                        "lastSeenMs" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ).filterValues { it != null }
                }
                dirRef.update(updateDir).await()
            }

            val finalSnap = runCatching { dirRef.get().await() }
                .getOrElse { dirRef.get(Source.CACHE).await() }
            val entry = finalSnap.toObject(
                UserDirectoryEntry::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: UserDirectoryEntry(
                id = uid,
                uid = uid,
                displayName = displayName,
                searchName = searchName,
                handle = handle,
                photoUrl = photoUrl,
                bio = "Disponible sur Yami",
                discoverable = true,
                sekaiSetupCompleted = false,
                isOnline = onlineNow,
                lastSeenMs = nowMs,
            )
            Result.success(entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "$privatePath / $dirPath")
            Result.failure(e)
        }
    }

    suspend fun registerFcmToken(token: String): Result<Unit> {
        val cleanToken = token.trim().take(512)
        if (cleanToken.isEmpty()) return Result.success(Unit)
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "users/$uid"
        return try {
            val ref = db.collection("users").document(uid)
            val snap = runCatching { ref.get().await() }.getOrNull()
            if (snap != null && snap.exists()) {
                val existing = (snap.get("fcmTokens") as? List<*>)
                    ?.mapNotNull { it as? String }
                    ?.filter { it.isNotBlank() }
                    .orEmpty()
                val nextTokens = (listOf(cleanToken) + existing).distinct().take(10)
                ref.update(
                    mapOf(
                        "fcmTokens" to nextTokens,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeFcmToken(token: String): Result<Unit> {
        val cleanToken = token.trim().take(512)
        if (cleanToken.isEmpty()) return Result.success(Unit)
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "fcmTokens" to FieldValue.arrayRemove(cleanToken),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // region Privacy-First Blocklist (owner-only /users/{uid}.blockedUids)
    @Suppress("UNCHECKED_CAST")
    fun observeBlockedUids(userId: String): Flow<List<String>> {
        if (userId.isBlank()) return flow { emit(emptyList()) }
        val key = "${System.identityHashCode(db)}|blocked|$userId"
        return sharedBlockedUids.getOrPut(key) {
            val path = "users/$userId"
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    (snapshot.get("blockedUids") as? List<*>)
                        ?.mapNotNull { it as? String }
                        ?.filter { it.isNotBlank() }
                        ?.distinct()
                        .orEmpty()
                }
                .retryWhen { error, attempt ->
                    unwrapAndLogFlowError(error, OperationType.GET, path, userId)
                    if (isTransientFirestoreError(error) && attempt < 4) {
                        delay((attempt + 1) * 2_000L)
                        true
                    } else {
                        sharedBlockedUids.remove(key)
                        false
                    }
                }
                .shareIn(sharedScope, SharingStarted.WhileSubscribed(5_000L), replay = 1)
        } as Flow<List<String>>
    }

    suspend fun blockUser(targetUid: String): Result<Unit> {
        val cleanTarget = targetUid.trim()
        if (cleanTarget.isEmpty()) {
            return Result.failure(IllegalArgumentException("Utilisateur invalide."))
        }
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (cleanTarget == uid) {
            return Result.failure(IllegalArgumentException("Impossible de vous bloquer vous-même."))
        }
        val path = "users/$uid"
        return try {
            val ref = db.collection("users").document(uid)
            val snap = ref.get().await()
            val existing = (snap.get("blockedUids") as? List<*>)
                ?.mapNotNull { it as? String }
                ?.filter { it.isNotBlank() }
                ?.distinct()
                .orEmpty()
            if (cleanTarget !in existing && existing.size >= 200) {
                return Result.failure(IllegalStateException("La liste noire est pleine (200 max)."))
            }
            ref.update(
                mapOf(
                    "blockedUids" to FieldValue.arrayUnion(cleanTarget),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun unblockUser(targetUid: String): Result<Unit> {
        val cleanTarget = targetUid.trim()
        if (cleanTarget.isEmpty()) return Result.success(Unit)
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid"
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "blockedUids" to FieldValue.arrayRemove(cleanTarget),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
    // endregion

    suspend fun updateOnlinePresence(isOnline: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (QuotaGuard.isFirestorePaused) return Result.success(Unit)
        val nowMs = System.currentTimeMillis()
        val prevState = lastPresenceByUid[uid]
        if (prevState != null && prevState.first == isOnline && (nowMs - prevState.second) < PRESENCE_THROTTLE_MS) {
            return Result.success(Unit)
        }
        return try {
            db.collection("user_directory").document(uid).update(
                mapOf(
                    "isOnline" to isOnline,
                    "lastSeenMs" to nowMs,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            lastPresenceByUid[uid] = isOnline to nowMs
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (QuotaGuard.isQuotaError(e)) QuotaGuard.tripFirestore()
            Result.failure(e)
        }
    }

    suspend fun markConversationRead(conversationId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        return try {
            db.collection("conversations").document(conversationId).update(
                mapOf(
                    "unreadCountsByUid.$uid" to 0L,
                    "lastReadAtMsByUid.$uid" to System.currentTimeMillis(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun togglePinConversation(conversationId: String, pin: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("conversations").document(conversationId).update(
                mapOf(
                    "pinnedByUids" to if (pin) FieldValue.arrayUnion(uid) else FieldValue.arrayRemove(uid),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId")
            Result.failure(e)
        }
    }

    suspend fun toggleArchiveConversation(conversationId: String, archive: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("conversations").document(conversationId).update(
                mapOf(
                    "archivedByUids" to if (archive) FieldValue.arrayUnion(uid) else FieldValue.arrayRemove(uid),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId")
            Result.failure(e)
        }
    }

    suspend fun updatePrivacySettings(
        showOnlineStatus: Boolean,
        readReceiptsEnabled: Boolean,
    ): Result<Unit> {
        var docPath = "user_directory/unauthenticated"
        return try {
            val uid = requireUserId()
            docPath = "user_directory/$uid"
            db.collection("user_directory").document(uid).update(
                mapOf(
                    "showOnlineStatus" to showOnlineStatus,
                    "readReceiptsEnabled" to readReceiptsEnabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun completeSekaiProfile(
        firstName: String,
        lastName: String,
        rawHandle: String,
        bio: String,
        photoBase64: String?,
    ): Result<Unit> {
        val cleanFirst = firstName.trim().take(40)
        val cleanLast = lastName.trim().take(40)
        if (cleanFirst.length < 2 || cleanLast.length < 2) {
            return Result.failure(IllegalArgumentException("Prénom et nom requis (2 caractères minimum)."))
        }
        val cleanName = "$cleanFirst $cleanLast".trim().take(80)
        val cleanHandleBody = rawHandle.trim()
            .removePrefix("@")
            .lowercase()
            .replace(Regex("[^a-z0-9_.]"), "")
            .take(36)
        if (cleanHandleBody.length < 2) {
            return Result.failure(IllegalArgumentException("L'identifiant doit contenir au moins 2 caractères."))
        }
        val cleanHandle = "@$cleanHandleBody".take(40)
        val cleanBio = bio.trim().take(160)
        val cleanPhoto = photoBase64?.takeIf { it.isNotBlank() && it.length <= 220_000 }

        var docPath = "user_directory/unauthenticated"
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to cleanName,
                    "firstName" to cleanFirst,
                    "lastName" to cleanLast,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            docPath = "user_directory/$uid"
            val updates = mutableMapOf<String, Any>(
                "displayName" to cleanName,
                "firstName" to cleanFirst,
                "lastName" to cleanLast,
                "searchName" to cleanName.lowercase(),
                "handle" to cleanHandle,
                "bio" to cleanBio,
                "sekaiSetupCompleted" to true,
                "discoverable" to true,
                "isOnline" to (resolvedContext?.let { NetworkMonitor.isOnline(it) } ?: true),
                "lastSeenMs" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (cleanPhoto != null) {
                updates["photoBase64"] = cleanPhoto
            }
            db.collection("user_directory").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateMyProfileDetails(
        displayName: String,
        rawHandle: String,
        bio: String,
        photoBase64: String?,
    ): Result<Unit> {
        val cleanName = displayName.trim().take(80)
        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("Le nom est requis."))
        }
        val cleanHandleBody = rawHandle.trim()
            .removePrefix("@")
            .lowercase()
            .replace(Regex("[^a-z0-9_.]"), "")
            .take(36)
        if (cleanHandleBody.length < 2) {
            return Result.failure(IllegalArgumentException("L'identifiant doit contenir au moins 2 caractères."))
        }
        val cleanHandle = "@$cleanHandleBody".take(40)
        val cleanBio = bio.trim().take(160)
        val cleanPhoto = photoBase64?.takeIf { it.isNotBlank() && it.length <= 220_000 }

        var docPath = "user_directory/unauthenticated"
        return try {
            val uid = requireUserId()
            docPath = "user_directory/$uid"
            val updates = mutableMapOf<String, Any>(
                "displayName" to cleanName,
                "searchName" to cleanName.lowercase(),
                "handle" to cleanHandle,
                "bio" to cleanBio,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (cleanPhoto != null) {
                updates["photoBase64"] = cleanPhoto
            }
            db.collection("user_directory").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // region Two-Way Friend Requests
    fun observeFriendRequests(userId: String): Flow<List<FriendRequest>> {
        val key = "${System.identityHashCode(db)}|fr|$userId"
        @Suppress("UNCHECKED_CAST")
        return sharedFriendRequests.getOrPut(key) {
            val path = "friend_requests"
            db.collection("friend_requests")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FriendRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .retryWhen { error, attempt ->
                    unwrapAndLogFlowError(error, OperationType.LIST, path, userId)
                    if (isTransientFirestoreError(error) && attempt < 4) {
                        delay((attempt + 1) * 2_000L)
                        true
                    } else {
                        sharedFriendRequests.remove(key)
                        false
                    }
                }
                .shareIn(sharedScope, SharingStarted.WhileSubscribed(5_000L), replay = 1)
        } as Flow<List<FriendRequest>>
    }

    suspend fun sendFriendRequest(
        currentUser: UserDirectoryEntry,
        targetUser: UserDirectoryEntry,
    ): Result<FriendRequestStatus> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (targetUser.uid == uid) {
            return Result.failure(IllegalArgumentException("Action impossible sur votre propre profil."))
        }
        if (targetUser.uid in currentUser.friendUids) {
            return Result.success(FriendRequestStatus.ACCEPTED)
        }

        val reverseId = "${targetUser.uid}_$uid"
        val forwardId = "${uid}_${targetUser.uid}"
        return try {
            val reverseSnap = db.collection("friend_requests").document(reverseId).get().await()
            if (reverseSnap.exists()) {
                val reverseReq = reverseSnap.toObject(FriendRequest::class.java)
                if (reverseReq != null && reverseReq.parsedStatus == FriendRequestStatus.PENDING) {
                    respondToFriendRequest(reverseReq, accept = true).getOrThrow()
                    return Result.success(FriendRequestStatus.ACCEPTED)
                }
            }

            val forwardRef = db.collection("friend_requests").document(forwardId)
            val forwardSnap = forwardRef.get().await()
            if (!forwardSnap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "fromUid" to uid,
                    "fromName" to currentUser.displayName.ifBlank { "Moi" }.take(80),
                    "fromHandle" to currentUser.handle.take(40),
                    "toUid" to targetUser.uid,
                    "toName" to targetUser.displayName.ifBlank { "Utilisateur" }.take(80),
                    "toHandle" to targetUser.handle.take(40),
                    "memberUids" to listOf(uid, targetUser.uid),
                    "status" to FriendRequestStatus.PENDING.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                currentUser.photoUrl?.takeIf { it.isNotBlank() }?.let {
                    payload["fromPhotoUrl"] = it.take(500)
                }
                currentUser.photoBase64?.takeIf { it.isNotBlank() && it.length <= 220_000 }?.let {
                    payload["fromPhotoBase64"] = it
                }
                forwardRef.set(payload).await()
            } else {
                forwardRef.update(
                    mapOf(
                        "status" to FriendRequestStatus.PENDING.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(FriendRequestStatus.PENDING)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "friend_requests/$forwardId")
            Result.failure(e)
        }
    }

    suspend fun respondToFriendRequest(
        request: FriendRequest,
        accept: Boolean,
    ): Result<Unit> {
        val docPath = "friend_requests/${request.id}"
        return try {
            requireUserId()
            val nextStatus = if (accept) FriendRequestStatus.ACCEPTED else FriendRequestStatus.DECLINED
            db.collection("friend_requests").document(request.id).update(
                mapOf(
                    "status" to nextStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            if (accept) {
                db.collection("user_directory").document(request.toUid).update(
                    mapOf(
                        "friendUids" to FieldValue.arrayUnion(request.fromUid),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                db.collection("user_directory").document(request.fromUid).update(
                    mapOf(
                        "friendUids" to FieldValue.arrayUnion(request.toUid),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun cancelFriendRequest(requestId: String): Result<Unit> {
        val docPath = "friend_requests/$requestId"
        return try {
            requireUserId()
            db.collection("friend_requests").document(requestId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeFriend(targetUid: String): Result<Unit> {
        var docPath = "user_directory/unauthenticated"
        return try {
            val uid = requireUserId()
            docPath = "user_directory/$uid"
            db.collection("user_directory").document(uid).update(
                mapOf(
                    "friendUids" to FieldValue.arrayRemove(targetUid),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val pairIds = listOf("${uid}_$targetUid", "${targetUid}_$uid")
            var hasLink = false
            for (pairId in pairIds) {
                val snap = db.collection("friend_requests").document(pairId).get().await()
                if (snap.exists()) {
                    hasLink = true
                }
            }
            if (hasLink) {
                runCatching {
                    db.collection("user_directory").document(targetUid).update(
                        mapOf(
                            "friendUids" to FieldValue.arrayRemove(uid),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
                for (pairId in pairIds) {
                    runCatching { db.collection("friend_requests").document(pairId).delete().await() }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }
    // endregion

    suspend fun updateDiscoverable(discoverable: Boolean): Result<Unit> {
        var docPath = "user_directory/unauthenticated"
        return try {
            val uid = requireUserId()
            docPath = "user_directory/$uid"
            db.collection("user_directory").document(uid).update(
                mapOf(
                    "discoverable" to discoverable,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    fun observeCurrentUserDirectory(userId: String): Flow<UserDirectoryEntry?> {
        val key = "${System.identityHashCode(db)}|me|$userId"
        @Suppress("UNCHECKED_CAST")
        return sharedCurrentUser.getOrPut(key) {
            val path = "user_directory/$userId"
            db.collection("user_directory").document(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserDirectoryEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .retryWhen { error, attempt ->
                    unwrapAndLogFlowError(error, OperationType.GET, path, userId)
                    if (isTransientFirestoreError(error) && attempt < 4) {
                        delay((attempt + 1) * 2_000L)
                        true
                    } else {
                        sharedCurrentUser.remove(key)
                        false
                    }
                }
                .shareIn(sharedScope, SharingStarted.WhileSubscribed(5_000L), replay = 1)
        } as Flow<UserDirectoryEntry?>
    }

    fun observeDiscoverableUsers(currentUserId: String): Flow<List<UserDirectoryEntry>> {
        val key = "${System.identityHashCode(db)}|dir"
        @Suppress("UNCHECKED_CAST")
        return sharedDiscoverableUsers.getOrPut(key) {
            val path = "user_directory"
            db.collection("user_directory")
                .whereEqualTo("discoverable", true)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        UserDirectoryEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.displayName.lowercase() }
                }
                .retryWhen { error, attempt ->
                    unwrapAndLogFlowError(error, OperationType.LIST, path, currentUserId)
                    if (isTransientFirestoreError(error) && attempt < 4) {
                        delay((attempt + 1) * 2_000L)
                        true
                    } else {
                        sharedDiscoverableUsers.remove(key)
                        false
                    }
                }
                .shareIn(sharedScope, SharingStarted.WhileSubscribed(5_000L), replay = 1)
        } as Flow<List<UserDirectoryEntry>>
    }

    @Suppress("UNCHECKED_CAST")
    private fun observeRemoteConversations(userId: String): Flow<List<Conversation>> {
        val key = "${System.identityHashCode(db)}|convs|$userId"
        return sharedConversations.getOrPut(key) {
            val path = "conversations"
            db.collection("conversations")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Conversation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending {
                        it.lastMessageAt ?: it.updatedAt ?: it.createdAt ?: Timestamp(0, 0)
                    }
                }
                .retryWhen { error, attempt ->
                    unwrapAndLogFlowError(error, OperationType.LIST, path, userId)
                    if (isTransientFirestoreError(error) && attempt < 4) {
                        delay((attempt + 1) * 2_000L)
                        true
                    } else {
                        sharedConversations.remove(key)
                        false
                    }
                }
                .shareIn(sharedScope, SharingStarted.WhileSubscribed(5_000L), replay = 1)
        } as Flow<List<Conversation>>
    }

    fun observeConversations(userId: String): Flow<List<Conversation>> = channelFlow {
        val dao = localDb?.conversationDao()
        val cacheJob = if (dao != null) {
            launch {
                dao.observeConversations(userId).collect { cached ->
                    if (cached.isNotEmpty()) {
                        send(cached.map { it.toDomain() })
                    }
                }
            }
        } else {
            null
        }

        observeRemoteConversations(userId).collect { remote ->
            cacheJob?.cancel()
            if (dao != null) {
                withContext(Dispatchers.IO) {
                    dao.upsertAll(remote.map { CachedConversationEntity.fromDomain(userId, it) })
                    val activeIds = remote.map { it.id }.filter { it.isNotBlank() }
                    if (activeIds.isEmpty()) {
                        dao.clearAllForUser(userId)
                    } else {
                        dao.pruneMissing(userId, activeIds)
                    }
                }
            }
            send(remote)
        }
    }

    fun observeConversation(conversationId: String, userId: String): Flow<Conversation?> = flow {
        val path = "conversations/$conversationId"
        emitAll(
            db.collection("conversations").document(conversationId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        Conversation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    unwrapAndLogFlowError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    fun observeMessages(conversationId: String, userId: String): Flow<List<ChatMessage>> =
        observeMessagesPage(conversationId, userId, Int.MAX_VALUE).map { it.messages }

    fun observeMessagesPage(
        conversationId: String,
        userId: String,
        limit: Int = 50,
    ): Flow<PaginatedMessages> = channelFlow {
        val path = "conversations/$conversationId/messages"
        val dao = localDb?.messageDao()
        val remoteState = MutableStateFlow<List<ChatMessage>?>(null)

        if (dao != null) {
            launch {
                combine(
                    dao.observeMessages(conversationId, userId),
                    remoteState,
                ) { cachedEntities, remote ->
                    val cachedDomain = cachedEntities.map { it.toDomain() }
                    val effectiveRemote = remote ?: cachedDomain.filter { it.syncStatus == SyncStatus.SENT }
                    val outbox = cachedDomain.filter { it.syncStatus != SyncStatus.SENT }
                    val full = reconcileMessages(effectiveRemote, outbox, Int.MAX_VALUE)
                    val safeLimit = limit.coerceAtLeast(1)
                    val sliced = if (full.size > safeLimit) full.takeLast(safeLimit) else full
                    PaginatedMessages(
                        messages = sliced,
                        totalCount = full.size,
                        hasMore = full.size > safeLimit,
                    )
                }.collect { page ->
                    send(page)
                }
            }
        }

        var retryAttempt = 0
        while (true) {
            try {
                db.collection("conversations")
                    .document(conversationId)
                    .collection("messages")
                    .whereArrayContains("memberUids", userId)
                    .snapshots(MetadataChanges.INCLUDE)
                    .map { snapshot ->
                        val isFromCache = snapshot.metadata.isFromCache
                        val docs = snapshot.documents.mapNotNull { doc ->
                            val pending = doc.metadata.hasPendingWrites()
                            doc.toObject(
                                ChatMessage::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )?.copy(
                                isPendingSync = pending,
                                localId = doc.id,
                                syncStatus = if (pending) SyncStatus.SENDING else SyncStatus.SENT,
                            )
                        }.sortedBy { it.createdAt ?: Timestamp(Long.MAX_VALUE / 2, 0) }
                        isFromCache to docs
                    }
                    .collect { (isFromCache, remote) ->
                        retryAttempt = 0
                        if (dao != null) {
                            withContext(Dispatchers.IO) {
                                val toUpsert = remote
                                    .filter { !it.isPendingSync }
                                    .map { CachedMessageEntity.fromDomain(userId, it) }
                                if (toUpsert.isNotEmpty()) {
                                    dao.upsertAll(toUpsert)
                                }
                                val activeIds = remote.map { it.id }.filter { it.isNotBlank() }
                                val cachedCount = dao.getSyncedCount(conversationId, userId)
                                if (shouldPruneRoomMessages(isFromCache, activeIds, cachedCount)) {
                                    if (activeIds.isEmpty()) {
                                        dao.clearSyncedForConversation(conversationId, userId)
                                    } else {
                                        dao.pruneSyncedMissing(conversationId, userId, activeIds)
                                    }
                                }
                            }
                            if (remote.isNotEmpty() || !isFromCache) {
                                remoteState.value = remote
                            }
                        } else {
                            val safeLimit = limit.coerceAtLeast(1)
                            val full = reconcileMessages(remote, emptyList(), Int.MAX_VALUE)
                            val sliced = if (full.size > safeLimit) full.takeLast(safeLimit) else full
                            send(
                                PaginatedMessages(
                                    messages = sliced,
                                    totalCount = full.size,
                                    hasMore = full.size > safeLimit,
                                )
                            )
                        }
                    }
                break
            } catch (error: CancellationException) {
                val hasFsCause = generateSequence<Throwable>(error) { it.cause }
                    .take(8)
                    .any { it is FirebaseFirestoreException }
                if (!hasFsCause) throw error
                unwrapAndLogFlowError(error, OperationType.LIST, path, userId)
                retryAttempt += 1
                delay((3_000L * retryAttempt).coerceAtMost(15_000L))
            } catch (error: Exception) {
                unwrapAndLogFlowError(error, OperationType.LIST, path, userId)
                if (QuotaGuard.isFirestorePaused) {
                    val currentRetry = QuotaGuard.status.value.retryVersion
                    runCatching {
                        QuotaGuard.status.first { it.retryVersion > currentRetry || !QuotaGuard.isFirestorePaused }
                    }
                } else {
                    retryAttempt += 1
                    kotlinx.coroutines.delay((3_000L * retryAttempt).coerceAtMost(15_000L))
                }
            }
        }
    }

    suspend fun getBlockedUidsOnce(userId: String): Set<String> {
        if (userId.isBlank()) return emptySet()
        return try {
            val snap = db.collection("users").document(userId).get().await()
            @Suppress("UNCHECKED_CAST")
            (snap.get("blockedUids") as? List<*>)
                ?.mapNotNull { it as? String }
                ?.filter { it.isNotBlank() }
                ?.toSet()
                .orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$userId")
            emptySet()
        }
    }

    suspend fun getCachedTotalUnread(
        userId: String,
        blockedUids: Set<String> = emptySet(),
    ): Int {
        val dao = localDb?.conversationDao() ?: return 0
        return withContext(Dispatchers.IO) {
            runCatching {
                val convs = dao.getConversations(userId).map { it.toDomain() }
                com.example.model.computeTotalUnreadCount(convs, userId, blockedUids)
            }.getOrDefault(0)
        }
    }

    suspend fun syncConversationsOnce(userId: String): List<Conversation> {
        if (userId.isBlank()) return emptyList()
        val path = "conversations"
        return try {
            val snap = db.collection(path)
                .whereArrayContains("memberUids", userId)
                .get()
                .await()
            val remote = snap.documents.mapNotNull { doc ->
                doc.toObject(
                    Conversation::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
            }.sortedByDescending {
                (it.lastMessageAt ?: it.updatedAt ?: it.createdAt)?.toDate()?.time ?: 0L
            }
            val dao = localDb?.conversationDao()
            if (dao != null) {
                withContext(Dispatchers.IO) {
                    if (remote.isNotEmpty()) {
                        dao.upsertAll(remote.map { CachedConversationEntity.fromDomain(userId, it) })
                    }
                    val activeIds = remote.map { it.id }.filter { it.isNotBlank() }
                    if (activeIds.isEmpty()) {
                        dao.clearAllForUser(userId)
                    } else {
                        dao.pruneMissing(userId, activeIds)
                    }
                }
            }
            remote
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            val dao = localDb?.conversationDao()
            if (dao != null) {
                withContext(Dispatchers.IO) {
                    runCatching { dao.getConversations(userId).map { it.toDomain() } }.getOrDefault(emptyList())
                }
            } else {
                emptyList()
            }
        }
    }

    /**
     * Fetches the latest messages of a conversation once and upserts them into Room
     * without removing older cached history, so notifications opened offline or
     * immediately after background arrival already show the latest messages.
     */
    suspend fun prefetchLatestMessages(
        conversationId: String,
        userId: String,
        limit: Int = 30,
        force: Boolean = false,
    ): Int {
        if (conversationId.isBlank() || userId.isBlank()) return 0
        if (!force && QuotaGuard.isFirestorePaused) return 0
        val dao = localDb?.messageDao() ?: return 0
        val nowMs = System.currentTimeMillis()
        val throttleKey = "$userId|$conversationId"
        val lastAt = lastPrefetchAtByConv[throttleKey] ?: 0L
        if (!force && (nowMs - lastAt) < PREFETCH_COOLDOWN_MS) return 0
        lastPrefetchAtByConv[throttleKey] = nowMs
        val path = "conversations/$conversationId/messages"
        return try {
            val snap = db.collection("conversations")
                .document(conversationId)
                .collection("messages")
                .whereArrayContains("memberUids", userId)
                .get()
                .await()
            val remote = snap.documents.mapNotNull { doc ->
                doc.toObject(
                    ChatMessage::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )?.copy(
                    isPendingSync = false,
                    localId = doc.id,
                    syncStatus = SyncStatus.SENT,
                )
            }
                .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                .takeLast(limit.coerceAtLeast(1))
            if (remote.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    dao.upsertAll(remote.map { CachedMessageEntity.fromDomain(userId, it) })
                }
            }
            remote.size
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            0
        }
    }

    /**
     * Immediately caches an incoming FCM message payload inside Room so the conversation
     * displays it with zero delay even before the next Firestore snapshot completes.
     */
    suspend fun cacheIncomingFcmMessage(
        ownerUid: String,
        conversationId: String,
        messageId: String?,
        senderId: String,
        senderName: String,
        text: String,
        createdAtMs: Long,
        unreadCountHint: Int?,
    ) {
        if (ownerUid.isBlank() || conversationId.isBlank() || text.isBlank()) return
        val dbLocal = localDb ?: return
        val safeMsgId = messageId?.takeIf { it.isNotBlank() } ?: "fcm_${conversationId}_$createdAtMs"
        val ts = Timestamp(Date(createdAtMs.coerceAtLeast(1L)))
        val domainMsg = ChatMessage(
            id = safeMsgId,
            conversationId = conversationId,
            senderId = senderId,
            senderName = senderName.ifBlank { "Nouveau message" },
            senderType = "USER",
            text = text,
            memberUids = listOf(ownerUid, senderId).filter { it.isNotBlank() }.distinct(),
            createdAt = ts,
            updatedAt = ts,
            isPendingSync = false,
            localId = safeMsgId,
            syncStatus = SyncStatus.SENT,
        )
        withContext(Dispatchers.IO) {
            runCatching {
                dbLocal.messageDao().upsert(CachedMessageEntity.fromDomain(ownerUid, domainMsg))
                val existingConv = dbLocal.conversationDao().getById(conversationId, ownerUid)
                if (existingConv != null) {
                    val conv = existingConv.toDomain()
                    val existingTime = conv.lastMessageAt?.toDate()?.time ?: 0L
                    if (createdAtMs >= existingTime) {
                        val updatedUnread = conv.unreadCountsByUid.toMutableMap()
                        val nextUnread = unreadCountHint?.coerceAtLeast(1)
                            ?: (conv.unreadCountFor(ownerUid) + 1)
                        updatedUnread[ownerUid] = maxOf(conv.unreadCountFor(ownerUid), nextUnread)
                        val updatedConv = conv.copy(
                            lastMessageText = text,
                            lastMessageSenderName = senderName.ifBlank { conv.lastMessageSenderName },
                            lastMessageSenderId = senderId.ifBlank { conv.lastMessageSenderId },
                            lastMessageAt = ts,
                            updatedAt = ts,
                            unreadCountsByUid = updatedUnread,
                        )
                        dbLocal.conversationDao().upsert(CachedConversationEntity.fromDomain(ownerUid, updatedConv))
                    }
                }
            }
        }
    }

    suspend fun startOrOpenDirectChat(
        currentUser: UserDirectoryEntry,
        peer: UserDirectoryEntry,
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val ordered = listOf(uid, peer.uid).distinct().sorted()
        val convId = if (ordered.size == 1) {
            "dm_${ordered[0]}"
        } else {
            "dm_${ordered[0]}_${ordered[1]}"
        }.take(128)
        val path = "conversations/$convId"

        return try {
            val docRef = db.collection("conversations").document(convId)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val names = mutableMapOf(uid to currentUser.displayName.take(80))
                names[peer.uid] = peer.displayName.take(80)
                val photos = mutableMapOf<String, String>()
                currentUser.photoUrl?.takeIf { it.isNotBlank() }?.let { photos[uid] = it }
                peer.photoUrl?.takeIf { it.isNotBlank() }?.let { photos[peer.uid] = it }

                val title = if (peer.uid == uid) "Messages enregistrés" else peer.displayName.take(80)
                val payload = mapOf(
                    "type" to ConversationType.DIRECT.name,
                    "title" to title.ifBlank { "Discussion" },
                    "memberUids" to ordered,
                    "memberNames" to names,
                    "memberPhotos" to photos,
                    "createdBy" to uid,
                    "lastMessageText" to "Nouvelle discussion",
                    "lastMessageSenderName" to "",
                    "lastMessageSenderId" to "",
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            }
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // region Rich Group Chat Management
    private fun generateInviteCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString {
            append("YM")
            repeat(6) {
                append(alphabet[Random.nextInt(alphabet.length)])
            }
        }
    }

    suspend fun createGroupChat(
        currentUser: UserDirectoryEntry,
        title: String,
        members: List<UserDirectoryEntry>,
        description: String? = null,
        groupPhotoBase64: String? = null,
    ): Result<String> {
        val cleanTitle = title.trim().take(80)
        if (cleanTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("Le nom du groupe est requis."))
        }
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val allMembers = (listOf(currentUser) + members).distinctBy { it.uid }.take(50)
        val memberUids = allMembers.map { it.uid }
        val memberNames = allMembers.associate { it.uid to it.displayName.take(80) }
        val memberPhotos = allMembers.mapNotNull { entry ->
            entry.photoUrl?.takeIf { it.isNotBlank() }?.let { entry.uid to it }
        }.toMap()
        val cleanDesc = description?.trim()?.takeIf { it.isNotBlank() }?.take(200)
        val cleanPhoto = groupPhotoBase64?.takeIf { it.isNotBlank() && it.length <= 220_000 }
        val inviteCode = generateInviteCode()

        val docRef = db.collection("conversations").document()
        val path = docRef.path
        return try {
            val payload = mutableMapOf<String, Any>(
                "type" to ConversationType.GROUP.name,
                "title" to cleanTitle,
                "inviteCode" to inviteCode,
                "memberUids" to memberUids,
                "adminUids" to listOf(uid),
                "memberNames" to memberNames,
                "memberPhotos" to memberPhotos,
                "createdBy" to uid,
                "lastMessageText" to "Groupe créé par ${currentUser.displayName}".take(300),
                "lastMessageSenderName" to currentUser.displayName.take(80),
                "lastMessageSenderId" to uid,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            cleanDesc?.let { payload["description"] = it }
            cleanPhoto?.let { payload["groupPhotoBase64"] = it }

            docRef.set(payload).await()

            val invitePayload = mutableMapOf<String, Any>(
                "inviteCode" to inviteCode,
                "conversationId" to docRef.id,
                "title" to cleanTitle,
                "memberCount" to memberUids.size,
                "createdBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            cleanPhoto?.let { invitePayload["groupPhotoBase64"] = it }
            db.collection("group_invites").document(inviteCode).set(invitePayload).await()

            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateGroupDetails(
        conversationId: String,
        title: String,
        description: String,
        groupPhotoBase64: String?,
    ): Result<Unit> {
        val cleanTitle = title.trim().take(80)
        if (cleanTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("Le nom du groupe est requis."))
        }
        val cleanDesc = description.trim().take(200)
        val cleanPhoto = groupPhotoBase64?.takeIf { it.isNotBlank() && it.length <= 220_000 }
        val path = "conversations/$conversationId"
        return try {
            requireUserId()
            val convRef = db.collection("conversations").document(conversationId)
            val snap = convRef.get().await()
            val conv = snap.toObject(Conversation::class.java)
                ?: return Result.failure(IllegalStateException("Groupe introuvable."))

            val updates = mutableMapOf<String, Any>(
                "title" to cleanTitle,
                "description" to cleanDesc,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (cleanPhoto != null) {
                updates["groupPhotoBase64"] = cleanPhoto
            }
            convRef.update(updates).await()

            conv.inviteCode?.takeIf { it.length >= 4 }?.let { code ->
                val inviteUpdates = mutableMapOf<String, Any>(
                    "title" to cleanTitle,
                    "memberCount" to conv.memberUids.size.coerceIn(1, 50),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (cleanPhoto != null) {
                    inviteUpdates["groupPhotoBase64"] = cleanPhoto
                }
                runCatching {
                    db.collection("group_invites").document(code).update(inviteUpdates).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleGroupAdmin(
        conversationId: String,
        targetUid: String,
        makeAdmin: Boolean,
    ): Result<Unit> {
        val path = "conversations/$conversationId"
        return try {
            requireUserId()
            val convRef = db.collection("conversations").document(conversationId)
            val snap = convRef.get().await()
            val conv = snap.toObject(Conversation::class.java)
                ?: return Result.failure(IllegalStateException("Groupe introuvable."))
            if (targetUid == conv.createdBy && !makeAdmin) {
                return Result.failure(IllegalArgumentException("Le créateur reste administrateur."))
            }
            val nextAdmins = if (makeAdmin) {
                (conv.adminUids + conv.createdBy + targetUid).distinct()
            } else {
                (conv.adminUids - targetUid).distinct()
            }
            convRef.update(
                mapOf(
                    "adminUids" to nextAdmins,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeGroupMember(
        conversationId: String,
        targetUid: String,
    ): Result<Unit> {
        val path = "conversations/$conversationId"
        return try {
            val uid = requireUserId()
            val convRef = db.collection("conversations").document(conversationId)
            val snap = convRef.get().await()
            val conv = snap.toObject(Conversation::class.java)
                ?: return Result.failure(IllegalStateException("Groupe introuvable."))
            if (targetUid == conv.createdBy) {
                return Result.failure(IllegalArgumentException("Impossible de retirer le créateur du groupe."))
            }
            if (!conv.isAdmin(uid)) {
                return Result.failure(SecurityException("Seul un administrateur peut retirer un membre."))
            }
            val nextMembers = conv.memberUids.filter { it != targetUid }
            val nextAdmins = conv.adminUids.filter { it != targetUid }
            val nextNames = conv.memberNames.toMutableMap().apply { remove(targetUid) }
            val nextPhotos = conv.memberPhotos.toMutableMap().apply { remove(targetUid) }

            convRef.update(
                mapOf(
                    "memberUids" to nextMembers,
                    "adminUids" to nextAdmins,
                    "memberNames" to nextNames,
                    "memberPhotos" to nextPhotos,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            conv.inviteCode?.takeIf { it.length >= 4 }?.let { code ->
                runCatching {
                    db.collection("group_invites").document(code).update(
                        mapOf(
                            "memberCount" to nextMembers.size.coerceIn(1, 50),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun regenerateGroupInviteCode(conversationId: String): Result<String> {
        val path = "conversations/$conversationId"
        return try {
            val uid = requireUserId()
            val convRef = db.collection("conversations").document(conversationId)
            val snap = convRef.get().await()
            val conv = snap.toObject(Conversation::class.java)
                ?: return Result.failure(IllegalStateException("Groupe introuvable."))

            val oldCode = conv.inviteCode
            val newCode = generateInviteCode()
            val invitePayload = mutableMapOf<String, Any>(
                "inviteCode" to newCode,
                "conversationId" to conversationId,
                "title" to conv.title.take(80),
                "memberCount" to conv.memberUids.size.coerceIn(1, 50),
                "createdBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            conv.groupPhotoBase64?.takeIf { it.isNotBlank() && it.length <= 220_000 }?.let {
                invitePayload["groupPhotoBase64"] = it
            }
            db.collection("group_invites").document(newCode).set(invitePayload).await()
            convRef.update(
                mapOf(
                    "inviteCode" to newCode,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            if (!oldCode.isNullOrBlank() && oldCode != newCode) {
                runCatching { db.collection("group_invites").document(oldCode).delete().await() }
            }
            Result.success(newCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinGroupByInviteCode(
        rawCode: String,
        currentUser: UserDirectoryEntry,
    ): Result<String> {
        val code = rawCode.trim().uppercase()
        if (code.length < 4) {
            return Result.failure(IllegalArgumentException("Code d'invitation invalide."))
        }
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val inviteSnap = db.collection("group_invites").document(code).get().await()
            val invite = inviteSnap.toObject(GroupInviteEntry::class.java)
                ?: return Result.failure(IllegalStateException("Aucun groupe trouvé avec ce code."))

            val convRef = db.collection("conversations").document(invite.conversationId)
            val convSnap = convRef.get().await()
            if (convSnap.exists()) {
                val conv = convSnap.toObject(Conversation::class.java)
                if (conv != null && uid in conv.memberUids) {
                    return Result.success(invite.conversationId)
                }
            }

            val updates = mutableMapOf<String, Any>(
                "memberUids" to FieldValue.arrayUnion(uid),
                "memberNames.$uid" to currentUser.displayName.ifBlank { "Moi" }.take(80),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            currentUser.photoUrl?.takeIf { it.isNotBlank() }?.let {
                updates["memberPhotos.$uid"] = it.take(500)
            }
            convRef.update(updates).await()

            runCatching {
                db.collection("group_invites").document(code).update(
                    mapOf(
                        "memberCount" to (invite.memberCount + 1).coerceIn(1, 50),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(invite.conversationId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "group_invites/$code")
            Result.failure(e)
        }
    }

    suspend fun leaveGroup(conversationId: String): Result<Unit> {
        val path = "conversations/$conversationId"
        return try {
            val uid = requireUserId()
            val convRef = db.collection("conversations").document(conversationId)
            val snap = convRef.get().await()
            val conv = snap.toObject(Conversation::class.java)
                ?: return Result.failure(IllegalStateException("Groupe introuvable."))
            if (conv.createdBy == uid) {
                return Result.failure(IllegalArgumentException("Le créateur ne peut pas quitter son groupe sans le supprimer."))
            }
            val nextMembers = conv.memberUids.filter { it != uid }
            convRef.update(
                mapOf(
                    "memberUids" to nextMembers,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
    // endregion

    suspend fun addMembersToGroup(
        conversationId: String,
        newMembers: List<UserDirectoryEntry>,
    ): Result<Unit> {
        if (newMembers.isEmpty()) return Result.success(Unit)
        val path = "conversations/$conversationId"
        return try {
            val uid = requireUserId()
            val convRef = db.collection("conversations").document(conversationId)
            val snap = convRef.get().await()
            val conv = snap.toObject(Conversation::class.java)
                ?: return Result.failure(IllegalStateException("Groupe introuvable."))

            val mergedUids = (conv.memberUids + newMembers.map { it.uid }).distinct().take(50)
            val mergedNames = conv.memberNames.toMutableMap()
            val mergedPhotos = conv.memberPhotos.toMutableMap()
            newMembers.forEach { member ->
                mergedNames[member.uid] = member.displayName.take(80)
                member.photoUrl?.takeIf { it.isNotBlank() }?.let { mergedPhotos[member.uid] = it }
            }

            convRef.update(
                mapOf(
                    "memberUids" to mergedUids,
                    "memberNames" to mergedNames,
                    "memberPhotos" to mergedPhotos,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            conv.inviteCode?.takeIf { it.length >= 4 }?.let { code ->
                runCatching {
                    db.collection("group_invites").document(code).update(
                        mapOf(
                            "memberCount" to mergedUids.size.coerceIn(1, 50),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            }

            val existingMessages = convRef.collection("messages")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            if (!existingMessages.isEmpty) {
                existingMessages.documents.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { msgDoc ->
                        batch.update(
                            msgDoc.reference,
                            mapOf(
                                "memberUids" to mergedUids,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        )
                    }
                    batch.commit().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markMessagesAsRead(
        conversationId: String,
        messageIds: List<String>,
    ): Result<Unit> {
        if (messageIds.isEmpty()) return Result.success(Unit)
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        return try {
            val convRef = db.collection("conversations").document(conversationId)
            messageIds.distinct().take(40).chunked(20).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { msgId ->
                    val msgRef = convRef.collection("messages").document(msgId)
                    batch.update(
                        msgRef,
                        mapOf(
                            "readByUids" to FieldValue.arrayUnion(uid),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun startOrOpenAiChat(
        currentUser: UserDirectoryEntry,
        persona: AiPersona,
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val convId = "ai_${uid}_${persona.id}".take(128)
        val convPath = "conversations/$convId"
        return try {
            val convRef = db.collection("conversations").document(convId)
            val snap = convRef.get().await()
            if (!snap.exists()) {
                val convPayload = mapOf(
                    "type" to ConversationType.AI.name,
                    "title" to persona.name.take(80),
                    "aiPersonaId" to persona.id.take(40),
                    "memberUids" to listOf(uid),
                    "memberNames" to mapOf(uid to currentUser.displayName.take(80)),
                    "createdBy" to uid,
                    "lastMessageText" to persona.greeting.take(300),
                    "lastMessageSenderName" to persona.name.take(80),
                    "lastMessageSenderId" to "ai_${persona.id}",
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                convRef.set(convPayload).await()

                val msgRef = convRef.collection("messages").document()
                val msgPayload = mapOf(
                    "conversationId" to convId,
                    "senderId" to "ai_${persona.id}",
                    "senderName" to persona.name.take(80),
                    "senderType" to SenderType.AI.name,
                    "text" to persona.greeting.take(4000),
                    "reactions" to emptyMap<String, List<String>>(),
                    "readByUids" to listOf(uid),
                    "memberUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                msgRef.set(msgPayload).await()
            }
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, convPath)
            Result.failure(e)
        }
    }

    suspend fun retryFailedMessage(conversationId: String, localId: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val dao = localDb?.messageDao()
            ?: return Result.failure(IllegalStateException("Cache local indisponible."))
        val cached = withContext(Dispatchers.IO) {
            dao.getById(localId, uid)?.toDomain()
        } ?: return Result.failure(IllegalStateException("Message à renvoyer introuvable."))

        val attachment = OutgoingAttachment(
            type = cached.parsedAttachmentType,
            name = cached.attachmentName,
            sizeBytes = cached.attachmentSizeBytes,
            imageBase64 = cached.imageBase64,
            audioBase64 = cached.audioBase64,
            audioDurationMs = cached.audioDurationMs,
            videoThumbnailBase64 = cached.videoThumbnailBase64,
            localMediaUri = cached.localMediaUri,
            stickerId = cached.stickerId,
            stickerBase64 = cached.stickerBase64,
        )
        return sendUserMessage(
            conversationId = conversationId,
            senderName = cached.senderName,
            text = cached.text,
            attachment = attachment,
            mentionedUids = cached.mentionedUids,
            replyTo = null,
            customReplyPreview = cached.replyToPreview,
            customReplySenderName = cached.replyToSenderName,
            existingLocalId = cached.localId.ifBlank { cached.id },
        )
    }

    suspend fun cancelFailedMessage(conversationId: String, localId: String) {
        val dao = localDb?.messageDao() ?: return
        withContext(Dispatchers.IO) {
            dao.deleteById(localId)
        }
    }

    suspend fun deleteMessageSilently(
        conversationId: String,
        messageId: String,
    ): Result<Unit> {
        val cleanMsgId = messageId.trim()
        if (cleanMsgId.isEmpty()) {
            return Result.failure(IllegalArgumentException("Message introuvable."))
        }
        val path = "conversations/$conversationId/messages/$cleanMsgId"
        return try {
            val uid = requireUserId()
            val convRef = db.collection("conversations").document(conversationId)
            val msgRef = convRef.collection("messages").document(cleanMsgId)

            msgRef.delete().await()
            localDb?.messageDao()?.let { dao ->
                withContext(Dispatchers.IO) {
                    dao.deleteById(cleanMsgId)
                }
            }

            // Refresh conversation preview from Room cache first to avoid scanning Firestore messages.
            runCatching {
                val cachedLatest = localDb?.messageDao()?.let { dao ->
                    withContext(Dispatchers.IO) {
                        dao.getLatestMessage(conversationId, uid)?.toDomain()
                    }
                }
                val latest = cachedLatest ?: run {
                    if (QuotaGuard.isFirestorePaused) return@run null
                    val remainingSnap = convRef.collection("messages")
                        .whereArrayContains("memberUids", uid)
                        .get()
                        .await()
                    remainingSnap.documents
                        .mapNotNull { doc ->
                            doc.toObject(
                                ChatMessage::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        }
                        .maxByOrNull { it.createdAt?.toDate()?.time ?: 0L }
                }

                if (latest != null) {
                    val preview = when (latest.parsedAttachmentType) {
                        AttachmentType.STICKER -> "✨ Sticker"
                        AttachmentType.AUDIO -> "🎤 Message vocal"
                        AttachmentType.VIDEO -> if (latest.text.isNotBlank()) "🎬 ${latest.text}" else "🎬 Vidéo"
                        AttachmentType.IMAGE -> if (latest.text.isNotBlank()) "📷 ${latest.text}" else "📷 Photo"
                        AttachmentType.NONE -> latest.text
                    }.take(300)
                    val updates = mutableMapOf<String, Any>(
                        "lastMessageText" to preview,
                        "lastMessageSenderName" to latest.senderName.take(80),
                        "lastMessageSenderId" to latest.senderId.take(128),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    latest.createdAt?.let { updates["lastMessageAt"] = it }
                    convRef.update(updates).await()
                } else {
                    convRef.update(
                        mapOf(
                            "lastMessageText" to "Aucun message",
                            "lastMessageSenderName" to "",
                            "lastMessageSenderId" to "",
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun sendUserMessage(
        conversationId: String,
        senderName: String,
        text: String,
        attachment: OutgoingAttachment = OutgoingAttachment(),
        mentionedUids: List<String> = emptyList(),
        replyTo: ChatMessage? = null,
        customReplyPreview: String? = null,
        customReplySenderName: String? = null,
        existingLocalId: String? = null,
    ): Result<Unit> {
        val cleanText = text.trim().take(4000)
        val cleanImage = attachment.imageBase64?.takeIf { it.isNotBlank() && it.length <= 350_000 }
        val cleanAudio = attachment.audioBase64?.takeIf { it.isNotBlank() && it.length <= 350_000 }
        val cleanVideoThumb = attachment.videoThumbnailBase64?.takeIf { it.isNotBlank() && it.length <= 220_000 }
        val cleanSticker = attachment.stickerBase64?.takeIf { it.isNotBlank() && it.length <= 180_000 }

        if (cleanText.isEmpty() && cleanImage == null && cleanAudio == null &&
            cleanVideoThumb == null && cleanSticker == null
        ) {
            return Result.failure(IllegalArgumentException("Message vide."))
        }

        val resolvedType = when {
            cleanSticker != null -> AttachmentType.STICKER
            cleanAudio != null -> AttachmentType.AUDIO
            cleanVideoThumb != null -> AttachmentType.VIDEO
            cleanImage != null -> AttachmentType.IMAGE
            else -> AttachmentType.NONE
        }

        val convPath = "conversations/$conversationId"
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanSenderName = senderName.ifBlank { "Moi" }.take(80)
        val convRef = db.collection("conversations").document(conversationId)
        val msgId = existingLocalId?.takeIf { it.isNotBlank() }
            ?: convRef.collection("messages").document().id
        val msgRef = convRef.collection("messages").document(msgId)
        val dao = localDb?.messageDao()
        var optimisticMessage: ChatMessage? = null

        return try {
            val onlineNow = resolvedContext?.let { NetworkMonitor.isOnline(it) } ?: true
            val cachedConv = localDb?.conversationDao()?.let { convDao ->
                withContext(Dispatchers.IO) {
                    runCatching { convDao.getById(conversationId, uid)?.toDomain() }.getOrNull()
                }
            }
            // Prefer fresh conversation metadata when online so memberUids matches Firestore rules.
            val remoteConv = if (onlineNow) {
                runCatching { convRef.get().await().toObject(Conversation::class.java) }.getOrNull()
            } else {
                null
            }
            val conv = remoteConv ?: cachedConv ?: run {
                val convSnap = runCatching { convRef.get(Source.CACHE).await() }
                    .getOrElse { convRef.get().await() }
                convSnap.toObject(Conversation::class.java)
            } ?: return Result.failure(IllegalStateException("Conversation introuvable."))
            if (remoteConv != null && localDb != null) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        localDb?.conversationDao()?.upsertAll(
                            listOf(CachedConversationEntity.fromDomain(uid, remoteConv))
                        )
                    }
                }
            }

            val cleanMentions = mentionedUids.distinct().take(20)
            var resolvedReplyId: String? = null
            var resolvedReplyPreview: String? = null
            var resolvedReplySender: String? = null

            val msgPayload = mutableMapOf<String, Any>(
                "conversationId" to conversationId,
                "senderId" to uid,
                "senderName" to cleanSenderName,
                "senderType" to SenderType.USER.name,
                "text" to cleanText,
                "attachmentType" to resolvedType.name,
                "reactions" to emptyMap<String, List<String>>(),
                "readByUids" to listOf(uid),
                "memberUids" to conv.memberUids,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            attachment.name?.takeIf { it.isNotBlank() }?.let {
                msgPayload["attachmentName"] = it.take(140)
            }
            attachment.sizeBytes?.let { bytes ->
                msgPayload["attachmentSizeBytes"] = bytes.coerceIn(0L, 52_428_800L)
            }
            cleanImage?.let { msgPayload["imageBase64"] = it }
            cleanAudio?.let { msgPayload["audioBase64"] = it }
            attachment.audioDurationMs?.let { dur ->
                msgPayload["audioDurationMs"] = dur.coerceIn(0L, 300_000L)
            }
            cleanVideoThumb?.let { msgPayload["videoThumbnailBase64"] = it }
            attachment.localMediaUri?.takeIf { it.isNotBlank() }?.let {
                msgPayload["localMediaUri"] = it.take(500)
            }
            attachment.stickerId?.takeIf { it.isNotBlank() }?.let {
                msgPayload["stickerId"] = it.take(128)
            }
            cleanSticker?.let { msgPayload["stickerBase64"] = it }
            if (cleanMentions.isNotEmpty()) {
                msgPayload["mentionedUids"] = cleanMentions
            }
            if (replyTo != null && replyTo.id.isNotBlank()) {
                resolvedReplyId = replyTo.id.take(128)
                msgPayload["replyToMessageId"] = resolvedReplyId
                val previewText = replyTo.text.ifBlank {
                    when (replyTo.parsedAttachmentType) {
                        AttachmentType.AUDIO -> "🎤 Message vocal"
                        AttachmentType.VIDEO -> "🎬 Vidéo"
                        AttachmentType.STICKER -> "✨ Sticker"
                        AttachmentType.IMAGE -> "📷 Photo"
                        AttachmentType.NONE -> "Message"
                    }
                }
                resolvedReplyPreview = previewText.take(160)
                resolvedReplySender = replyTo.senderName.take(80)
                msgPayload["replyToPreview"] = resolvedReplyPreview
                msgPayload["replyToSenderName"] = resolvedReplySender
            } else if (!customReplyPreview.isNullOrBlank()) {
                resolvedReplyPreview = customReplyPreview.trim().take(160)
                msgPayload["replyToPreview"] = resolvedReplyPreview
                if (!customReplySenderName.isNullOrBlank()) {
                    resolvedReplySender = customReplySenderName.trim().take(80)
                    msgPayload["replyToSenderName"] = resolvedReplySender
                }
            }

            val nowTs = Timestamp.now()
            optimisticMessage = ChatMessage(
                id = msgId,
                conversationId = conversationId,
                senderId = uid,
                senderName = cleanSenderName,
                senderType = SenderType.USER.name,
                text = cleanText,
                attachmentType = resolvedType.name,
                attachmentName = attachment.name?.takeIf { it.isNotBlank() }?.take(140),
                attachmentSizeBytes = attachment.sizeBytes?.coerceIn(0L, 52_428_800L),
                imageBase64 = cleanImage,
                audioBase64 = cleanAudio,
                audioDurationMs = attachment.audioDurationMs?.coerceIn(0L, 300_000L),
                videoThumbnailBase64 = cleanVideoThumb,
                localMediaUri = attachment.localMediaUri?.takeIf { it.isNotBlank() }?.take(500),
                stickerId = attachment.stickerId?.takeIf { it.isNotBlank() }?.take(128),
                stickerBase64 = cleanSticker,
                mentionedUids = cleanMentions,
                replyToMessageId = resolvedReplyId,
                replyToPreview = resolvedReplyPreview,
                replyToSenderName = resolvedReplySender,
                reactions = emptyMap(),
                readByUids = listOf(uid),
                memberUids = conv.memberUids,
                createdAt = nowTs,
                updatedAt = nowTs,
                isPendingSync = true,
                localId = msgId,
                syncStatus = SyncStatus.SENDING,
                failureReason = null,
            )
            if (dao != null) {
                withContext(Dispatchers.IO) {
                    dao.upsert(CachedMessageEntity.fromDomain(uid, optimisticMessage))
                }
            }

            val preview = when (resolvedType) {
                AttachmentType.STICKER -> "✨ Sticker"
                AttachmentType.AUDIO -> "🎤 Message vocal"
                AttachmentType.VIDEO -> if (cleanText.isNotEmpty()) "🎬 $cleanText" else "🎬 Vidéo"
                AttachmentType.IMAGE -> if (cleanText.isNotEmpty()) "📷 $cleanText" else "📷 Photo"
                AttachmentType.NONE -> cleanText
            }.take(300)

            val nextUnread = conv.unreadCountsByUid.toMutableMap()
            conv.memberUids.forEach { memberUid ->
                if (memberUid == uid) {
                    nextUnread[uid] = 0
                } else {
                    nextUnread[memberUid] = (nextUnread[memberUid] ?: 0) + 1
                }
            }
            val nextReadAt = conv.lastReadAtMsByUid.toMutableMap()
            nextReadAt[uid] = System.currentTimeMillis()

            fun buildSendBatch(targetConv: Conversation): com.google.firebase.firestore.WriteBatch {
                val safeMembers = if (uid in targetConv.memberUids) targetConv.memberUids else (targetConv.memberUids + uid).distinct()
                val payload = msgPayload.toMutableMap().apply {
                    put("memberUids", safeMembers)
                }
                val unreadMap = targetConv.unreadCountsByUid.toMutableMap()
                safeMembers.forEach { memberUid ->
                    if (memberUid == uid) {
                        unreadMap[uid] = 0
                    } else {
                        unreadMap[memberUid] = (unreadMap[memberUid] ?: 0) + 1
                    }
                }
                val readAtMap = targetConv.lastReadAtMsByUid.toMutableMap().apply {
                    put(uid, System.currentTimeMillis())
                }
                return db.batch().apply {
                    set(msgRef, payload)
                    update(
                        convRef,
                        mapOf(
                            "lastMessageText" to preview,
                            "lastMessageSenderName" to cleanSenderName,
                            "lastMessageSenderId" to uid,
                            "lastMessageAt" to FieldValue.serverTimestamp(),
                            "unreadCountsByUid" to unreadMap,
                            "lastReadAtMsByUid" to readAtMap,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
            }

            if (onlineNow) {
                try {
                    buildSendBatch(conv).commit().await()
                } catch (firstErr: Exception) {
                    val isPerm = firstErr is FirebaseFirestoreException &&
                        firstErr.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                    if (isPerm) {
                        // Resync conversation metadata once in case memberUids changed remotely
                        val refreshed = runCatching {
                            convRef.get(Source.SERVER).await().toObject(Conversation::class.java)
                        }.getOrNull()
                        if (refreshed != null) {
                            buildSendBatch(refreshed).commit().await()
                        } else {
                            throw firstErr
                        }
                    } else {
                        throw firstErr
                    }
                }
                if (QuotaGuard.isFirestorePaused) {
                    QuotaGuard.resetFirestore()
                }
                if (dao != null) {
                    withContext(Dispatchers.IO) {
                        dao.upsert(
                            CachedMessageEntity.fromDomain(
                                uid,
                                optimisticMessage.copy(
                                    isPendingSync = false,
                                    syncStatus = SyncStatus.SENT,
                                    failureReason = null,
                                )
                            )
                        )
                    }
                }
            } else {
                val pendingMsg = optimisticMessage
                buildSendBatch(conv).commit().addOnFailureListener { err ->
                    if (QuotaGuard.isQuotaError(err)) QuotaGuard.tripFirestore()
                    if (dao != null) {
                        sharedScope.launch {
                            runCatching {
                                dao.upsert(
                                    CachedMessageEntity.fromDomain(
                                        uid,
                                        pendingMsg.copy(
                                            isPendingSync = false,
                                            syncStatus = SyncStatus.FAILED,
                                            failureReason = QuotaGuard.friendlyFirestoreMessage(
                                                err,
                                                err.localizedMessage ?: "Échec de l'envoi",
                                            ),
                                        )
                                    )
                                )
                            }
                        }
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val friendly = QuotaGuard.friendlyFirestoreMessage(
                e,
                e.localizedMessage ?: "Échec de l'envoi",
            )
            if (dao != null && optimisticMessage != null) {
                runCatching {
                    withContext(Dispatchers.IO) {
                        dao.upsert(
                            CachedMessageEntity.fromDomain(
                                uid,
                                optimisticMessage.copy(
                                    isPendingSync = false,
                                    syncStatus = SyncStatus.FAILED,
                                    failureReason = friendly,
                                )
                            )
                        )
                    }
                }
            }
            handleFirestoreError(e, OperationType.WRITE, "$convPath/messages")
            Result.failure(if (QuotaGuard.isQuotaError(e)) IllegalStateException(friendly, e) else e)
        }
    }

    suspend fun saveAiReplyMessage(
        conversationId: String,
        persona: AiPersona,
        text: String,
        replyTo: ChatMessage? = null,
    ): Result<Unit> {
        val cleanText = text.trim().take(4000)
        if (cleanText.isEmpty()) {
            return Result.failure(IllegalArgumentException("Réponse vide."))
        }
        val convPath = "conversations/$conversationId"
        return try {
            val uid = requireUserId()
            val convRef = db.collection("conversations").document(conversationId)
            val convSnap = convRef.get().await()
            val conv = convSnap.toObject(Conversation::class.java)
                ?: return Result.failure(IllegalStateException("Conversation introuvable."))

            val msgRef = convRef.collection("messages").document()
            val msgPayload = mutableMapOf<String, Any>(
                "conversationId" to conversationId,
                "senderId" to "ai_${persona.id}",
                "senderName" to persona.name.take(80),
                "senderType" to SenderType.AI.name,
                "text" to cleanText,
                "reactions" to emptyMap<String, List<String>>(),
                "readByUids" to listOf(uid),
                "memberUids" to conv.memberUids.ifEmpty { listOf(uid) },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (replyTo != null && replyTo.id.isNotBlank()) {
                msgPayload["replyToMessageId"] = replyTo.id.take(128)
                msgPayload["replyToPreview"] = replyTo.text.ifBlank { "📷 Photo" }.take(160)
                msgPayload["replyToSenderName"] = replyTo.senderName.take(80)
            }
            msgRef.set(msgPayload).await()

            convRef.update(
                mapOf(
                    "lastMessageText" to cleanText.take(300),
                    "lastMessageSenderName" to persona.name.take(80),
                    "lastMessageSenderId" to "ai_${persona.id}",
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "$convPath/messages")
            Result.failure(e)
        }
    }

    suspend fun saveYamiTagReply(conversationId: String, text: String): Result<Unit> {
        val yamiPersona = AiPersonas.all.first()
        return saveAiReplyMessage(conversationId, yamiPersona, text)
    }

    suspend fun toggleReaction(
        conversationId: String,
        messageId: String,
        emoji: String,
    ): Result<Unit> {
        val docPath = "conversations/$conversationId/messages/$messageId"
        return try {
            val uid = requireUserId()
            val msgRef = db.collection("conversations")
                .document(conversationId)
                .collection("messages")
                .document(messageId)
            val snap = msgRef.get().await()
            val message = snap.toObject(ChatMessage::class.java)
                ?: return Result.failure(IllegalStateException("Message introuvable."))

            val updatedReactions = message.reactions.mapValues { it.value.toMutableList() }.toMutableMap()
            val currentReactors = updatedReactions.getOrPut(emoji) { mutableListOf() }
            if (uid in currentReactors) {
                currentReactors.remove(uid)
                if (currentReactors.isEmpty()) {
                    updatedReactions.remove(emoji)
                }
            } else {
                currentReactors.add(uid)
            }

            msgRef.update(
                mapOf(
                    "reactions" to updatedReactions,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(conversationId: String): Result<Unit> {
        val docPath = "conversations/$conversationId"
        return try {
            requireUserId()
            db.collection("conversations").document(conversationId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun isTransientFirestoreError(error: Throwable): Boolean {
        if (QuotaGuard.isFirestorePaused || QuotaGuard.isQuotaError(error)) {
            if (QuotaGuard.isQuotaError(error)) QuotaGuard.tripFirestore()
            return false
        }
        val code = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
            ?.code
        return code == FirebaseFirestoreException.Code.UNAVAILABLE ||
            code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ||
            code == FirebaseFirestoreException.Code.ABORTED
    }

    private fun unwrapAndLogFlowError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String,
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val toLog = firestoreError ?: (error as? Exception)
        if (toLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(toLog, operationType, path)
        }
    }

    companion object {
        private const val PRESENCE_THROTTLE_MS = 120_000L
        private const val PREFETCH_COOLDOWN_MS = 60_000L
        private val sharedScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val sharedFriendRequests = ConcurrentHashMap<String, Flow<*>>()
        private val sharedCurrentUser = ConcurrentHashMap<String, Flow<*>>()
        private val sharedDiscoverableUsers = ConcurrentHashMap<String, Flow<*>>()
        private val sharedConversations = ConcurrentHashMap<String, Flow<*>>()
        private val sharedBlockedUids = ConcurrentHashMap<String, Flow<*>>()
        private val lastPresenceByUid = ConcurrentHashMap<String, Pair<Boolean, Long>>()
        private val lastPrefetchAtByConv = ConcurrentHashMap<String, Long>()

        fun clearSharedListeners() {
            sharedFriendRequests.clear()
            sharedCurrentUser.clear()
            sharedDiscoverableUsers.clear()
            sharedConversations.clear()
            sharedBlockedUids.clear()
            lastPrefetchAtByConv.clear()
        }

        fun shouldPruneRoomMessages(
            isFromCache: Boolean,
            activeIds: List<String>,
            cachedSyncedCount: Int,
        ): Boolean {
            if (isFromCache) {
                if (activeIds.isEmpty()) return false
                if (activeIds.size < cachedSyncedCount) return false
            }
            return true
        }

        fun reconcileMessages(
            remote: List<ChatMessage>,
            outbox: List<ChatMessage>,
            limit: Int,
        ): List<ChatMessage> {
            val mergedByKey = LinkedHashMap<String, ChatMessage>()
            remote.forEach { msg ->
                val key = msg.id.ifBlank { msg.localId }
                if (key.isNotBlank()) {
                    val effectiveStatus = if (msg.isPendingSync) SyncStatus.SENDING else SyncStatus.SENT
                    mergedByKey[key] = msg.copy(
                        localId = key,
                        syncStatus = effectiveStatus,
                        failureReason = null,
                    )
                }
            }
            outbox.forEach { local ->
                val key = local.localId.ifBlank { local.id }
                if (key.isBlank()) return@forEach
                val existingRemote = mergedByKey[key]
                if (existingRemote == null) {
                    mergedByKey[key] = local.copy(
                        id = local.id.ifBlank { key },
                        localId = key,
                    )
                } else if (existingRemote.isPendingSync && local.syncStatus == SyncStatus.FAILED) {
                    mergedByKey[key] = local
                }
            }
            val sorted = mergedByKey.values.sortedWith(
                compareBy<ChatMessage>(
                    { it.createdAt?.toDate()?.time ?: (Long.MAX_VALUE / 2) },
                    { it.localId.ifBlank { it.id } },
                )
            )
            val safeLimit = limit.coerceAtLeast(1)
            return if (sorted.size > safeLimit) {
                sorted.takeLast(safeLimit)
            } else {
                sorted
            }
        }
    }
}
