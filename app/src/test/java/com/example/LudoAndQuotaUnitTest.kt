package com.example

import com.example.core.GameEngine
import com.example.core.LudoState
import com.example.core.QuotaGuard
import com.example.data.ChatRepository
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.ConversationType
import com.example.model.SyncStatus
import com.example.model.computeTotalUnreadCount
import com.example.model.formatUnreadBadge
import com.example.model.isBlockedDirectPeer
import com.google.firebase.Timestamp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Date

class LudoAndQuotaUnitTest {

    private val players = listOf("p0", "p1", "p2", "p3")
    private val names = mapOf(
        "p0" to "Alice",
        "p1" to "Bob",
        "p2" to "Chloe",
        "p3" to "David",
    )

    @Before
    fun setUp() {
        QuotaGuard.resetAll()
    }

    @After
    fun tearDown() {
        QuotaGuard.resetAll()
    }

    // region Ludo Royal (15 tests)

    @Test
    fun `ludo roll returns value in 1 to 6 and cannot roll twice`() {
        val initial = LudoState(
            tokens = players.associateWith { listOf(0, -1, -1, -1) },
        )
        val (rolled, nextIdx) = GameEngine.rollLudoDice(initial, players, names, 0, forcedRoll = 4)
        assertEquals(4, rolled.dice)
        assertTrue(rolled.hasRolled)
        assertEquals(0, nextIdx)

        val (doubleRolled, nextIdx2) = GameEngine.rollLudoDice(rolled, players, names, 0, forcedRoll = 6)
        assertEquals(rolled, doubleRolled)
        assertEquals(0, nextIdx2)
    }

    @Test
    fun `ludo base token requires 6 to exit and enters at relPos 0`() {
        for (d in 1..5) {
            assertFalse(GameEngine.canMoveLudoToken(-1, d))
        }
        assertTrue(GameEngine.canMoveLudoToken(-1, 6))

        val state = LudoState(
            tokens = mapOf("p0" to listOf(-1, -1, -1, -1), "p1" to listOf(-1, -1, -1, -1)),
            dice = 6,
            hasRolled = true,
        )
        val (after, nextIdx, winner) = GameEngine.moveLudoToken(state, players, names, 0, 2)
        assertEquals(listOf(-1, -1, 0, -1), after.tokens["p0"])
        assertEquals(0, nextIdx) // rolling 6 gives extra turn
        assertFalse(after.hasRolled)
        assertNull(winner)
    }

    @Test
    fun `ludo rolling 6 with no movable token keeps turn`() {
        val blockedOn6 = LudoState(
            tokens = mapOf("p0" to listOf(56, 56, 56, 51)),
        )
        val (after, nextIdx) = GameEngine.rollLudoDice(blockedOn6, players, names, 0, forcedRoll = 6)
        assertEquals(6, after.dice)
        assertFalse(after.hasRolled)
        assertEquals(0, nextIdx)
        assertTrue(after.lastEvent.contains("rejouez"))
    }

    @Test
    fun `ludo rolling non-6 with no movable token advances turn`() {
        val allInBase = LudoState(
            tokens = players.associateWith { listOf(-1, -1, -1, -1) },
        )
        val (after, nextIdx) = GameEngine.rollLudoDice(allInBase, players, names, 0, forcedRoll = 3)
        assertEquals(3, after.dice)
        assertFalse(after.hasRolled)
        assertEquals(1, nextIdx)
    }

    @Test
    fun `ludo move without rolling is rejected as no-op`() {
        val state = LudoState(
            tokens = mapOf("p0" to listOf(5, -1, -1, -1)),
            dice = 0,
            hasRolled = false,
        )
        val (after, nextIdx, winner) = GameEngine.moveLudoToken(state, players, names, 0, 0)
        assertEquals(state, after)
        assertEquals(0, nextIdx)
        assertNull(winner)
    }

    @Test
    fun `ludo invalid token index is rejected safely`() {
        val state = LudoState(
            tokens = mapOf("p0" to listOf(5, -1, -1, -1)),
            dice = 4,
            hasRolled = true,
        )
        val (neg, _, _) = GameEngine.moveLudoToken(state, players, names, 0, -1)
        val (oob, _, _) = GameEngine.moveLudoToken(state, players, names, 0, 4)
        assertEquals(state, neg)
        assertEquals(state, oob)
    }

