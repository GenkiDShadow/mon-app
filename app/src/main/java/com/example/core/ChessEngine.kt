package com.example.core

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

data class ChessMove(
    val from: Int,
    val to: Int,
    val promotion: Char? = null,
    val isCastleKing: Boolean = false,
    val isCastleQueen: Boolean = false,
    val isEnPassant: Boolean = false,
)

data class ChessState(
    val board: String = ChessEngine.INITIAL_BOARD,
    val turn: String = "W",
    val castling: String = "KQkq",
    val enPassant: Int = -1,
    val moves: List<String> = emptyList(),
    val capturedByWhite: String = "",
    val capturedByBlack: String = "",
    val lastFrom: Int = -1,
    val lastTo: Int = -1,
    val inCheck: Boolean = false,
    val result: String = "", // "", "WHITE", "BLACK", "DRAW"
    val resultReason: String = "",
    val lastEvent: String = "Aux Blancs de jouer",
    val aiElo: Int = 0, // 0 = PvP / Pass-and-Play, 400 / 1500 / 3500 = Solo vs IA Locale
    val mode: String = if (aiElo > 0) "AI_LOCAL" else "PVP", // "PVP", "PASS_AND_PLAY", "AI_LOCAL"
    val halfMoveClock: Int = 0,
    val positionHistory: List<String> = emptyList(),
    val timeControlSeconds: Int = 0, // 0 = Illimité; e.g. 60, 180, 300, 600, 900
    val whiteTimeMs: Long = timeControlSeconds.coerceAtLeast(0) * 1000L,
    val blackTimeMs: Long = timeControlSeconds.coerceAtLeast(0) * 1000L,
    val lastMoveTimestampMs: Long = 0L,
) {
    val isPassAndPlay: Boolean get() = mode == "PASS_AND_PLAY"
    val isLocalAi: Boolean get() = mode == "AI_LOCAL" || aiElo > 0
    val hasClock: Boolean get() = timeControlSeconds > 0

    fun pieceAt(sq: Int): Char = board.getOrNull(sq) ?: '.'
    fun isFinished(): Boolean = result.isNotBlank()
}

object ChessEngine {
    const val INITIAL_BOARD =
        "rnbqkbnr" +
        "pppppppp" +
        "........" +
        "........" +
        "........" +
        "........" +
        "PPPPPPPP" +
        "RNBQKBNR"

    private const val MATE_SCORE = 100_000

    val TIME_CONTROL_PRESETS = listOf(0, 60, 180, 300, 600, 900)

    fun initialChessJson(
        aiElo: Int = 0,
        mode: String = if (aiElo > 0) "AI_LOCAL" else "PVP",
        timeControlSeconds: Int = 0,
    ): String {
        val safeSeconds = timeControlSeconds.coerceIn(0, 3600)
        val initialMs = safeSeconds * 1000L
        val resolvedMode = if (aiElo > 0) "AI_LOCAL" else mode
        val clockSuffix = if (safeSeconds > 0) " • ${safeSeconds / 60} min" else ""
        val event = when (resolvedMode) {
            "AI_LOCAL" -> "Aux Blancs de jouer • IA Locale ($aiElo ELO)$clockSuffix"
            "PASS_AND_PLAY" -> "Aux Blancs de jouer • Passe-et-Joue$clockSuffix"
            else -> "Aux Blancs de jouer$clockSuffix"
        }
        val initialKey = positionKey(INITIAL_BOARD, "W", "KQkq", -1)
        return encodeChess(
            ChessState(
                aiElo = aiElo,
                mode = resolvedMode,
                lastEvent = event,
                positionHistory = listOf(initialKey),
                timeControlSeconds = safeSeconds,
                whiteTimeMs = initialMs,
                blackTimeMs = initialMs,
                lastMoveTimestampMs = 0L,
            )
        )
    }

    fun parseChess(json: String): ChessState {
        return try {
            val obj = JSONObject(json)
            val rawBoard = obj.optString("board", INITIAL_BOARD)
            val board = if (rawBoard.length == 64) rawBoard else INITIAL_BOARD
            val movesArr = obj.optJSONArray("moves") ?: JSONArray()
            val moves = List(movesArr.length()) { i -> movesArr.optString(i) }.filter { it.isNotBlank() }
            val posArr = obj.optJSONArray("positionHistory")
            val posHistory = if (posArr != null) {
                List(posArr.length()) { i -> posArr.optString(i) }.filter { it.isNotBlank() }
            } else {
                emptyList()
            }
            val aiElo = obj.optInt("aiElo", 0)
            val rawMode = obj.optString("mode", "")
            val mode = when {
                rawMode in setOf("PVP", "PASS_AND_PLAY", "AI_LOCAL") -> rawMode
                aiElo > 0 -> "AI_LOCAL"
                else -> "PVP"
            }
            val timeControlSeconds = obj.optInt("timeControlSeconds", 0).coerceIn(0, 3600)
            val defaultTimeMs = timeControlSeconds * 1000L
            ChessState(
                board = board,
                turn = obj.optString("turn", "W"),
                castling = obj.optString("castling", "KQkq"),
                enPassant = obj.optInt("enPassant", -1),
                moves = moves,
                capturedByWhite = obj.optString("capturedByWhite", ""),
                capturedByBlack = obj.optString("capturedByBlack", ""),
                lastFrom = obj.optInt("lastFrom", -1),
                lastTo = obj.optInt("lastTo", -1),
                inCheck = obj.optBoolean("inCheck", false),
                result = obj.optString("result", ""),
                resultReason = obj.optString("resultReason", ""),
                lastEvent = obj.optString("lastEvent", "Aux Blancs de jouer"),
                aiElo = aiElo,
                mode = mode,
                halfMoveClock = obj.optInt("halfMoveClock", 0),
                positionHistory = posHistory,
                timeControlSeconds = timeControlSeconds,
                whiteTimeMs = obj.optLong("whiteTimeMs", defaultTimeMs).coerceAtLeast(0L),
                blackTimeMs = obj.optLong("blackTimeMs", defaultTimeMs).coerceAtLeast(0L),
                lastMoveTimestampMs = obj.optLong("lastMoveTimestampMs", 0L).coerceAtLeast(0L),
            )
        } catch (_: Exception) {
            ChessState()
        }
    }

