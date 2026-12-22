package com.example

import com.example.core.ChessEngine
import com.example.core.ChessState
import com.example.core.GameEngine
import com.example.core.LudoState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GamesJsonRoundTripRobolectricTest {

    private val p4 = listOf("p0", "p1", "p2", "p3")
    private val names4 = mapOf("p0" to "Alice", "p1" to "Bob", "p2" to "Chloe", "p3" to "David")

    @Test
    fun chessJson_roundTripAndCorruptFallback() {
        val initialJson = ChessEngine.initialChessJson(aiElo = 1500, mode = "AI_LOCAL", timeControlSeconds = 300)
        val parsed = ChessEngine.parseChess(initialJson)
        assertEquals(1500, parsed.aiElo)
        assertEquals("AI_LOCAL", parsed.mode)
        assertEquals(300, parsed.timeControlSeconds)
        assertEquals(300_000L, parsed.whiteTimeMs)
        assertEquals(ChessEngine.INITIAL_BOARD, parsed.board)

        val corrupt = ChessEngine.parseChess("{broken-json")
        assertEquals(ChessEngine.INITIAL_BOARD, corrupt.board)
        assertEquals("W", corrupt.turn)
    }

    @Test
    fun ludoJson_roundTripFullMoveCaptureAndCorruptFallback() {
        val initialJson = GameEngine.initialLudoJson(p4)
        val parsed = GameEngine.parseLudo(initialJson, p4)
        assertEquals(4, parsed.tokens.size)
        p4.forEach { uid -> assertEquals(listOf(-1, -1, -1, -1), parsed.tokens[uid]) }

        // Corrupt JSON falls back cleanly
        val corrupt = GameEngine.parseLudo("not-json", p4)
        assertEquals(4, corrupt.tokens.size)
        assertFalse(corrupt.hasRolled)

        // Roll 6 -> move token 0 out -> encode -> parse -> verify persisted
        val (rolled, turnAfterRoll) = GameEngine.rollLudoDice(parsed, p4, names4, 0, forcedRoll = 6)
        assertEquals(0, turnAfterRoll)
        assertTrue(rolled.hasRolled)
        val (moved, turnAfterMove, _) = GameEngine.moveLudoToken(rolled, p4, names4, 0, 0)
        assertEquals(0, turnAfterMove) // extra turn on 6
        assertEquals(0, moved.tokens["p0"]?.get(0))

        val reloaded = GameEngine.parseLudo(GameEngine.encodeLudo(moved), p4)
        assertEquals(moved.tokens, reloaded.tokens)
        assertFalse(reloaded.hasRolled)

        // Verify safe square protects against capture
        val safeState = LudoState(
            tokens = mapOf(
                "p0" to listOf(7, -1, -1, -1), // abs 7; +1 = 8 (safe square!)
                "p1" to listOf(47, -1, -1, -1), // abs (13 + 47) % 52 = 8 (safe square!)
                "p2" to listOf(-1, -1, -1, -1),
                "p3" to listOf(-1, -1, -1, -1),
            ),
            dice = 1,
            hasRolled = true,
        )
        val (afterSafe, _, _) = GameEngine.moveLudoToken(safeState, p4, names4, 0, 0)
        assertEquals(47, afterSafe.tokens["p1"]?.get(0)) // NOT captured
    }

    @Test
    fun undercoverJson_distinctWordsValidUndercoverAndCorruptFallback() {
        val json = GameEngine.initialUndercoverJson(p4)
        val parsed = GameEngine.parseUndercover(json)
        assertEquals("REVEAL", parsed.phase)
        assertNotEquals(parsed.civilWord, parsed.undercoverWord)
        assertTrue(parsed.undercoverUid in p4)

        val mutated = parsed.copy(
            phase = "VOTE",
            clues = mapOf("p0" to "Chaud", "p1" to "Tasse"),
            votes = mapOf("p0" to "p2"),
            eliminatedUids = listOf("p3"),
            round = 2,
        )
        val reloaded = GameEngine.parseUndercover(GameEngine.encodeUndercover(mutated))
        assertEquals(mutated, reloaded)

        val fallback = GameEngine.parseUndercover("{bad")
        assertEquals("REVEAL", fallback.phase)
    }

    @Test
    fun ticTacToeAndTruthOrDareJson_roundTripAndCorruptFallback() {
        val tttJson = GameEngine.initialTicTacToeJson(5)
        val ttt = GameEngine.parseTicTacToe(tttJson)
        assertEquals(5, ttt.gridSize)
        assertEquals(4, ttt.winLength)
        assertEquals(25, ttt.board.size)
        assertEquals(3, GameEngine.parseTicTacToe("bad").gridSize)

        val todJson = GameEngine.initialTruthOrDareJson(GameEngine.TruthOrDareTheme.AMIS)
        val tod = GameEngine.parseTruthOrDare(todJson)
        assertEquals(GameEngine.TruthOrDareTheme.AMIS, tod.parsedTheme)
        assertEquals("SPIN", tod.phase)
        val choice = GameEngine.pickTruthOrDareChoice(tod, p4, names4, 0, "VERITE")
        val reloadedTod = GameEngine.parseTruthOrDare(GameEngine.encodeTruthOrDare(choice))
        assertEquals(choice.promptText, reloadedTod.promptText)
        assertEquals("REVEAL", reloadedTod.phase)
        assertEquals("SPIN", GameEngine.parseTruthOrDare("invalid").phase)
    }
}