    @Test
    fun `ludo exact roll to 56 required overshoot rejected`() {
        assertFalse(GameEngine.canMoveLudoToken(54, 3))
        assertTrue(GameEngine.canMoveLudoToken(54, 2))
        assertTrue(GameEngine.canMoveLudoToken(55, 1))
        assertFalse(GameEngine.canMoveLudoToken(55, 2))

        val state = LudoState(
            tokens = mapOf("p0" to listOf(54, -1, -1, -1)),
            dice = 3,
            hasRolled = true,
        )
        val (after, nextIdx, _) = GameEngine.moveLudoToken(state, players, names, 0, 0)
        assertEquals(state, after)
        assertEquals(0, nextIdx)
    }

    @Test
    fun `ludo capture sends opponent to base and grants extra turn`() {
        // P0 at 10 + 4 -> rel 14 (abs 14, not safe). P1 starts at 13, rel 1 = abs 14.
        val state = LudoState(
            tokens = mapOf(
                "p0" to listOf(10, -1, -1, -1),
                "p1" to listOf(1, -1, -1, -1),
            ),
            dice = 4,
            hasRolled = true,
        )
        val (after, nextIdx, winner) = GameEngine.moveLudoToken(state, players, names, 0, 0)
        assertEquals(14, after.tokens["p0"]?.get(0))
        assertEquals(-1, after.tokens["p1"]?.get(0))
        assertEquals(0, nextIdx)
        assertNull(winner)
        assertTrue(after.lastEvent.contains("Bob"))
        assertTrue(after.lastEvent.contains("rejoue"))
    }

    @Test
    fun `ludo capture on all 8 safe squares is blocked`() {
        for (safeAbs in GameEngine.LUDO_SAFE_SQUARES) {
            val p1Rel = (safeAbs - 13).mod(52)
            if (p1Rel !in 0..50) continue
            val p0StartRel = (safeAbs - 2).mod(52)
            if (p0StartRel !in 0..48) continue
            val state = LudoState(
                tokens = mapOf(
                    "p0" to listOf(p0StartRel, -1, -1, -1),
                    "p1" to listOf(p1Rel, -1, -1, -1),
                ),
                dice = 2,
                hasRolled = true,
            )
            val (after, nextIdx, _) = GameEngine.moveLudoToken(state, players, names, 0, 0)
            assertEquals("Safe square $safeAbs should protect P1", p1Rel, after.tokens["p1"]?.get(0))
            assertEquals("No capture extra turn on safe square $safeAbs", 1, nextIdx)
        }
    }

    @Test
    fun `ludo double capture returns both opponents and lists both names`() {
        // Target abs = 30 (not safe). P0 at 26+4=30. P1 offset 13 -> rel 17. P2 offset 26 -> rel 4.
        val state = LudoState(
            tokens = mapOf(
                "p0" to listOf(26, -1, -1, -1),
                "p1" to listOf(17, -1, -1, -1),
                "p2" to listOf(4, -1, -1, -1),
            ),
            dice = 4,
            hasRolled = true,
        )
        val (after, nextIdx, _) = GameEngine.moveLudoToken(state, players, names, 0, 0)
        assertEquals(30, after.tokens["p0"]?.get(0))
        assertEquals(-1, after.tokens["p1"]?.get(0))
        assertEquals(-1, after.tokens["p2"]?.get(0))
        assertEquals(0, nextIdx)
        assertTrue(after.lastEvent.contains("2 pions"))
        assertTrue(after.lastEvent.contains("Bob"))
        assertTrue(after.lastEvent.contains("Chloe"))
    }

    @Test
    fun `ludo reaching goal 56 grants extra turn`() {
        val state = LudoState(
            tokens = mapOf("p0" to listOf(52, 0, -1, -1)),
            dice = 4,
            hasRolled = true,
        )
        val (after, nextIdx, winner) = GameEngine.moveLudoToken(state, players, names, 0, 0)
        assertEquals(56, after.tokens["p0"]?.get(0))
        assertEquals(0, nextIdx)
        assertNull(winner)
    }