    fun encodeChess(state: ChessState): String {
        return JSONObject().apply {
            put("board", state.board)
            put("turn", state.turn)
            put("castling", state.castling)
            put("enPassant", state.enPassant)
            put("moves", JSONArray(state.moves))
            put("capturedByWhite", state.capturedByWhite)
            put("capturedByBlack", state.capturedByBlack)
            put("lastFrom", state.lastFrom)
            put("lastTo", state.lastTo)
            put("inCheck", state.inCheck)
            put("result", state.result)
            put("resultReason", state.resultReason)
            put("lastEvent", state.lastEvent)
            put("aiElo", state.aiElo)
            put("mode", state.mode)
            put("halfMoveClock", state.halfMoveClock)
            put("positionHistory", JSONArray(state.positionHistory.takeLast(120)))
            put("timeControlSeconds", state.timeControlSeconds)
            put("whiteTimeMs", state.whiteTimeMs.coerceAtLeast(0L))
            put("blackTimeMs", state.blackTimeMs.coerceAtLeast(0L))
            put("lastMoveTimestampMs", state.lastMoveTimestampMs.coerceAtLeast(0L))
        }.toString()
    }

    fun remainingTimeMs(
        state: ChessState,
        color: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Long {
        if (!state.hasClock) return 0L
        val base = if (color == "W") state.whiteTimeMs else state.blackTimeMs
        if (state.isFinished() || state.turn != color || state.lastMoveTimestampMs <= 0L) {
            return base.coerceAtLeast(0L)
        }
        val elapsed = (nowMs - state.lastMoveTimestampMs).coerceAtLeast(0L)
        return (base - elapsed).coerceAtLeast(0L)
    }

    fun formatClockMs(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val totalSeconds = clamped / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return if (clamped < 20_000L) {
            val tenths = (clamped % 1000L) / 100L
            "%d:%02d.%d".format(minutes, seconds, tenths)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }

    fun isWhitePiece(c: Char): Boolean = c in 'A'..'Z'
    fun isBlackPiece(c: Char): Boolean = c in 'a'..'z'
    fun isOwnPiece(c: Char, whiteTurn: Boolean): Boolean =
        if (whiteTurn) isWhitePiece(c) else isBlackPiece(c)

    fun isEnemyPiece(c: Char, whiteTurn: Boolean): Boolean =
        if (whiteTurn) isBlackPiece(c) else isWhitePiece(c)

    fun squareName(sq: Int): String {
        val file = 'a' + (sq % 8)
        val rank = 8 - (sq / 8)
        return "$file$rank"
    }

    fun toUci(move: ChessMove): String {
        val promo = move.promotion?.lowercaseChar()?.toString() ?: ""
        return squareName(move.from) + squareName(move.to) + promo
    }

    fun toFen(state: ChessState): String {
        val ranks = (0..7).joinToString("/") { row ->
            val sb = StringBuilder()
            var empty = 0
            for (col in 0..7) {
                val ch = state.pieceAt(row * 8 + col)
                if (ch == '.') {
                    empty++
                } else {
                    if (empty > 0) {
                        sb.append(empty)
                        empty = 0
                    }
                    sb.append(ch)
                }
            }
            if (empty > 0) sb.append(empty)
            sb.toString()
        }
        val active = if (state.turn == "W") "w" else "b"
        val castling = state.castling.ifBlank { "-" }
        val ep = if (state.enPassant in 0..63) squareName(state.enPassant) else "-"
        val fullMove = (state.moves.size / 2) + 1
        return "$ranks $active $castling $ep ${state.halfMoveClock} $fullMove"
    }

    fun legalMovesUci(state: ChessState): List<String> =
        allLegalMoves(state, state.turn == "W").map { toUci(it) }

    fun findLegalMoveByUci(state: ChessState, rawUci: String): ChessMove? {
        val clean = rawUci.trim().lowercase().replace("-", "").replace(" ", "")
        if (clean.length < 4) return null
        val legal = allLegalMoves(state, state.turn == "W")
        legal.firstOrNull { toUci(it) == clean }?.let { return it }
        val prefix = clean.take(4)
        return legal.firstOrNull { toUci(it).take(4) == prefix }
    }

    /**
     * Fast local Alpha-Beta chess engine (zero network calls) tuned for 400 / 1500 / 3500 ELO.
     */
    fun pickLocalAiMove(state: ChessState, elo: Int): ChessMove? {
        val whiteTurn = state.turn == "W"
        val legal = allLegalMoves(state, whiteTurn)
        if (legal.isEmpty()) return null
        if (legal.size == 1) return legal.first()

        val boardArr = state.board.toCharArray()
        val orderedRoot = orderMoves(boardArr, legal)

        // Immediate checkmate in 1 at all ELOs >= 1000 (and 70% chance at 400)
        for (move in orderedRoot) {
            val nextBoard = applyMoveToBoard(boardArr.copyOf(), move)
            val probe = ChessState(
                board = String(nextBoard),
                turn = if (whiteTurn) "B" else "W",
                castling = updateCastlingRights(state.castling, move.from, move.to, boardArr[move.from]),
                enPassant = computeEnPassant(boardArr[move.from], move),
            )
            if (isKingInCheck(nextBoard, !whiteTurn) && allLegalMoves(probe, !whiteTurn).isEmpty()) {
                return move
            }
        }

        if (elo <= 400) {
            val scored = orderedRoot.map { move ->
                val undo = makeFastMove(boardArr, move, state.castling, state.enPassant)
                val eval = -evaluateBoard(boardArr, !whiteTurn)
                undoFastMove(boardArr, move, undo)
                move to eval
            }.sortedByDescending { it.second }
            val topPool = scored.take(minOf(4, scored.size))
            return topPool.random().first
        }

        val totalPieces = boardArr.count { it != '.' }
        val depth = when {
            elo >= 3500 && totalPieces <= 12 -> 4
            elo >= 3500 -> 3
            else -> 2 // 1500 ELO
        }

        val startTimeNs = System.nanoTime()
        val maxDurationNs = if (elo >= 3500) 450_000_000L else 180_000_000L

        var bestMove = orderedRoot.first()
        var bestScore = Int.MIN_VALUE + 1
        var alpha = -MATE_SCORE * 2
        val beta = MATE_SCORE * 2

        for (move in orderedRoot) {
            val undo = makeFastMove(boardArr, move, state.castling, state.enPassant)
            val score = -negamax(
                board = boardArr,
                depth = depth - 1,
                ply = 1,
                alpha = -beta,
                beta = -alpha,
                whiteToMove = !whiteTurn,
                castling = undo.nextCastling,
                enPassant = undo.nextEnPassant,
                startTimeNs = startTimeNs,
                maxDurationNs = maxDurationNs,
            )
            undoFastMove(boardArr, move, undo)
            if (score > bestScore) {
                bestScore = score
                bestMove = move
            }
            if (score > alpha) {
                alpha = score
            }
            if (System.nanoTime() - startTimeNs > maxDurationNs) break
        }
        return bestMove
    }

    fun pickHeuristicMove(state: ChessState, elo: Int): ChessMove? = pickLocalAiMove(state, elo)

    fun pieceSymbol(piece: Char): String = when (piece) {
        'K' -> "♔"
        'Q' -> "♕"
        'R' -> "♖"
        'B' -> "♗"
        'N' -> "♘"
        'P' -> "♙"
        'k' -> "♚"
        'q' -> "♛"
        'r' -> "♜"
        'b' -> "♝"
        'n' -> "♞"
        'p' -> "♟"
        else -> ""
    }

    fun filledPieceGlyph(piece: Char): String = when (piece.lowercaseChar()) {
        'k' -> "♚"
        'q' -> "♛"
        'r' -> "♜"
        'b' -> "♝"
        'n' -> "♞"
        'p' -> "♟"
        else -> ""
    }

    fun materialAdvantage(state: ChessState): Int {
        fun valueOf(c: Char): Int = when (c.uppercaseChar()) {
            'P' -> 1
            'N', 'B' -> 3
            'R' -> 5
            'Q' -> 9
            else -> 0
        }
        var whiteScore = 0
        var blackScore = 0
        state.board.forEach { ch ->
            if (isWhitePiece(ch)) whiteScore += valueOf(ch)
            else if (isBlackPiece(ch)) blackScore += valueOf(ch)
        }
        return whiteScore - blackScore
    }

    fun legalMovesFrom(state: ChessState, fromSq: Int): List<ChessMove> {
        if (state.isFinished() || fromSq !in 0..63) return emptyList()
        val whiteTurn = state.turn == "W"
        val piece = state.pieceAt(fromSq)
        if (!isOwnPiece(piece, whiteTurn)) return emptyList()
        return generatePseudoMovesForSquare(state, fromSq, whiteTurn).filter { move ->
            val after = applyMoveToBoard(state.board.toCharArray(), move)
            !isKingInCheck(after, whiteTurn)
        }
    }

    fun allLegalMoves(state: ChessState, whiteTurn: Boolean): List<ChessMove> {
        val list = mutableListOf<ChessMove>()
        for (sq in 0..63) {
            val piece = state.pieceAt(sq)
            if (isOwnPiece(piece, whiteTurn)) {
                generatePseudoMovesForSquare(state, sq, whiteTurn).forEach { move ->
                    val after = applyMoveToBoard(state.board.toCharArray(), move)
                    if (!isKingInCheck(after, whiteTurn)) {
                        list.add(move)
                    }
                }
            }
        }
        return list
    }

    fun makeMove(
        state: ChessState,
        playerUids: List<String>,
        playerNames: Map<String, String>,
        fromSq: Int,
        toSq: Int,
        promotionChoice: Char = 'Q',
        nowMs: Long = System.currentTimeMillis(),
    ): Triple<ChessState, Int, String?> {
        if (state.isFinished()) {
            return Triple(state, if (state.turn == "W") 0 else 1, null)
        }
        if (!state.isPassAndPlay && playerUids.size < 2) {
            return Triple(state, if (state.turn == "W") 0 else 1, null)
        }
        val whiteTurn = state.turn == "W"
        var nextWhiteTimeMs = state.whiteTimeMs
        var nextBlackTimeMs = state.blackTimeMs
        if (state.hasClock && state.lastMoveTimestampMs > 0L) {
            val elapsed = (nowMs - state.lastMoveTimestampMs).coerceAtLeast(0L)
            if (whiteTurn) {
                nextWhiteTimeMs = (state.whiteTimeMs - elapsed).coerceAtLeast(0L)
                if (nextWhiteTimeMs <= 0L) {
                    return timeout(state, playerUids, playerNames, "W")
                }
            } else {
                nextBlackTimeMs = (state.blackTimeMs - elapsed).coerceAtLeast(0L)
                if (nextBlackTimeMs <= 0L) {
                    return timeout(state, playerUids, playerNames, "B")
                }
            }
        }
        val candidates = legalMovesFrom(state, fromSq).filter { it.to == toSq }
        if (candidates.isEmpty()) {
            return Triple(state, if (whiteTurn) 0 else 1, null)
        }
        val move = candidates.firstOrNull {
            it.promotion == null || it.promotion.uppercaseChar() == promotionChoice.uppercaseChar()
        } ?: candidates.first()

        val movingPiece = state.pieceAt(move.from)
        val directTarget = state.pieceAt(move.to)
        val capturedChar = when {
            move.isEnPassant -> if (whiteTurn) 'p' else 'P'
            directTarget != '.' -> directTarget
            else -> null
        }

        val nextBoardArr = applyMoveToBoard(state.board.toCharArray(), move)
        val nextBoardStr = String(nextBoardArr)
        val nextCastling = updateCastlingRights(state.castling, move.from, move.to, movingPiece)
        val nextEnPassant = computeEnPassant(movingPiece, move)

        val nextCapWhite = if (whiteTurn && capturedChar != null) state.capturedByWhite + capturedChar else state.capturedByWhite
        val nextCapBlack = if (!whiteTurn && capturedChar != null) state.capturedByBlack + capturedChar else state.capturedByBlack

        val nextHalfMove = if (movingPiece.uppercaseChar() == 'P' || capturedChar != null) 0 else state.halfMoveClock + 1
        val oppWhite = !whiteTurn
        val oppTurnStr = if (oppWhite) "W" else "B"
        val nextPosKey = positionKey(nextBoardStr, oppTurnStr, nextCastling, nextEnPassant)
        val nextPosHistory = (state.positionHistory + nextPosKey).takeLast(120)
        val isThreefoldRepetition = nextPosHistory.count { it == nextPosKey } >= 3

        val oppInCheck = isKingInCheck(nextBoardArr, oppWhite)
        val probeState = state.copy(
            board = nextBoardStr,
            turn = oppTurnStr,
            castling = nextCastling,
            enPassant = nextEnPassant,
            result = "",
        )
        val oppLegalMoves = allLegalMoves(probeState, oppWhite)

        val whiteDisplayName = sideDisplayName(state, playerUids, playerNames, isWhiteSide = true)
        val blackDisplayName = sideDisplayName(state, playerUids, playerNames, isWhiteSide = false)
        val moverDisplay = if (whiteTurn) whiteDisplayName else blackDisplayName
        val nextDisplay = if (oppWhite) whiteDisplayName else blackDisplayName

        val result: String
        val resultReason: String
        val winnerName: String?
        val eventText: String
        val suffix: String

        when {
            oppLegalMoves.isEmpty() && oppInCheck -> {
                result = if (whiteTurn) "WHITE" else "BLACK"
                resultReason = "Échec et mat"
                winnerName = moverDisplay
                suffix = "#"
                eventText = "Échec et mat ! $winnerName remporte la partie"
            }
            oppLegalMoves.isEmpty() -> {
                result = "DRAW"
                resultReason = "Pat (aucun coup légal)"
                winnerName = "Match nul"
                suffix = ""
                eventText = "Pat — Match nul"
            }
            hasInsufficientMaterial(nextBoardStr) -> {
                result = "DRAW"
                resultReason = "Matériel insuffisant"
                winnerName = "Match nul"
                suffix = if (oppInCheck) "+" else ""
                eventText = "Matériel insuffisant — Match nul"
            }
            isThreefoldRepetition -> {
                result = "DRAW"
                resultReason = "Triple répétition"
                winnerName = "Match nul"
                suffix = if (oppInCheck) "+" else ""
                eventText = "Triple répétition — Match nul"
            }
            nextHalfMove >= 100 -> {
                result = "DRAW"
                resultReason = "Règle des 50 coups"
                winnerName = "Match nul"
                suffix = if (oppInCheck) "+" else ""
                eventText = "Règle des 50 coups — Match nul"
            }
            else -> {
                result = ""
                resultReason = ""
                winnerName = null
                suffix = if (oppInCheck) "+" else ""
                eventText = if (oppInCheck) "Échec ! À $nextDisplay" else "Au tour de $nextDisplay"
            }
        }

        val san = buildSan(movingPiece, move, capturedChar != null, suffix)
        val nextState = ChessState(
            board = nextBoardStr,
            turn = oppTurnStr,
            castling = nextCastling,
            enPassant = nextEnPassant,
            moves = state.moves + san,
            capturedByWhite = nextCapWhite,
            capturedByBlack = nextCapBlack,
            lastFrom = move.from,
            lastTo = move.to,
            inCheck = oppInCheck,
            result = result,
            resultReason = resultReason,
            lastEvent = eventText,
            aiElo = state.aiElo,
            mode = state.mode,
            halfMoveClock = nextHalfMove,
            positionHistory = nextPosHistory,
            timeControlSeconds = state.timeControlSeconds,
            whiteTimeMs = nextWhiteTimeMs,
            blackTimeMs = nextBlackTimeMs,
            lastMoveTimestampMs = if (state.hasClock && result.isBlank()) nowMs else 0L,
        )
        val nextTurnIdx = if (state.isPassAndPlay) 0 else if (oppWhite) 0 else 1
        return Triple(nextState, nextTurnIdx, winnerName)
    }

    fun timeout(
        state: ChessState,
        playerUids: List<String>,
        playerNames: Map<String, String>,
        timedOutColor: String,
    ): Triple<ChessState, Int, String?> {
        if (state.isFinished() || !state.hasClock) return Triple(state, 0, null)
        val whiteTimedOut = timedOutColor == "W"
        val winnerResult = if (whiteTimedOut) "BLACK" else "WHITE"
        val whiteName = sideDisplayName(state, playerUids, playerNames, isWhiteSide = true)
        val blackName = sideDisplayName(state, playerUids, playerNames, isWhiteSide = false)
        val winnerName = if (whiteTimedOut) blackName else whiteName
        val loserName = if (whiteTimedOut) whiteName else blackName
        val nextState = state.copy(
            result = winnerResult,
            resultReason = "Temps écoulé",
            lastEvent = "$loserName a perdu au temps • $winnerName gagne",
            whiteTimeMs = if (whiteTimedOut) 0L else state.whiteTimeMs,
            blackTimeMs = if (whiteTimedOut) state.blackTimeMs else 0L,
            lastMoveTimestampMs = 0L,
        )
        return Triple(nextState, 0, winnerName)
    }

    fun resign(
        state: ChessState,
        playerUids: List<String>,
        playerNames: Map<String, String>,
        resigningSide: String? = null, // "W" or "B"
    ): Triple<ChessState, Int, String?> {
        if (state.isFinished()) return Triple(state, 0, null)
        val side = when (resigningSide) {
            "W", "B" -> resigningSide
            else -> state.turn
        }
        val winnerIsWhite = side == "B"
        val winnerResult = if (winnerIsWhite) "WHITE" else "BLACK"
        val whiteName = sideDisplayName(state, playerUids, playerNames, isWhiteSide = true)
        val blackName = sideDisplayName(state, playerUids, playerNames, isWhiteSide = false)
        val winnerName = if (winnerIsWhite) whiteName else blackName
        val loserName = if (winnerIsWhite) blackName else whiteName

        val nextState = state.copy(
            result = winnerResult,
            resultReason = "Abandon",
            lastEvent = "$loserName abandonne • $winnerName gagne",
            lastMoveTimestampMs = 0L,
        )
        return Triple(nextState, 0, winnerName)
    }

    fun sideDisplayName(
        state: ChessState,
        playerUids: List<String>,
        playerNames: Map<String, String>,
        isWhiteSide: Boolean,
    ): String {
        if (state.isPassAndPlay) {
            return if (isWhiteSide) "Blancs" else "Noirs"
        }
        val uid = if (isWhiteSide) playerUids.getOrNull(0) else playerUids.getOrNull(1)
        return uid?.let { playerNames[it] } ?: if (isWhiteSide) "Blancs" else "Noirs"
    }

    private fun positionKey(board: String, turn: String, castling: String, enPassant: Int): String =
        "$board|$turn|$castling|$enPassant"

    private fun computeEnPassant(movingPiece: Char, move: ChessMove): Int =
        if (movingPiece.uppercaseChar() == 'P' && abs(move.from / 8 - move.to / 8) == 2) {
            (move.from + move.to) / 2
        } else {
            -1
        }

    // region Fast Alpha-Beta Search Internals
    private data class FastUndo(
        val captured: Char,
        val prevPiece: Char,
        val prevCastling: String,
        val nextCastling: String,
        val nextEnPassant: Int,
    )

    private fun makeFastMove(
        board: CharArray,
        move: ChessMove,
        castling: String,
        @Suppress("UNUSED_PARAMETER") enPassant: Int,
    ): FastUndo {
        val prevPiece = board[move.from]
        val white = isWhitePiece(prevPiece)
        val captured = if (move.isEnPassant) {
            val capIdx = (move.from / 8) * 8 + (move.to % 8)
            val c = board[capIdx]
            board[capIdx] = '.'
            c
        } else {
            board[move.to]
        }
        board[move.from] = '.'
        board[move.to] = move.promotion ?: prevPiece
        if (move.isCastleKing) {
            val row = move.from / 8
            board[row * 8 + 7] = '.'
            board[row * 8 + 5] = if (white) 'R' else 'r'
        } else if (move.isCastleQueen) {
            val row = move.from / 8
            board[row * 8 + 0] = '.'
            board[row * 8 + 3] = if (white) 'R' else 'r'
        }
        val nextCastling = updateCastlingRights(castling, move.from, move.to, prevPiece)
        val nextEp = computeEnPassant(prevPiece, move)
        return FastUndo(captured, prevPiece, castling, nextCastling, nextEp)
    }

    private fun undoFastMove(board: CharArray, move: ChessMove, undo: FastUndo) {
        val white = isWhitePiece(undo.prevPiece)
        board[move.from] = undo.prevPiece
        if (move.isEnPassant) {
            board[move.to] = '.'
            val capIdx = (move.from / 8) * 8 + (move.to % 8)
            board[capIdx] = undo.captured
        } else {
            board[move.to] = undo.captured
        }
        if (move.isCastleKing) {
            val row = move.from / 8
            board[row * 8 + 5] = '.'
            board[row * 8 + 7] = if (white) 'R' else 'r'
        } else if (move.isCastleQueen) {
            val row = move.from / 8
            board[row * 8 + 3] = '.'
            board[row * 8 + 0] = if (white) 'R' else 'r'
        }
    }

    private fun negamax(
        board: CharArray,
        depth: Int,
        ply: Int,
        alpha: Int,
        beta: Int,
        whiteToMove: Boolean,
        castling: String,
        enPassant: Int,
        startTimeNs: Long,
        maxDurationNs: Long,
    ): Int {
        if (depth <= 0 || System.nanoTime() - startTimeNs > maxDurationNs) {
            return quiesce(board, alpha, beta, whiteToMove, 2)
        }

        val stateSnapshot = ChessState(
            board = String(board),
            turn = if (whiteToMove) "W" else "B",
            castling = castling,
            enPassant = enPassant,
        )
        val legal = allLegalMoves(stateSnapshot, whiteToMove)
        if (legal.isEmpty()) {
            return if (isKingInCheck(board, whiteToMove)) {
                -MATE_SCORE + ply
            } else {
                0
            }
        }

        val ordered = orderMoves(board, legal)
        var best = Int.MIN_VALUE + 1
        var a = alpha

        for (move in ordered) {
            val undo = makeFastMove(board, move, castling, enPassant)
            val score = -negamax(
                board = board,
                depth = depth - 1,
                ply = ply + 1,
                alpha = -beta,
                beta = -a,
                whiteToMove = !whiteToMove,
                castling = undo.nextCastling,
                enPassant = undo.nextEnPassant,
                startTimeNs = startTimeNs,
                maxDurationNs = maxDurationNs,
            )
            undoFastMove(board, move, undo)
            if (score > best) best = score
            if (score > a) a = score
            if (a >= beta) break
        }
        return best
    }

    private fun quiesce(
        board: CharArray,
        alpha: Int,
        beta: Int,
        whiteToMove: Boolean,
        qDepth: Int,
    ): Int {
        val standPat = evaluateBoard(board, whiteToMove)
        if (qDepth <= 0) return standPat
        var a = alpha
        if (standPat >= beta) return beta
        if (standPat > a) a = standPat

        val stateSnapshot = ChessState(
            board = String(board),
            turn = if (whiteToMove) "W" else "B",
            castling = "-",
            enPassant = -1,
        )
        val captures = allLegalMoves(stateSnapshot, whiteToMove)
            .filter { board[it.to] != '.' || it.promotion != null }
            .sortedByDescending { moveScoreHint(board, it) }

        for (move in captures) {
            val undo = makeFastMove(board, move, "-", -1)
            val score = -quiesce(board, -beta, -a, !whiteToMove, qDepth - 1)
            undoFastMove(board, move, undo)
            if (score >= beta) return beta
            if (score > a) a = score
        }
        return a
    }

    private fun orderMoves(board: CharArray, moves: List<ChessMove>): List<ChessMove> =
        moves.sortedByDescending { moveScoreHint(board, it) }

    private fun moveScoreHint(board: CharArray, move: ChessMove): Int {
        var score = 0
        val target = board[move.to]
        val attacker = board[move.from]
        if (target != '.') {
            score += pieceVal(target) * 10 - pieceVal(attacker)
        }
        if (move.isEnPassant) score += 900
        if (move.promotion != null) score += 8500
        if (move.isCastleKing || move.isCastleQueen) score += 120
        val row = move.to / 8
        val col = move.to % 8
        if (row in 2..5 && col in 2..5) score += 35
        return score
    }

    private fun pieceVal(c: Char): Int = when (c.uppercaseChar()) {
        'P' -> 100
        'N' -> 320
        'B' -> 335
        'R' -> 500
        'Q' -> 900
        'K' -> 20_000
        else -> 0
    }

    private val PAWN_PST = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0,
        50, 50, 50, 50, 50, 50, 50, 50,
        10, 10, 20, 30, 30, 20, 10, 10,
        5, 5, 10, 25, 25, 10, 5, 5,
        0, 0, 0, 22, 22, 0, 0, 0,
        5, -5, -10, 0, 0, -10, -5, 5,
        5, 10, 10, -20, -20, 10, 10, 5,
        0, 0, 0, 0, 0, 0, 0, 0,
    )

    private val KNIGHT_PST = intArrayOf(
        -50, -40, -30, -30, -30, -30, -40, -50,
        -40, -20, 0, 0, 0, 0, -20, -40,
        -30, 0, 10, 15, 15, 10, 0, -30,
        -30, 5, 15, 20, 20, 15, 5, -30,
        -30, 0, 15, 20, 20, 15, 0, -30,
        -30, 5, 10, 15, 15, 10, 5, -30,
        -40, -20, 0, 5, 5, 0, -20, -40,
        -50, -40, -30, -30, -30, -30, -40, -50,
    )

    private val BISHOP_PST = intArrayOf(
        -20, -10, -10, -10, -10, -10, -10, -20,
        -10, 0, 0, 0, 0, 0, 0, -10,
        -10, 0, 5, 10, 10, 5, 0, -10,
        -10, 5, 5, 10, 10, 5, 5, -10,
        -10, 0, 10, 10, 10, 10, 0, -10,
        -10, 10, 10, 10, 10, 10, 10, -10,
        -10, 5, 0, 0, 0, 0, 5, -10,
        -20, -10, -10, -10, -10, -10, -10, -20,
    )

    private val ROOK_PST = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0,
        5, 10, 10, 10, 10, 10, 10, 5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        0, 0, 0, 5, 5, 0, 0, 0,
    )

