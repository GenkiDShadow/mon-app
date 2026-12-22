package com.example

import com.example.core.CallQualityLevel
import com.example.core.ChessEngine
import com.example.core.ChessState
import com.example.core.GameEngine
import com.example.core.WebRtcCallManager
import com.example.data.ChatRepository
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.SyncStatus
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class PureLogicUnitTest {

    @Test
    fun `chess moves white and black pieces exports FEN and resolves UCI AI moves`() {
        val players = listOf("u1", "ai_chess_local")
        val names = mapOf("u1" to "Alice", "ai_chess_local" to "IA Locale (1500 ELO)")

        val initial = ChessState(aiElo = 1500, mode = "AI_LOCAL")
        assertEquals(1500, initial.aiElo)
        assertEquals("W", initial.turn)
        assertEquals("♟", ChessEngine.filledPieceGlyph('P'))
        assertEquals("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", ChessEngine.toFen(initial))

        val whiteLegal = ChessEngine.legalMovesFrom(initial, 52).map { it.to }
        assertTrue(36 in whiteLegal)

        val (afterWhite, nextTurn, winner) = ChessEngine.makeMove(initial, players, names, 52, 36, 'Q')
        assertEquals("B", afterWhite.turn)
        assertEquals(1, nextTurn)
        assertEquals(null, winner)
        assertEquals('P', afterWhite.pieceAt(36))
        assertEquals('.', afterWhite.pieceAt(52))

        val e7e5 = ChessEngine.findLegalMoveByUci(afterWhite, "e7e5")
        assertNotNull(e7e5)
        for (elo in listOf(400, 1500, 3500)) {
            val aiMove = ChessEngine.pickLocalAiMove(afterWhite, elo)
            assertNotNull(aiMove)
            assertTrue(ChessEngine.toUci(aiMove!!) in ChessEngine.legalMovesUci(afterWhite))
        }
    }

    @Test
    fun `chess plays sequentially to checkmate and supports pass-and-play and resign`() {
        val passPlayers = listOf("u1")
        val passNames = mapOf("u1" to "Alice")
        var state = ChessState(mode = "PASS_AND_PLAY")

        fun playUci(uci: String): String? {
            val mv = ChessEngine.findLegalMoveByUci(state, uci)
            assertNotNull("Expected legal move $uci", mv)
            val (nextState, _, winnerName) = ChessEngine.makeMove(state, passPlayers, passNames, mv!!.from, mv.to, mv.promotion ?: 'Q')
            state = nextState
            return winnerName
        }

        // Scholar's Mate: 1. e4 e5 2. Qh5 Nc6 3. Bc4 Nf6 4. Qxf7#
        assertEquals(null, playUci("e2e4"))
        assertEquals("B", state.turn)
        assertEquals(null, playUci("e7e5"))
        assertEquals("W", state.turn)
        assertEquals(null, playUci("d1h5"))
        assertEquals(null, playUci("b8c6"))
        assertEquals(null, playUci("f1c4"))
        assertEquals(null, playUci("g8f6"))
        val checkmateWinner = playUci("h5f7")
        assertNotNull(checkmateWinner)
        assertEquals("WHITE", state.result)
        assertEquals("Échec et mat", state.resultReason)
        assertEquals(7, state.moves.size)

        // Resign test in 2-player mode
        val pvpPlayers = listOf("u1", "u2")
        val pvpNames = mapOf("u1" to "Alice", "u2" to "Bob")
        val fresh = ChessState(mode = "PVP")
        val (resignedState, _, winnerName) = ChessEngine.resign(fresh, pvpPlayers, pvpNames, "W")
        assertEquals("BLACK", resignedState.result)
        assertEquals("Abandon", resignedState.resultReason)
        assertEquals("Bob", winnerName)
    }

    @Test
    fun `truth or dare spins bottle lets challenger write custom order and advances turns`() {
        val players = listOf("u1", "u2")
        val names = mapOf("u1" to "Alice", "u2" to "Bob")

        var tod = GameEngine.TruthOrDareState()
        assertEquals("SPIN", tod.phase)

        tod = GameEngine.changeTruthOrDareTheme(tod, GameEngine.TruthOrDareTheme.SOIREE)
        assertEquals(GameEngine.TruthOrDareTheme.SOIREE, tod.parsedTheme)

        tod = GameEngine.spinTruthOrDareBottle(tod, players, names, 0, "u1")
        assertEquals("ASSIGN", tod.phase)
        assertEquals("u1", tod.challengerUid)
        assertEquals("u2", tod.targetUid)
        assertTrue(tod.bottleAngleDeg >= 1440f)

        tod = GameEngine.submitTruthOrDareOrder(tod, names, "ACTION", "Fais un compliment épique au groupe")
        assertEquals("REVEAL", tod.phase)
        assertEquals("ACTION", tod.chosenType)
        assertEquals("Fais un compliment épique au groupe", tod.promptText)

        val (nextTod, nextIdx) = GameEngine.completeTruthOrDareTurn(tod, players, names, 0)
        assertEquals("SPIN", nextTod.phase)
        assertEquals(2, nextTod.round)
        assertEquals(1, nextIdx)

        // Fallback suggestion helper works without AI
        val fallbackPicked = GameEngine.pickTruthOrDareChoice(nextTod, players, names, 1, "VERITE")
        assertEquals("REVEAL", fallbackPicked.phase)
        assertTrue(fallbackPicked.promptText.isNotBlank())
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
    fun `ludo enforces outer track 0 to 50 home lane 51 to 55 and goal 56`() {
        val players = listOf("p0", "p1", "p2", "p3")
        val names = mapOf("p0" to "P0", "p1" to "P1", "p2" to "P2", "p3" to "P3")

        // Entering from base requires 6
        assertTrue(!GameEngine.canMoveLudoToken(-1, 5))
        assertTrue(GameEngine.canMoveLudoToken(-1, 6))

        // Exact roll to reach goal 56
        assertTrue(GameEngine.canMoveLudoToken(53, 3))
        assertTrue(!GameEngine.canMoveLudoToken(53, 4))
        assertTrue(!GameEngine.canMoveLudoToken(56, 1))

        // Home entrances align right before each player's colored stretch (50, 11, 24, 37)
        assertEquals(50, GameEngine.toAbsoluteTrackIndex(0, 50))
        assertEquals(11, GameEngine.toAbsoluteTrackIndex(1, 50))
        assertEquals(24, GameEngine.toAbsoluteTrackIndex(2, 50))
        assertEquals(37, GameEngine.toAbsoluteTrackIndex(3, 50))

        // Capture works on non-safe outer track (0..50)
        // P0 at relPos 14 (abs 14, not safe); P1 at relPos 1 (abs 14)
        val captureState = com.example.core.LudoState(
            tokens = mapOf(
                "p0" to listOf(10, -1, -1, -1),
                "p1" to listOf(1, -1, -1, -1),
            ),
            dice = 4,
            hasRolled = true,
        )
        val (afterCapture, nextIdx, winner) = GameEngine.moveLudoToken(captureState, players, names, 0, 0)
        assertEquals(14, afterCapture.tokens["p0"]?.get(0))
        assertEquals(-1, afterCapture.tokens["p1"]?.get(0))
        assertEquals(0, nextIdx) // Extra turn granted on capture
        assertEquals(null, winner)

        // Win condition triggers at 56 for all 4 tokens
        val almostWon = com.example.core.LudoState(
            tokens = mapOf(
                "p0" to listOf(56, 56, 56, 54),
                "p1" to listOf(-1, -1, -1, -1),
            ),
            dice = 2,
            hasRolled = true,
        )
        val (wonState, _, wonName) = GameEngine.moveLudoToken(almostWon, players, names, 0, 3)
        assertEquals(listOf(56, 56, 56, 56), wonState.tokens["p0"])
        assertEquals("P0", wonName)
    }

    @Test
    fun `friend status defaults likedByUids safely`() {
        val status = com.example.model.FriendStatus(
            id = "s1",
            authorUid = "u1",
            likedByUids = listOf("u2", "u3"),
        )
        assertEquals(2, status.likedByUids.size)
        assertTrue("u2" in status.likedByUids)
    }

    @Test
    fun `chess progresses past move 1 and 2 across PASS_AND_PLAY, AI_LOCAL and PVP`() {
        // AI_LOCAL: human plays white 1.e4, local AI plays black 1..., human plays 2.Nf3
        val aiPlayers = listOf("u1", "ai_chess_local")
        val aiNames = mapOf("u1" to "Alice", "ai_chess_local" to "IA Locale")
        val s0 = ChessState(aiElo = 400, mode = "AI_LOCAL")
        val m1 = ChessEngine.findLegalMoveByUci(s0, "e2e4")!!
        val (s1, turn1, _) = ChessEngine.makeMove(s0, aiPlayers, aiNames, m1.from, m1.to, 'Q')
        assertEquals("B", s1.turn)
        assertEquals(1, turn1)

        val aiReply = ChessEngine.pickLocalAiMove(s1, s1.aiElo)!!
        val (s2, turn2, _) = ChessEngine.makeMove(s1, aiPlayers, aiNames, aiReply.from, aiReply.to, aiReply.promotion ?: 'Q')
        assertEquals("W", s2.turn)
        assertEquals(0, turn2)
        val m2 = ChessEngine.findLegalMoveByUci(s2, "g1f3")!!
        val (s3, turn3, _) = ChessEngine.makeMove(s2, aiPlayers, aiNames, m2.from, m2.to, 'Q')
        assertEquals("B", s3.turn)
        assertEquals(1, turn3)
        assertEquals(3, s3.moves.size)

        // PVP: alternating white and black turns
        val pvpPlayers = listOf("u1", "u2")
        val pvpNames = mapOf("u1" to "Alice", "u2" to "Bob")
        val p0 = ChessState(mode = "PVP")
        val w1 = ChessEngine.findLegalMoveByUci(p0, "d2d4")!!
        val (p1, pTurn1, _) = ChessEngine.makeMove(p0, pvpPlayers, pvpNames, w1.from, w1.to, 'Q')
        assertEquals("B", p1.turn)
        assertEquals(1, pTurn1)
        val b1 = ChessEngine.findLegalMoveByUci(p1, "d7d5")!!
        val (p2, pTurn2, _) = ChessEngine.makeMove(p1, pvpPlayers, pvpNames, b1.from, b1.to, 'Q')
        assertEquals("W", p2.turn)
        assertEquals(0, pTurn2)
        assertEquals(2, p2.moves.size)
    }

    @Test
    fun `ludo transitions smoothly from track 50 into home lane 51 to 55 and goal 56`() {
        val players = listOf("p0", "p1", "p2", "p3")
        val names = mapOf("p0" to "P0", "p1" to "P1", "p2" to "P2", "p3" to "P3")
        val state = com.example.core.LudoState(
            tokens = mapOf(
                "p0" to listOf(49, -1, -1, -1),
                "p1" to listOf(50, -1, -1, -1),
                "p2" to listOf(53, -1, -1, -1),
                "p3" to listOf(55, -1, -1, -1),
            ),
            dice = 3,
            hasRolled = true,
        )
        // P0 at 49 + 3 -> 52 (home stretch square 2)
        val (afterP0, nextAfterP0, _) = GameEngine.moveLudoToken(state, players, names, 0, 0)
        assertEquals(52, afterP0.tokens["p0"]?.get(0))
        assertEquals(1, nextAfterP0)

        // P2 at 53 + 3 -> 56 (goal + extra turn)
        val stateP2 = state.copy(dice = 3, hasRolled = true)
        val (afterP2, nextAfterP2, _) = GameEngine.moveLudoToken(stateP2, players, names, 2, 0)
        assertEquals(56, afterP2.tokens["p2"]?.get(0))
        assertEquals(2, nextAfterP2) // Extra turn on reaching goal 56
    }

    @Test
    fun `unread badge totals exclude archived chats and SuggestionCategory parses safely`() {
        val uid = "me"
        val c1 = Conversation(id = "c1", unreadCountsByUid = mapOf(uid to 4))
        val c2 = Conversation(id = "c2", unreadCountsByUid = mapOf(uid to 6))
        val archived = Conversation(id = "c3", unreadCountsByUid = mapOf(uid to 9), archivedByUids = listOf(uid))

        val totalUnread = listOf(c1, c2, archived)
            .filter { !it.isArchivedFor(uid) }
            .sumOf { it.unreadCountFor(uid) }
        assertEquals(10, totalUnread)

        assertEquals(
            com.example.model.SuggestionCategory.DESIGN,
            com.example.model.SuggestionCategory.fromRaw("DESIGN"),
        )
        assertEquals(
            com.example.model.SuggestionCategory.FONCTIONNALITE,
            com.example.model.SuggestionCategory.fromRaw("UNKNOWN_VALUE"),
        )
    }

    @Test
    fun `reconcileMessages deduplicates confirmed outbox preserves failed items and caps page size`() {
        val t1 = Timestamp(Date(1700000001000L))
        val t2 = Timestamp(Date(1700000002000L))
        val t3 = Timestamp(Date(1700000003000L))
        val t4 = Timestamp(Date(1700000004000L))

        val remote = listOf(
            ChatMessage(id = "m1", text = "Un", createdAt = t1, isPendingSync = false),
            ChatMessage(id = "m2", text = "Deux", createdAt = t2, isPendingSync = false),
            ChatMessage(id = "m3_pending", text = "Trois", createdAt = t3, isPendingSync = true),
        )
        val outbox = listOf(
            // Confirmed remotely -> remote wins with SyncStatus.SENT
            ChatMessage(id = "m2", localId = "m2", text = "Deux", createdAt = t2, syncStatus = SyncStatus.SENDING),
            // Pending local echo that actually failed -> local FAILED must override pending remote
            ChatMessage(
                id = "m3_pending",
                localId = "m3_pending",
                text = "Trois",
                createdAt = t3,
                syncStatus = SyncStatus.FAILED,
                failureReason = "Réseau coupé",
            ),
            // Purely local SENDING message not yet in remote snapshot
            ChatMessage(id = "m4_local", localId = "m4_local", text = "Quatre", createdAt = t4, syncStatus = SyncStatus.SENDING),
        )

        val mergedAll = ChatRepository.reconcileMessages(remote, outbox, limit = 10)
        assertEquals(listOf("m1", "m2", "m3_pending", "m4_local"), mergedAll.map { it.id })
        assertEquals(SyncStatus.SENT, mergedAll[1].syncStatus)
        assertEquals(SyncStatus.FAILED, mergedAll[2].syncStatus)
        assertEquals("Réseau coupé", mergedAll[2].failureReason)
        assertEquals(SyncStatus.SENDING, mergedAll[3].syncStatus)

        // Pagination cap keeps the most recent N chronological messages
        val capped = ChatRepository.reconcileMessages(remote, outbox, limit = 2)
        assertEquals(listOf("m3_pending", "m4_local"), capped.map { it.id })
    }

    @Test
    fun `classifyCallQuality maps RTT and packet loss thresholds accurately`() {
        assertEquals(CallQualityLevel.UNKNOWN, WebRtcCallManager.classifyCallQuality(null, null))
        assertEquals(CallQualityLevel.EXCELLENT, WebRtcCallManager.classifyCallQuality(75, 0.2))
        assertEquals(CallQualityLevel.EXCELLENT, WebRtcCallManager.classifyCallQuality(150, 1.9))
        assertEquals(CallQualityLevel.FAIR, WebRtcCallManager.classifyCallQuality(220, 2.5))
        assertEquals(CallQualityLevel.FAIR, WebRtcCallManager.classifyCallQuality(350, 5.9))
        assertEquals(CallQualityLevel.POOR, WebRtcCallManager.classifyCallQuality(420, 0.5))
        assertEquals(CallQualityLevel.POOR, WebRtcCallManager.classifyCallQuality(90, 7.5))
    }

    @Test
    fun `chess clock deducts move time formats low time and ends game on timeout`() {
        val players = listOf("u1", "u2")
        val names = mapOf("u1" to "Alice", "u2" to "Bob")
        val initial = ChessState(aiElo = 0, mode = "PVP", timeControlSeconds = 60)
        assertTrue(initial.hasClock)
        assertEquals(60_000L, initial.whiteTimeMs)
        assertEquals(60_000L, initial.blackTimeMs)
        assertEquals(0L, initial.lastMoveTimestampMs)
        assertEquals("01:00", ChessEngine.formatClockMs(60_000L))
        assertEquals("0:12.4", ChessEngine.formatClockMs(12_450L))

        // First move starts the clock without deducting before game begins
        val t0 = 1_000_000L
        val (afterW1, _, _) = ChessEngine.makeMove(initial, players, names, 52, 36, 'Q', nowMs = t0)
        assertEquals(60_000L, afterW1.whiteTimeMs)
        assertEquals(60_000L, afterW1.blackTimeMs)
        assertEquals(t0, afterW1.lastMoveTimestampMs)

        // Black takes 15 seconds to reply
        val t1 = t0 + 15_000L
        assertEquals(45_000L, ChessEngine.remainingTimeMs(afterW1, "B", t1))
        val (afterB1, _, _) = ChessEngine.makeMove(afterW1, players, names, 12, 28, 'Q', nowMs = t1)
        assertEquals(45_000L, afterB1.blackTimeMs)
        assertEquals(60_000L, afterB1.whiteTimeMs)
        assertEquals(t1, afterB1.lastMoveTimestampMs)

        // White exceeds remaining 60 seconds -> loses on time
        val tTimeout = t1 + 61_000L
        assertEquals(0L, ChessEngine.remainingTimeMs(afterB1, "W", tTimeout))
        val (lateMoveState, _, lateWinner) = ChessEngine.makeMove(afterB1, players, names, 62, 45, 'Q', nowMs = tTimeout)
        assertEquals("BLACK", lateMoveState.result)
        assertEquals("Temps écoulé", lateMoveState.resultReason)
        assertEquals("Bob", lateWinner)
        assertEquals(0L, lateMoveState.whiteTimeMs)

        // Direct timeout helper also ends the game cleanly
        val (timeoutBState, _, timeoutBWinner) = ChessEngine.timeout(afterW1, players, names, "B")
        assertEquals("WHITE", timeoutBState.result)
        assertEquals("Temps écoulé", timeoutBState.resultReason)
        assertEquals("Alice", timeoutBWinner)
        assertEquals(0L, timeoutBState.blackTimeMs)
    }

    @Test
    fun `formatUnreadBadge caps at 500+ and computeTotalUnreadCount excludes archived and blocked direct peers`() {
        assertEquals("0", com.example.model.formatUnreadBadge(0))
        assertEquals("1", com.example.model.formatUnreadBadge(1))
        assertEquals("499", com.example.model.formatUnreadBadge(499))
        assertEquals("500", com.example.model.formatUnreadBadge(500))
        assertEquals("500+", com.example.model.formatUnreadBadge(501))
        assertEquals("500+", com.example.model.formatUnreadBadge(1250))

        val uid = "me"
        val groupHuge = Conversation(
            id = "g1",
            type = com.example.model.ConversationType.GROUP.name,
            memberUids = listOf(uid, "u2", "u3"),
            unreadCountsByUid = mapOf(uid to 642),
        )
        assertEquals("500+", groupHuge.formattedUnreadCountFor(uid))

        val blockedDirect = Conversation(
            id = "d_blocked",
            type = com.example.model.ConversationType.DIRECT.name,
            memberUids = listOf(uid, "spammer"),
            unreadCountsByUid = mapOf(uid to 25),
        )
        val archivedDirect = Conversation(
            id = "d_archived",
            type = com.example.model.ConversationType.DIRECT.name,
            memberUids = listOf(uid, "u4"),
            archivedByUids = listOf(uid),
            unreadCountsByUid = mapOf(uid to 12),
        )
        val activeDirect = Conversation(
            id = "d_ok",
            type = com.example.model.ConversationType.DIRECT.name,
            memberUids = listOf(uid, "friend"),
            unreadCountsByUid = mapOf(uid to 8),
        )

        val total = com.example.model.computeTotalUnreadCount(
            conversations = listOf(groupHuge, blockedDirect, archivedDirect, activeDirect),
            currentUserId = uid,
            blockedUids = setOf("spammer"),
        )
        assertEquals(650, total)
        assertEquals("500+", com.example.model.formatUnreadBadge(total))
    }
}