    @Test
    fun `ludo winning locks subsequent rolls and moves`() {
        val almostWon = LudoState(
            tokens = mapOf("p0" to listOf(56, 56, 56, 55), "p1" to listOf(0, -1, -1, -1)),
            dice = 1,
            hasRolled = true,
        )
        val (won, _, winner) = GameEngine.moveLudoToken(almostWon, players, names, 0, 3)
        assertEquals("Alice", winner)
        assertTrue(GameEngine.isLudoGameWon(won, "p0"))

        val (afterRoll, _) = GameEngine.rollLudoDice(won, players, names, 0, forcedRoll = 6)
        assertEquals(won, afterRoll)
        val (afterMove, _, moveWinner) = GameEngine.moveLudoToken(
            won.copy(dice = 1, hasRolled = true),
            players,
            names,
            0,
            0,
        )
        assertEquals(won.copy(dice = 1, hasRolled = true), afterMove)
        assertNull(moveWinner)
    }

    @Test
    fun `ludo getMovableLudoTokenIndices returns exact legal indices`() {
        val state = LudoState(
            tokens = mapOf("p0" to listOf(-1, 10, 54, 56)),
            dice = 3,
            hasRolled = true,
        )
        assertEquals(listOf(1), GameEngine.getMovableLudoTokenIndices(state, "p0"))

        val state6 = state.copy(dice = 6)
        assertEquals(listOf(0, 1), GameEngine.getMovableLudoTokenIndices(state6, "p0"))

        val unrolled = state.copy(hasRolled = false)
        assertTrue(GameEngine.getMovableLudoTokenIndices(unrolled, "p0").isEmpty())
    }

    @Test
    fun `ludo isLudoGameWon returns true only when all 4 tokens at 56`() {
        assertTrue(GameEngine.isLudoGameWon(LudoState(mapOf("p0" to listOf(56, 56, 56, 56))), "p0"))
        assertFalse(GameEngine.isLudoGameWon(LudoState(mapOf("p0" to listOf(56, 56, 56, 55))), "p0"))
        assertFalse(GameEngine.isLudoGameWon(LudoState(mapOf("p0" to listOf(56, 56))), "p0"))
        assertFalse(GameEngine.isLudoGameWon(LudoState(), "p0"))
    }

    @Test
    fun `ludo toAbsoluteTrackIndex wraps cleanly modulo 52 for all 4 players`() {
        assertEquals(0, GameEngine.toAbsoluteTrackIndex(0, 0))
        assertEquals(13, GameEngine.toAbsoluteTrackIndex(1, 0))
        assertEquals(26, GameEngine.toAbsoluteTrackIndex(2, 0))
        assertEquals(39, GameEngine.toAbsoluteTrackIndex(3, 0))
        assertEquals(0, GameEngine.toAbsoluteTrackIndex(1, 39))
        assertEquals(11, GameEngine.toAbsoluteTrackIndex(2, 37))
        assertEquals(38, GameEngine.toAbsoluteTrackIndex(3, 51))
    }

    // endregion

    // region QuotaGuard (8 tests)

    @Test
    fun `quota guard detects RESOURCE_EXHAUSTED text variants including typo quatz`() {
        assertTrue(QuotaGuard.isQuotaError(RuntimeException("RESOURCE_EXHAUSTED: quota exceeded")))
        assertTrue(QuotaGuard.isQuotaError(RuntimeException("resource exhausted for project")))
        assertTrue(QuotaGuard.isQuotaError(RuntimeException("Ressource_exhausted: quatz limit exceeded")))
    }

    @Test
    fun `quota guard detects HTTP 429 and rate limit and too many requests`() {
        assertTrue(QuotaGuard.isQuotaError(RuntimeException("HTTP 429 from backend")))
        assertTrue(QuotaGuard.isQuotaError(RuntimeException("Rate limit exceeded")))
        assertTrue(QuotaGuard.isQuotaError(RuntimeException("Too many requests right now")))
    }

    @Test
    fun `quota guard detects quota error in nested cause chain`() {
        val root = IllegalStateException("RESOURCE_EXHAUSTED: daily quota")
        val wrapped = RuntimeException("wrapper", IllegalArgumentException("mid", root))
        assertTrue(QuotaGuard.isQuotaError(wrapped))
    }