    private fun evaluateBoard(board: CharArray, whiteToMove: Boolean): Int {
        var score = 0
        for (sq in 0..63) {
            val ch = board[sq]
            if (ch == '.') continue
            val white = isWhitePiece(ch)
            val row = sq / 8
            val col = sq % 8
            val pstSq = if (white) sq else (7 - row) * 8 + col
            val base = pieceVal(ch)
            val positional = when (ch.uppercaseChar()) {
                'P' -> PAWN_PST[pstSq]
                'N' -> KNIGHT_PST[pstSq]
                'B' -> BISHOP_PST[pstSq]
                'R' -> ROOK_PST[pstSq]
                'Q' -> if (row in 2..5 && col in 2..5) 12 else 0
                else -> 0
            }
            val total = base + positional
            if (white) score += total else score -= total
        }
        return if (whiteToMove) score else -score
    }
    // endregion

    private fun buildSan(piece: Char, move: ChessMove, isCapture: Boolean, suffix: String): String {
        if (move.isCastleKing) return "O-O$suffix"
        if (move.isCastleQueen) return "O-O-O$suffix"
        val dest = squareName(move.to)
        val promo = move.promotion?.let { "=${it.uppercaseChar()}" } ?: ""
        return if (piece.uppercaseChar() == 'P') {
            if (isCapture) "${'a' + (move.from % 8)}x$dest$promo$suffix" else "$dest$promo$suffix"
        } else {
            val letter = piece.uppercaseChar()
            val cap = if (isCapture) "x" else ""
            "$letter$cap$dest$suffix"
        }
    }

