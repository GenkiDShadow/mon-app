package com.example.data

import com.example.core.ChessEngine
import com.example.core.GameEngine
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.AppSuggestion
import com.example.model.GameStatus
import com.example.model.GameType
import com.example.model.GroupGame
import com.example.model.SuggestionCategory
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class GamesAndAdminRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Connexion requise.")

    // region Multiplayer & Solo Group Mini-Games
    fun observeGroupGames(conversationId: String, userId: String): Flow<List<GroupGame>> = flow {
        val path = "conversations/$conversationId/games"
        emitAll(
            db.collection("conversations")
                .document(conversationId)
                .collection("games")
                .whereArrayContains("memberUids", userId)
                .limit(30)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        GroupGame::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    unwrapAndLogFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun createGroupGame(
        conversationId: String,
        gameType: GameType,
        hostName: String,
        memberUids: List<String>,
        ticTacToeGridSize: Int = 3,
        chessAiElo: Int = 0,
        chessMode: String = if (chessAiElo > 0) "AI_LOCAL" else "PVP",
        chessTimeControlSeconds: Int = 0,
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val cleanHostName = hostName.ifBlank { "Hôte" }.take(80)
            val isSoloAiChess = gameType == GameType.CHESS && chessAiElo > 0
            val isPassAndPlayChess = gameType == GameType.CHESS && chessMode == "PASS_AND_PLAY"
            val players = if (isSoloAiChess) listOf(uid, AI_CHESS_UID) else listOf(uid)
            val playerNames = if (isSoloAiChess) {
                mapOf(
                    uid to cleanHostName,
                    AI_CHESS_UID to "IA Locale ($chessAiElo ELO)",
                )
            } else {
                mapOf(uid to cleanHostName)
            }
            val initialState = when (gameType) {
                GameType.LUDO -> GameEngine.initialLudoJson(players)
                GameType.CHESS -> ChessEngine.initialChessJson(
                    aiElo = if (isSoloAiChess) chessAiElo else 0,
                    mode = chessMode,
                    timeControlSeconds = chessTimeControlSeconds,
                )
                GameType.UNDERCOVER -> GameEngine.initialUndercoverJson(players)
                GameType.TIC_TAC_TOE -> GameEngine.initialTicTacToeJson(ticTacToeGridSize)
                GameType.TRUTH_OR_DARE -> GameEngine.initialTruthOrDareJson()
            }
            val initialStatus = if (isSoloAiChess || isPassAndPlayChess || gameType == GameType.TRUTH_OR_DARE) {
                GameStatus.PLAYING.name
            } else {
                GameStatus.LOBBY.name
            }
            val safeMembers = (memberUids + uid).distinct().take(50)
            val ref = db.collection("conversations")
                .document(conversationId)
                .collection("games")
                .document()
            val payload = mapOf(
                "conversationId" to conversationId,
                "gameType" to gameType.name,
                "status" to initialStatus,
                "hostUid" to uid,
                "memberUids" to safeMembers,
                "playerUids" to players,
                "playerNames" to playerNames,
                "currentTurnIndex" to 0,
                "stateJson" to initialState,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "conversations/$conversationId/games")
            Result.failure(e)
        }
    }

    suspend fun updateGroupGame(
        conversationId: String,
        gameId: String,
        status: GameStatus,
        playerUids: List<String>,
        playerNames: Map<String, String>,
        currentTurnIndex: Int,
        stateJson: String,
        winnerName: String? = null,
        expectedTurnIndex: Int? = null,
        expectedStatus: GameStatus? = null,
    ): Result<Unit> {
        return try {
            requireUserId()
            val ref = db.collection("conversations")
                .document(conversationId)
                .collection("games")
                .document(gameId)
            val updates = mutableMapOf<String, Any>(
                "status" to status.name,
                "playerUids" to playerUids.distinct().take(10),
                "playerNames" to playerNames,
                "currentTurnIndex" to currentTurnIndex.coerceAtLeast(0),
                "stateJson" to stateJson.take(32_000),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (status == GameStatus.FINISHED) {
                updates["winnerName"] = (winnerName?.takeIf { it.isNotBlank() } ?: "Fin").take(80)
            } else {
                updates["winnerName"] = FieldValue.delete()
            }
            if (expectedTurnIndex != null || expectedStatus != null) {
                db.runTransaction { tx ->
                    val snap = tx.get(ref)
                    if (!snap.exists()) {
                        throw IllegalStateException("Cette partie n'existe plus.")
                    }
                    val remoteStatus = snap.getString("status")
                    val remoteTurn = snap.getLong("currentTurnIndex")?.toInt() ?: 0
                    if (expectedStatus != null && remoteStatus != expectedStatus.name) {
                        throw IllegalStateException("Un autre joueur vient de jouer, plateau actualisé.")
                    }
                    if (expectedTurnIndex != null && remoteTurn != expectedTurnIndex) {
                        throw IllegalStateException("Un autre joueur vient de jouer, plateau actualisé.")
                    }
                    tx.update(ref, updates)
                }.await()
            } else {
                ref.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId/games/$gameId")
            Result.failure(e)
        }
    }

    suspend fun deleteGroupGame(conversationId: String, gameId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("conversations")
                .document(conversationId)
                .collection("games")
                .document(gameId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "conversations/$conversationId/games/$gameId")
            Result.failure(e)
        }
    }
    // endregion

    // region App Improvement Suggestions
    fun observeSuggestions(expectedUid: String): Flow<List<AppSuggestion>> = flow {
        val path = "app_suggestions"
        emitAll(
            db.collection(path)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AppSuggestion::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: it.updatedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    unwrapAndLogFlowError(error, OperationType.LIST, path, expectedUid)
                    throw error
                }
        )
    }

    suspend fun submitSuggestion(
        authorName: String,
        title: String,
        description: String,
        category: SuggestionCategory,
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(120)
            val cleanDesc = description.trim().take(2000)
            if (cleanTitle.isEmpty() || cleanDesc.isEmpty()) {
                return Result.failure(IllegalArgumentException("Titre et description requis."))
            }
            val cleanName = authorName.trim().ifBlank { "Utilisateur Yami" }.take(80)
            val ref = db.collection("app_suggestions").document()
            val payload = mutableMapOf<String, Any>(
                "authorUid" to uid,
                "authorName" to cleanName,
                "title" to cleanTitle,
                "description" to cleanDesc,
                "category" to category.name,
                "selectedForUpdate" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            auth.currentUser?.email?.trim()?.take(160)?.takeIf { it.isNotEmpty() }?.let {
                payload["authorEmail"] = it
            }
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "app_suggestions")
            Result.failure(e)
        }
    }

    suspend fun toggleSuggestionSelection(
        suggestionId: String,
        selected: Boolean,
    ): Result<Unit> {
        return try {
            requireUserId()
            db.collection("app_suggestions")
                .document(suggestionId)
                .update(
                    mapOf(
                        "selectedForUpdate" to selected,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "app_suggestions/$suggestionId")
            Result.failure(e)
        }
    }

    suspend fun deleteSuggestion(suggestionId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("app_suggestions")
                .document(suggestionId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "app_suggestions/$suggestionId")
            Result.failure(e)
        }
    }
    // endregion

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
        const val AI_CHESS_UID = "ai_chess_local"
        const val LEGACY_AI_CHESS_UID = "ai_chess_gemini"

        fun isAiChessUid(uid: String?): Boolean =
            uid == AI_CHESS_UID || uid == LEGACY_AI_CHESS_UID
    }
}