    @Test
    fun `quota guard ignores ordinary network and permission errors`() {
        assertFalse(QuotaGuard.isQuotaError(null))
        assertFalse(QuotaGuard.isQuotaError(RuntimeException("PERMISSION_DENIED")))
        assertFalse(QuotaGuard.isQuotaError(RuntimeException("Unable to resolve host")))
    }

    @Test
    fun `quota guard trips firestore independently from ai`() {
        QuotaGuard.tripFirestore()
        assertTrue(QuotaGuard.isFirestorePaused)
        assertFalse(QuotaGuard.isAiPaused)
        assertTrue(QuotaGuard.status.value.isAnyPaused)
        assertEquals(QuotaGuard.DEFAULT_FIRESTORE_MESSAGE, QuotaGuard.status.value.firestoreMessage)
    }

    @Test
    fun `quota guard trips ai independently from firestore`() {
        QuotaGuard.tripAi()
        assertTrue(QuotaGuard.isAiPaused)
        assertFalse(QuotaGuard.isFirestorePaused)
        assertTrue(QuotaGuard.status.value.isAnyPaused)
        assertEquals(QuotaGuard.DEFAULT_AI_MESSAGE, QuotaGuard.status.value.aiMessage)
    }

    @Test
    fun `quota guard resetFirestore clears pause and increments retryVersion`() {
        val v0 = QuotaGuard.status.value.retryVersion
        QuotaGuard.tripFirestore()
        QuotaGuard.tripAi()
        QuotaGuard.resetFirestore()
        assertFalse(QuotaGuard.isFirestorePaused)
        assertTrue(QuotaGuard.isAiPaused)
        assertEquals(v0 + 1, QuotaGuard.status.value.retryVersion)
    }

    @Test
    fun `quota guard resetAll clears both pauses and increments retryVersion`() {
        val v0 = QuotaGuard.status.value.retryVersion
        QuotaGuard.tripFirestore()
        QuotaGuard.tripAi()
        QuotaGuard.resetAll()
        assertFalse(QuotaGuard.isFirestorePaused)
        assertFalse(QuotaGuard.isAiPaused)
        assertFalse(QuotaGuard.status.value.isAnyPaused)
        assertEquals(v0 + 1, QuotaGuard.status.value.retryVersion)
        assertEquals(
            QuotaGuard.DEFAULT_FIRESTORE_MESSAGE,
            QuotaGuard.friendlyFirestoreMessage(RuntimeException("quota exceeded"), "fallback"),
        )
        assertEquals(
            "fallback",
            QuotaGuard.friendlyFirestoreMessage(RuntimeException("other"), "fallback"),
        )
    }

    // endregion

    // region Messaging outbox, blocklist, badges (9 tests)

    @Test
    fun `reconcileMessages prefers remote SENT over local SENDING`() {
        val t = Timestamp(Date(1700000010000L))
        val remote = listOf(ChatMessage(id = "m1", text = "Salut", createdAt = t, isPendingSync = false))
        val outbox = listOf(ChatMessage(id = "m1", localId = "m1", text = "Salut", createdAt = t, syncStatus = SyncStatus.SENDING))
        val merged = ChatRepository.reconcileMessages(remote, outbox, limit = 20)
        assertEquals(1, merged.size)
        assertEquals(SyncStatus.SENT, merged.first().syncStatus)
    }

    @Test
    fun `reconcileMessages preserves local FAILED over pending remote echo`() {
        val t = Timestamp(Date(1700000010000L))
        val remote = listOf(ChatMessage(id = "m1", text = "Salut", createdAt = t, isPendingSync = true))
        val outbox = listOf(
            ChatMessage(
                id = "m1",
                localId = "m1",
                text = "Salut",
                createdAt = t,
                syncStatus = SyncStatus.FAILED,
                failureReason = "Quota atteint",
            )
        )
        val merged = ChatRepository.reconcileMessages(remote, outbox, limit = 20)
        assertEquals(SyncStatus.FAILED, merged.first().syncStatus)
        assertEquals("Quota atteint", merged.first().failureReason)
    }