    private fun applyMoveToBoard(arr: CharArray, move: ChessMove): CharArray {
        val piece = arr[move.from]
        val white = isWhitePiece(piece)
        arr[move.from] = '.'
        if (move.isEnPassant) {
            val captureRow = move.from / 8
            val captureCol = move.to % 8
            arr[captureRow * 8 + captureCol] = '.'
        }
        if (move.isCastleKing) {
            val row = move.from / 8
            arr[row * 8 + 7] = '.'
            arr[row * 8 + 5] = if (white) 'R' else 'r'
        } else if (move.isCastleQueen) {
            val row = move.from / 8
            arr[row * 8 + 0] = '.'
            arr[row * 8 + 3] = if (white) 'R' else 'r'
        }
        val placed = move.promotion ?: piece
        arr[move.to] = placed
        return arr
    }

    private fun updateCastlingRights(
        rights: String,
        from: Int,
        to: Int,
        piece: Char,
    ): String {
        var r = rights
        if (piece == 'K') r = r.replace("K", "").replace("Q", "")
        if (piece == 'k') r = r.replace("k", "").replace("q", "")
        if (from == 63 || to == 63) r = r.replace("K", "")
        if (from == 56 || to == 56) r = r.replace("Q", "")
        if (from == 7 || to == 7) r = r.replace("k", "")
        if (from == 0 || to == 0) r = r.replace("q", "")
        return r.ifBlank { "-" }
    }

