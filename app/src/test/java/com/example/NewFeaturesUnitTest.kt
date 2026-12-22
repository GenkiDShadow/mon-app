package com.example

import com.example.core.ChatBackgroundStyle
import com.example.core.QuotaGuard
import com.example.core.YamiAccentTheme
import com.example.core.YamiSmartPulseScanner
import com.example.data.ChatRepository
import com.example.model.Conversation
import com.example.model.ConversationType
import com.example.model.computeTotalUnreadCount
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewFeaturesUnitTest {

    @After
    fun tearDown() {
        QuotaGuard.nowMsProvider = { System.currentTimeMillis() }
        QuotaGuard.resetAll()
    }

    @Test
    fun smartPulseScanner_stopsAutomaticallyAfterThreeIdleCycles() = runBlocking {
        var scans = 0
        val delays = mutableListOf<Long>()
        val scanner = YamiSmartPulseScanner(
            intervalMs = 10_000L,
            maxIdleCycles = 3,
            isPaused = { false },
            delayFn = { ms -> delays.add(ms) },
            scanBlock = {
                scans += 1
                false // no new notifications
            },
        )

        scanner.wake(this)
        // Wait for coroutine launched on this scope to finish idle cycles
        kotlinx.coroutines.yield()
        var guard = 0
        while (scanner.isRunning.value && guard < 20) {
            kotlinx.coroutines.yield()
            guard += 1
        }

        assertEquals(3, scans)
        assertEquals(3, scanner.totalCycles.value)
        assertFalse(scanner.isRunning.value)
        assertTrue(delays.all { it == 10_000L })
    }

    @Test
    fun smartPulseScanner_resetsIdleCountOnActivityThenStops() = runBlocking {
        val sequence = listOf(false, false, true, false, false, false)
        var idx = 0
        val scanner = YamiSmartPulseScanner(
            intervalMs = 10_000L,
            maxIdleCycles = 3,
            isPaused = { false },
            delayFn = { },
            scanBlock = {
                val res = sequence.getOrElse(idx) { false }
                idx += 1
                res
            },
        )

        scanner.wake(this)
        var guard = 0
        while (scanner.isRunning.value && guard < 30) {
            kotlinx.coroutines.yield()
            guard += 1
        }

        // 2 idle -> 1 active (resets idle counter to 0) -> 3 idle (stops) = 6 total scans
        assertEquals(6, scanner.totalCycles.value)
        assertFalse(scanner.isRunning.value)
    }

    @Test
    fun smartPulseScanner_doesNotStartWhenPaused() = runBlocking {
        var scans = 0
        val scanner = YamiSmartPulseScanner(
            intervalMs = 10_000L,
            maxIdleCycles = 3,
            isPaused = { true },
            delayFn = { },
            scanBlock = {
                scans += 1
                true
            },
        )

        scanner.wake(this)
        kotlinx.coroutines.yield()

        assertEquals(0, scans)
        assertFalse(scanner.isRunning.value)
    }

    @Test
    fun smartPulseScanner_canWakeAgainAfterStopping() = runBlocking {
        var scans = 0
        val scanner = YamiSmartPulseScanner(
            intervalMs = 10_000L,
            maxIdleCycles = 2,
            isPaused = { false },
            delayFn = { },
            scanBlock = {
                scans += 1
                false
            },
        )

        scanner.wake(this)
        var guard = 0
        while (scanner.isRunning.value && guard < 20) {
            kotlinx.coroutines.yield()
            guard += 1
        }
        assertEquals(2, scans)
        assertFalse(scanner.isRunning.value)

        // Wake again simulates a new incoming message or notification
        scanner.wake(this)
        guard = 0
        while (scanner.isRunning.value && guard < 20) {
            kotlinx.coroutines.yield()
            guard += 1
        }
        assertEquals(4, scans)
        assertFalse(scanner.isRunning.value)
    }

    @Test
    fun quotaGuard_autoRecoversAfterCooldown() {
        var fakeClock = 1_000L
        QuotaGuard.nowMsProvider = { fakeClock }

        QuotaGuard.tripFirestore(cooldownMs = 30_000L)
        assertTrue(QuotaGuard.isFirestorePaused)

        fakeClock += 29_999L
        assertTrue(QuotaGuard.isFirestorePaused)

        fakeClock += 1L
        assertFalse(QuotaGuard.isFirestorePaused)
        assertFalse(QuotaGuard.status.value.isFirestorePaused)
    }

    @Test
    fun quotaGuard_aiAutoRecoversAfterCooldown() {
        var fakeClock = 5_000L
        QuotaGuard.nowMsProvider = { fakeClock }

        QuotaGuard.tripAi(cooldownMs = 15_000L)
        assertTrue(QuotaGuard.isAiPaused)

        fakeClock += 15_000L
        assertFalse(QuotaGuard.isAiPaused)
    }

    @Test
    fun accentTheme_mapsAllEightThemesAndLegacyAliases() {
        assertEquals(8, YamiAccentTheme.userSelectable.size)
        assertEquals(YamiAccentTheme.CYAN, YamiAccentTheme.fromId("CYAN"))
        assertEquals(YamiAccentTheme.OCEAN, YamiAccentTheme.fromId("OCEAN"))
        assertEquals(YamiAccentTheme.FOREST, YamiAccentTheme.fromId("FOREST"))
        assertEquals(YamiAccentTheme.EMERALD, YamiAccentTheme.fromId("EMERALD"))
        assertEquals(YamiAccentTheme.NEON, YamiAccentTheme.fromId("NEON"))
        assertEquals(YamiAccentTheme.SUNSET, YamiAccentTheme.fromId("SUNSET"))
        assertEquals(YamiAccentTheme.GOLD, YamiAccentTheme.fromId("GOLD"))
        assertEquals(YamiAccentTheme.AMETHYST, YamiAccentTheme.fromId("AMETHYST"))

        // Legacy alias still migrates cleanly
        assertEquals(YamiAccentTheme.SUNSET, YamiAccentTheme.fromId("CORAL"))
        assertEquals(YamiAccentTheme.CYAN, YamiAccentTheme.fromId(null))
        assertEquals(YamiAccentTheme.CYAN, YamiAccentTheme.fromId("UNKNOWN"))
    }

    @Test
    fun shouldPruneRoomMessages_neverWipesOnEmptyOrPartialCacheSnapshot() {
        // Empty cache snapshot must NEVER delete prefetched/FCM-cached messages
        assertFalse(ChatRepository.shouldPruneRoomMessages(isFromCache = true, activeIds = emptyList(), cachedSyncedCount = 5))
        // Partial cache snapshot must NOT delete newer cached messages
        assertFalse(ChatRepository.shouldPruneRoomMessages(isFromCache = true, activeIds = listOf("m1", "m2"), cachedSyncedCount = 5))
        // Complete cache snapshot can safely prune
        assertTrue(ChatRepository.shouldPruneRoomMessages(isFromCache = true, activeIds = listOf("m1", "m2", "m3"), cachedSyncedCount = 3))
        // Authoritative server snapshot always allowed to reconcile/prune
        assertTrue(ChatRepository.shouldPruneRoomMessages(isFromCache = false, activeIds = emptyList(), cachedSyncedCount = 5))
        assertTrue(ChatRepository.shouldPruneRoomMessages(isFromCache = false, activeIds = listOf("m1"), cachedSyncedCount = 5))
    }

    @Test
    fun chatBackgroundStyle_parsesAllAndFallsBackToDefault() {
        ChatBackgroundStyle.entries.forEach { style ->
            assertEquals(style, ChatBackgroundStyle.fromId(style.id))
        }
        assertEquals(ChatBackgroundStyle.DEFAULT, ChatBackgroundStyle.fromId(null))
        assertEquals(ChatBackgroundStyle.DEFAULT, ChatBackgroundStyle.fromId("INVALID"))
    }

    @Test
    fun computeTotalUnreadCount_excludesAiConversations() {
        val convs = listOf(
            Conversation(
                id = "dm_1",
                type = ConversationType.DIRECT.name,
                memberUids = listOf("me", "alice"),
                unreadCountsByUid = mapOf("me" to 4),
            ),
            Conversation(
                id = "grp_1",
                type = ConversationType.GROUP.name,
                memberUids = listOf("me", "alice", "bob"),
                unreadCountsByUid = mapOf("me" to 7),
            ),
            Conversation(
                id = "ai_bot",
                type = ConversationType.AI.name,
                memberUids = listOf("me"),
                unreadCountsByUid = mapOf("me" to 99),
            ),
        )
        assertEquals(11, computeTotalUnreadCount(convs, "me"))
    }
}