    @Test
    fun `reconcileMessages appends purely local SENDING message chronologically`() {
        val t1 = Timestamp(Date(1700000001000L))
        val t2 = Timestamp(Date(1700000005000L))
        val remote = listOf(ChatMessage(id = "r1", text = "Premier", createdAt = t1))
        val outbox = listOf(ChatMessage(id = "l1", localId = "l1", text = "Local", createdAt = t2, syncStatus = SyncStatus.SENDING))
        val merged = ChatRepository.reconcileMessages(remote, outbox, limit = 20)
        assertEquals(listOf("r1", "l1"), merged.map { it.id })
    }

    @Test
    fun `reconcileMessages deduplicates duplicate remote ids cleanly`() {
        val t1 = Timestamp(Date(1700000001000L))
        val t2 = Timestamp(Date(1700000002000L))
        val remote = listOf(
            ChatMessage(id = "dup", text = "V1", createdAt = t1),
            ChatMessage(id = "dup", text = "V2", createdAt = t2),
        )
        val merged = ChatRepository.reconcileMessages(remote, emptyList(), limit = 20)
        assertEquals(1, merged.size)
        assertNotNull(merged.first().id)
    }

    @Test
    fun `reconcileMessages handles empty remote and non-empty outbox`() {
        val t1 = Timestamp(Date(1700000001000L))
        val outbox = listOf(
            ChatMessage(id = "o1", localId = "o1", text = "Hors-ligne", createdAt = t1, syncStatus = SyncStatus.FAILED)
        )
        val merged = ChatRepository.reconcileMessages(emptyList(), outbox, limit = 20)
        assertEquals(listOf("o1"), merged.map { it.id })
        assertEquals(SyncStatus.FAILED, merged.first().syncStatus)
    }

    @Test
    fun `reconcileMessages respects limit parameter keeping newest messages`() {
        val msgs = (1..10).map { i ->
            ChatMessage(id = "m$i", text = "Msg $i", createdAt = Timestamp(Date(1700000000000L + i * 1000L)))
        }
        val merged = ChatRepository.reconcileMessages(msgs, emptyList(), limit = 3)
        assertEquals(listOf("m8", "m9", "m10"), merged.map { it.id })
    }

    @Test
    fun `isBlockedDirectPeer detects blocked peer in DIRECT and ignores GROUP`() {
        val direct = Conversation(
            id = "d1",
            type = ConversationType.DIRECT.name,
            memberUids = listOf("me", "bad"),
        )
        val group = Conversation(
            id = "g1",
            type = ConversationType.GROUP.name,
            memberUids = listOf("me", "bad", "good"),
        )
        assertTrue(direct.isBlockedDirectPeer("me", setOf("bad")))
        assertFalse(direct.isBlockedDirectPeer("me", setOf("other")))
        assertFalse(group.isBlockedDirectPeer("me", setOf("bad")))
    }

    @Test
    fun `formatUnreadBadge handles negative zero boundary and above 500`() {
        assertEquals("0", formatUnreadBadge(-5))
        assertEquals("0", formatUnreadBadge(0))
        assertEquals("500", formatUnreadBadge(500))
        assertEquals("500+", formatUnreadBadge(501))
        assertEquals("500+", formatUnreadBadge(9999))
    }

    @Test
    fun `computeTotalUnreadCount clamps negative counts and skips archived and blocked`() {
        val me = "me"
        val list = listOf(
            Conversation(id = "c1", type = ConversationType.DIRECT.name, memberUids = listOf(me, "a"), unreadCountsByUid = mapOf(me to 12)),
            Conversation(id = "c2", type = ConversationType.GROUP.name, memberUids = listOf(me, "b", "c"), unreadCountsByUid = mapOf(me to -3)),
            Conversation(id = "c3", type = ConversationType.DIRECT.name, memberUids = listOf(me, "spam"), unreadCountsByUid = mapOf(me to 50)),
            Conversation(id = "c4", type = ConversationType.DIRECT.name, memberUids = listOf(me, "d"), archivedByUids = listOf(me), unreadCountsByUid = mapOf(me to 7)),
        )
        assertEquals(12, computeTotalUnreadCount(list, me, setOf("spam")))
    }

    // endregion
}
