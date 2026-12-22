package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.GameEngine
import com.example.core.LudoSoundEngine
import com.example.core.LudoState
import com.example.model.GameStatus
import com.example.model.GroupGame
import com.example.ui.theme.YamiTextPrimary
import com.example.ui.theme.YamiTextSecondary
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin

private val LudoPlayerColors = listOf(
    Color(0xFFE53935), // Classic Vivid Red (P0)
    Color(0xFF43A047), // Classic Vivid Green (P1)
    Color(0xFFFBC02D), // Classic Vivid Yellow (P2)
    Color(0xFF1E88E5), // Classic Vivid Blue (P3)
)

private val LudoPlayerLightColors = listOf(
    Color(0xFFFF6F60),
    Color(0xFF76D275),
    Color(0xFFFFF263),
    Color(0xFF6AB7FF),
)

private val LudoPlayerDarkColors = listOf(
    Color(0xFFB71C1C),
    Color(0xFF1B5E20),
    Color(0xFFC49000),
    Color(0xFF0D47A1),
)

private val LudoPlayerTintColors = listOf(
    Color(0xFFFFEBEE),
    Color(0xFFE8F5E9),
    Color(0xFFFFFDE7),
    Color(0xFFE3F2FD),
)

private val LudoGoldBright = Color(0xFFFFD54F)
private val LudoGoldMain = Color(0xFFF59E0B)
private val LudoBorderLight = Color(0xFFCBD5E1)
private val LudoBoardSurface = Color(0xFFF8FAFC)
private val LudoBoardFrameBg = Color(0xFFFFFFFF)
private val LudoStartCells = setOf(1 to 6, 8 to 1, 13 to 8, 6 to 13)

private val LudoTrackCoords: List<Pair<Int, Int>> = listOf(
    1 to 6, 2 to 6, 3 to 6, 4 to 6, 5 to 6,
    6 to 5, 6 to 4, 6 to 3, 6 to 2, 6 to 1, 6 to 0,
    7 to 0,
    8 to 0, 8 to 1, 8 to 2, 8 to 3, 8 to 4, 8 to 5,
    9 to 6, 10 to 6, 11 to 6, 12 to 6, 13 to 6, 14 to 6,
    14 to 7,
    14 to 8, 13 to 8, 12 to 8, 11 to 8, 10 to 8, 9 to 8,
    8 to 9, 8 to 10, 8 to 11, 8 to 12, 8 to 13, 8 to 14,
    7 to 14,
    6 to 14, 6 to 13, 6 to 12, 6 to 11, 6 to 10, 6 to 9,
    5 to 8, 4 to 8, 3 to 8, 2 to 8, 1 to 8, 0 to 8,
    0 to 7, 0 to 6,
)

private val LudoBaseTokenOffsets = listOf(
    listOf(1.6f to 1.6f, 3.4f to 1.6f, 1.6f to 3.4f, 3.4f to 3.4f),
    listOf(10.6f to 1.6f, 12.4f to 1.6f, 10.6f to 3.4f, 12.4f to 3.4f),
    listOf(10.6f to 10.6f, 12.4f to 10.6f, 10.6f to 12.4f, 12.4f to 12.4f),
    listOf(1.6f to 10.6f, 3.4f to 10.6f, 1.6f to 12.4f, 3.4f to 12.4f),
)

private val LudoGoalSlotOffsets: List<List<Pair<Float, Float>>> = listOf(
    // P0 (Left ruby triangle)
    listOf(5.86f to 6.36f, 5.86f to 7.64f, 6.26f to 6.72f, 6.26f to 7.28f),
    // P1 (Top emerald triangle)
    listOf(6.36f to 5.86f, 7.64f to 5.86f, 6.72f to 6.26f, 7.28f to 6.26f),
    // P2 (Right gold triangle)
    listOf(8.14f to 6.36f, 8.14f to 7.64f, 7.74f to 6.72f, 7.74f to 7.28f),
    // P3 (Bottom sapphire triangle)
    listOf(6.36f to 8.14f, 7.64f to 8.14f, 6.72f to 7.74f, 7.28f to 7.74f),
)

private val LudoStackOffsets2 = listOf(-0.15f to -0.10f, 0.15f to 0.10f)
private val LudoStackOffsets3 = listOf(-0.16f to -0.12f, 0.16f to -0.12f, 0f to 0.16f)
private val LudoStackOffsets4 = listOf(-0.15f to -0.15f, 0.15f to -0.15f, -0.15f to 0.15f, 0.15f to 0.15f)

private fun tokenGridCoord(playerIdx: Int, tokenIdx: Int, relPos: Int): Pair<Float, Float> {
    val p = playerIdx.mod(4)
    if (relPos < 0) return LudoBaseTokenOffsets[p][tokenIdx.mod(4)]
    if (relPos in 0..50) {
        val absIdx = GameEngine.toAbsoluteTrackIndex(p, relPos)
        val (c, r) = LudoTrackCoords[absIdx]
        return c.toFloat() to r.toFloat()
    }
    if (relPos in 51..55) {
        val step = relPos - 50 // 1..5 inside the colored home stretch
        return when (p) {
            0 -> step.toFloat() to 7f
            1 -> 7f to step.toFloat()
            2 -> (14 - step).toFloat() to 7f
            else -> 7f to (14 - step).toFloat()
        }
    }
    return LudoGoalSlotOffsets[p][tokenIdx.mod(4)]
}

private data class RenderedLudoToken(
    val uid: String,
    val playerIdx: Int,
    val tokenIdx: Int,
    val relPos: Int,
    val gridX: Float,
    val gridY: Float,
    val scaleFactor: Float,
)

