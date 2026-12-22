package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.ChessEngine
import com.example.core.GameEngine
import com.example.model.Conversation
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Yami", appName)
  }

  @Test
  fun `morpion supports 3x3 4x4 and 5x5 grids`() {
    val players = listOf("u1", "u2")
    val names = mapOf("u1" to "Alice", "u2" to "Bob")

    val s4 = GameEngine.parseTicTacToe(GameEngine.initialTicTacToeJson(4))
    assertEquals(4, s4.gridSize)
    assertEquals(4, s4.winLength)
    assertEquals(16, s4.board.size)

    var state = GameEngine.parseTicTacToe(GameEngine.initialTicTacToeJson(5))
    assertEquals(5, state.gridSize)
    assertEquals(4, state.winLength)
    assertEquals(25, state.board.size)

    // X plays (0,0), (1,1), (2,2), (3,3) while O plays bottom row
    val moves = listOf(0, 20, 6, 21, 12, 22, 18)
    var turn = 0
    var winner: String? = null
    for (cell in moves) {
      val res = GameEngine.playTicTacToeCell(state, players, names, turn, cell)
      state = res.first
      turn = res.second
      winner = res.third
    }
    assertEquals("Alice", winner)
    assertEquals(listOf(0, 6, 12, 18), state.winLine)
    assertTrue(state.scoreX == 1)
  }

  @Test
  fun `chess moves white and black pieces, exports FEN, and resolves UCI AI moves`() {
    val players = listOf("u1", "ai_chess_gemini")
    val names = mapOf("u1" to "Alice", "ai_chess_gemini" to "IA Gemini (1500 ELO)")

    val initial = ChessEngine.parseChess(ChessEngine.initialChessJson(1500))
    assertEquals(1500, initial.aiElo)
    assertEquals("W", initial.turn)
    assertEquals("♟", ChessEngine.filledPieceGlyph('P'))
    assertEquals("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", ChessEngine.toFen(initial))

    // White plays e2 (sq 52) -> e4 (sq 36)
    val whiteLegal = ChessEngine.legalMovesFrom(initial, 52).map { it.to }
    assertTrue(36 in whiteLegal)

    val (afterWhite, nextTurn, winner) = ChessEngine.makeMove(initial, players, names, 52, 36, 'Q')
    assertEquals("B", afterWhite.turn)
    assertEquals(1, nextTurn)
    assertEquals(null, winner)
    assertEquals('P', afterWhite.pieceAt(36))
    assertEquals('.', afterWhite.pieceAt(52))

    // UCI move lookup & heuristic fallback for Black
    val e7e5 = ChessEngine.findLegalMoveByUci(afterWhite, "e7e5")
    assertNotNull(e7e5)
    val blackHeuristic = ChessEngine.pickHeuristicMove(afterWhite, 1500)
    assertNotNull(blackHeuristic)
    assertTrue(ChessEngine.toUci(blackHeuristic!!) in ChessEngine.legalMovesUci(afterWhite))
  }

  @Test
  fun `truth or dare spins bottle lets challenger write custom order and advances turns`() {
    val players = listOf("u1", "u2")
    val names = mapOf("u1" to "Alice", "u2" to "Bob")

    var tod = GameEngine.parseTruthOrDare(GameEngine.initialTruthOrDareJson())
    assertEquals("SPIN", tod.phase)

    tod = GameEngine.changeTruthOrDareTheme(tod, GameEngine.TruthOrDareTheme.SOIREE)
    assertEquals(GameEngine.TruthOrDareTheme.SOIREE, tod.parsedTheme)

    tod = GameEngine.spinTruthOrDareBottle(tod, players, names, 0, "u1")
    assertEquals("ASSIGN", tod.phase)
    assertEquals("u1", tod.challengerUid)
    assertEquals("u2", tod.targetUid)

    tod = GameEngine.submitTruthOrDareOrder(tod, names, "VERITE", "Quel est ton film préféré ?")
    assertEquals("REVEAL", tod.phase)
    assertEquals("VERITE", tod.chosenType)
    assertEquals("Quel est ton film préféré ?", tod.promptText)

    val (nextTod, nextIdx) = GameEngine.completeTruthOrDareTurn(tod, players, names, 0)
    assertEquals("SPIN", nextTod.phase)
    assertEquals(2, nextTod.round)
    assertEquals(1, nextIdx)
  }

  @Test
  fun `conversations sort by sub-second millisecond timestamp descending`() {
    val older = Conversation(id = "c1", lastMessageAt = Timestamp(Date(1700000000100L)))
    val newerSameSecond = Conversation(id = "c2", lastMessageAt = Timestamp(Date(1700000000900L)))
    val sorted = listOf(older, newerSameSecond).sortedByDescending {
      (it.lastMessageAt ?: it.updatedAt ?: it.createdAt)?.toDate()?.time ?: 0L
    }
    assertEquals(listOf("c2", "c1"), sorted.map { it.id })
  }

  @Test
  fun `chess clock JSON round-trip preserves time control and remaining clocks`() {
    val players = listOf("u1", "u2")
    val names = mapOf("u1" to "Alice", "u2" to "Bob")
    val initial = ChessEngine.parseChess(
      ChessEngine.initialChessJson(aiElo = 0, mode = "PVP", timeControlSeconds = 180)
    )
    assertTrue(initial.hasClock)
    assertEquals(180, initial.timeControlSeconds)
    assertEquals(180_000L, initial.whiteTimeMs)
    assertEquals(180_000L, initial.blackTimeMs)
    assertEquals(0L, initial.lastMoveTimestampMs)

    val t0 = 2_000_000L
    val (afterW1, _, _) = ChessEngine.makeMove(initial, players, names, 52, 36, 'Q', nowMs = t0)
    val t1 = t0 + 12_000L
    val (afterB1, _, _) = ChessEngine.makeMove(afterW1, players, names, 12, 28, 'Q', nowMs = t1)
    val reparsed = ChessEngine.parseChess(ChessEngine.encodeChess(afterB1))
    assertEquals(180, reparsed.timeControlSeconds)
    assertEquals(180_000L, reparsed.whiteTimeMs)
    assertEquals(168_000L, reparsed.blackTimeMs)
    assertEquals(t1, reparsed.lastMoveTimestampMs)
  }

  @Test
  fun `ludo JSON round-trip preserves tokens dice and capture extra turn`() {
    val players = listOf("p0", "p1")
    val names = mapOf("p0" to "Alice", "p1" to "Bob")
    val initial = GameEngine.parseLudo(GameEngine.initialLudoJson(players), players)
    assertEquals(0, initial.dice)
    assertEquals(listOf(-1, -1, -1, -1), initial.tokens["p0"])

    val setup = initial.copy(
      tokens = mapOf("p0" to listOf(10, -1, -1, -1), "p1" to listOf(1, -1, -1, -1)),
      dice = 4,
      hasRolled = true,
    )
    val (afterCapture, nextTurn, _) = GameEngine.moveLudoToken(setup, players, names, 0, 0)
    assertEquals(0, nextTurn)

    val reparsed = GameEngine.parseLudo(GameEngine.encodeLudo(afterCapture), players)
    assertEquals(listOf(14, -1, -1, -1), reparsed.tokens["p0"])
    assertEquals(listOf(-1, -1, -1, -1), reparsed.tokens["p1"])
    assertEquals(0, reparsed.dice)
    assertTrue(!reparsed.hasRolled)
  }

  @Test
  fun `ludo parseLudo handles malformed JSON and clamps out-of-range values`() {
    val players = listOf("p0", "p1")
    val malformed = GameEngine.parseLudo("{not valid json", players)
    assertEquals(listOf(-1, -1, -1, -1), malformed.tokens["p0"])
    assertEquals(0, malformed.dice)
    assertTrue(!malformed.hasRolled)

    val dirtyJson = """{"tokens":{"p0":[-99,12,56,999]},"dice":42,"hasRolled":true,"lastEvent":"test"}"""
    val clamped = GameEngine.parseLudo(dirtyJson, players)
    assertEquals(listOf(-1, 12, 56, 56), clamped.tokens["p0"])
    assertEquals(6, clamped.dice)
    assertTrue(clamped.hasRolled)

    val invalidHasRolled = """{"tokens":{"p0":[0,0,0,0]},"dice":0,"hasRolled":true}"""
    val sanitized = GameEngine.parseLudo(invalidHasRolled, players)
    assertEquals(0, sanitized.dice)
    assertTrue(!sanitized.hasRolled)
  }
}
