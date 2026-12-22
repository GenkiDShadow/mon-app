package com.example.data

import android.content.Context
import android.net.Uri
import com.example.core.MediaUtils
import com.example.core.OperationType
import com.example.core.StickerShape
import com.example.core.handleFirestoreError
import com.example.model.AiPersonas
import com.example.model.AttachmentType
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.CallType
import com.example.model.Conversation
import com.example.model.FriendStatus
import com.example.model.GroupCallMeshSignal
import com.example.model.IceCandidateRecord
import com.example.model.SekaiComment
import com.example.model.SekaiPost
import com.example.model.SekaiVideoChunk
import com.example.model.SenderType
import com.example.model.StatusViewEntry
import com.example.model.StickerItem
import com.example.model.UserDirectoryEntry
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.tasks.await
import org.webrtc.IceCandidate
import java.util.concurrent.ConcurrentHashMap

class SocialAndCallRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Connexion requise.")

    // region Stickers
    fun observeMyStickers(userId: String): Flow<List<StickerItem>> = flow {
        val path = "users/$userId/stickers"
        emitAll(
            db.collection("users").document(userId).collection("stickers")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StickerItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    unwrapAndLogFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun saveStickerToStock(
        name: String,
        shape: StickerShape,
        imageBase64: String,
        sourceAuthorName: String? = null,
    ): Result<String> {
        val cleanName = name.trim().ifBlank { "Sticker Yami" }.take(40)
        if (imageBase64.isBlank() || imageBase64.length > 180_000) {
            return Result.failure(IllegalArgumentException("Sticker invalide ou trop lourd."))
        }
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("stickers").document()
            val payload = mutableMapOf<String, Any>(
                "ownerUid" to uid,
                "name" to cleanName,
                "shape" to shape.name,
                "imageBase64" to imageBase64,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            sourceAuthorName?.takeIf { it.isNotBlank() }?.let {
                payload["sourceAuthorName"] = it.take(80)
            }
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/stickers")
            Result.failure(e)
        }
    }

    suspend fun deleteSticker(stickerId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("stickers").document(stickerId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/stickers/$stickerId")
            Result.failure(e)
        }
    }
    // endregion

    // region Sekai Public Feed
    fun observeSekaiPosts(userId: String): Flow<List<SekaiPost>> = flow {
        val path = "sekai_posts"
        emitAll(
            db.collection("sekai_posts")
                .whereEqualTo("visibility", "PUBLIC")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SekaiPost::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    unwrapAndLogFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun createSekaiPost(
        author: UserDirectoryEntry,
        text: String,
        attachment: OutgoingAttachment = OutgoingAttachment(),
        mentionedUids: List<String> = emptyList(),
    ): Result<String> {
        val cleanText = text.trim().take(2000)
        val cleanImage = attachment.imageBase64?.takeIf { it.isNotBlank() && it.length <= 350_000 }
        val cleanVideoThumb = attachment.videoThumbnailBase64?.takeIf { it.isNotBlank() && it.length <= 220_000 }
        val cleanSticker = attachment.stickerBase64?.takeIf { it.isNotBlank() && it.length <= 180_000 }

        if (cleanText.isEmpty() && cleanImage == null && cleanVideoThumb == null && cleanSticker == null) {
            return Result.failure(IllegalArgumentException("La publication est vide."))
        }

        val resolvedType = when {
            cleanSticker != null -> AttachmentType.STICKER
            cleanVideoThumb != null -> AttachmentType.VIDEO
            cleanImage != null -> AttachmentType.IMAGE
            else -> AttachmentType.NONE
        }

        return try {
            val uid = requireUserId()
            val ref = db.collection("sekai_posts").document()
            val handle = author.handle.ifBlank { "@yami_${uid.takeLast(4)}" }.take(40)
            val videoChunks = if (resolvedType == AttachmentType.VIDEO) {
                MediaUtils.readVideoBase64Chunks(attachment.localMediaUri)
            } else {
                emptyList()
            }
            if (resolvedType == AttachmentType.VIDEO && videoChunks.isEmpty() && !attachment.localMediaUri.isNullOrBlank()) {
                val len = MediaUtils.inspectUri(
                    auth.app.applicationContext,
                    Uri.parse(attachment.localMediaUri)
                ).sizeBytes
                if (len > MediaUtils.MAX_CLOUD_VIDEO_BYTES) {
                    return Result.failure(
                        IllegalArgumentException("Vidéo trop lourde pour le fil Sekaï (max 8 Mo).")
                    )
                }
            }

            val payload = mutableMapOf<String, Any>(
                "authorUid" to uid,
                "authorName" to author.displayName.ifBlank { "Moi" }.take(80),
                "authorHandle" to handle,
                "text" to cleanText,
                "visibility" to "PUBLIC",
                "attachmentType" to resolvedType.name,
                "likedByUids" to emptyList<String>(),
                "mentionedUids" to mentionedUids.distinct().take(20),
                "commentsCount" to 0,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            author.photoUrl?.takeIf { it.isNotBlank() }?.let {
                payload["authorPhotoUrl"] = it.take(500)
            }
            author.photoBase64?.takeIf { it.isNotBlank() && it.length <= 220_000 }?.let {
                payload["authorPhotoBase64"] = it
            }
            attachment.name?.takeIf { it.isNotBlank() }?.let {
                payload["attachmentName"] = it.take(140)
            }
            attachment.sizeBytes?.let { bytes ->
                payload["attachmentSizeBytes"] = bytes.coerceIn(0L, 52_428_800L)
            }
            cleanImage?.let { payload["imageBase64"] = it }
            cleanVideoThumb?.let { payload["videoThumbnailBase64"] = it }
            if (resolvedType == AttachmentType.VIDEO) {
                attachment.localMediaUri?.takeIf { it.isNotBlank() }?.let {
                    payload["localMediaUri"] = it.take(500)
                }
                payload["videoChunkCount"] = videoChunks.size
            }
            attachment.stickerId?.takeIf { it.isNotBlank() }?.let {
                payload["stickerId"] = it.take(128)
            }
            cleanSticker?.let { payload["stickerBase64"] = it }

            ref.set(payload).await()
            if (videoChunks.isNotEmpty()) {
                try {
                    videoChunks.withIndex().chunked(4).forEach { group ->
                        val batch = db.batch()
                        group.forEach { (index, b64) ->
                            val chunkDoc = ref.collection("video_chunks")
                                .document("chunk_${index.toString().padStart(3, '0')}")
                            batch.set(
                                chunkDoc,
                                mapOf(
                                    "postId" to ref.id,
                                    "authorUid" to uid,
                                    "index" to index,
                                    "dataBase64" to b64,
                                    "visibility" to "PUBLIC",
                                    "createdAt" to FieldValue.serverTimestamp(),
                                )
                            )
                        }
                        batch.commit().await()
                    }
                } catch (chunkErr: Exception) {
                    runCatching { ref.delete().await() }
                    throw chunkErr
                }
            }
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "sekai_posts")
            Result.failure(e)
        }
    }

    suspend fun resolveSekaiPlayableVideoUri(context: Context, post: SekaiPost): Result<Uri> {
        MediaUtils.getExistingCachedSekaiVideo(context, post.id)?.let { cached ->
            return Result.success(Uri.fromFile(cached))
        }
        if (MediaUtils.isLocalVideoReadable(context, post.localMediaUri)) {
            return Result.success(Uri.parse(post.localMediaUri))
        }
        if (post.videoChunkCount <= 0) {
            return Result.failure(
                IllegalStateException(
                    "Vidéo indisponible hors appareil d'origine (max 8 Mo requis pour le partage)."
                )
            )
        }
        return try {
            requireUserId()
            val snap = db.collection("sekai_posts")
                .document(post.id)
                .collection("video_chunks")
                .get()
                .await()
            val orderedChunks = snap.toObjects(SekaiVideoChunk::class.java)
                .sortedBy { it.index }
                .mapNotNull { chunk -> chunk.dataBase64.takeIf { it.isNotBlank() } }
            if (orderedChunks.isEmpty()) {
                return Result.failure(IllegalStateException("Vidéo indisponible (segments manquants)."))
            }
            val file = MediaUtils.writeVideoChunksToCacheFile(context, post.id, orderedChunks)
                ?: return Result.failure(IllegalStateException("Impossible de préparer la lecture vidéo."))
            Result.success(Uri.fromFile(file))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "sekai_posts/${post.id}/video_chunks")
            Result.failure(e)
        }
    }

    suspend fun toggleLikePost(postId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val ref = db.collection("sekai_posts").document(postId)
            val snap = ref.get().await()
            val post = snap.toObject(SekaiPost::class.java)
                ?: return Result.failure(IllegalStateException("Publication introuvable."))
            val likes = post.likedByUids.toMutableList()
            if (uid in likes) likes.removeAll { it == uid } else likes.add(uid)
            ref.update(
                mapOf(
                    "likedByUids" to likes,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "sekai_posts/$postId")
            Result.failure(e)
        }
    }

    suspend fun deleteSekaiPost(postId: String): Result<Unit> {
        return try {
            requireUserId()
            val postRef = db.collection("sekai_posts").document(postId)
            val chunks = runCatching { postRef.collection("video_chunks").get().await() }.getOrNull()
            if (chunks != null && !chunks.isEmpty) {
                val batch = db.batch()
                chunks.documents.forEach { batch.delete(it.reference) }
                runCatching { batch.commit().await() }
            }
            postRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "sekai_posts/$postId")
            Result.failure(e)
        }
    }

    fun observeComments(postId: String, userId: String): Flow<List<SekaiComment>> = flow {
        val path = "sekai_posts/$postId/comments"
        emitAll(
            db.collection("sekai_posts").document(postId).collection("comments")
                .whereEqualTo("visibility", "PUBLIC")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SekaiComment::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt ?: Timestamp(Long.MAX_VALUE / 2, 0) }
                }
                .catch { error ->
                    unwrapAndLogFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun addSekaiComment(
        postId: String,
        authorName: String,
        text: String,
        parentCommentId: String? = null,
        replyToAuthorName: String? = null,
    ): Result<Unit> {
        val cleanText = text.trim().take(1500)
        if (cleanText.isEmpty()) return Result.failure(IllegalArgumentException("Commentaire vide."))
        return try {
            val uid = requireUserId()
            val postRef = db.collection("sekai_posts").document(postId)
            val commentRef = postRef.collection("comments").document()
            val payload = mutableMapOf<String, Any>(
                "postId" to postId,
                "authorUid" to uid,
                "authorName" to authorName.ifBlank { "Moi" }.take(80),
                "authorType" to SenderType.USER.name,
                "text" to cleanText,
                "visibility" to "PUBLIC",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            parentCommentId?.takeIf { it.isNotBlank() }?.let {
                payload["parentCommentId"] = it.take(128)
            }
            replyToAuthorName?.takeIf { it.isNotBlank() }?.let {
                payload["replyToAuthorName"] = it.take(80)
            }
            commentRef.set(payload).await()
            postRef.update(
                mapOf(
                    "commentsCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "sekai_posts/$postId/comments")
            Result.failure(e)
        }
    }
    // endregion

    // region Friends-only Statuses
    fun observeFriendStatuses(userId: String): Flow<List<FriendStatus>> = flow {
        val path = "statuses"
        emitAll(
            db.collection("statuses")
                .whereArrayContains("allowedViewerUids", userId)
                .snapshots()
                .map { snapshot ->
                    val now = System.currentTimeMillis()
                    snapshot.toObjects(
                        FriendStatus::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { it.expiresAtMs > now }
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    unwrapAndLogFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun createFriendStatus(
        author: UserDirectoryEntry,
        text: String,
        backgroundHex: String,
        imageBase64: String? = null,
    ): Result<String> {
        val cleanText = text.trim().take(300)
        val cleanImage = imageBase64?.takeIf { it.isNotBlank() && it.length <= 350_000 }
        if (cleanText.isEmpty() && cleanImage == null) {
            return Result.failure(IllegalArgumentException("Le statut ne peut pas être vide."))
        }
        return try {
            val uid = requireUserId()
            val allowed = (listOf(uid) + author.friendUids).distinct().take(201)
            val ref = db.collection("statuses").document()
            val payload = mutableMapOf<String, Any>(
                "authorUid" to uid,
                "authorName" to author.displayName.ifBlank { "Moi" }.take(80),
                "authorHandle" to author.handle.ifBlank { "@yami_${uid.takeLast(4)}" }.take(40),
                "text" to cleanText,
                "backgroundHex" to backgroundHex.take(20),
                "allowedViewerUids" to allowed,
                "viewerUids" to emptyList<String>(),
                "likedByUids" to emptyList<String>(),
                "expiresAtMs" to (System.currentTimeMillis() + 86_400_000L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            author.photoUrl?.takeIf { it.isNotBlank() }?.let {
                payload["authorPhotoUrl"] = it.take(500)
            }
            author.photoBase64?.takeIf { it.isNotBlank() && it.length <= 220_000 }?.let {
                payload["authorPhotoBase64"] = it
            }
            cleanImage?.let { payload["imageBase64"] = it }
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "statuses")
            Result.failure(e)
        }
    }

    suspend fun markStatusViewed(
        statusId: String,
        viewer: UserDirectoryEntry? = null,
        readReceiptsEnabled: Boolean = true,
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val ref = db.collection("statuses").document(statusId)
            val snap = ref.get().await()
            val status = snap.toObject(FriendStatus::class.java) ?: return Result.success(Unit)
            if (status.authorUid == uid) return Result.success(Unit)
            val alreadyInUids = uid in status.viewerUids
            val alreadyRecorded = status.viewerRecords.containsKey(uid)
            if (alreadyInUids && (!readReceiptsEnabled || alreadyRecorded)) {
                return Result.success(Unit)
            }

            val nextViewers = (status.viewerUids + uid).distinct().take(201)
            val updates = mutableMapOf<String, Any>(
                "viewerUids" to nextViewers,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (readReceiptsEnabled && !alreadyRecorded) {
                val nextRecords = status.viewerRecords.mapValues { (_, entry) ->
                    mapOf(
                        "uid" to entry.uid,
                        "displayName" to entry.displayName,
                        "handle" to entry.handle,
                        "viewedAtMs" to entry.viewedAtMs,
                    )
                }.toMutableMap()
                nextRecords[uid] = mapOf(
                    "uid" to uid,
                    "displayName" to (viewer?.displayName?.ifBlank { "Ami" }?.take(80) ?: "Ami"),
                    "handle" to (viewer?.handle?.ifBlank { "@yami_${uid.takeLast(4)}" }?.take(40) ?: "@yami"),
                    "viewedAtMs" to System.currentTimeMillis(),
                )
                updates["viewerRecords"] = nextRecords
            }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "statuses/$statusId")
            Result.failure(e)
        }
    }

    suspend fun toggleLikeStatus(statusId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val ref = db.collection("statuses").document(statusId)
            val snap = ref.get().await()
            val status = snap.toObject(FriendStatus::class.java)
                ?: return Result.failure(IllegalStateException("Statut introuvable."))
            val nextLikes = status.likedByUids.toMutableList()
            if (uid in nextLikes) nextLikes.removeAll { it == uid } else nextLikes.add(uid)
            ref.update(
                mapOf(
                    "likedByUids" to nextLikes.distinct().take(201),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "statuses/$statusId")
            Result.failure(e)
        }
    }

    suspend fun deleteStatus(statusId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("statuses").document(statusId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "statuses/$statusId")
            Result.failure(e)
        }
    }
    // endregion

    // region WebRTC Calls
    fun observeMyCalls(userId: String): Flow<List<CallSession>> {
        val key = "${System.identityHashCode(db)}|calls|$userId"
        @Suppress("UNCHECKED_CAST")
        return sharedMyCalls.getOrPut(key) {
            val path = "calls"
            db.collection("calls")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CallSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .retryWhen { error, attempt ->
                    unwrapAndLogFlowError(error, OperationType.LIST, path, userId)
                    if (isTransientFirestoreError(error) && attempt < 4) {
                        delay((attempt + 1) * 2_000L)
                        true
                    } else {
                        sharedMyCalls.remove(key)
                        false
                    }
                }
                .shareIn(sharedScope, SharingStarted.WhileSubscribed(5_000L), replay = 1)
        } as Flow<List<CallSession>>
    }

    suspend fun createCall(
        caller: UserDirectoryEntry,
        calleeUid: String,
        calleeName: String,
        calleePhotoUrl: String?,
        conversationId: String,
        callType: CallType,
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val ref = db.collection("calls").document()
            val payload = mutableMapOf<String, Any>(
                "callerUid" to uid,
                "callerName" to caller.displayName.ifBlank { "Moi" }.take(80),
                "calleeUid" to calleeUid.take(128),
                "calleeName" to calleeName.ifBlank { "Contact" }.take(80),
                "conversationId" to conversationId.take(128),
                "callType" to callType.name,
                "status" to CallStatus.RINGING.name,
                "memberUids" to listOf(uid, calleeUid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            caller.photoUrl?.takeIf { it.isNotBlank() }?.let {
                payload["callerPhoto"] = it.take(500)
            }
            calleePhotoUrl?.takeIf { it.isNotBlank() }?.let {
                payload["calleePhoto"] = it.take(500)
            }
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "calls")
            Result.failure(e)
        }
    }

    suspend fun createGroupCall(
        caller: UserDirectoryEntry,
        conversation: Conversation,
        participantNames: Map<String, String>,
        callType: CallType,
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val members = conversation.memberUids.distinct().take(50)
            if (members.size < 2) {
                return Result.failure(IllegalArgumentException("Le groupe doit contenir au moins 2 membres."))
            }
            val groupTitle = conversation.title.ifBlank { "Appel de groupe" }.take(80)
            val safeNames = participantNames.entries.take(50).associate { (k, v) ->
                k.take(128) to v.ifBlank { "Membre" }.take(80)
            }
            val ref = db.collection("calls").document()
            val payload = mutableMapOf<String, Any>(
                "callerUid" to uid,
                "callerName" to caller.displayName.ifBlank { "Moi" }.take(80),
                "calleeUid" to "GROUP",
                "calleeName" to groupTitle,
                "conversationId" to conversation.id.take(128),
                "conversationTitle" to groupTitle,
                "isGroupCall" to true,
                "callType" to callType.name,
                "status" to CallStatus.RINGING.name,
                "memberUids" to members,
                "joinedUids" to listOf(uid),
                "selfMutedUids" to emptyList<String>(),
                "hostMutedUids" to emptyList<String>(),
                "participantNames" to safeNames,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            caller.photoUrl?.takeIf { it.isNotBlank() }?.let {
                payload["callerPhoto"] = it.take(500)
            }
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "calls")
            Result.failure(e)
        }
    }

    suspend fun joinGroupCall(callId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("calls").document(callId).update(
                mapOf(
                    "status" to CallStatus.ACCEPTED.name,
                    "joinedUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
            Result.failure(e)
        }
    }

    suspend fun leaveGroupCall(callId: String, endCallForAll: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            val updates = mutableMapOf<String, Any>(
                "joinedUids" to FieldValue.arrayRemove(uid),
                "selfMutedUids" to FieldValue.arrayRemove(uid),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (endCallForAll) {
                updates["status"] = CallStatus.ENDED.name
            }
            db.collection("calls").document(callId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
            Result.failure(e)
        }
    }

    suspend fun setSelfMicMutedState(callId: String, muted: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("calls").document(callId).update(
                mapOf(
                    "selfMutedUids" to if (muted) FieldValue.arrayUnion(uid) else FieldValue.arrayRemove(uid),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
            Result.failure(e)
        }
    }

    suspend fun setHostMutedUids(callId: String, hostMutedUids: List<String>): Result<Unit> =
        updateCallFields(callId, mapOf("hostMutedUids" to hostMutedUids.distinct().take(50)))

    suspend fun setCallOffer(callId: String, offerSdp: String): Result<Unit> =
        updateCallFields(callId, mapOf("offerSdp" to offerSdp.take(50_000)))

    suspend fun setCallAnswerAndAccept(callId: String, answerSdp: String): Result<Unit> =
        updateCallFields(
            callId,
            mapOf(
                "answerSdp" to answerSdp.take(50_000),
                "status" to CallStatus.ACCEPTED.name,
            )
        )

    suspend fun updateCallStatus(callId: String, status: CallStatus): Result<Unit> =
        updateCallFields(callId, mapOf("status" to status.name))

    private suspend fun updateCallFields(callId: String, fields: Map<String, Any>): Result<Unit> {
        return try {
            requireUserId()
            val updates = fields.toMutableMap()
            updates["updatedAt"] = FieldValue.serverTimestamp()
            db.collection("calls").document(callId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
            Result.failure(e)
        }
    }

    suspend fun sendMeshSignal(
        callId: String,
        toUid: String,
        signalType: String,
        payload: String,
        memberUids: List<String>,
        sdpMid: String? = null,
        sdpMLineIndex: Int? = null,
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val body = mutableMapOf<String, Any>(
                "fromUid" to uid,
                "toUid" to toUid.take(128),
                "signalType" to signalType,
                "payload" to payload.take(50_000),
                "memberUids" to memberUids.take(50),
                "createdAt" to FieldValue.serverTimestamp(),
            )
            if (sdpMid != null) body["sdpMid"] = sdpMid.take(64)
            if (sdpMLineIndex != null) body["sdpMLineIndex"] = sdpMLineIndex.coerceAtLeast(0)
            db.collection("calls").document(callId).collection("meshSignals").document()
                .set(body).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "calls/$callId/meshSignals")
            Result.failure(e)
        }
    }

    fun observeMeshSignals(callId: String, userId: String): Flow<List<GroupCallMeshSignal>> = flow {
        val path = "calls/$callId/meshSignals"
        emitAll(
            db.collection("calls").document(callId).collection("meshSignals")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        GroupCallMeshSignal::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { it.toUid == userId }
                }
                .catch { error ->
                    unwrapAndLogFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun addIceCandidate(
        callId: String,
        isCaller: Boolean,
        memberUids: List<String>,
        candidate: IceCandidate,
    ): Result<Unit> {
        val subCollection = if (isCaller) "callerCandidates" else "calleeCandidates"
        return try {
            requireUserId()
            val payload = mapOf(
                "sdpMid" to (candidate.sdpMid ?: "").take(64),
                "sdpMLineIndex" to candidate.sdpMLineIndex.coerceAtLeast(0),
                "candidate" to candidate.sdp.take(2000),
                "memberUids" to memberUids.take(2),
                "createdAt" to FieldValue.serverTimestamp(),
            )
            db.collection("calls").document(callId).collection(subCollection).document()
                .set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "calls/$callId/$subCollection")
            Result.failure(e)
        }
    }

    fun observeRemoteIceCandidates(
        callId: String,
        userId: String,
        listenCallerCandidates: Boolean,
    ): Flow<List<IceCandidateRecord>> = flow {
        val subCollection = if (listenCallerCandidates) "callerCandidates" else "calleeCandidates"
        val path = "calls/$callId/$subCollection"
        emitAll(
            db.collection("calls").document(callId).collection(subCollection)
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        IceCandidateRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    unwrapAndLogFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }
    // endregion

    private fun isTransientFirestoreError(error: Throwable): Boolean {
        if (com.example.core.QuotaGuard.isFirestorePaused || com.example.core.QuotaGuard.isQuotaError(error)) {
            if (com.example.core.QuotaGuard.isQuotaError(error)) {
                com.example.core.QuotaGuard.tripFirestore()
            }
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
        private val sharedScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val sharedMyCalls = ConcurrentHashMap<String, Flow<*>>()

        fun clearSharedListeners() {
            sharedMyCalls.clear()
        }
    }
}
