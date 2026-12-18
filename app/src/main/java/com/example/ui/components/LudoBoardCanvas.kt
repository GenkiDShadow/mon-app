package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Casino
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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

private val LudoPlayerColors = listOf(
    Color(0xFFEF4444), // Crimson Red (P0)
    Color(0xFF10B981), // Emerald (P1)
    Color(0xFFF59E0B), // Royal Gold (P2)
    Color(0xFF38BDF8), // Sapphire Blue (P3)
)

private val LudoPlayerDarkColors = listOf(
    Color(0xFF991B1B),
    Color(0xFF065F46),
    Color(0xFFB45309),
    Color(0xFF0369A1),
)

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
    // P0 (Left red triangle)
    listOf(5.86f to 6.36f, 5.86f to 7.64f, 6.26f to 6.72f, 6.26f to 7.28f),
    // P1 (Top emerald triangle)
    listOf(6.36f to 5.86f, 7.64f to 5.86f, 6.72f to 6.26f, 7.28f to 6.26f),
    // P2 (Right gold triangle)
    listOf(8.14f to 6.36f, 8.14f to 7.64f, 7.74f to 6.72f, 7.74f to 7.28f),
    // P3 (Bottom sapphire triangle)
    listOf(6.36f to 8.14f, 7.64f to 8.14f, 6.72f to 7.74f, 7.28f to 7.74f),
)

private val LudoStackOffsets2 = listOf(-0.14f to -0.10f, 0.14f to 0.10f)
private val LudoStackOffsets3 = listOf(-0.15f to -0.12f, 0.15f to -0.12f, 0f to 0.15f)
private val LudoStackOffsets4 = listOf(-0.14f to -0.14f, 0.14f to -0.14f, -0.14f to 0.14f, 0.14f to 0.14f)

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
        .groupBy { kotlin.math.round(it.gx).toInt() to kotlin.math.round(it.gy).toInt() }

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
                val cellKey = kotlin.math.round(item.gx).toInt() to kotlin.math.round(item.gy).toInt()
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