    private fun generatePseudoMovesForSquare(state: ChessState, sq: Int, white: Boolean): List<ChessMove> {
        val piece = state.pieceAt(sq)
        val r = sq / 8
        val c = sq % 8
        val moves = mutableListOf<ChessMove>()

        when (piece.uppercaseChar()) {
            'P' -> {
                val dir = if (white) -1 else 1
                val startRow = if (white) 6 else 1
                val promoRow = if (white) 0 else 7
                val oneRow = r + dir
                if (oneRow in 0..7) {
                    val oneSq = oneRow * 8 + c
                    if (state.pieceAt(oneSq) == '.') {
                        if (oneRow == promoRow) {
                            listOf('Q', 'R', 'B', 'N').forEach { p ->
                                moves.add(ChessMove(sq, oneSq, promotion = if (white) p else p.lowercaseChar()))
                            }
                        } else {
                            moves.add(ChessMove(sq, oneSq))
                            if (r == startRow) {
                                val twoSq = (r + 2 * dir) * 8 + c
                                if (state.pieceAt(twoSq) == '.') {
                                    moves.add(ChessMove(sq, twoSq))
                                }
                            }
                        }
                    }
                    for (dc in listOf(-1, 1)) {
                        val nc = c + dc
                        if (nc in 0..7) {
                            val capSq = oneRow * 8 + nc
                            val target = state.pieceAt(capSq)
                            if (isEnemyPiece(target, white)) {
                                if (oneRow == promoRow) {
                                    listOf('Q', 'R', 'B', 'N').forEach { p ->
                                        moves.add(ChessMove(sq, capSq, promotion = if (white) p else p.lowercaseChar()))
                                    }
                                } else {
                                    moves.add(ChessMove(sq, capSq))
                                }
                            } else if (capSq == state.enPassant) {
                                moves.add(ChessMove(sq, capSq, isEnPassant = true))
                            }
                        }
                    }
                }
            }

            'N' -> {
                val jumps = listOf(
                    -2 to -1, -2 to 1, -1 to -2, -1 to 2,
                    1 to -2, 1 to 2, 2 to -1, 2 to 1,
                )
                jumps.forEach { (dr, dc) ->
                    val nr = r + dr
                    val nc = c + dc
                    if (nr in 0..7 && nc in 0..7) {
                        val toSq = nr * 8 + nc
                        if (!isOwnPiece(state.pieceAt(toSq), white)) {
                            moves.add(ChessMove(sq, toSq))
                        }
                    }
                }
            }

            'B' -> addSlidingMoves(state, sq, r, c, white, listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1), moves)
            'R' -> addSlidingMoves(state, sq, r, c, white, listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1), moves)
            'Q' -> addSlidingMoves(
                state,
                sq,
                r,
                c,
                white,
                listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1, -1 to 0, 1 to 0, 0 to -1, 0 to 1),
                moves,
            )

            'K' -> {
                for (dr in -1..1) {
                    for (dc in -1..1) {
                        if (dr == 0 && dc == 0) continue
                        val nr = r + dr
                        val nc = c + dc
                        if (nr in 0..7 && nc in 0..7) {
                            val toSq = nr * 8 + nc
                            if (!isOwnPiece(state.pieceAt(toSq), white)) {
                                moves.add(ChessMove(sq, toSq))
                            }
                        }
                    }
                }
                val boardArr = state.board.toCharArray()
                val homeRow = if (white) 7 else 0
                if (r == homeRow && c == 4 && !isKingInCheck(boardArr, white)) {
                    val kingRight = if (white) 'K' else 'k'
                    val queenRight = if (white) 'Q' else 'q'
                    val rookChar = if (white) 'R' else 'r'
                    if (kingRight in state.castling &&
                        state.pieceAt(homeRow * 8 + 5) == '.' &&
                        state.pieceAt(homeRow * 8 + 6) == '.' &&
                        state.pieceAt(homeRow * 8 + 7) == rookChar &&
                        !isSquareAttacked(boardArr, homeRow * 8 + 5, !white) &&
                        !isSquareAttacked(boardArr, homeRow * 8 + 6, !white)
                    ) {
                        moves.add(ChessMove(sq, homeRow * 8 + 6, isCastleKing = true))
                    }
                    if (queenRight in state.castling &&
                        state.pieceAt(homeRow * 8 + 3) == '.' &&
                        state.pieceAt(homeRow * 8 + 2) == '.' &&
                        state.pieceAt(homeRow * 8 + 1) == '.' &&
                        state.pieceAt(homeRow * 8 + 0) == rookChar &&
                        !isSquareAttacked(boardArr, homeRow * 8 + 3, !white) &&
                        !isSquareAttacked(boardArr, homeRow * 8 + 2, !white)
                    ) {
                        moves.add(ChessMove(sq, homeRow * 8 + 2, isCastleQueen = true))
                    }
                }
            }
        }
        return moves
    }

    private fun addSlidingMoves(
        state: ChessState,
        fromSq: Int,
        r: Int,
        c: Int,
        white: Boolean,
        dirs: List<Pair<Int, Int>>,
        out: MutableList<ChessMove>,
    ) {
        dirs.forEach { (dr, dc) ->
            var nr = r + dr
            var nc = c + dc
            while (nr in 0..7 && nc in 0..7) {
                val toSq = nr * 8 + nc
                val target = state.pieceAt(toSq)
                if (target == '.') {
                    out.add(ChessMove(fromSq, toSq))
                } else {
                    if (isEnemyPiece(target, white)) {
                        out.add(ChessMove(fromSq, toSq))
                    }
                    break
                }
                nr += dr
                nc += dc
            }
        }
    }

    fun findKingSquare(board: CharArray, white: Boolean): Int {
        val target = if (white) 'K' else 'k'
        return board.indexOfFirst { it == target }
    }

    fun isKingInCheck(board: CharArray, white: Boolean): Boolean {
        val kSq = findKingSquare(board, white)
        if (kSq < 0) return false
        return isSquareAttacked(board, kSq, byWhite = !white)
    }

    private fun isSquareAttacked(board: CharArray, sq: Int, byWhite: Boolean): Boolean {
        val r = sq / 8
        val c = sq % 8

        val pawnChar = if (byWhite) 'P' else 'p'
        val pawnSourceRow = if (byWhite) r + 1 else r - 1
        if (pawnSourceRow in 0..7) {
            if (c - 1 in 0..7 && board[pawnSourceRow * 8 + c - 1] == pawnChar) return true
            if (c + 1 in 0..7 && board[pawnSourceRow * 8 + c + 1] == pawnChar) return true
        }

        val knightChar = if (byWhite) 'N' else 'n'
        val jumps = listOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
        jumps.forEach { (dr, dc) ->
            val nr = r + dr
            val nc = c + dc
            if (nr in 0..7 && nc in 0..7 && board[nr * 8 + nc] == knightChar) return true
        }

        val kingChar = if (byWhite) 'K' else 'k'
        for (dr in -1..1) {
            for (dc in -1..1) {
                if (dr == 0 && dc == 0) continue
                val nr = r + dr
                val nc = c + dc
                if (nr in 0..7 && nc in 0..7 && board[nr * 8 + nc] == kingChar) return true
            }
        }

        val bishopChar = if (byWhite) 'B' else 'b'
        val queenChar = if (byWhite) 'Q' else 'q'
        listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1).forEach { (dr, dc) ->
            var nr = r + dr
            var nc = c + dc
            while (nr in 0..7 && nc in 0..7) {
                val ch = board[nr * 8 + nc]
                if (ch != '.') {
                    if (ch == bishopChar || ch == queenChar) return true
                    break
                }
                nr += dr
                nc += dc
            }
        }

        val rookChar = if (byWhite) 'R' else 'r'
        listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1).forEach { (dr, dc) ->
            var nr = r + dr
            var nc = c + dc
            while (nr in 0..7 && nc in 0..7) {
                val ch = board[nr * 8 + nc]
                if (ch != '.') {
                    if (ch == rookChar || ch == queenChar) return true
                    break
                }
                nr += dr
                nc += dc
            }
        }

        return false
    }

    private fun hasInsufficientMaterial(board: String): Boolean {
        val pieces = mutableListOf<Pair<Char, Int>>()
        board.forEachIndexed { idx, ch ->
            if (ch != '.' && ch != 'K' && ch != 'k') {
                pieces.add(ch to idx)
            }
        }
        if (pieces.isEmpty()) return true
        if (pieces.size == 1 && pieces[0].first.uppercaseChar() in setOf('N', 'B')) return true
        if (pieces.size == 2 &&
            pieces[0].first.uppercaseChar() == 'B' &&
            pieces[1].first.uppercaseChar() == 'B' &&
            pieces[0].first != pieces[1].first
        ) {
            val c1 = (pieces[0].second / 8 + pieces[0].second % 8) % 2
            val c2 = (pieces[1].second / 8 + pieces[1].second % 8) % 2
            if (c1 == c2) return true
        }
        return false
    }
}
