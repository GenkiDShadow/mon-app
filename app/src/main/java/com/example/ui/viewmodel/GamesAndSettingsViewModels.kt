package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ChessEngine
import com.example.core.GameEngine
import com.example.core.ChatBackgroundStyle
import com.example.core.QuotaGuard
import com.example.core.SettingsPreferences
import com.example.core.YamiAccentTheme
import com.example.core.YamiUserSettings
import com.example.data.ChatRepository
import com.example.data.GamesAndAdminRepository
import com.example.model.GameStatus
import com.example.model.GameType
import com.example.model.GroupGame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GroupGamesViewModel(
    private val repo: GamesAndAdminRepository,
    private val conversationId: String,
    private val currentUserId: String,
) : ViewModel() {

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _aiChessThinking = MutableStateFlow(false)
    val aiChessThinking: StateFlow<Boolean> = _aiChessThinking.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val optimisticGames = MutableStateFlow<Map<String, GroupGame>>(emptyMap())
    private val optimisticBaseStates = mutableMapOf<String, String>()
    private val ludoActionsInFlight = mutableSetOf<String>()
    private val chessMovesInFlight = mutableSetOf<String>()
    private var aiChessJob: Job? = null
    private var lastAiMoveSignature: String? = null

    val games: StateFlow<List<GroupGame>> =
        combine(
            repo.observeGroupGames(conversationId, currentUserId)
                .catch { err ->
                    if (isPureCancellation(err)) throw err
                    Log.w("GroupGamesVM", "Observe games error", err)
                    emit(emptyList())
                },
            optimisticGames,
        ) { remoteGames, localOverrides ->
            if (localOverrides.isEmpty()) {
                remoteGames
            } else {
                remoteGames.map { remote ->
                    val local = localOverrides[remote.id] ?: return@map remote
                    when {
                        remote.parsedGameType == GameType.CHESS && local.parsedGameType == GameType.CHESS -> {
                            val remoteState = ChessEngine.parseChess(remote.stateJson)
                            val localState = ChessEngine.parseChess(local.stateJson)
                            val isRemoteRematchFresh =
                                localState.moves.isEmpty() && remoteState.moves.isEmpty() && remote.status == local.status
                            val isRemoteAheadOrSynced =
                                remoteState.moves.size > localState.moves.size ||
                                    (remoteState.moves.size == localState.moves.size && remote.status == local.status)
                            if (isRemoteRematchFresh || isRemoteAheadOrSynced) remote else local
                        }
                        remote.parsedGameType == GameType.LUDO && local.parsedGameType == GameType.LUDO -> {
                            val baseJson = optimisticBaseStates[remote.id]
                            val remoteChangedFromBase = baseJson != null && remote.stateJson != baseJson
                            val remoteSynced = remote.stateJson == local.stateJson && remote.status == local.status
                            if (remoteSynced || remoteChangedFromBase || remote.parsedStatus == GameStatus.FINISHED) {
                                remote
                            } else {
                                local
                            }
                        }
                        else -> remote
                    }
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    fun clearError() { _error.value = null }

    fun createGame(
        type: GameType,
        hostName: String,
        memberUids: List<String>,
        ticTacToeGridSize: Int = 3,
        chessTimeControlSeconds: Int = 0,
    ) {
        viewModelScope.launch {
            _busy.value = true
            repo.createGroupGame(
                conversationId = conversationId,
                gameType = type,
                hostName = hostName,
                memberUids = memberUids,
                ticTacToeGridSize = ticTacToeGridSize,
                chessTimeControlSeconds = chessTimeControlSeconds,
            ).onFailure { _error.value = it.localizedMessage ?: "Impossible de créer la partie." }
            _busy.value = false
        }
    }

    fun createSoloAiChessGame(
        hostName: String,
        memberUids: List<String>,
        eloLevel: Int,
        timeControlSeconds: Int = 0,
    ) {
        val normalizedElo = when {
            eloLevel <= 400 -> 400
            eloLevel <= 1500 -> 1500
            else -> 3500
        }
        viewModelScope.launch {
            _busy.value = true
            repo.createGroupGame(
                conversationId = conversationId,
                gameType = GameType.CHESS,
                hostName = hostName,
                memberUids = memberUids,
                chessAiElo = normalizedElo,
                chessMode = "AI_LOCAL",
                chessTimeControlSeconds = timeControlSeconds,
            ).onFailure {
                _error.value = it.localizedMessage ?: "Impossible de créer la partie contre l'IA locale."
            }
            _busy.value = false
        }
    }

    fun createPassAndPlayChessGame(
        hostName: String,
        memberUids: List<String>,
        timeControlSeconds: Int = 0,
    ) {
        viewModelScope.launch {
            _busy.value = true
            repo.createGroupGame(
                conversationId = conversationId,
                gameType = GameType.CHESS,
                hostName = hostName,
                memberUids = memberUids,
                chessAiElo = 0,
                chessMode = "PASS_AND_PLAY",
                chessTimeControlSeconds = timeControlSeconds,
            ).onFailure {
                _error.value = it.localizedMessage ?: "Impossible de créer la partie Passe-et-Joue."
            }
            _busy.value = false
        }
    }

    fun joinGame(game: GroupGame, userName: String) {
        if (currentUserId in game.playerUids) return
        val maxPlayers = when (game.parsedGameType) {
            GameType.TIC_TAC_TOE, GameType.CHESS -> 2
            GameType.LUDO -> 4
            GameType.UNDERCOVER, GameType.TRUTH_OR_DARE -> 8
        }
        if (game.playerUids.size >= maxPlayers) {
            _error.value = "Cette partie est déjà complète ($maxPlayers joueurs max)."
            return
        }
        val nextPlayers = game.playerUids + currentUserId
        val nextNames = game.playerNames.toMutableMap().apply {
            this[currentUserId] = userName.ifBlank { "Joueur" }.take(80)
        }
        val nextState = when (game.parsedGameType) {
            GameType.LUDO -> GameEngine.initialLudoJson(nextPlayers)
            GameType.UNDERCOVER -> GameEngine.initialUndercoverJson(nextPlayers)
            GameType.TIC_TAC_TOE, GameType.CHESS, GameType.TRUTH_OR_DARE -> game.stateJson
        }
        viewModelScope.launch {
            repo.updateGroupGame(
                conversationId = conversationId,
                gameId = game.id,
                status = if (game.parsedGameType == GameType.TRUTH_OR_DARE) GameStatus.PLAYING else GameStatus.LOBBY,
                playerUids = nextPlayers,
                playerNames = nextNames,
                currentTurnIndex = 0,
                stateJson = nextState,
                expectedStatus = game.parsedStatus,
            ).onFailure { _error.value = it.localizedMessage ?: "Impossible de rejoindre." }
        }
    }

    fun startGame(game: GroupGame) {
        val parsedChess = if (game.parsedGameType == GameType.CHESS) ChessEngine.parseChess(game.stateJson) else null
        val minPlayers = if (game.parsedGameType == GameType.TRUTH_OR_DARE || parsedChess?.isPassAndPlay == true) 1 else 2
        if (game.playerUids.size < minPlayers) {
            _error.value = "Il faut au moins $minPlayers joueurs pour démarrer."
            return
        }
        val initialJson = when (game.parsedGameType) {
            GameType.LUDO -> GameEngine.initialLudoJson(game.playerUids)
            GameType.CHESS -> ChessEngine.initialChessJson(
                aiElo = parsedChess?.aiElo ?: 0,
                mode = parsedChess?.mode ?: "PVP",
                timeControlSeconds = parsedChess?.timeControlSeconds ?: 0,
            )
            GameType.UNDERCOVER -> GameEngine.initialUndercoverJson(game.playerUids)
            GameType.TIC_TAC_TOE -> GameEngine.initialTicTacToeJson(GameEngine.parseTicTacToe(game.stateJson).gridSize)
            GameType.TRUTH_OR_DARE -> game.stateJson
        }
        viewModelScope.launch {
            repo.updateGroupGame(
                conversationId = conversationId,
                gameId = game.id,
                status = GameStatus.PLAYING,
                playerUids = game.playerUids,
                playerNames = game.playerNames,
                currentTurnIndex = 0,
                stateJson = initialJson,
                expectedStatus = game.parsedStatus,
            ).onFailure { _error.value = it.localizedMessage ?: "Impossible de lancer la partie." }
        }
    }

    fun makeChessMove(game: GroupGame, fromSq: Int, toSq: Int, promotion: Char) {
        val liveGame = games.value.firstOrNull { it.id == game.id } ?: game
        val parsed = ChessEngine.parseChess(liveGame.stateJson)
        if (parsed.isFinished()) return
        val canAct = if (parsed.isPassAndPlay) {
            currentUserId in liveGame.playerUids || liveGame.hostUid == currentUserId
        } else {
            val expectedUid = if (parsed.turn == "W") liveGame.playerUids.getOrNull(0) else liveGame.playerUids.getOrNull(1)
            expectedUid == currentUserId
        }
        if (!canAct) return

        val moveLockKey = "${liveGame.id}:${parsed.moves.size}:$fromSq:$toSq"
        if (!chessMovesInFlight.add(moveLockKey)) return

        val (nextState, nextTurnIdx, winner) = ChessEngine.makeMove(
            state = parsed,
            playerUids = liveGame.playerUids,
            playerNames = liveGame.playerNames,
            fromSq = fromSq,
            toSq = toSq,
            promotionChoice = promotion,
            nowMs = System.currentTimeMillis(),
        )
        if (nextState == parsed) {
            chessMovesInFlight.remove(moveLockKey)
            return
        }

        val encoded = ChessEngine.encodeChess(nextState)
        val nextStatus = if (nextState.isFinished()) GameStatus.FINISHED else GameStatus.PLAYING
        val updatedSnapshot = liveGame.copy(
            status = nextStatus.name,
            currentTurnIndex = nextTurnIdx,
            stateJson = encoded,
            winnerName = winner,
        )
        optimisticGames.update { it + (liveGame.id to updatedSnapshot) }

        viewModelScope.launch {
            try {
                repo.updateGroupGame(
                    conversationId = conversationId,
                    gameId = liveGame.id,
                    status = nextStatus,
                    playerUids = liveGame.playerUids,
                    playerNames = liveGame.playerNames,
                    currentTurnIndex = nextTurnIdx,
                    stateJson = encoded,
                    winnerName = winner,
                    expectedTurnIndex = liveGame.currentTurnIndex,
                    expectedStatus = GameStatus.PLAYING,
                ).onSuccess {
                    triggerAiChessIfPending(updatedSnapshot)
                }.onFailure { err ->
                    lastAiMoveSignature = null
                    optimisticGames.update { it - liveGame.id }
                    _error.value = err.localizedMessage ?: "Coup impossible."
                }
            } finally {
                chessMovesInFlight.remove(moveLockKey)
            }
        }
    }

    fun triggerAiChessIfPending(game: GroupGame?) {
        if (game == null) return
        val fromFlow = games.value.firstOrNull { it.id == game.id }
        val liveGame = if (fromFlow != null) {
            val flowMoves = ChessEngine.parseChess(fromFlow.stateJson).moves.size
            val paramMoves = ChessEngine.parseChess(game.stateJson).moves.size
            if (flowMoves > paramMoves) fromFlow else game
        } else {
            game
        }
        if (liveGame.parsedGameType != GameType.CHESS) return
        if (liveGame.parsedStatus != GameStatus.PLAYING) return
        val hasAiPlayer = liveGame.playerUids.any { GamesAndAdminRepository.isAiChessUid(it) }
        if (!hasAiPlayer) return

        val parsed = ChessEngine.parseChess(liveGame.stateJson)
        if (parsed.isFinished()) return
        val turnUid = if (parsed.turn == "W") liveGame.playerUids.getOrNull(0) else liveGame.playerUids.getOrNull(1)
        if (!GamesAndAdminRepository.isAiChessUid(turnUid)) return

        val signature = "${liveGame.id}:${parsed.moves.size}:${parsed.turn}"
        if (lastAiMoveSignature == signature) return
        lastAiMoveSignature = signature

        aiChessJob?.cancel()
        aiChessJob = viewModelScope.launch {
            _aiChessThinking.value = true
            try {
                delay(120L)
                val elo = parsed.aiElo.takeIf { it > 0 } ?: 1500
                val chosenMove = withContext(Dispatchers.Default) {
                    ChessEngine.pickLocalAiMove(parsed, elo)
                }
                if (chosenMove == null) {
                    lastAiMoveSignature = null
                    return@launch
                }

                val (afterAi, nextTurnIdx, winner) = ChessEngine.makeMove(
                    state = parsed,
                    playerUids = liveGame.playerUids,
                    playerNames = liveGame.playerNames,
                    fromSq = chosenMove.from,
                    toSq = chosenMove.to,
                    promotionChoice = chosenMove.promotion?.uppercaseChar() ?: 'Q',
                    nowMs = System.currentTimeMillis(),
                )
                if (afterAi != parsed) {
                    val encoded = ChessEngine.encodeChess(afterAi)
                    val nextStatus = if (afterAi.isFinished()) GameStatus.FINISHED else GameStatus.PLAYING
                    val aiSnapshot = liveGame.copy(
                        status = nextStatus.name,
                        currentTurnIndex = nextTurnIdx,
                        stateJson = encoded,
                        winnerName = winner,
                    )
                    optimisticGames.update { it + (liveGame.id to aiSnapshot) }
                    repo.updateGroupGame(
                        conversationId = conversationId,
                        gameId = liveGame.id,
                        status = nextStatus,
                        playerUids = liveGame.playerUids,
                        playerNames = liveGame.playerNames,
                        currentTurnIndex = nextTurnIdx,
                        stateJson = encoded,
                        winnerName = winner,
                        expectedTurnIndex = liveGame.currentTurnIndex,
                        expectedStatus = GameStatus.PLAYING,
                    ).onFailure { err ->
                        lastAiMoveSignature = null
                        optimisticGames.update { it - liveGame.id }
                        _error.value = err.localizedMessage ?: "Erreur lors du coup de l'IA."
                    }
                } else {
                    lastAiMoveSignature = null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastAiMoveSignature = null
                _error.value = e.localizedMessage ?: "Erreur lors du coup de l'IA."
            } finally {
                _aiChessThinking.value = false
            }
        }
    }

    fun resignChess(game: GroupGame) {
        val parsed = ChessEngine.parseChess(game.stateJson)
        if (parsed.isFinished()) return
        val resigningSide = when {
            parsed.isPassAndPlay -> parsed.turn
            game.playerUids.getOrNull(0) == currentUserId -> "W"
            game.playerUids.getOrNull(1) == currentUserId -> "B"
            else -> return
        }
        val (resignedState, nextTurnIdx, winner) = ChessEngine.resign(
            state = parsed,
            playerUids = game.playerUids,
            playerNames = game.playerNames,
            resigningSide = resigningSide,
        )
        if (resignedState == parsed) return
        aiChessJob?.cancel()
        _aiChessThinking.value = false

        val encoded = ChessEngine.encodeChess(resignedState)
        val snapshot = game.copy(
            status = GameStatus.FINISHED.name,
            currentTurnIndex = nextTurnIdx,
            stateJson = encoded,
            winnerName = winner,
        )
        optimisticGames.update { it + (game.id to snapshot) }
        viewModelScope.launch {
            repo.updateGroupGame(
                conversationId = conversationId,
                gameId = game.id,
                status = GameStatus.FINISHED,
                playerUids = game.playerUids,
                playerNames = game.playerNames,
                currentTurnIndex = nextTurnIdx,
                stateJson = encoded,
                winnerName = winner,
                expectedStatus = GameStatus.PLAYING,
            ).onFailure { err ->
                optimisticGames.update { it - game.id }
                _error.value = err.localizedMessage ?: "Impossible d'abandonner."
            }
        }
    }

    fun timeoutChess(game: GroupGame, timedOutColor: String) {
        val liveGame = games.value.firstOrNull { it.id == game.id } ?: game
        if (liveGame.parsedStatus == GameStatus.FINISHED) return
        val parsed = ChessEngine.parseChess(liveGame.stateJson)
        if (parsed.isFinished() || !parsed.hasClock) return
        if (parsed.turn != timedOutColor) return
        if (ChessEngine.remainingTimeMs(parsed, timedOutColor) > 0L) return

        val (timeoutState, nextTurnIdx, winner) = ChessEngine.timeout(
            state = parsed,
            playerUids = liveGame.playerUids,
            playerNames = liveGame.playerNames,
            timedOutColor = timedOutColor,
        )
        if (timeoutState == parsed) return
        aiChessJob?.cancel()
        _aiChessThinking.value = false

        val encoded = ChessEngine.encodeChess(timeoutState)
        val snapshot = liveGame.copy(
            status = GameStatus.FINISHED.name,
            currentTurnIndex = nextTurnIdx,
            stateJson = encoded,
            winnerName = winner,
        )
        optimisticGames.update { it + (liveGame.id to snapshot) }
        viewModelScope.launch {
            repo.updateGroupGame(
                conversationId = conversationId,
                gameId = liveGame.id,
                status = GameStatus.FINISHED,
                playerUids = liveGame.playerUids,
                playerNames = liveGame.playerNames,
                currentTurnIndex = nextTurnIdx,
                stateJson = encoded,
                winnerName = winner,
                expectedStatus = GameStatus.PLAYING,
            ).onFailure {
                optimisticGames.update { it - liveGame.id }
            }
        }
    }

    fun rematchChess(game: GroupGame) {
        aiChessJob?.cancel()
        _aiChessThinking.value = false
        lastAiMoveSignature = null

        val parsed = ChessEngine.parseChess(game.stateJson)
        val swappedPlayers = if (!parsed.isPassAndPlay && game.playerUids.size >= 2) {
            listOf(game.playerUids[1], game.playerUids[0])
        } else {
            game.playerUids
        }
        val freshJson = ChessEngine.initialChessJson(
            aiElo = parsed.aiElo,
            mode = parsed.mode,
            timeControlSeconds = parsed.timeControlSeconds,
        )
        val snapshot = game.copy(
            status = GameStatus.PLAYING.name,
            playerUids = swappedPlayers,
            currentTurnIndex = 0,
            stateJson = freshJson,
            winnerName = null,
        )
        optimisticGames.update { it + (game.id to snapshot) }

        viewModelScope.launch {
            repo.updateGroupGame(
                conversationId = conversationId,
                gameId = game.id,
                status = GameStatus.PLAYING,
                playerUids = swappedPlayers,
                playerNames = game.playerNames,
                currentTurnIndex = 0,
                stateJson = freshJson,
                winnerName = null,
                expectedStatus = game.parsedStatus,
            ).onSuccess {
                triggerAiChessIfPending(snapshot)
            }.onFailure { err ->
                optimisticGames.update { it - game.id }
                _error.value = err.localizedMessage ?: "Impossible de relancer la partie."
            }
        }
    }

    fun rollLudoDice(game: GroupGame) {
        if (game.id in ludoActionsInFlight) return
        val liveGame = games.value.firstOrNull { it.id == game.id } ?: game
        if (liveGame.currentTurnUid() != currentUserId || liveGame.parsedStatus != GameStatus.PLAYING) return
        val parsed = GameEngine.parseLudo(liveGame.stateJson, liveGame.playerUids)
        if (parsed.hasRolled) return
        val (nextState, nextTurn) = GameEngine.rollLudoDice(
            state = parsed,
            playerUids = liveGame.playerUids,
            playerNames = liveGame.playerNames,
            currentTurnIndex = liveGame.currentTurnIndex,
        )
        if (nextState == parsed) return
        val encoded = GameEngine.encodeLudo(nextState)
        val snapshot = liveGame.copy(
            currentTurnIndex = nextTurn,
            stateJson = encoded,
        )
        ludoActionsInFlight.add(liveGame.id)
        optimisticBaseStates[liveGame.id] = liveGame.stateJson
        optimisticGames.update { it + (liveGame.id to snapshot) }
        viewModelScope.launch {
            try {
                repo.updateGroupGame(
                    conversationId = conversationId,
                    gameId = liveGame.id,
                    status = GameStatus.PLAYING,
                    playerUids = liveGame.playerUids,
                    playerNames = liveGame.playerNames,
                    currentTurnIndex = nextTurn,
                    stateJson = encoded,
                    expectedTurnIndex = liveGame.currentTurnIndex,
                    expectedStatus = GameStatus.PLAYING,
                ).onFailure { err ->
                    optimisticGames.update { it - liveGame.id }
                    optimisticBaseStates.remove(liveGame.id)
                    _error.value = QuotaGuard.friendlyFirestoreMessage(
                        err,
                        err.localizedMessage ?: "Erreur de lancer de dé.",
                    )
                }
            } finally {
                ludoActionsInFlight.remove(liveGame.id)
            }
        }
    }

    fun moveLudoToken(game: GroupGame, tokenIndex: Int) {
        if (game.id in ludoActionsInFlight) return
        val liveGame = games.value.firstOrNull { it.id == game.id } ?: game
        if (liveGame.currentTurnUid() != currentUserId || liveGame.parsedStatus != GameStatus.PLAYING) return
        val parsed = GameEngine.parseLudo(liveGame.stateJson, liveGame.playerUids)
        if (!parsed.hasRolled) return
        val (nextState, nextTurn, winner) = GameEngine.moveLudoToken(
            state = parsed,
            playerUids = liveGame.playerUids,
            playerNames = liveGame.playerNames,
            currentTurnIndex = liveGame.currentTurnIndex,
            tokenIndex = tokenIndex,
        )
        if (nextState == parsed) return
        val encoded = GameEngine.encodeLudo(nextState)
        val nextStatus = if (winner != null) GameStatus.FINISHED else GameStatus.PLAYING
        val snapshot = liveGame.copy(
            status = nextStatus.name,
            currentTurnIndex = nextTurn,
            stateJson = encoded,
            winnerName = winner,
        )
        ludoActionsInFlight.add(liveGame.id)
        optimisticBaseStates[liveGame.id] = liveGame.stateJson
        optimisticGames.update { it + (liveGame.id to snapshot) }
        viewModelScope.launch {
            try {
                repo.updateGroupGame(
                    conversationId = conversationId,
                    gameId = liveGame.id,
                    status = nextStatus,
                    playerUids = liveGame.playerUids,
                    playerNames = liveGame.playerNames,
                    currentTurnIndex = nextTurn,
                    stateJson = encoded,
                    winnerName = winner,
                    expectedTurnIndex = liveGame.currentTurnIndex,
                    expectedStatus = GameStatus.PLAYING,
                ).onFailure { err ->
                    optimisticGames.update { it - liveGame.id }
                    optimisticBaseStates.remove(liveGame.id)
                    _error.value = QuotaGuard.friendlyFirestoreMessage(
                        err,
                        err.localizedMessage ?: "Coup invalide.",
                    )
                }
            } finally {
                ludoActionsInFlight.remove(liveGame.id)
            }
        }
    }

    fun rematchLudo(game: GroupGame) {
        if (game.id in ludoActionsInFlight) return
        val liveGame = games.value.firstOrNull { it.id == game.id } ?: game
        if (liveGame.playerUids.size < 2) {
            _error.value = "Il faut au moins 2 joueurs pour relancer une manche."
            return
        }
        val rotatedPlayers = liveGame.playerUids.drop(1) + liveGame.playerUids.first()
        val freshJson = GameEngine.initialLudoJson(rotatedPlayers)
        val snapshot = liveGame.copy(
            status = GameStatus.PLAYING.name,
            playerUids = rotatedPlayers,
            currentTurnIndex = 0,
            stateJson = freshJson,
            winnerName = null,
        )
        ludoActionsInFlight.add(liveGame.id)
        optimisticBaseStates[liveGame.id] = liveGame.stateJson
        optimisticGames.update { it + (liveGame.id to snapshot) }
        viewModelScope.launch {
            try {
                repo.updateGroupGame(
                    conversationId = conversationId,
                    gameId = liveGame.id,
                    status = GameStatus.PLAYING,
                    playerUids = rotatedPlayers,
                    playerNames = liveGame.playerNames,
                    currentTurnIndex = 0,
                    stateJson = freshJson,
                    winnerName = null,
                    expectedStatus = liveGame.parsedStatus,
                ).onFailure { err ->
                    optimisticGames.update { it - liveGame.id }
                    optimisticBaseStates.remove(liveGame.id)
                    _error.value = QuotaGuard.friendlyFirestoreMessage(
                        err,
                        err.localizedMessage ?: "Impossible de relancer la partie.",
                    )
                }
            } finally {
                ludoActionsInFlight.remove(liveGame.id)
            }
        }
    }

    fun playTicTacToeCell(game: GroupGame, cellIndex: Int) {
        if (game.currentTurnUid() != currentUserId) return
        val parsed = GameEngine.parseTicTacToe(game.stateJson)
        val (nextState, nextTurn, winnerOrDraw) = GameEngine.playTicTacToeCell(
            state = parsed,
            playerUids = game.playerUids,
            playerNames = game.playerNames,
            currentTurnIndex = game.currentTurnIndex,
            cellIndex = cellIndex,
        )
        val finished = nextState.winLine.isNotEmpty() || nextState.board.none { it.isEmpty() }
        viewModelScope.launch {
            repo.updateGroupGame(
                conversationId = conversationId,
                gameId = game.id,
                status = if (finished) GameStatus.FINISHED else GameStatus.PLAYING,
                playerUids = game.playerUids,
                playerNames = game.playerNames,
                currentTurnIndex = nextTurn,
                stateJson = GameEngine.encodeTicTacToe(nextState),
                winnerName = winnerOrDraw,
                expectedTurnIndex = game.currentTurnIndex,
                expectedStatus = GameStatus.PLAYING,
            ).onFailure { _error.value = it.localizedMessage ?: "Coup impossible." }
        }
    }

    fun rematchTicTacToe(game: GroupGame, nextGridSize: Int? = null) {
        val parsed = GameEngine.parseTicTacToe(game.stateJson)
        val size = (nextGridSize ?: parsed.gridSize).coerceIn(3, 5)
        val winLen = if (size <= 3) 3 else 4
        val next = parsed.copy(
            gridSize = size,
            winLength = winLen,
            board = List(size * size) { "" },
            winLine = emptyList(),
            lastEvent = "Nouvelle manche ${size}×${size} ($winLen alignés) !",
        )
        viewModelScope.launch {
            repo.updateGroupGame(
                conversationId = conversationId,
                gameId = game.id,
                status = GameStatus.PLAYING,
                playerUids = game.playerUids,
                playerNames = game.playerNames,
                currentTurnIndex = 0,
                stateJson = GameEngine.encodeTicTacToe(next),
                expectedStatus = game.parsedStatus,
            )
        }
    }

    fun submitUndercoverClue(game: GroupGame, clue: String) {
        val clean = clue.trim().take(40)
        if (clean.isEmpty()) return
        val state = GameEngine.parseUndercover(game.stateJson)
        if (currentUserId in state.eliminatedUids) return
        val nextClues = state.clues.toMutableMap().apply { put(currentUserId, clean) }
        val activePlayers = game.playerUids.filter { it !in state.eliminatedUids }
        val allSubmitted = activePlayers.all { !nextClues[it].isNullOrBlank() }
        val nextPhase = if (allSubmitted) "VOTE" else "DISCUSS"
        val msg = if (allSubmitted) {
            "Tous les indices sont posés ! Passez au vote d'élimination."
        } else {
            "${game.playerNames[currentUserId] ?: "Un joueur"} a donné un indice."
        }
        val updated = state.copy(clues = nextClues, phase = nextPhase, lastEvent = msg)
        viewModelScope.launch {
            repo.updateGroupGame(
                conversationId = conversationId,
                gameId = game.id,
                status = GameStatus.PLAYING,
                playerUids = game.playerUids,
                playerNames = game.playerNames,
                currentTurnIndex = game.currentTurnIndex,
                stateJson = GameEngine.encodeUndercover(updated),
            )
        }
    }

    fun advanceUndercoverToDiscuss(game: GroupGame) {
        val state = GameEngine.parseUndercover(game.stateJson)
        val updated = state.copy(
            phase = "DISCUSS",
            lastEvent = "Manche ${state.round} : chaque joueur propose 1 indice !",
        )
        viewModelScope.launch {
            repo.updateGroupGame(
                conversationId = conversationId,
                gameId = game.id,
                status = GameStatus.PLAYING,
                playerUids = game.playerUids,
                playerNames = game.playerNames,
                currentTurnIndex = 0,
                stateJson = GameEngine.encodeUndercover(updated),
            )
        }
    }

    fun voteUndercover(game: GroupGame, targetUid: String) {
        val state = GameEngine.parseUndercover(game.stateJson)
        if (currentUserId in state.eliminatedUids || targetUid in state.eliminatedUids || targetUid == currentUserId) return
        val nextVotes = state.votes.toMutableMap().apply { put(currentUserId, targetUid) }
        val activePlayers = game.playerUids.filter { it !in state.eliminatedUids }

        if (nextVotes.size < activePlayers.size) {
            val updated = state.copy(
                votes = nextVotes,
                lastEvent = "${nextVotes.size}/${activePlayers.size} votes enregistrés...",
            )
            viewModelScope.launch {
                repo.updateGroupGame(
                    conversationId = conversationId,
                    gameId = game.id,
                    status = GameStatus.PLAYING,
                    playerUids = game.playerUids,
                    playerNames = game.playerNames,
                    currentTurnIndex = game.currentTurnIndex,
                    stateJson = GameEngine.encodeUndercover(updated),
                )
            }
            return
        }

        val tally = nextVotes.values.groupingBy { it }.eachCount()
        val eliminatedUid = tally.maxByOrNull { it.value }?.key ?: targetUid
        val nextEliminated = state.eliminatedUids + eliminatedUid
        val elimName = game.playerNames[eliminatedUid] ?: "Joueur"
        val remaining = game.playerUids.filter { it !in nextEliminated }

        val undercoverCaught = eliminatedUid == state.undercoverUid
        val undercoverWon = !undercoverCaught && remaining.size <= 2

        val (finalPhase, status, winner, eventText) = when {
            undercoverCaught -> Quad(
                "FINISHED",
                GameStatus.FINISHED,
                "Civils",
                "🕵️ $elimName était l'Undercover ! Les Civils gagnent (mot : ${state.civilWord}).",
            )
            undercoverWon -> {
                val ucName = game.playerNames[state.undercoverUid] ?: "L'Undercover"
                Quad(
                    "FINISHED",
                    GameStatus.FINISHED,
                    ucName,
                    "🎭 $elimName était Civil ! $ucName (Undercover) remporte la partie !",
                )
            }
            else -> Quad(
                "DISCUSS",
                GameStatus.PLAYING,
                null,
                "$elimName (Civil) est éliminé ! Manche ${state.round + 1} : nouveaux indices.",
            )
        }

        val updated = state.copy(
            phase = finalPhase,
            eliminatedUids = nextEliminated,
            clues = if (status == GameStatus.PLAYING) emptyMap() else state.clues,
            votes = if (status == GameStatus.PLAYING) emptyMap() else nextVotes,
            round = if (status == GameStatus.PLAYING) state.round + 1 else state.round,
            lastEvent = eventText,
        )
        viewModelScope.launch {
            repo.updateGroupGame(
                conversationId = conversationId,
                gameId = game.id,
                status = status,
                playerUids = game.playerUids,
                playerNames = game.playerNames,
                currentTurnIndex = 0,
                stateJson = GameEngine.encodeUndercover(updated),
                winnerName = winner,
            )
        }
    }

    fun spinTruthOrDareBottle(game: GroupGame) {
        val liveGame = games.value.firstOrNull { it.id == game.id } ?: game
        val inGame = currentUserId in liveGame.playerUids
        if (!inGame && liveGame.hostUid != currentUserId) return
        val state = GameEngine.parseTruthOrDare(liveGame.stateJson)
        if (state.phase != "SPIN") return
        val turnUid = liveGame.currentTurnUid()
        if (turnUid != null && turnUid != currentUserId && liveGame.playerUids.size > 1) return
        val next = GameEngine.spinTruthOrDareBottle(
            state = state,
            playerUids = liveGame.playerUids,
            playerNames = liveGame.playerNames,
            currentTurnIndex = liveGame.currentTurnIndex,
            spinnerUid = currentUserId,
        )
        viewModelScope.launch {
            repo.updateGroupGame(
                conversationId = conversationId,
                gameId = liveGame.id,
                status = GameStatus.PLAYING,
                playerUids = liveGame.playerUids,
                playerNames = liveGame.playerNames,
                currentTurnIndex = liveGame.currentTurnIndex,
                stateJson = GameEngine.encodeTruthOrDare(next),
                expectedTurnIndex = liveGame.currentTurnIndex,
                expectedStatus = GameStatus.PLAYING,
            ).onFailure { _error.value = it.localizedMessage ?: "Impossible de tourner la bouteille." }
        }
    }

    fun submitTruthOrDareOrder(game: GroupGame, choice: String, orderText: String) {
        val liveGame = games.value.firstOrNull { it.id == game.id } ?: game
        val state = GameEngine.parseTruthOrDare(liveGame.stateJson)
        if (state.phase != "ASSIGN") return
        if (state.challengerUid.isNotBlank() &&
            state.challengerUid != currentUserId &&
            liveGame.hostUid != currentUserId &&
            liveGame.playerUids.size > 1
        ) return
        val next = GameEngine.submitTruthOrDareOrder(
            state = state,
            playerNames = liveGame.playerNames,
            choice = choice,
            orderText = orderText,
        )
        if (next == state) return
        viewModelScope.launch {
            repo.updateGroupGame(
                conversationId = conversationId,
                gameId = liveGame.id,
                status = GameStatus.PLAYING,
                playerUids = liveGame.playerUids,
                playerNames = liveGame.playerNames,
                currentTurnIndex = liveGame.currentTurnIndex,
                stateJson = GameEngine.encodeTruthOrDare(next),
                expectedTurnIndex = liveGame.currentTurnIndex,
                expectedStatus = GameStatus.PLAYING,
            ).onFailure { _error.value = it.localizedMessage ?: "Impossible d'envoyer l'ordre." }
        }
    }

    fun pickTruthOrDareChoice(game: GroupGame, choice: String) {
        val turnUid = game.currentTurnUid()
        if (turnUid != null && turnUid != currentUserId && game.playerUids.size > 1) return
        val state = GameEngine.parseTruthOrDare(game.stateJson)
        val next = GameEngine.pickTruthOrDareChoice(
            state = state,
            playerUids = game.playerUids,
            playerNames = game.playerNames,
            currentTurnIndex = game.currentTurnIndex,
            choice = choice,
        )
        viewModelScope.launch {
            repo.updateGroupGame(
                conversationId = conversationId,
                gameId = game.id,
                status = GameStatus.PLAYING,
                playerUids = game.playerUids,
                playerNames = game.playerNames,
                currentTurnIndex = game.currentTurnIndex,
                stateJson = GameEngine.encodeTruthOrDare(next),
            )
        }
    }

    fun completeTruthOrDareTurn(game: GroupGame) {
        val liveGame = games.value.firstOrNull { it.id == game.id } ?: game
        val state = GameEngine.parseTruthOrDare(liveGame.stateJson)
        val turnUid = liveGame.currentTurnUid()
        val canComplete = turnUid == null ||
            turnUid == currentUserId ||
            state.targetUid == currentUserId ||
            state.challengerUid == currentUserId ||
            liveGame.hostUid == currentUserId
        if (!canComplete) return
        val (nextState, nextTurn) = GameEngine.completeTruthOrDareTurn(
            state = state,
            playerUids = liveGame.playerUids,
            playerNames = liveGame.playerNames,
            currentTurnIndex = liveGame.currentTurnIndex,
        )
        viewModelScope.launch {
            repo.updateGroupGame(
                conversationId = conversationId,
                gameId = liveGame.id,
                status = GameStatus.PLAYING,
                playerUids = liveGame.playerUids,
                playerNames = liveGame.playerNames,
                currentTurnIndex = nextTurn,
                stateJson = GameEngine.encodeTruthOrDare(nextState),
                expectedTurnIndex = liveGame.currentTurnIndex,
                expectedStatus = GameStatus.PLAYING,
            )
        }
    }

    fun changeTruthOrDareTheme(game: GroupGame, theme: GameEngine.TruthOrDareTheme) {
        val state = GameEngine.parseTruthOrDare(game.stateJson)
        val next = GameEngine.changeTruthOrDareTheme(state, theme)
        viewModelScope.launch {
            repo.updateGroupGame(
                conversationId = conversationId,
                gameId = game.id,
                status = GameStatus.PLAYING,
                playerUids = game.playerUids,
                playerNames = game.playerNames,
                currentTurnIndex = game.currentTurnIndex,
                stateJson = GameEngine.encodeTruthOrDare(next),
            )
        }
    }

    fun deleteGame(gameId: String) {
        viewModelScope.launch {
            repo.deleteGroupGame(conversationId, gameId)
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}

data class BlockedUserEntry(
    val uid: String,
    val displayName: String,
    val handle: String,
)

class SettingsViewModel(
    private val prefs: SettingsPreferences,
    private val chatRepo: ChatRepository,
    private val currentUserId: String = "",
) : ViewModel() {

    val settings: StateFlow<YamiUserSettings> =
        prefs.settingsFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), YamiUserSettings())

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _cacheBytes = MutableStateFlow(0L)
    val cacheBytes: StateFlow<Long> = _cacheBytes.asStateFlow()

    val blockedProfiles: StateFlow<List<BlockedUserEntry>> =
        if (currentUserId.isBlank()) {
            MutableStateFlow(emptyList())
        } else {
            combine(
                chatRepo.observeBlockedUids(currentUserId)
                    .catch { emit(emptyList()) },
                chatRepo.observeDiscoverableUsers(currentUserId)
                    .catch { emit(emptyList()) },
            ) { blockedUids, directory ->
                val byUid = directory.associateBy { it.uid }
                blockedUids.map { uid ->
                    val entry = byUid[uid]
                    BlockedUserEntry(
                        uid = uid,
                        displayName = entry?.displayName?.takeIf { it.isNotBlank() }
                            ?: "Utilisateur bloqué",
                        handle = entry?.handle?.takeIf { it.isNotBlank() }
                            ?: "#${uid.takeLast(5)}",
                    )
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
        }

    init {
        viewModelScope.launch {
            prefs.ensureDeviceInstallId()
            _cacheBytes.value = prefs.estimateLocalCacheBytes()
        }
    }

    fun unblockUser(targetUid: String) {
        viewModelScope.launch {
            chatRepo.unblockUser(targetUid)
                .onSuccess {
                    _feedbackMessage.value = "Personne retirée de la liste noire."
                }
                .onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Impossible de débloquer."
                }
        }
    }

    fun refreshCacheEstimate() {
        viewModelScope.launch {
            _cacheBytes.value = prefs.estimateLocalCacheBytes()
        }
    }

    fun clearLocalCache() {
        viewModelScope.launch {
            val freed = prefs.clearLocalCache()
            _cacheBytes.value = prefs.estimateLocalCacheBytes()
            _feedbackMessage.value = if (freed > 0L) "Cache vidé (${freed / 1024} Ko libérés)." else "Cache déjà propre."
        }
    }

    fun setAccentTheme(theme: YamiAccentTheme) {
        viewModelScope.launch { prefs.setAccentTheme(theme) }
    }

    fun setChatBackgroundStyle(style: ChatBackgroundStyle) {
        viewModelScope.launch { prefs.setChatBackgroundStyle(style) }
    }

    fun setCallRingtoneEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setCallRingtoneEnabled(enabled) }
    }

    fun setCallVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setCallVibrationEnabled(enabled) }
    }

    fun setBackgroundSyncEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setBackgroundSyncEnabled(enabled) }
    }

    fun setAutoCompressMedia(enabled: Boolean) {
        viewModelScope.launch { prefs.setAutoCompressMedia(enabled) }
    }

    fun setDiscoverableInDirectory(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setDiscoverableInDirectory(enabled)
            chatRepo.updateDiscoverable(enabled)
        }
    }

    fun setShowOnlineStatus(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setShowOnlineStatus(enabled)
            val currentReadReceipts = settings.value.readReceiptsEnabled
            chatRepo.updatePrivacySettings(
                showOnlineStatus = enabled,
                readReceiptsEnabled = currentReadReceipts,
            )
        }
    }

    fun setReadReceiptsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setReadReceiptsEnabled(enabled)
            val currentShowOnline = settings.value.showOnlineStatus
            chatRepo.updatePrivacySettings(
                showOnlineStatus = currentShowOnline,
                readReceiptsEnabled = enabled,
            )
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }
}