@Composable
fun LudoRoyalBoardSection(
    game: GroupGame,
    state: LudoState,
    currentUserId: String,
    onRollDice: () -> Unit,
    onMoveToken: (Int) -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val surfaceElevated = MaterialTheme.colorScheme.surfaceVariant
    val turnUid = game.currentTurnUid()
    val isMyTurn = turnUid == currentUserId && game.parsedStatus == GameStatus.PLAYING
    val myPlayerIdx = game.playerUids.indexOf(currentUserId)
    val myTokens = state.tokens[currentUserId] ?: listOf(-1, -1, -1, -1)

    var isSoundMuted by remember { mutableStateOf(false) }
    val displayedTokens = remember(game.id) { mutableStateMapOf<String, List<Int>>() }
    var activeHopTokenKey by remember(game.id) { mutableStateOf<String?>(null) }
    var previousDicePair by remember(game.id) { mutableStateOf(state.dice to state.hasRolled) }
    val dieScale = remember(game.id) { Animatable(1f) }

    LaunchedEffect(state.dice, state.hasRolled) {
        val nextPair = state.dice to state.hasRolled
        if (nextPair != previousDicePair && state.dice in 1..6) {
            previousDicePair = nextPair
            LudoSoundEngine.playDiceRoll(muted = isSoundMuted)
            dieScale.snapTo(1.26f)
            dieScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
            )
        } else {
            previousDicePair = nextPair
        }
    }

    LaunchedEffect(game.id, state.tokens) {
        val hasReset = state.tokens.any { (uid, targetList) ->
            val oldList = displayedTokens[uid] ?: return@any false
            targetList.all { it < 0 } && oldList.any { it >= 0 }
        }
        if (displayedTokens.isEmpty() || displayedTokens.keys != state.tokens.keys || hasReset) {
            displayedTokens.clear()
            state.tokens.forEach { (uid, list) -> displayedTokens[uid] = list }
            activeHopTokenKey = null
            return@LaunchedEffect
        }
        var hadCapture = false
        var reachedGoal = false
        var wonGame = false

        val advances = mutableListOf<Triple<String, Int, List<Int>>>()
        state.tokens.forEach { (uid, targetList) ->
            val oldList = displayedTokens[uid] ?: listOf(-1, -1, -1, -1)
            targetList.forEachIndexed { tIdx, newPos ->
                val oldPos = oldList.getOrElse(tIdx) { -1 }
                if (oldPos >= 0 && newPos < 0) {
                    hadCapture = true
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
                val working = (displayedTokens[uid] ?: listOf(-1, -1, -1, -1)).toMutableList()
                steps.forEachIndexed { stepIdx, stepPos ->
                    working[tIdx] = stepPos
                    displayedTokens[uid] = working.toList()
                    activeHopTokenKey = "${uid}_$tIdx"
                    LudoSoundEngine.playTokenStep(stepIdx, muted = isSoundMuted)
                    delay(85L)
                }
            }

            if (hadCapture) LudoSoundEngine.playCapture(muted = isSoundMuted)
            if (wonGame) {
                LudoSoundEngine.playVictory(muted = isSoundMuted)
            } else if (reachedGoal) {
                LudoSoundEngine.playGoal(muted = isSoundMuted)
            }
        } finally {
            state.tokens.forEach { (uid, list) -> displayedTokens[uid] = list }
            activeHopTokenKey = null
        }
    }

    val liveTokenSource = if (displayedTokens.isNotEmpty()) displayedTokens else state.tokens
    val renderedTokens = remember(game.playerUids, liveTokenSource.toMap()) {
        buildRenderedLudoTokens(game.playerUids, liveTokenSource)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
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
                    color = if (isTurn) color.copy(alpha = 0.24f) else surfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .border(
                            if (isTurn) 1.5.dp else 0.5.dp,
                            if (isTurn) color else Color.White.copy(alpha = 0.1f),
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
                modifier = Modifier.size(38.dp).testTag("ludo_sound_toggle"),
            ) {
                Icon(
                    imageVector = if (isSoundMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = if (isSoundMuted) "Activer le son" else "Couper le son",
                    tint = if (isSoundMuted) YamiTextSecondary else primary,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Realistic 3D Slate-and-Brass Ludo Board Frame
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF231814), Color(0xFF111827), Color(0xFF1F1612))
                    )
                )
                .border(2.5.dp, Color(0xFFD4AF37).copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                .padding(8.dp),
        ) {
            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .pointerInput(game.id, state, isMyTurn, activeHopTokenKey, renderedTokens) {
                        if (!isMyTurn || !state.hasRolled || myPlayerIdx < 0 || activeHopTokenKey != null) {
                            return@pointerInput
                        }
                        detectTapGestures { offset ->
                            val cell = size.width / 15f
                            var bestToken = -1
                            var bestDist = cell * 1.15f
                            renderedTokens
                                .filter { it.uid == currentUserId && GameEngine.canMoveLudoToken(it.relPos, state.dice) }
                                .forEach { token ->
                                    val center = Offset((token.gridX + 0.5f) * cell, (token.gridY + 0.5f) * cell)
                                    val dist = (center - offset).getDistance()
                                    if (dist < bestDist) {
                                        bestDist = dist
                                        bestToken = token.tokenIdx
                                    }
                                }
                            if (bestToken >= 0) {
                                onMoveToken(bestToken)
                            }
                        }
                    },
            ) {
                val cell = size.width / 15f

                // Recessed board felt
                drawRect(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFF273449), Color(0xFF111827))
                    )
                )

                // Beveled track squares + directional home-turn hints
                for (r in 0..14) {
                    for (c in 0..14) {
                        val inCornerYard = (c < 6 && r < 6) || (c > 8 && r < 6) || (c > 8 && r > 8) || (c < 6 && r > 8)
                        val inCenter = c in 6..8 && r in 6..8
                        if (!inCornerYard && !inCenter) {
                            val cellColor = when {
                                r == 7 && c in 1..5 -> LudoPlayerColors[0].copy(alpha = 0.58f)
                                c == 7 && r in 1..5 -> LudoPlayerColors[1].copy(alpha = 0.58f)
                                r == 7 && c in 9..13 -> LudoPlayerColors[2].copy(alpha = 0.58f)
                                c == 7 && r in 9..13 -> LudoPlayerColors[3].copy(alpha = 0.58f)
                                c == 1 && r == 6 -> LudoPlayerColors[0]
                                c == 8 && r == 1 -> LudoPlayerColors[1]
                                c == 13 && r == 8 -> LudoPlayerColors[2]
                                c == 6 && r == 13 -> LudoPlayerColors[3]
                                c == 0 && r == 7 -> Color(0xFFFEE2E2)
                                c == 7 && r == 0 -> Color(0xFFD1FAE5)
                                c == 14 && r == 7 -> Color(0xFFFEF3C7)
                                c == 7 && r == 14 -> Color(0xFFE0F2FE)
                                else -> Color(0xFFF3F4F6)
                            }
                            val pad = cell * 0.05f
                            val tileTopLeft = Offset(c * cell + pad, r * cell + pad)
                            val tileSize = Size(cell - pad * 2f, cell - pad * 2f)
                            drawRoundRect(
                                color = Color.Black.copy(alpha = 0.28f),
                                topLeft = tileTopLeft + Offset(0f, 1.6f),
                                size = tileSize,
                                cornerRadius = CornerRadius(cell * 0.14f, cell * 0.14f),
                            )
                            drawRoundRect(
                                color = cellColor,
                                topLeft = tileTopLeft,
                                size = tileSize,
                                cornerRadius = CornerRadius(cell * 0.14f, cell * 0.14f),
                            )
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.35f),
                                topLeft = tileTopLeft,
                                size = tileSize,
                                cornerRadius = CornerRadius(cell * 0.14f, cell * 0.14f),
                                style = Stroke(width = 1f),
                            )

                            val cellCenter = Offset((c + 0.5f) * cell, (r + 0.5f) * cell)
                            when {
                                c == 0 && r == 7 -> drawDirectionChevron(cellCenter, cell * 0.26f, 0f, LudoPlayerDarkColors[0])
                                c == 7 && r == 0 -> drawDirectionChevron(cellCenter, cell * 0.26f, 90f, LudoPlayerDarkColors[1])
                                c == 14 && r == 7 -> drawDirectionChevron(cellCenter, cell * 0.26f, 180f, LudoPlayerDarkColors[2])
                                c == 7 && r == 14 -> drawDirectionChevron(cellCenter, cell * 0.26f, 270f, LudoPlayerDarkColors[3])
                                r == 7 && c in 1..5 -> drawDirectionChevron(cellCenter, cell * 0.19f, 0f, Color.White.copy(alpha = 0.55f))
                                c == 7 && r in 1..5 -> drawDirectionChevron(cellCenter, cell * 0.19f, 90f, Color.White.copy(alpha = 0.55f))
                                r == 7 && c in 9..13 -> drawDirectionChevron(cellCenter, cell * 0.19f, 180f, Color.White.copy(alpha = 0.55f))
                                c == 7 && r in 9..13 -> drawDirectionChevron(cellCenter, cell * 0.19f, 270f, Color.White.copy(alpha = 0.55f))
                            }
                        }
                    }
                }

                // Embossed 8-point star markers on Safe Squares
                GameEngine.LUDO_SAFE_SQUARES.forEach { absIdx ->
                    val (c, r) = LudoTrackCoords[absIdx]
                    val center = Offset((c + 0.5f) * cell, (r + 0.5f) * cell)
                    drawStarMarker(center = center, radius = cell * 0.28f, color = Color(0xFFD97706))
                }

                // 4 3D Embossed Corner Yards
                drawRealisticLudoYard(0, 0, LudoPlayerColors[0], LudoPlayerDarkColors[0], cell)
                drawRealisticLudoYard(9, 0, LudoPlayerColors[1], LudoPlayerDarkColors[1], cell)
                drawRealisticLudoYard(9, 9, LudoPlayerColors[2], LudoPlayerDarkColors[2], cell)
                drawRealisticLudoYard(0, 9, LudoPlayerColors[3], LudoPlayerDarkColors[3], cell)

                // Center Home Crown Triangles
                val left = 6f * cell
                val top = 6f * cell
                val right = 9f * cell
                val bottom = 9f * cell
                val midX = 7.5f * cell
                val midY = 7.5f * cell

                drawTriangle(Offset(left, top), Offset(left, bottom), Offset(midX, midY), LudoPlayerColors[0])
                drawTriangle(Offset(left, top), Offset(right, top), Offset(midX, midY), LudoPlayerColors[1])
                drawTriangle(Offset(right, top), Offset(right, bottom), Offset(midX, midY), LudoPlayerColors[2])
                drawTriangle(Offset(left, bottom), Offset(right, bottom), Offset(midX, midY), LudoPlayerColors[3])
                drawCircle(
                    color = Color(0xFFD4AF37),
                    radius = cell * 0.48f,
                    center = Offset(midX, midY),
                )
                drawCircle(
                    color = Color(0xFF0F172A),
                    radius = cell * 0.36f,
                    center = Offset(midX, midY),
                )

                // Realistic 3D Glossy Tokens with Hop Pulse, Stack Spread, Pedestal Ring & Specular Highlight
                renderedTokens.forEach { token ->
                    val pColor = LudoPlayerColors[token.playerIdx.mod(4)]
                    val pDark = LudoPlayerDarkColors[token.playerIdx.mod(4)]
                    val isHopping = activeHopTokenKey == "${token.uid}_${token.tokenIdx}"
                    val center = Offset(
                        x = (token.gridX + 0.5f) * cell,
                        y = (token.gridY + 0.5f) * cell - (if (isHopping) cell * 0.14f else 0f),
                    )
                    val scale = (if (isHopping) 1.18f else 1f) * token.scaleFactor
                    val canMove = isMyTurn &&
                        state.hasRolled &&
                        token.uid == currentUserId &&
                        activeHopTokenKey == null &&
                        GameEngine.canMoveLudoToken(token.relPos, state.dice)

                    if (canMove || isHopping) {
                        drawCircle(
                            color = if (isHopping) Color(0xFFFDE047) else Color.White,
                            radius = cell * 0.46f * scale,
                            center = center,
                            style = Stroke(width = 3.5f),
                        )
                    }
                    // Drop shadow
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.52f),
                        radius = cell * 0.36f * scale,
                        center = center + Offset(2.5f, if (isHopping) 7f else 4f),
                    )
                    // Base pedestal
                    drawCircle(
                        color = pDark,
                        radius = cell * 0.36f * scale,
                        center = center,
                    )
                    // Body gradient
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.85f), pColor, pDark),
                            center = center - Offset(cell * 0.1f, cell * 0.1f),
                            radius = cell * 0.36f * scale,
                        ),
                        radius = cell * 0.31f * scale,
                        center = center,
                    )
                    // Crown ring
                    drawCircle(
                        color = Color.White.copy(alpha = 0.9f),
                        radius = cell * 0.17f * scale,
                        center = center,
                        style = Stroke(width = 1.8f),
                    )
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

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.graphicsLayer(
                        scaleX = dieScale.value,
                        scaleY = dieScale.value,
                    )
                ) {
                    RealisticDieView(diceValue = state.dice)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Button(
                    onClick = onRollDice,
                    enabled = isMyTurn && !state.hasRolled && activeHopTokenKey == null,
                    colors = ButtonDefaults.buttonColors(containerColor = primary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(48.dp).testTag("ludo_roll_dice_button"),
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
                    )
                }
            }

            if (isMyTurn && state.hasRolled) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    myTokens.forEachIndexed { idx, relPos ->
                        val canMove = activeHopTokenKey == null && GameEngine.canMoveLudoToken(relPos, state.dice)
                        OutlinedButton(
                            onClick = { onMoveToken(idx) },
                            enabled = canMove,
                            shape = CircleShape,
                            modifier = Modifier.size(40.dp).testTag("ludo_token_btn_$idx"),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                        ) {
                            Text(
                                text = "P${idx + 1}",
                                style = MaterialTheme.typography.labelSmall.copy(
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
        color = Color(0xFFF8FAFC),
        shape = RoundedCornerShape(12.dp),
        shadowElevation = 6.dp,
        modifier = Modifier
            .size(48.dp)
            .border(1.5.dp, Color(0xFFCBD5E1), RoundedCornerShape(12.dp)),
    ) {
        Canvas(modifier = Modifier.size(48.dp).padding(8.dp)) {
            if (diceValue !in 1..6) {
                drawCircle(color = Color(0xFF94A3B8), radius = size.minDimension * 0.14f, center = center)
                return@Canvas
            }
            val r = size.minDimension * 0.12f
            val pipColor = if (diceValue == 1 || diceValue == 6) Color(0xFFDC2626) else Color(0xFF0F172A)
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
                drawCircle(color = pipColor, radius = r, center = pt)
            }
        }
    }
}

private fun DrawScope.drawRealisticLudoYard(
    startCol: Int,
    startRow: Int,
    color: Color,
    darkColor: Color,
    cell: Float,
) {
    val left = startCol * cell
    val top = startRow * cell
    val yardSize = 6f * cell
    drawRoundRect(
        brush = Brush.linearGradient(
            listOf(color, darkColor),
            start = Offset(left, top),
            end = Offset(left + yardSize, top + yardSize),
        ),
        topLeft = Offset(left + 2f, top + 2f),
        size = Size(yardSize - 4f, yardSize - 4f),
        cornerRadius = CornerRadius(cell * 0.55f, cell * 0.55f),
    )
    drawRoundRect(
        color = Color(0xFFF8FAFC),
        topLeft = Offset(left + cell, top + cell),
        size = Size(4f * cell, 4f * cell),
        cornerRadius = CornerRadius(cell * 0.45f, cell * 0.45f),
    )
    listOf(2.1f to 2.1f, 3.9f to 2.1f, 2.1f to 3.9f, 3.9f to 3.9f).forEach { (dx, dy) ->
        drawCircle(
            color = darkColor.copy(alpha = 0.22f),
            radius = cell * 0.5f,
            center = Offset(left + dx * cell, top + dy * cell),
        )
        drawCircle(
            color = color.copy(alpha = 0.5f),
            radius = cell * 0.46f,
            center = Offset(left + dx * cell, top + dy * cell),
            style = Stroke(width = 1.5f),
        )
    }
}

private fun DrawScope.drawStarMarker(center: Offset, radius: Float, color: Color) {
    val path = Path()
    for (i in 0 until 8) {
        val angle = Math.toRadians((i * 45.0) - 90.0)
        val r = if (i % 2 == 0) radius else radius * 0.42f
        val x = center.x + (r * kotlin.math.cos(angle)).toFloat()
        val y = center.y + (r * kotlin.math.sin(angle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path = path, color = color.copy(alpha = 0.85f))
}

private fun DrawScope.drawTriangle(p1: Offset, p2: Offset, p3: Offset, color: Color) {
    val path = Path().apply {
        moveTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        lineTo(p3.x, p3.y)
        close()
    }
    drawPath(path = path, color = color.copy(alpha = 0.92f))
    drawPath(path = path, color = Color.White.copy(alpha = 0.22f), style = Stroke(width = 1.5f))
}

private fun DrawScope.drawDirectionChevron(
    center: Offset,
    radius: Float,
    angleDegrees: Float,
    color: Color,
) {
    val rad = Math.toRadians(angleDegrees.toDouble())
    val cos = kotlin.math.cos(rad).toFloat()
    val sin = kotlin.math.sin(rad).toFloat()
    fun rot(x: Float, y: Float): Offset = Offset(
        x = center.x + x * cos - y * sin,
        y = center.y + x * sin + y * cos,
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
        style = Stroke(width = (radius * 0.34f).coerceAtLeast(1.8f)),
    )
}