private fun buildRenderedLudoTokens(
    playerUids: List<String>,
    tokenSource: Map<String, List<Int>>,
): List<RenderedLudoToken> {
    data class RawToken(
        val uid: String,
        val playerIdx: Int,
        val tokenIdx: Int,
        val relPos: Int,
        val gx: Float,
        val gy: Float,
    )

    val raw = mutableListOf<RawToken>()
    playerUids.take(4).forEachIndexed { pIdx, uid ->
        val list = tokenSource[uid] ?: listOf(-1, -1, -1, -1)
        list.forEachIndexed { tIdx, relPos ->
            val (gx, gy) = tokenGridCoord(pIdx, tIdx, relPos)
            raw.add(RawToken(uid, pIdx, tIdx, relPos, gx, gy))
        }
    }

    val trackGroups = raw
        .filter { it.relPos in 0..55 }
        .groupBy { round(it.gx).toInt() to round(it.gy).toInt() }

    return raw.map { item ->
        when {
            item.relPos >= 56 -> RenderedLudoToken(
                uid = item.uid,
                playerIdx = item.playerIdx,
                tokenIdx = item.tokenIdx,
                relPos = item.relPos,
                gridX = item.gx,
                gridY = item.gy,
                scaleFactor = 0.76f,
            )
            item.relPos in 0..55 -> {
                val cellKey = round(item.gx).toInt() to round(item.gy).toInt()
                val siblings = trackGroups[cellKey].orEmpty()
                if (siblings.size <= 1) {
                    RenderedLudoToken(item.uid, item.playerIdx, item.tokenIdx, item.relPos, item.gx, item.gy, 1f)
                } else {
                    val idxInCell = siblings.indexOfFirst { it.uid == item.uid && it.tokenIdx == item.tokenIdx }.coerceAtLeast(0)
                    val (dx, dy) = when (siblings.size) {
                        2 -> LudoStackOffsets2[idxInCell.mod(2)]
                        3 -> LudoStackOffsets3[idxInCell.mod(3)]
                        else -> LudoStackOffsets4[idxInCell.mod(4)]
                    }
                    RenderedLudoToken(
                        uid = item.uid,
                        playerIdx = item.playerIdx,
                        tokenIdx = item.tokenIdx,
                        relPos = item.relPos,
                        gridX = item.gx + dx,
                        gridY = item.gy + dy,
                        scaleFactor = 0.82f,
                    )
                }
            }
            else -> RenderedLudoToken(item.uid, item.playerIdx, item.tokenIdx, item.relPos, item.gx, item.gy, 1f)
        }
    }
}

private data class HopAnimationState(
    val tokenKey: String,
    val fromCoord: Pair<Float, Float>,
    val toCoord: Pair<Float, Float>,
)

private data class CaptureReturnAnim(
    val playerIdx: Int,
    val fromCoord: Pair<Float, Float>,
    val toCoord: Pair<Float, Float>,
)

private data class TrailRipple(
    val coord: Pair<Float, Float>,
    val color: Color,
    val alpha: Float,
)

