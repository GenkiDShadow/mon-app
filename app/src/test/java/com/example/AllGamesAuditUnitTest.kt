package com.example

import com.example.core.ChessEngine
import com.example.core.ChessState
import com.example.core.GameEngine
import com.example.core.TicTacToeState
import com.example.ui.components.chessMoveAnimKey
import com.example.ui.components.shouldAnimateChessMove
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AllGamesAuditUnitTest {

    private val p2 = listOf("u_white", "u_black")
    private val names2 = mapOf("u_white" to "Alice", "u_black" to "Bob")
    private val p4 = listOf("p0", "p1", "p2", "p3")
    private val names4 = mapOf("p0" to "Alice", "p1" to "Bob", "p2" to "Chloe", "p3" to "David")

    private fun sq(name: String): Int {
        val file = name[0] - 'a'
        val rank = 8 - (name[1] - '0')
        return rank * 8 + file
    }

    // region Chess move animation deduplication
    @Test
    fun chessAnim_initialEmptyStateNeverAnimates() {
        assertFalse(
            shouldAnimateChessMove(
                moveCount = 0,
                lastFrom = -1,
                lastTo = -1,
                lastMoveNotation = "",
                highestSeenMoveCount = 0,
                animatedMoveKeys = emptySet(),
            )
        )
    }

    @Test
    fun chessAnim_sameMoveReEmittedDoesNotAnimateTwice() {
        val animated = mutableSetOf<String>()
        var highestSeen = 0

        val key1 = chessMoveAnimKey(1, sq("e2"), sq("e4"), "e4")
        assertTrue(shouldAnimateChessMove(1, sq("e2"), sq("e4"), "e4", highestSeen, animated))
        animated.add(key1)
        highestSeen = 1

        // Recomposition / duplicate snapshot / optimistic->remote sync of exact same move
        assertFalse(shouldAnimateChessMove(1, sq("e2"), sq("e4"), "e4", highestSeen, animated))
        // Stale lower snapshot must also be ignored
        assertFalse(shouldAnimateChessMove(1, sq("d2"), sq("d4"), "d4", 2, animated))
    }

    @Test
    fun chessAnim_preSeededExistingGameDoesNotReplayLastMove() {
        val existingKey = chessMoveAnimKey(4, sq("g8"), sq("f6"), "Nf6")
        val animated = mutableSetOf(existingKey)
        assertFalse(shouldAnimateChessMove(4, sq("g8"), sq("f6"), "Nf6", 4, animated))

        // Next genuinely new move DOES animate once
        val nextKey = chessMoveAnimKey(5, sq("f1"), sq("c4"), "Bc4")
        assertTrue(shouldAnimateChessMove(5, sq("f1"), sq("c4"), "Bc4", 4, animated))
        animated.add(nextKey)
        assertFalse(shouldAnimateChessMove(5, sq("f1"), sq("c4"), "Bc4", 5, animated))
    }

    @Test
    fun chessAnim_rejectsOutOfBoundsSquaresAndSupportsRematchReset() {
        assertFalse(shouldAnimateChessMove(1, -1, 10, "e4", 0, emptySet()))
        assertFalse(shouldAnimateChessMove(1, 10, 64, "e4", 0, emptySet()))

        val animated = mutableSetOf(chessMoveAnimKey(1, sq("e2"), sq("e4"), "e4"))
        assertFalse(shouldAnimateChessMove(1, sq("e2"), sq("e4"), "e4", 1, animated))

        // Rematch clears seen keys and resets monotonic counter
        animated.clear()
        assertTrue(shouldAnimateChessMove(1, sq("e2"), sq("e4"), "e4", 0, animated))
    }
    // endregion

    // region ChessEngine rules & edge cases
    @Test
    fun chessEngine_foolsMateCheckmateAndPostGameLock() {
        var state = ChessState()
        val moves = listOf("f2" to "f3", "e7" to "e5", "g2" to "g4", "d8" to "h4")
        var winner: String? = null
        moves.forEach { (from, to) ->
            val res = ChessEngine.makeMove(state, p2, names2, sq(from), sq(to), 'Q', 1000L)
            assertNotEquals("Move $from->$to must succeed", state, res.first)
            state = res.first
            winner = res.third
        }
        assertTrue(state.isFinished())
        assertEquals("BLACK", state.result)
        assertEquals("Bob", winner)

        // Further moves after checkmate are rejected
        val after = ChessEngine.makeMove(state, p2, names2, sq("e2"), sq("e4"), 'Q', 2000L)
        assertEquals(state, after.first)
    }

    @Test
    fun chessEngine_rejectsIllegalMoveAndSupportsLocalAi() {
        val initial = ChessState()
        // Cannot move pawn sideways
        val illegal = ChessEngine.makeMove(initial, p2, names2, sq("e2"), sq("d2"), 'Q', 1000L)
        assertEquals(initial, illegal.first)

        // Cannot move black piece on white's turn
        val wrongTurn = ChessEngine.makeMove(initial, p2, names2, sq("e7"), sq("e5"), 'Q', 1000L)
        assertEquals(initial, wrongTurn.first)

        // White plays e4, Black AI responds legally at 400 and 1500 ELO
        val afterE4 = ChessEngine.makeMove(initial, p2, names2, sq("e2"), sq("e4"), 'Q', 1000L).first
        val aiMove400 = ChessEngine.pickLocalAiMove(afterE4, 400)
        val aiMove1500 = ChessEngine.pickLocalAiMove(afterE4, 1500)
        assertNotNull(aiMove400)
        assertNotNull(aiMove1500)
        val aiAfter = ChessEngine.makeMove(afterE4, p2, names2, aiMove1500!!.from, aiMove1500.to, 'Q', 2000L).first
        assertEquals("W", aiAfter.turn)
        assertEquals(2, aiAfter.moves.size)
    }

    @Test
    fun chessEngine_castlingPromotionTimeoutAndResign() {
        // White kingside castling
        val castleBoard =
            "r...k..r" +
            "pppppppp" +
            "........" +
            "........" +
            "........" +
            "........" +
            "PPPPPPPP" +
            "R...K..R"
        val castleState = ChessState(board = castleBoard, turn = "W", castling = "KQkq")
        val afterCastle = ChessEngine.makeMove(castleState, p2, names2, sq("e1"), sq("g1"), 'Q', 1000L).first
        assertEquals('K', afterCastle.pieceAt(sq("g1")))
        assertEquals('R', afterCastle.pieceAt(sq("f1")))
        assertEquals('.', afterCastle.pieceAt(sq("e1")))
        assertEquals('.', afterCastle.pieceAt(sq("h1")))

        // Promotion to Rook
        val promoBoard =
            ".......k" +
            "P......." +
            "........" +
            "........" +
            "........" +
            "........" +
            "........" +
            ".......K"
        val promoState = ChessState(board = promoBoard, turn = "W", castling = "")
        val afterPromo = ChessEngine.makeMove(promoState, p2, names2, sq("a7"), sq("a8"), 'R', 1000L).first
        assertEquals('R', afterPromo.pieceAt(sq("a8")))

        // Timeout
        val timedState = ChessState(timeControlSeconds = 60, whiteTimeMs = 60_000L, blackTimeMs = 60_000L, lastMoveTimestampMs = 1000L)
        val (timedOut, _, timeoutWinner) = ChessEngine.timeout(timedState, p2, names2, "W")
        assertEquals("BLACK", timedOut.result)
        assertEquals("Bob", timeoutWinner)
        assertEquals(0L, timedOut.whiteTimeMs)

        // Resign
        val (resigned, _, resignWinner) = ChessEngine.resign(ChessState(), p2, names2, "B")
        assertEquals("WHITE", resigned.result)
        assertEquals("Alice", resignWinner)
    }

    @Test
    fun chessEngine_stalemateDetectedAsDraw() {
        // Black king on h8, White king on f6, White queen slides g5 -> g6 (stalemate, NOT check!)
        val setup =
            ".......k" +
            "........" +
            ".....K.." +
            "......Q." +
            "........" +
            "........" +
            "........" +
            "........"
        val after = ChessEngine.makeMove(
            ChessState(board = setup, turn = "W", castling = ""),
            p2,
            names2,
            sq("g5"),
            sq("g6"),
            'Q',
            1000L,
        ).first
        assertEquals("DRAW", after.result)
    }
    // endregion

    // region TicTacToe (3x3, 4x4, 5x5)
    @Test
    fun ticTacToe_winDrawDuplicateCellAndPostWinLock() {
        var s = TicTacToeState(gridSize = 3, winLength = 3, board = List(9) { "" })
        // X wins top row (0, 1, 2)
        s = GameEngine.playTicTacToeCell(s, p2, names2, 0, 0).first
        val dupAttempt = GameEngine.playTicTacToeCell(s, p2, names2, 1, 0)
        assertEquals(s, dupAttempt.first) // occupied cell ignored
        s = GameEngine.playTicTacToeCell(s, p2, names2, 1, 3).first
        s = GameEngine.playTicTacToeCell(s, p2, names2, 0, 1).first
        s = GameEngine.playTicTacToeCell(s, p2, names2, 1, 4).first
        val (wonState, _, winner) = GameEngine.playTicTacToeCell(s, p2, names2, 0, 2)
        assertEquals("Alice", winner)
        assertEquals(1, wonState.scoreX)
        assertEquals(listOf(0, 1, 2), wonState.winLine)
        // Locked after win
        assertEquals(wonState, GameEngine.playTicTacToeCell(wonState, p2, names2, 1, 5).first)

        // Draw sequence on 3x3: X O X / X O O / O X X
        var drawState = TicTacToeState(gridSize = 3, winLength = 3, board = List(9) { "" })
        val seq = listOf(0, 1, 2, 4, 3, 5, 7, 6, 8)
        var lastWinner: String? = null
        seq.forEachIndexed { i, cell ->
            val res = GameEngine.playTicTacToeCell(drawState, p2, names2, i % 2, cell)
            drawState = res.first
            lastWinner = res.third
        }
        assertEquals("Égalité", lastWinner)
        assertEquals(1, drawState.draws)
    }

    @Test
    fun ticTacToe_4x4DiagonalWin() {
        var s = TicTacToeState(gridSize = 4, winLength = 4, board = List(16) { "" })
        // Diagonal 0, 5, 10, 15 for X
        val moves = listOf(0 to 0, 1 to 1, 0 to 5, 1 to 2, 0 to 10, 1 to 3)
        moves.forEach { (t, c) -> s = GameEngine.playTicTacToeCell(s, p2, names2, t, c).first }
        val (won, _, winner) = GameEngine.playTicTacToeCell(s, p2, names2, 0, 15)
        assertEquals("Alice", winner)
        assertEquals(listOf(0, 5, 10, 15), won.winLine)
    }
    // endregion

    // region Truth or Dare
    @Test
    fun truthOrDare_spinAssignOrderThemeAndRotateTurn() {
        var state = GameEngine.TruthOrDareState(theme = GameEngine.TruthOrDareTheme.CLASSIQUE.name)
        state = GameEngine.changeTruthOrDareTheme(state, GameEngine.TruthOrDareTheme.SOIREE)
        assertEquals(GameEngine.TruthOrDareTheme.SOIREE, state.parsedTheme)

        state = GameEngine.spinTruthOrDareBottle(state, p4, names4, currentTurnIndex = 0, spinnerUid = "p0")
        assertEquals("ASSIGN", state.phase)
        assertEquals("p0", state.challengerUid)
        assertTrue(state.targetUid in p4 && state.targetUid != "p0")
        assertEquals(1, state.spinNonce)

        // Blank order is ignored
        assertEquals(state, GameEngine.submitTruthOrDareOrder(state, names4, "ACTION", "   "))

        state = GameEngine.submitTruthOrDareOrder(state, names4, "ACTION", "Chante un refrain !")
        assertEquals("REVEAL", state.phase)
        assertEquals("ACTION", state.chosenType)
        assertEquals("Chante un refrain !", state.promptText)
        assertTrue(state.usedPrompts.contains("Chante un refrain !"))

        val (nextState, nextTurn) = GameEngine.completeTruthOrDareTurn(state, p4, names4, 0)
        assertEquals("SPIN", nextState.phase)
        assertEquals(2, nextState.round)
        assertEquals(p4.indexOf(state.targetUid), nextTurn)
        assertNull(nextState.promptText.ifEmpty { null })
    }
    // endregion
}