@Composable
fun LudoRoyalBoardSection(
    game: GroupGame,
    state: LudoState,
    currentUserId: String,
    onRollDice: () -> Unit,
    onMoveToken: (Int) -> Unit,
    onRematch: () -> Unit = {},
) {
    val primary = MaterialTheme.colorScheme.primary
    val surfaceElevated = MaterialTheme.colorScheme.surfaceVariant
    val turnUid = game.currentTurnUid()
    val turnPlayerIdx = game.playerUids.indexOf(turnUid)
    val isMyTurn = turnUid == currentUserId && game.parsedStatus == GameStatus.PLAYING
    val myPlayerIdx = game.playerUids.indexOf(currentUserId)
    val myTokens = state.tokens[currentUserId] ?: listOf(-1, -1, -1, -1)

    var isSoundMuted by remember { mutableStateOf(false) }
    val displayedTokens = remember(game.id) { mutableStateMapOf<String, List<Int>>() }
    var activeHopTokenKey by remember(game.id) { mutableStateOf<String?>(null) }
    var hopAnimState by remember(game.id) { mutableStateOf<HopAnimationState?>(null) }
    val hopProgress = remember(game.id) { Animatable(0f) }
    val landSquash = remember(game.id) { Animatable(0f) }
    var trailRipples by remember(game.id) { mutableStateOf<List<TrailRipple>>(emptyList()) }

    var captureBurstCell by remember(game.id) { mutableStateOf<Pair<Float, Float>?>(null) }
    var captureBurstColor by remember(game.id) { mutableStateOf(LudoGoldBright) }
    val captureBurstProgress = remember(game.id) { Animatable(0f) }
    var captureReturnAnim by remember(game.id) { mutableStateOf<CaptureReturnAnim?>(null) }
    val captureReturnProgress = remember(game.id) { Animatable(0f) }

    val goalBurstProgress = remember(game.id) { Animatable(0f) }

    var previousDicePair by remember(game.id) { mutableStateOf(state.dice to state.hasRolled) }
    var displayedDieFace by remember(game.id) { mutableIntStateOf(state.dice) }
    val dieScale = remember(game.id) { Animatable(1f) }
    val dieRotation = remember(game.id) { Animatable(0f) }
    val dieSixBurst = remember(game.id) { Animatable(0f) }

    // Continuous subtle pulse for active yard, safe stars, and movable pawns
    val infiniteTransition = rememberInfiniteTransition(label = "ludo_royal_pulse")
    val pulsePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_phase",
    )
    val bobPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "bob_phase",
    )

    // Tumbling die animation with multi-face cycle + celebratory gold burst on rolling 6
    LaunchedEffect(state.dice, state.hasRolled) {
        val nextPair = state.dice to state.hasRolled
        if (nextPair != previousDicePair && state.dice in 1..6) {
            previousDicePair = nextPair
            LudoSoundEngine.playDiceRoll(muted = isSoundMuted)
            val cycleFaces = listOf(
                ((state.dice + 1) % 6) + 1,
                ((state.dice + 4) % 6) + 1,
                ((state.dice + 2) % 6) + 1,
                ((state.dice + 5) % 6) + 1,
                state.dice,
            )
            dieRotation.snapTo(0f)
            dieScale.snapTo(1.32f)
            cycleFaces.forEachIndexed { idx, face ->
                displayedDieFace = face
                dieRotation.animateTo(
                    targetValue = (idx + 1) * 108f,
                    animationSpec = tween(durationMillis = 68, easing = LinearEasing),
                )
            }
            displayedDieFace = state.dice
            dieScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
            )
            dieRotation.snapTo(0f)
            if (state.dice == 6) {
                LudoSoundEngine.playBonusSix(muted = isSoundMuted)
                dieSixBurst.snapTo(0f)
                dieSixBurst.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
                )
                dieSixBurst.snapTo(0f)
            }
        } else {
            previousDicePair = nextPair
            displayedDieFace = state.dice
        }
    }

    // Ample parabolic step-by-step pawn hop, trail ripples, capture flying return, and goal burst
    LaunchedEffect(game.id, state.tokens) {
        val hasReset = state.tokens.any { (uid, targetList) ->
            val oldList = displayedTokens[uid] ?: return@any false
            targetList.all { it < 0 } && oldList.any { it >= 0 }
        }
        if (displayedTokens.isEmpty() || displayedTokens.keys != state.tokens.keys || hasReset) {
            displayedTokens.clear()
            state.tokens.forEach { (uid, list) -> displayedTokens[uid] = list }
            activeHopTokenKey = null
            hopAnimState = null
            captureBurstCell = null
            captureReturnAnim = null
            trailRipples = emptyList()
            return@LaunchedEffect
        }

        val capturedInfos = mutableListOf<CaptureReturnAnim>()
        var reachedGoal = false
        var wonGame = false

        val advances = mutableListOf<Triple<String, Int, List<Int>>>()
        state.tokens.forEach { (uid, targetList) ->
            val pIdx = game.playerUids.indexOf(uid).coerceAtLeast(0)
            val oldList = displayedTokens[uid] ?: listOf(-1, -1, -1, -1)
            targetList.forEachIndexed { tIdx, newPos ->
                val oldPos = oldList.getOrElse(tIdx) { -1 }
                if (oldPos >= 0 && newPos < 0) {
                    capturedInfos.add(
                        CaptureReturnAnim(
                            playerIdx = pIdx,
                            fromCoord = tokenGridCoord(pIdx, tIdx, oldPos),
                            toCoord = tokenGridCoord(pIdx, tIdx, -1),
                        )
                    )
                } else if (newPos > oldPos) {
                    val pathSteps = if (oldPos < 0) {
                        listOf(0)
                    } else {
                        ((oldPos + 1)..newPos).toList().take(12)
                    }
                    advances.add(Triple(uid, tIdx, pathSteps))
                    if (newPos >= 56) {
                        reachedGoal = true
                        if (targetList.all { it >= 56 }) wonGame = true
                    }
                }
            }
        }

        try {
            advances.forEach { (uid, tIdx, steps) ->
                val pIdx = game.playerUids.indexOf(uid).coerceAtLeast(0)
                val pColor = LudoPlayerColors[pIdx.mod(4)]
                val working = (displayedTokens[uid] ?: listOf(-1, -1, -1, -1)).toMutableList()
                val tokenKey = "${uid}_$tIdx"
                activeHopTokenKey = tokenKey

                steps.forEachIndexed { stepIdx, stepPos ->
                    val fromPos = working.getOrElse(tIdx) { -1 }
                    val fromCoord = tokenGridCoord(pIdx, tIdx, fromPos)
                    val toCoord = tokenGridCoord(pIdx, tIdx, stepPos)
                    hopAnimState = HopAnimationState(
                        tokenKey = tokenKey,
                        fromCoord = fromCoord,
                        toCoord = toCoord,
                    )
                    if (fromPos >= 0) {
                        trailRipples = (trailRipples.map { it.copy(alpha = it.alpha * 0.58f) }
                            .filter { it.alpha > 0.14f } + TrailRipple(fromCoord, pColor, 0.85f))
                            .takeLast(5)
                    }
                    LudoSoundEngine.playTokenStep(stepIdx, muted = isSoundMuted)
                    hopProgress.snapTo(0f)
                    hopProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = if (fromPos < 0) 300 else 185,
                            easing = FastOutSlowInEasing,
                        ),
                    )
                    working[tIdx] = stepPos
                    displayedTokens[uid] = working.toList()
                }
                // Landing squash & stretch bounce
                hopAnimState = null
                landSquash.snapTo(1f)
                landSquash.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                )
            }
            trailRipples = emptyList()

            if (capturedInfos.isNotEmpty()) {
                val cap = capturedInfos.first()
                captureBurstCell = cap.fromCoord
                captureBurstColor = LudoPlayerColors[cap.playerIdx.mod(4)]
                captureReturnAnim = cap
                LudoSoundEngine.playCapture(muted = isSoundMuted)
                captureBurstProgress.snapTo(0f)
                captureReturnProgress.snapTo(0f)
                captureBurstProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
                )
                captureReturnProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 460, easing = FastOutSlowInEasing),
                )
                captureBurstCell = null
                captureReturnAnim = null
            }

            if (wonGame) {
                LudoSoundEngine.playVictory(muted = isSoundMuted)
                goalBurstProgress.snapTo(0f)
                goalBurstProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 950, easing = FastOutSlowInEasing),
                )
                delay(140L)
            } else if (reachedGoal) {
                LudoSoundEngine.playGoal(muted = isSoundMuted)
                goalBurstProgress.snapTo(0f)
                goalBurstProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing),
                )
            }
        } finally {
            state.tokens.forEach { (uid, list) -> displayedTokens[uid] = list }
            activeHopTokenKey = null
            hopAnimState = null
            captureReturnAnim = null
            trailRipples = emptyList()
        }
    }

    val liveTokenSource = if (displayedTokens.isNotEmpty()) displayedTokens else state.tokens
    val renderedTokens = remember(game.playerUids, liveTokenSource.toMap()) {
        buildRenderedLudoTokens(game.playerUids, liveTokenSource)
    }

    val latestState by rememberUpdatedState(state)
    val latestIsMyTurn by rememberUpdatedState(isMyTurn)
    val latestMyPlayerIdx by rememberUpdatedState(myPlayerIdx)
    val latestActiveHop by rememberUpdatedState(activeHopTokenKey)
    val latestRenderedTokens by rememberUpdatedState(renderedTokens)
    val latestOnMoveToken by rememberUpdatedState(onMoveToken)

    Column(modifier = Modifier.fillMaxWidth()) {
        // Player scoreboard pills + sound toggle
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            game.playerUids.take(4).forEachIndexed { idx, uid ->
                val color = LudoPlayerColors[idx.mod(4)]
                val isTurn = uid == turnUid && game.parsedStatus == GameStatus.PLAYING
                val arrived = (state.tokens[uid] ?: emptyList()).count { it >= 56 }
                Surface(
                    color = if (isTurn) color.copy(alpha = 0.25f) else surfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .border(
                            if (isTurn) 1.5.dp else 0.5.dp,
                            if (isTurn) color.copy(alpha = 0.65f + 0.35f * pulsePhase) else Color.White.copy(alpha = 0.1f),
                            RoundedCornerShape(12.dp),
                        ),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = (game.playerNames[uid] ?: "J${idx + 1}").take(10),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = YamiTextPrimary,
                                    fontWeight = if (isTurn) FontWeight.Bold else FontWeight.Medium,
                                ),
                                maxLines = 1,
                            )
                        }
                        Text(
                            text = "$arrived/4 arrivés",
                            style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary),
                        )
                    }
                }
            }
            IconButton(
                onClick = { isSoundMuted = !isSoundMuted },
                modifier = Modifier.testTag("ludo_sound_toggle"),
            ) {
                Icon(
                    imageVector = if (isSoundMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = if (isSoundMuted) "Activer le son" else "Couper le son",
                    tint = if (isSoundMuted) YamiTextSecondary else primary,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Modern Clean White Floating Ludo Board (Rendered Ideas vector style)
        Surface(
            color = LudoBoardFrameBg,
            shape = RoundedCornerShape(24.dp),
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .border(
                    width = 2.dp,
                    color = LudoBorderLight,
                    shape = RoundedCornerShape(24.dp),
                ),
        ) {
            Box(
                modifier = Modifier
                    .padding(8.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFFE8EEF5))
                    .padding(3.dp),
            ) {
            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(15.dp))
                    .pointerInput(game.id, currentUserId) {
                        detectTapGestures { offset ->
                            val currentState = latestState
                            if (!latestIsMyTurn || !currentState.hasRolled || latestMyPlayerIdx < 0 || latestActiveHop != null) {
                                return@detectTapGestures
                            }
                            val cell = size.width / 15f
                            var bestToken = -1
                            var bestDist = cell * 1.15f
                            latestRenderedTokens
                                .filter { it.uid == currentUserId && GameEngine.canMoveLudoToken(it.relPos, currentState.dice) }
                                .forEach { token ->
                                    val center = Offset((token.gridX + 0.5f) * cell, (token.gridY + 0.5f) * cell)
                                    val dist = (center - offset).getDistance()
                                    if (dist < bestDist) {
                                        bestDist = dist
                                        bestToken = token.tokenIdx
                                    }
                                }
                            if (bestToken >= 0) {
                                latestOnMoveToken(bestToken)
                            }
                        }
                    },
            ) {
                val cell = size.width / 15f

                // Clean crisp light background behind track grid
                drawRect(color = LudoBoardSurface)

                // Modern crisp rounded track cells & vivid solid home-stretch lanes
                for (r in 0..14) {
                    for (c in 0..14) {
                        val inCornerYard = (c < 6 && r < 6) || (c > 8 && r < 6) || (c > 8 && r > 8) || (c < 6 && r > 8)
                        val inCenter = c in 6..8 && r in 6..8
                        if (!inCornerYard && !inCenter) {
                            val tileTopColor: Color
                            val tileBottomColor: Color
                            val tileBorderColor: Color
                            when {
                                r == 7 && c in 1..5 -> {
                                    tileTopColor = LudoPlayerLightColors[0]
                                    tileBottomColor = LudoPlayerColors[0]
                                    tileBorderColor = Color.White.copy(alpha = 0.85f)
                                }
                                c == 7 && r in 1..5 -> {
                                    tileTopColor = LudoPlayerLightColors[1]
                                    tileBottomColor = LudoPlayerColors[1]
                                    tileBorderColor = Color.White.copy(alpha = 0.85f)
                                }
                                r == 7 && c in 9..13 -> {
                                    tileTopColor = LudoPlayerLightColors[2]
                                    tileBottomColor = LudoPlayerColors[2]
                                    tileBorderColor = Color.White.copy(alpha = 0.85f)
                                }
                                c == 7 && r in 9..13 -> {
                                    tileTopColor = LudoPlayerLightColors[3]
                                    tileBottomColor = LudoPlayerColors[3]
                                    tileBorderColor = Color.White.copy(alpha = 0.85f)
                                }
                                c == 1 && r == 6 -> {
                                    tileTopColor = LudoPlayerColors[0]
                                    tileBottomColor = LudoPlayerColors[0]
                                    tileBorderColor = LudoPlayerDarkColors[0].copy(alpha = 0.35f)
                                }
                                c == 8 && r == 1 -> {
                                    tileTopColor = LudoPlayerColors[1]
                                    tileBottomColor = LudoPlayerColors[1]
                                    tileBorderColor = LudoPlayerDarkColors[1].copy(alpha = 0.35f)
                                }
                                c == 13 && r == 8 -> {
                                    tileTopColor = LudoPlayerColors[2]
                                    tileBottomColor = LudoPlayerColors[2]
                                    tileBorderColor = LudoPlayerDarkColors[2].copy(alpha = 0.35f)
                                }
                                c == 6 && r == 13 -> {
                                    tileTopColor = LudoPlayerColors[3]
                                    tileBottomColor = LudoPlayerColors[3]
                                    tileBorderColor = LudoPlayerDarkColors[3].copy(alpha = 0.35f)
                                }
                                c == 0 && r == 7 -> {
                                    tileTopColor = LudoPlayerTintColors[0]
                                    tileBottomColor = LudoPlayerTintColors[0]
                                    tileBorderColor = LudoPlayerColors[0].copy(alpha = 0.35f)
                                }
                                c == 7 && r == 0 -> {
                                    tileTopColor = LudoPlayerTintColors[1]
                                    tileBottomColor = LudoPlayerTintColors[1]
                                    tileBorderColor = LudoPlayerColors[1].copy(alpha = 0.35f)
                                }
                                c == 14 && r == 7 -> {
                                    tileTopColor = LudoPlayerTintColors[2]
                                    tileBottomColor = LudoPlayerTintColors[2]
                                    tileBorderColor = LudoPlayerColors[2].copy(alpha = 0.45f)
                                }
                                c == 7 && r == 14 -> {
                                    tileTopColor = LudoPlayerTintColors[3]
                                    tileBottomColor = LudoPlayerTintColors[3]
                                    tileBorderColor = LudoPlayerColors[3].copy(alpha = 0.35f)
                                }
                                else -> {
                                    tileTopColor = Color.White
                                    tileBottomColor = Color(0xFFF8FAFC)
                                    tileBorderColor = LudoBorderLight
                                }
                            }
                            val pad = cell * 0.045f
                            val tileTopLeft = Offset(c * cell + pad, r * cell + pad)
                            val tileSize = Size(cell - pad * 2f, cell - pad * 2f)
                            val cr = CornerRadius(cell * 0.20f, cell * 0.20f)
                            // Very subtle contact shadow for clean layered vector feel
                            drawRoundRect(
                                color = Color(0xFF0F172A).copy(alpha = 0.06f),
                                topLeft = tileTopLeft + Offset(0f, 1.4f),
                                size = tileSize,
                                cornerRadius = cr,
                            )
                            // Clean smooth flat-glossy tile face
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(tileTopColor, tileBottomColor),
                                    startY = tileTopLeft.y,
                                    endY = tileTopLeft.y + tileSize.height,
                                ),
                                topLeft = tileTopLeft,
                                size = tileSize,
                                cornerRadius = cr,
                            )
                            // Subtle top sheen
                            drawRoundRect(
                                color = tileBorderColor,
                                topLeft = tileTopLeft,
                                size = tileSize,
                                cornerRadius = cr,
                                style = Stroke(width = 1.15f),
                            )

                            val cellCenter = Offset((c + 0.5f) * cell, (r + 0.5f) * cell)
                            when {
                                c == 0 && r == 7 -> drawDirectionChevron(cellCenter, cell * 0.26f, 0f, LudoPlayerColors[0])
                                c == 7 && r == 0 -> drawDirectionChevron(cellCenter, cell * 0.26f, 90f, LudoPlayerColors[1])
                                c == 14 && r == 7 -> drawDirectionChevron(cellCenter, cell * 0.26f, 180f, LudoPlayerDarkColors[2])
                                c == 7 && r == 14 -> drawDirectionChevron(cellCenter, cell * 0.26f, 270f, LudoPlayerColors[3])
                                r == 7 && c in 1..5 -> drawDirectionChevron(cellCenter, cell * 0.19f, 0f, Color.White.copy(alpha = 0.85f))
                                c == 7 && r in 1..5 -> drawDirectionChevron(cellCenter, cell * 0.19f, 90f, Color.White.copy(alpha = 0.85f))
                                r == 7 && c in 9..13 -> drawDirectionChevron(cellCenter, cell * 0.19f, 180f, Color.White.copy(alpha = 0.90f))
                                c == 7 && r in 9..13 -> drawDirectionChevron(cellCenter, cell * 0.19f, 270f, Color.White.copy(alpha = 0.85f))
                            }
                        }
                    }
                }

                // Crisp modern 5-point safe stars
                GameEngine.LUDO_SAFE_SQUARES.forEach { absIdx ->
                    val (c, r) = LudoTrackCoords[absIdx]
                    val center = Offset((c + 0.5f) * cell, (r + 0.5f) * cell)
                    val isStartCell = (c to r) in LudoStartCells
                    if (isStartCell) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.20f + 0.14f * pulsePhase),
                            radius = cell * 0.36f,
                            center = center,
                        )
                        drawStarMarker(center = center, radius = cell * 0.30f, color = Color.White)
                    } else {
                        drawCircle(
                            color = LudoGoldBright.copy(alpha = 0.22f + 0.12f * pulsePhase),
                            radius = cell * 0.36f,
                            center = center,
                        )
                        drawStarMarker(center = center, radius = cell * 0.29f, color = LudoGoldMain)
                        drawStarMarker(center = center, radius = cell * 0.17f, color = Color(0xFFFEF08A))
                    }
                }

                // 4 Vibrant Modern Vector Corner Yards with clean white inner cards
                val isPlaying = game.parsedStatus == GameStatus.PLAYING
                drawModernLudoYard(0, 0, LudoPlayerColors[0], LudoPlayerLightColors[0], LudoPlayerDarkColors[0], LudoPlayerTintColors[0], cell, isActive = isPlaying && turnPlayerIdx == 0, pulsePhase = pulsePhase)
                drawModernLudoYard(9, 0, LudoPlayerColors[1], LudoPlayerLightColors[1], LudoPlayerDarkColors[1], LudoPlayerTintColors[1], cell, isActive = isPlaying && turnPlayerIdx == 1, pulsePhase = pulsePhase)
                drawModernLudoYard(9, 9, LudoPlayerColors[2], LudoPlayerLightColors[2], LudoPlayerDarkColors[2], LudoPlayerTintColors[2], cell, isActive = isPlaying && turnPlayerIdx == 2, pulsePhase = pulsePhase)
                drawModernLudoYard(0, 9, LudoPlayerColors[3], LudoPlayerLightColors[3], LudoPlayerDarkColors[3], LudoPlayerTintColors[3], cell, isActive = isPlaying && turnPlayerIdx == 3, pulsePhase = pulsePhase)

                // Modern Crisp 4-Color Center Goal Triangles + White-Rimmed Gold Star Badge
                val left = 6f * cell
                val top = 6f * cell
                val right = 9f * cell
                val bottom = 9f * cell
                val midX = 7.5f * cell
                val midY = 7.5f * cell

                drawModernTriangle(Offset(left, top), Offset(left, bottom), Offset(midX, midY), LudoPlayerLightColors[0], LudoPlayerColors[0])
                drawModernTriangle(Offset(left, top), Offset(right, top), Offset(midX, midY), LudoPlayerLightColors[1], LudoPlayerColors[1])
                drawModernTriangle(Offset(right, top), Offset(right, bottom), Offset(midX, midY), LudoPlayerLightColors[2], LudoPlayerColors[2])
                drawModernTriangle(Offset(left, bottom), Offset(right, bottom), Offset(midX, midY), LudoPlayerLightColors[3], LudoPlayerColors[3])

                // Outer crisp white medallion rim
                drawCircle(
                    color = Color.White,
                    radius = cell * 0.56f,
                    center = Offset(midX, midY),
                )
                // Glossy golden inner trophy badge
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFFFF59D), LudoGoldBright, LudoGoldMain),
                        center = Offset(midX - cell * 0.12f, midY - cell * 0.12f),
                        radius = cell * 0.52f,
                    ),
                    radius = cell * 0.44f,
                    center = Offset(midX, midY),
                )
                drawStarMarker(
                    center = Offset(midX, midY),
                    radius = cell * 0.27f,
                    color = Color.White,
                )

                // Capture shockwave ring & spark rays
                val burstCell = captureBurstCell
                val cProg = captureBurstProgress.value
                if (burstCell != null && cProg in 0.01f..0.99f) {
                    val bCenter = Offset((burstCell.first + 0.5f) * cell, (burstCell.second + 0.5f) * cell)
                    val alpha = (1f - cProg).coerceIn(0f, 1f)
                    val ringRadius = cell * (0.35f + 1.35f * cProg)
                    drawCircle(
                        color = captureBurstColor.copy(alpha = alpha * 0.9f),
                        radius = ringRadius,
                        center = bCenter,
                        style = Stroke(width = (6f * alpha).coerceAtLeast(1.5f)),
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = alpha * 0.85f),
                        radius = ringRadius * 0.65f,
                        center = bCenter,
                        style = Stroke(width = (3f * alpha).coerceAtLeast(1f)),
                    )
                    for (i in 0 until 8) {
                        val angle = i * (PI / 4.0)
                        val inner = ringRadius * 0.55f
                        val outer = ringRadius * 1.18f
                        drawLine(
                            color = LudoGoldBright.copy(alpha = alpha),
                            start = Offset(bCenter.x + (cos(angle) * inner).toFloat(), bCenter.y + (sin(angle) * inner).toFloat()),
                            end = Offset(bCenter.x + (cos(angle) * outer).toFloat(), bCenter.y + (sin(angle) * outer).toFloat()),
                            strokeWidth = 3f * alpha,
                            cap = StrokeCap.Round,
                        )
                    }
                }

                // Goal / victory golden sparkle burst around center medallion
                val gProg = goalBurstProgress.value
                if (gProg in 0.01f..0.99f) {
                    val gCenter = Offset(midX, midY)
                    val alpha = (1f - gProg).coerceIn(0f, 1f)
                    drawCircle(
                        color = LudoGoldMain.copy(alpha = alpha * 0.85f),
                        radius = cell * (0.5f + 2.4f * gProg),
                        center = gCenter,
                        style = Stroke(width = 4.5f * alpha),
                    )
                    for (i in 0 until 12) {
                        val angle = (i * 30.0) * (PI / 180.0) + gProg * 0.6
                        val dist = cell * (0.55f + 2.1f * gProg)
                        val pt = Offset(
                            x = gCenter.x + (cos(angle) * dist).toFloat(),
                            y = gCenter.y + (sin(angle) * dist).toFloat(),
                        )
                        drawCircle(
                            color = if (i % 2 == 0) LudoGoldMain.copy(alpha = alpha) else LudoPlayerColors[i % 4].copy(alpha = alpha),
                            radius = (cell * 0.14f * (1f - gProg * 0.5f)).coerceAtLeast(2f),
                            center = pt,
                        )
                    }
                }

                // Glowing trail ripples along stepped cells
                trailRipples.forEach { ripple ->
                    val rCenter = Offset((ripple.coord.first + 0.5f) * cell, (ripple.coord.second + 0.5f) * cell)
                    drawCircle(
                        color = ripple.color.copy(alpha = ripple.alpha * 0.55f),
                        radius = cell * 0.36f,
                        center = rCenter,
                        style = Stroke(width = 3f),
                    )
                }

                // Sculptural 3D Glossy Pawns (draw non-hopping first so hopping token sits on top)
                val currentHop = hopAnimState
                val sortedTokens = renderedTokens.sortedBy {
                    if (currentHop?.tokenKey == "${it.uid}_${it.tokenIdx}") 1 else 0
                }
                sortedTokens.forEach { token ->
                    val tokenKey = "${token.uid}_${token.tokenIdx}"
                    val pIdx = token.playerIdx.mod(4)
                    val pColor = LudoPlayerColors[pIdx]
                    val pLight = LudoPlayerLightColors[pIdx]
                    val pDark = LudoPlayerDarkColors[pIdx]
                    val isHopping = currentHop != null && currentHop.tokenKey == tokenKey

                    val canMove = isMyTurn &&
                        state.hasRolled &&
                        token.uid == currentUserId &&
                        activeHopTokenKey == null &&
                        GameEngine.canMoveLudoToken(token.relPos, state.dice)

                    val baseX: Float
                    val baseY: Float
                    val arcLift: Float
                    val hopScaleBoost: Float
                    val shadowOffsetY: Float
                    val shadowAlpha: Float

                    if (isHopping && currentHop != null) {
                        val p = hopProgress.value.coerceIn(0f, 1f)
                        baseX = currentHop.fromCoord.first + (currentHop.toCoord.first - currentHop.fromCoord.first) * p
                        baseY = currentHop.fromCoord.second + (currentHop.toCoord.second - currentHop.fromCoord.second) * p
                        val arc = sin(p * PI).toFloat()
                        arcLift = arc * cell * 0.68f
                        hopScaleBoost = 1f + 0.34f * arc
                        shadowOffsetY = cell * (0.10f + 0.28f * arc)
                        shadowAlpha = (0.52f - 0.20f * arc).coerceIn(0.2f, 0.55f)
                    } else {
                        baseX = token.gridX
                        baseY = token.gridY
                        val bob = if (canMove) (sin(bobPhase).coerceAtLeast(0f)) * cell * 0.14f else 0f
                        arcLift = bob
                        hopScaleBoost = if (canMove) 1f + 0.08f * pulsePhase else 1f
                        shadowOffsetY = cell * 0.09f + bob * 0.7f
                        shadowAlpha = 0.50f
                    }

                    val squashFactor = if (tokenKey == activeHopTokenKey && !isHopping) {
                        1f + 0.20f * landSquash.value
                    } else {
                        1f
                    }

                    val center = Offset(
                        x = (baseX + 0.5f) * cell,
                        y = (baseY + 0.5f) * cell - arcLift,
                    )
                    val shadowCenter = Offset(
                        x = (baseX + 0.5f) * cell + cell * 0.05f,
                        y = (baseY + 0.5f) * cell + shadowOffsetY,
                    )

                    drawModernPinPawn(
                        center = center,
                        shadowCenter = shadowCenter,
                        baseRadius = cell * 0.36f * token.scaleFactor * hopScaleBoost,
                        squashX = squashFactor,
                        squashY = 1f / squashFactor,
                        shadowAlpha = (shadowAlpha * 0.58f).coerceIn(0.14f, 0.34f),
                        color = pColor,
                        lightColor = pLight,
                        darkColor = pDark,
                        showHalo = canMove || isHopping,
                        haloColor = if (isHopping) LudoGoldMain else pColor,
                        haloPulse = pulsePhase,
                    )
                }

                // Flying captured pawn knockback arc returning to its yard
                val flyingCap = captureReturnAnim
                val capP = captureReturnProgress.value
                if (flyingCap != null && capP in 0.01f..0.99f) {
                    val fx = flyingCap.fromCoord.first + (flyingCap.toCoord.first - flyingCap.fromCoord.first) * capP
                    val fy = flyingCap.fromCoord.second + (flyingCap.toCoord.second - flyingCap.fromCoord.second) * capP
                    val arc = sin(capP * PI).toFloat()
                    val lift = arc * cell * 1.15f
                    val pIdx = flyingCap.playerIdx.mod(4)
                    val cCenter = Offset((fx + 0.5f) * cell, (fy + 0.5f) * cell - lift)
                    val cShadow = Offset((fx + 0.5f) * cell, (fy + 0.5f) * cell + cell * 0.22f)
                    drawModernPinPawn(
                        center = cCenter,
                        shadowCenter = cShadow,
                        baseRadius = cell * (0.38f + 0.22f * arc),
                        squashX = 1f,
                        squashY = 1f,
                        shadowAlpha = (0.30f * (1f - arc * 0.5f)).coerceIn(0.12f, 0.34f),
                        color = LudoPlayerColors[pIdx],
                        lightColor = LudoPlayerLightColors[pIdx],
                        darkColor = LudoPlayerDarkColors[pIdx],
                        showHalo = true,
                        haloColor = LudoGoldBright,
                        haloPulse = 1f,
                    )
                }
            }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Surface(
            color = surfaceElevated,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = state.lastEvent.ifBlank { "Lancez le dé" },
                style = MaterialTheme.typography.bodySmall.copy(color = YamiTextPrimary),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (game.parsedStatus == GameStatus.FINISHED) {
            Surface(
                color = primary.copy(alpha = 0.16f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, primary.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = "Victoire",
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (!game.winnerName.isNullOrBlank()) {
                                "${game.winnerName} a gagné !"
                            } else {
                                "Partie terminée"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = YamiTextPrimary,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onRematch,
                        colors = ButtonDefaults.buttonColors(containerColor = primary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ludo_rematch_button"),
                    ) {
                        Icon(Icons.Rounded.Replay, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "Revanche", color = Color.White)
                    }
                }
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val burst = dieSixBurst.value
                    if (burst in 0.01f..0.99f) {
                        Canvas(modifier = Modifier.size(64.dp)) {
                            val alpha = (1f - burst).coerceIn(0f, 1f)
                            drawCircle(
                                color = LudoGoldMain.copy(alpha = alpha * 0.90f),
                                radius = size.minDimension * (0.4f + 0.48f * burst),
                                style = Stroke(width = (5f * alpha).coerceAtLeast(1.5f)),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier.graphicsLayer(
                            scaleX = dieScale.value,
                            scaleY = dieScale.value,
                            rotationZ = dieRotation.value,
                        )
                    ) {
                        RealisticDieView(diceValue = displayedDieFace)
                    }
                }
                Button(
                    onClick = onRollDice,
                    enabled = isMyTurn && !state.hasRolled && activeHopTokenKey == null,
                    colors = ButtonDefaults.buttonColors(containerColor = primary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("ludo_roll_dice_button"),
                ) {
                    Icon(Icons.Rounded.Casino, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            !isMyTurn -> "Tour adverse"
                            state.hasRolled -> "Bougez un pion"
                            else -> "Lancer le dé"
                        },
                        color = Color.White,
                        maxLines = 1,
                    )
                }
            }

            if (isMyTurn && state.hasRolled) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    myTokens.forEachIndexed { idx, relPos ->
                        val canMove = activeHopTokenKey == null && GameEngine.canMoveLudoToken(relPos, state.dice)
                        OutlinedButton(
                            onClick = { onMoveToken(idx) },
                            enabled = canMove,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .widthIn(min = 48.dp)
                                .testTag("ludo_token_btn_$idx"),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        ) {
                            Text(
                                text = "P${idx + 1}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (canMove) primary else YamiTextSecondary,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RealisticDieView(diceValue: Int) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(13.dp),
        shadowElevation = 6.dp,
        modifier = Modifier
            .size(48.dp)
            .border(1.5.dp, LudoBorderLight, RoundedCornerShape(13.dp)),
    ) {
        Canvas(modifier = Modifier.size(48.dp).padding(7.dp)) {
            if (diceValue !in 1..6) {
                drawCircle(color = Color(0xFF94A3B8), radius = size.minDimension * 0.14f, center = center)
                return@Canvas
            }
            val r = size.minDimension * 0.13f
            val pipColor = if (diceValue == 1 || diceValue == 6) Color(0xFFE53935) else Color(0xFF1E293B)
            val l = size.width * 0.22f
            val m = size.width * 0.5f
            val rg = size.width * 0.78f
            val t = size.height * 0.22f
            val c = size.height * 0.5f
            val b = size.height * 0.78f
            val pips = when (diceValue) {
                1 -> listOf(Offset(m, c))
                2 -> listOf(Offset(l, t), Offset(rg, b))
                3 -> listOf(Offset(l, t), Offset(m, c), Offset(rg, b))
                4 -> listOf(Offset(l, t), Offset(rg, t), Offset(l, b), Offset(rg, b))
                5 -> listOf(Offset(l, t), Offset(rg, t), Offset(m, c), Offset(l, b), Offset(rg, b))
                else -> listOf(Offset(l, t), Offset(rg, t), Offset(l, c), Offset(rg, c), Offset(l, b), Offset(rg, b))
            }
            pips.forEach { pt ->
                drawCircle(color = pipColor.copy(alpha = 0.18f), radius = r * 1.18f, center = pt + Offset(0f, 1f))
                drawCircle(color = pipColor, radius = r, center = pt)
                drawCircle(
                    color = Color.White.copy(alpha = 0.30f),
                    radius = r * 0.30f,
                    center = pt - Offset(r * 0.26f, r * 0.26f),
                )
            }
        }
    }
}

private fun DrawScope.drawModernPinPawn(
    center: Offset,
    shadowCenter: Offset,
    baseRadius: Float,
    squashX: Float,
    squashY: Float,
    shadowAlpha: Float,
    color: Color,
    lightColor: Color,
    darkColor: Color,
    showHalo: Boolean,
    haloColor: Color,
    haloPulse: Float,
) {
    // Soft ground contact shadow
    drawOval(
        color = Color(0xFF0F172A).copy(alpha = shadowAlpha),
        topLeft = Offset(shadowCenter.x - baseRadius * 0.90f * squashX, shadowCenter.y - baseRadius * 0.48f * squashY),
        size = Size(baseRadius * 1.80f * squashX, baseRadius * 0.96f * squashY),
    )

    // Pulsing selection / hop ring
    if (showHalo) {
        val haloRadius = baseRadius * (1.30f + 0.18f * haloPulse)
        drawCircle(
            color = haloColor.copy(alpha = 0.28f + 0.45f * haloPulse),
            radius = haloRadius,
            center = center + Offset(0f, baseRadius * 0.04f),
            style = Stroke(width = 3.4f),
        )
    }

    // Modern smooth glossy teardrop/pin pawn (Rendered Ideas style)
    val pinBaseY = center.y + baseRadius * 0.50f * squashY
    val headCenter = Offset(center.x, center.y - baseRadius * 0.24f * squashY)
    val headRadius = baseRadius * 0.72f * squashX

    val pinPath = Path().apply {
        moveTo(center.x, pinBaseY)
        cubicTo(
            center.x - headRadius * 1.15f, pinBaseY - baseRadius * 0.20f,
            headCenter.x - headRadius * 1.12f, headCenter.y + headRadius * 0.45f,
            headCenter.x - headRadius * 0.88f, headCenter.y - headRadius * 0.15f,
        )
        cubicTo(
            headCenter.x - headRadius * 0.62f, headCenter.y - headRadius * 1.18f,
            headCenter.x + headRadius * 0.62f, headCenter.y - headRadius * 1.18f,
            headCenter.x + headRadius * 0.88f, headCenter.y - headRadius * 0.15f,
        )
        cubicTo(
            headCenter.x + headRadius * 1.12f, headCenter.y + headRadius * 0.45f,
            center.x + headRadius * 1.15f, pinBaseY - baseRadius * 0.20f,
            center.x, pinBaseY,
        )
        close()
    }

    // Crisp pure-white outer rim for maximum readability on any colored or white square
    drawPath(
        path = pinPath,
        color = Color.White,
        style = Stroke(width = (baseRadius * 0.26f).coerceAtLeast(3.2f)),
    )

    // Smooth glossy vector fill
    drawPath(
        path = pinPath,
        brush = Brush.radialGradient(
            colors = listOf(lightColor, color, darkColor),
            center = headCenter - Offset(headRadius * 0.28f, headRadius * 0.30f),
            radius = headRadius * 1.8f,
        ),
    )

    // Crisp white inner collar ring
    drawCircle(
        color = Color.White.copy(alpha = 0.96f),
        radius = headRadius * 0.48f,
        center = headCenter,
    )
    // Inner colored gem core
    drawCircle(
        brush = Brush.linearGradient(
            colors = listOf(lightColor, color, darkColor),
            start = headCenter - Offset(headRadius * 0.2f, headRadius * 0.2f),
            end = headCenter + Offset(headRadius * 0.25f, headRadius * 0.25f),
        ),
        radius = headRadius * 0.30f,
        center = headCenter,
    )
    // Crisp top-left glossy specular highlight
    drawCircle(
        color = Color.White.copy(alpha = 0.88f),
        radius = headRadius * 0.16f,
        center = headCenter - Offset(headRadius * 0.34f, headRadius * 0.38f),
    )
}

private fun DrawScope.drawModernLudoYard(
    startCol: Int,
    startRow: Int,
    color: Color,
    lightColor: Color,
    darkColor: Color,
    tintColor: Color,
    cell: Float,
    isActive: Boolean,
    pulsePhase: Float,
) {
    val left = startCol * cell
    val top = startRow * cell
    val yardSize = 6f * cell
    val pad = cell * 0.08f
    val cr = CornerRadius(cell * 0.52f, cell * 0.52f)

    // Soft pulsing glow when it's this player's turn
    if (isActive) {
        drawRoundRect(
            color = color.copy(alpha = 0.28f + 0.35f * pulsePhase),
            topLeft = Offset(left + pad - 2f, top + pad - 2f),
            size = Size(yardSize - pad * 2f + 4f, yardSize - pad * 2f + 4f),
            cornerRadius = cr,
            style = Stroke(width = 5f),
        )
    }

    // Vibrant smooth rounded outer yard
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(lightColor, color),
            start = Offset(left, top),
            end = Offset(left + yardSize, top + yardSize),
        ),
        topLeft = Offset(left + pad, top + pad),
        size = Size(yardSize - pad * 2f, yardSize - pad * 2f),
        cornerRadius = cr,
    )

    // Clean pure-white inner card (signature Rendered Ideas look)
    val cardPad = cell * 0.86f
    val cardSize = yardSize - cardPad * 2f
    val cardCr = CornerRadius(cell * 0.44f, cell * 0.44f)
    drawRoundRect(
        color = darkColor.copy(alpha = 0.14f),
        topLeft = Offset(left + cardPad, top + cardPad + 2f),
        size = Size(cardSize, cardSize),
        cornerRadius = cardCr,
    )
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(left + cardPad, top + cardPad),
        size = Size(cardSize, cardSize),
        cornerRadius = cardCr,
    )

    // 4 clean color-ringed circular home pads
    listOf(2.1f to 2.1f, 3.9f to 2.1f, 2.1f to 3.9f, 3.9f to 3.9f).forEach { (dx, dy) ->
        val socketCenter = Offset(left + dx * cell, top + dy * cell)
        drawCircle(
            color = tintColor,
            radius = cell * 0.56f,
            center = socketCenter,
        )
        drawCircle(
            color = color.copy(alpha = 0.90f),
            radius = cell * 0.50f,
            center = socketCenter,
            style = Stroke(width = 2.6f),
        )
        drawCircle(
            color = Color.White,
            radius = cell * 0.38f,
            center = socketCenter,
        )
    }
}

private fun DrawScope.drawStarMarker(center: Offset, radius: Float, color: Color) {
    val path = Path()
    for (i in 0 until 10) {
        val angle = Math.toRadians((i * 36.0) - 90.0)
        val r = if (i % 2 == 0) radius else radius * 0.44f
        val x = center.x + (r * cos(angle)).toFloat()
        val y = center.y + (r * sin(angle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path = path, color = color.copy(alpha = 0.96f))
}

private fun DrawScope.drawModernTriangle(
    p1: Offset,
    p2: Offset,
    p3: Offset,
    lightColor: Color,
    color: Color,
) {
    val path = Path().apply {
        moveTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        lineTo(p3.x, p3.y)
        close()
    }
    drawPath(
        path = path,
        brush = Brush.linearGradient(
            colors = listOf(lightColor, color),
            start = Offset((p1.x + p2.x) * 0.5f, (p1.y + p2.y) * 0.5f),
            end = p3,
        ),
    )
    drawPath(path = path, color = Color.White, style = Stroke(width = 3.2f))
}

private fun DrawScope.drawDirectionChevron(
    center: Offset,
    radius: Float,
    angleDegrees: Float,
    color: Color,
) {
    val rad = Math.toRadians(angleDegrees.toDouble())
    val c = cos(rad).toFloat()
    val s = sin(rad).toFloat()
    fun rot(x: Float, y: Float): Offset = Offset(
        x = center.x + x * c - y * s,
        y = center.y + x * s + y * c,
    )
    val path = Path().apply {
        val tip = rot(radius * 0.72f, 0f)
        val topWing = rot(-radius * 0.52f, -radius * 0.72f)
        val botWing = rot(-radius * 0.52f, radius * 0.72f)
        moveTo(topWing.x, topWing.y)
        lineTo(tip.x, tip.y)
        lineTo(botWing.x, botWing.y)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = (radius * 0.34f).coerceAtLeast(1.8f), cap = StrokeCap.Round),
    )
}
