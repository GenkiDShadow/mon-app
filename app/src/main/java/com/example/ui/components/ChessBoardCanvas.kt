package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.ChessEngine
import com.example.core.ChessState
import com.example.model.GameStatus
import com.example.model.GroupGame
import com.example.ui.theme.YamiEmeraldOnline
import com.example.ui.theme.YamiErrorRed
import com.example.ui.theme.YamiGoldPrimary
import com.example.ui.theme.YamiTextPrimary
import com.example.ui.theme.YamiTextSecondary
import com.example.ui.theme.YamiVioletAi
import kotlin.math.PI
import kotlin.math.sin

// Luxury Marble & Walnut Palette
private val ChessMarbleLight = Color(0xFFF3ECE0)
private val ChessMarbleVein = Color(0xFFD9CFBE)
private val ChessWalnutDark = Color(0xFF7D4E31)
private val ChessWalnutGrain = Color(0xFF633B22)
private val ChessFrameWoodDark = Color(0xFF331D12)
private val ChessFrameWoodLight = Color(0xFF5A3724)
private val ChessGoldTrim = Color(0xFFD4AF37)
private val ChessHighlightLast = Color(0xFFFACC15)
private val ChessHighlightSelected = Color(0xFFF59E0B)

internal fun chessMoveAnimKey(
    moveCount: Int,
    lastFrom: Int,
    lastTo: Int,
    lastMoveNotation: String,
): String = "$moveCount:$lastFrom:$lastTo:$lastMoveNotation"

internal fun shouldAnimateChessMove(
    moveCount: Int,
    lastFrom: Int,
    lastTo: Int,
    lastMoveNotation: String,
    highestSeenMoveCount: Int,
    animatedMoveKeys: Set<String>,
): Boolean {
    if (moveCount <= 0 || lastFrom !in 0..63 || lastTo !in 0..63) return false
    if (moveCount < highestSeenMoveCount) return false
    val key = chessMoveAnimKey(moveCount, lastFrom, lastTo, lastMoveNotation)
    return key !in animatedMoveKeys
}

@Composable
fun ChessBoardSection(
    game: GroupGame,
    state: ChessState,
    currentUserId: String,
    isAiThinking: Boolean = false,
    onMakeMove: (fromSq: Int, toSq: Int, promotion: Char) -> Unit,
    onResign: () -> Unit = {},
    onTimeout: (timedOutColor: String) -> Unit = {},
    onRematch: () -> Unit,
    onBackToGames: () -> Unit = {},
) {
    val primary = MaterialTheme.colorScheme.primary
    val surfaceElevated = MaterialTheme.colorScheme.surfaceVariant

    val whiteUid = game.playerUids.getOrNull(0)
    val blackUid = game.playerUids.getOrNull(1)
    val whiteName = ChessEngine.sideDisplayName(state, game.playerUids, game.playerNames, isWhiteSide = true)
    val blackName = ChessEngine.sideDisplayName(state, game.playerUids, game.playerNames, isWhiteSide = false)

    val canControlBoth = state.isPassAndPlay && (currentUserId in game.playerUids || game.hostUid == currentUserId)
    val isWhitePlayer = canControlBoth || currentUserId == whiteUid
    val isBlackPlayer = canControlBoth || currentUserId == blackUid
    val isSpectator = !isWhitePlayer && !isBlackPlayer

    var manualFlipInPassAndPlay by remember(game.id) { mutableStateOf(false) }
    val flipped = if (state.isPassAndPlay) {
        manualFlipInPassAndPlay
    } else {
        currentUserId == blackUid && currentUserId != whiteUid
    }

    val isFinished = game.parsedStatus == GameStatus.FINISHED || state.isFinished()
    val isMyTurn = !isSpectator &&
        !isAiThinking &&
        !isFinished &&
        (canControlBoth || (state.turn == "W" && isWhitePlayer) || (state.turn == "B" && isBlackPlayer))

    var selectedSq by remember(game.id) { mutableStateOf<Int?>(null) }
    var pendingPromotion by remember(game.id) { mutableStateOf<Pair<Int, Int>?>(null) }
    var showResignDialog by remember(game.id) { mutableStateOf(false) }

    var nowTickMs by remember(game.id) { mutableLongStateOf(System.currentTimeMillis()) }
    var timeoutSentForMoveKey by remember(game.id) { mutableStateOf<String?>(null) }

    val whiteRemainingMs = remember(state, nowTickMs) {
        ChessEngine.remainingTimeMs(state, "W", nowTickMs)
    }
    val blackRemainingMs = remember(state, nowTickMs) {
        ChessEngine.remainingTimeMs(state, "B", nowTickMs)
    }

    LaunchedEffect(game.id, state.turn, state.lastMoveTimestampMs, state.hasClock, isFinished) {
        if (!state.hasClock || isFinished || state.lastMoveTimestampMs <= 0L) return@LaunchedEffect
        val moveKey = "${state.moves.size}:${state.turn}:${state.lastMoveTimestampMs}"
        while (true) {
            val now = System.currentTimeMillis()
            nowTickMs = now
            val activeRem = ChessEngine.remainingTimeMs(state, state.turn, now)
            if (activeRem <= 0L) {
                if (timeoutSentForMoveKey != moveKey) {
                    timeoutSentForMoveKey = moveKey
                    onTimeout(state.turn)
                }
                break
            }
            delay(if (activeRem < 20_000L) 100L else 250L)
        }
    }

    // Smooth piece glide + capture ripple animations — deduplicated per move key so each move animates ONCE
    val initialMoveKey = remember(game.id) {
        if (state.moves.isNotEmpty() && state.lastFrom in 0..63 && state.lastTo in 0..63) {
            chessMoveAnimKey(state.moves.size, state.lastFrom, state.lastTo, state.moves.lastOrNull().orEmpty())
        } else {
            null
        }
    }
    var highestSeenMoveCount by remember(game.id) { mutableIntStateOf(state.moves.size) }
    val animatedMoveKeys = remember(game.id) {
        mutableSetOf<String>().apply {
            if (initialMoveKey != null) add(initialMoveKey)
        }
    }
    val slideAnim = remember(game.id) { Animatable(1f) }
    val captureRippleAnim = remember(game.id) { Animatable(1f) }

    val currentMoveKey = chessMoveAnimKey(
        moveCount = state.moves.size,
        lastFrom = state.lastFrom,
        lastTo = state.lastTo,
        lastMoveNotation = state.moves.lastOrNull().orEmpty(),
    )

    LaunchedEffect(game.id, currentMoveKey) {
        selectedSq = null
        pendingPromotion = null
        if (state.moves.isEmpty() && state.lastFrom < 0 && state.lastTo < 0) {
            // Explicit rematch reset
            highestSeenMoveCount = 0
            animatedMoveKeys.clear()
            slideAnim.snapTo(1f)
            captureRippleAnim.snapTo(1f)
            return@LaunchedEffect
        }
        val shouldAnimate = shouldAnimateChessMove(
            moveCount = state.moves.size,
            lastFrom = state.lastFrom,
            lastTo = state.lastTo,
            lastMoveNotation = state.moves.lastOrNull().orEmpty(),
            highestSeenMoveCount = highestSeenMoveCount,
            animatedMoveKeys = animatedMoveKeys,
        )
        if (shouldAnimate) {
            animatedMoveKeys.add(currentMoveKey)
            highestSeenMoveCount = maxOf(highestSeenMoveCount, state.moves.size)
            slideAnim.snapTo(0f)
            slideAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
            )
            if (state.moves.lastOrNull()?.contains('x') == true) {
                captureRippleAnim.snapTo(0f)
                captureRippleAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                )
            }
        } else {
            highestSeenMoveCount = maxOf(highestSeenMoveCount, state.moves.size)
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "chess_check_pulse")
    val checkPulse by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "check_pulse_alpha",
    )

    val legalDestinations = remember(selectedSq, state) {
        val sq = selectedSq ?: return@remember emptySet<Int>()
        ChessEngine.legalMovesFrom(state, sq).map { it.to }.toSet()
    }

    val checkKingSq = remember(state.board, state.turn, state.inCheck) {
        if (state.inCheck) {
            ChessEngine.findKingSquare(state.board.toCharArray(), state.turn == "W")
        } else {
            -1
        }
    }

    val materialDiff = remember(state.board) { ChessEngine.materialAdvantage(state) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (state.isLocalAi) {
            Surface(
                color = YamiVioletAi.copy(alpha = 0.16f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Psychology,
                            contentDescription = null,
                            tint = YamiVioletAi,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Solo vs IA Locale • ${state.aiElo.takeIf { it > 0 } ?: 1500} ELO",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = YamiVioletAi,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                    if (isAiThinking) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                color = YamiVioletAi,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Réflexion...",
                                style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary),
                            )
                        }
                    }
                }
            }
        } else if (state.isPassAndPlay) {
            Surface(
                color = ChessWalnutDark.copy(alpha = 0.26f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.SwapHoriz,
                            contentDescription = null,
                            tint = ChessGoldTrim,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Passe-et-Joue • ${if (state.turn == "W") "Aux Blancs" else "Aux Noirs"}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = YamiTextPrimary,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                    Surface(
                        color = Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { manualFlipInPassAndPlay = !manualFlipInPassAndPlay }
                            .testTag("chess_flip_board_button"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Icon(
                                Icons.Rounded.ScreenRotation,
                                contentDescription = "Pivoter l'échiquier",
                                tint = YamiTextPrimary,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pivoter", style = MaterialTheme.typography.labelSmall.copy(color = YamiTextPrimary))
                        }
                    }
                }
            }
        } else if (isSpectator) {
            Surface(
                color = primary.copy(alpha = 0.16f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Rounded.Visibility, contentDescription = null, tint = primary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Mode spectateur",
                        style = MaterialTheme.typography.labelMedium.copy(color = primary, fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }

        if (isFinished) {
            ChessResultCard(
                game = game,
                state = state,
                whiteName = whiteName,
                blackName = blackName,
                onRematch = onRematch,
                onBackToGames = onBackToGames,
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        // Top opponent bar
        ChessPlayerBar(
            name = if (flipped) whiteName else blackName,
            isWhiteSide = flipped,
            isTurn = !isFinished && ((flipped && state.turn == "W") || (!flipped && state.turn == "B")),
            capturedPieces = if (flipped) state.capturedByWhite else state.capturedByBlack,
            advantage = if (flipped) materialDiff else -materialDiff,
            clockMs = if (state.hasClock) (if (flipped) whiteRemainingMs else blackRemainingMs) else null,
            clockTestTag = "chess_clock_top",
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Wood Frame + Gold Bevel + Veined Marble/Walnut 8x8 Board
        Box(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.linearGradient(
                        listOf(ChessFrameWoodDark, ChessFrameWoodLight, ChessFrameWoodDark)
                    )
                )
                .border(1.5.dp, ChessGoldTrim.copy(alpha = 0.72f), RoundedCornerShape(16.dp))
                .padding(7.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, ChessGoldTrim.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("chess_board_canvas"),
                ) {
                    val cell = size.width / 8f
                    val glideT = slideAnim.value
                    val isSliding = glideT < 0.995f && state.lastFrom in 0..63 && state.lastTo in 0..63

                    // 1. Draw squares with marble veins and walnut grain + highlights
                    for (visRow in 0..7) {
                        for (visCol in 0..7) {
                            val row = if (flipped) 7 - visRow else visRow
                            val col = if (flipped) 7 - visCol else visCol
                            val sq = row * 8 + col
                            val isLight = (row + col) % 2 == 0
                            val topLeft = Offset(visCol * cell, visRow * cell)

                            drawRect(
                                color = if (isLight) ChessMarbleLight else ChessWalnutDark,
                                topLeft = topLeft,
                                size = Size(cell, cell),
                            )

                            // Organic surface texture: marble veins on light, wood grain on dark
                            if (isLight) {
                                val veinShift = ((row * 5 + col * 3) % 4) * 0.08f
                                drawLine(
                                    color = ChessMarbleVein.copy(alpha = 0.45f),
                                    start = Offset(topLeft.x + cell * (0.1f + veinShift), topLeft.y + cell * 0.85f),
                                    end = Offset(topLeft.x + cell * 0.88f, topLeft.y + cell * (0.14f + veinShift)),
                                    strokeWidth = 1.2f,
                                )
                                drawLine(
                                    color = Color.White.copy(alpha = 0.35f),
                                    start = Offset(topLeft.x + cell * 0.08f, topLeft.y + cell * 0.28f),
                                    end = Offset(topLeft.x + cell * 0.65f, topLeft.y + cell * 0.08f),
                                    strokeWidth = 1f,
                                )
                            } else {
                                val grainOffset = ((row * 3 + col * 7) % 3) * 0.1f
                                drawLine(
                                    color = ChessWalnutGrain.copy(alpha = 0.55f),
                                    start = Offset(topLeft.x, topLeft.y + cell * (0.25f + grainOffset)),
                                    end = Offset(topLeft.x + cell, topLeft.y + cell * (0.32f + grainOffset)),
                                    strokeWidth = 1.5f,
                                )
                                drawLine(
                                    color = ChessWalnutGrain.copy(alpha = 0.4f),
                                    start = Offset(topLeft.x, topLeft.y + cell * (0.68f - grainOffset * 0.5f)),
                                    end = Offset(topLeft.x + cell, topLeft.y + cell * (0.74f - grainOffset * 0.5f)),
                                    strokeWidth = 1.3f,
                                )
                            }

                            if (sq == state.lastFrom || sq == state.lastTo) {
                                drawRect(
                                    color = ChessHighlightLast.copy(alpha = 0.34f),
                                    topLeft = topLeft,
                                    size = Size(cell, cell),
                                )
                            }
                            if (sq == selectedSq) {
                                drawRect(
                                    color = ChessHighlightSelected.copy(alpha = 0.48f),
                                    topLeft = topLeft,
                                    size = Size(cell, cell),
                                )
                                drawRect(
                                    color = ChessGoldTrim,
                                    topLeft = topLeft + Offset(2f, 2f),
                                    size = Size(cell - 4f, cell - 4f),
                                    style = Stroke(width = 3f),
                                )
                            }
                            if (sq == checkKingSq) {
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            YamiErrorRed.copy(alpha = 0.88f * checkPulse),
                                            YamiErrorRed.copy(alpha = 0.28f * checkPulse),
                                            Color.Transparent,
                                        ),
                                        center = Offset(topLeft.x + cell / 2f, topLeft.y + cell / 2f),
                                        radius = cell * 0.54f,
                                    ),
                                    radius = cell * 0.54f,
                                    center = Offset(topLeft.x + cell / 2f, topLeft.y + cell / 2f),
                                )
                            }

                            if (sq in legalDestinations) {
                                val center = Offset(topLeft.x + cell / 2f, topLeft.y + cell / 2f)
                                if (state.pieceAt(sq) != '.') {
                                    drawCircle(
                                        color = YamiGoldPrimary.copy(alpha = 0.85f),
                                        radius = cell * 0.43f,
                                        center = center,
                                        style = Stroke(width = cell * 0.085f),
                                    )
                                } else {
                                    drawCircle(
                                        color = if (isLight) Color(0xFF4E342E).copy(alpha = 0.32f) else ChessGoldTrim.copy(alpha = 0.55f),
                                        radius = cell * 0.15f,
                                        center = center,
                                    )
                                }
                            }
                        }
                    }

                    // Capture shockwave animation on destination square
                    if (captureRippleAnim.value < 0.99f && state.lastTo in 0..63) {
                        val toRow = state.lastTo / 8
                        val toCol = state.lastTo % 8
                        val visR = if (flipped) 7 - toRow else toRow
                        val visC = if (flipped) 7 - toCol else toCol
                        val center = Offset(visC * cell + cell / 2f, visR * cell + cell / 2f)
                        val p = captureRippleAnim.value
                        drawCircle(
                            color = ChessGoldTrim.copy(alpha = (1f - p) * 0.75f),
                            radius = cell * (0.28f + 0.34f * p),
                            center = center,
                            style = Stroke(width = cell * 0.07f * (1f - p * 0.6f)),
                        )
                    }

                    // 2. Draw stationary sculpted Staunton pieces
                    for (sq in 0..63) {
                        val piece = state.pieceAt(sq)
                        if (piece == '.') continue
                        if (isSliding && sq == state.lastTo) continue

                        val row = sq / 8
                        val col = sq % 8
                        val visR = if (flipped) 7 - row else row
                        val visC = if (flipped) 7 - col else col
                        val center = Offset(visC * cell + cell / 2f, visR * cell + cell / 2f)
                        drawSculptedChessPiece(
                            piece = piece,
                            center = center,
                            cellSize = cell,
                            liftScale = if (sq == selectedSq) 1.08f else 1f,
                        )
                    }

                    // 3. Draw gliding piece on top with subtle arc lift
                    if (isSliding) {
                        val movingPiece = state.pieceAt(state.lastTo)
                        if (movingPiece != '.') {
                            val fromRow = state.lastFrom / 8
                            val fromCol = state.lastFrom % 8
                            val toRow = state.lastTo / 8
                            val toCol = state.lastTo % 8
                            val fromVisR = if (flipped) 7 - fromRow else fromRow
                            val fromVisC = if (flipped) 7 - fromCol else fromCol
                            val toVisR = if (flipped) 7 - toRow else toRow
                            val toVisC = if (flipped) 7 - toCol else toCol

                            val startCenter = Offset(fromVisC * cell + cell / 2f, fromVisR * cell + cell / 2f)
                            val endCenter = Offset(toVisC * cell + cell / 2f, toVisR * cell + cell / 2f)
                            val currentCenter = Offset(
                                x = startCenter.x + (endCenter.x - startCenter.x) * glideT,
                                y = startCenter.y + (endCenter.y - startCenter.y) * glideT,
                            )
                            val liftScale = 1f + 0.14f * sin(PI * glideT).toFloat()
                            drawSculptedChessPiece(
                                piece = movingPiece,
                                center = currentCenter,
                                cellSize = cell,
                                liftScale = liftScale,
                            )
                        }
                    }
                }

                // 64 native clickable squares + coordinates overlay
                Column(modifier = Modifier.fillMaxSize()) {
                    for (visRow in 0..7) {
                        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            for (visCol in 0..7) {
                                val row = if (flipped) 7 - visRow else visRow
                                val col = if (flipped) 7 - visCol else visCol
                                val sq = row * 8 + col
                                val isLight = (row + col) % 2 == 0
                                val coordColor = if (isLight) ChessWalnutDark else ChessMarbleLight.copy(alpha = 0.85f)
                                val squareInteraction = remember(sq) { MutableInteractionSource() }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxSize()
                                        .testTag("chess_sq_$sq")
                                        .clickable(
                                            enabled = isMyTurn,
                                            interactionSource = squareInteraction,
                                            indication = null,
                                        ) {
                                            val currentSel = selectedSq
                                            if (currentSel != null && sq in legalDestinations) {
                                                val movingPiece = state.pieceAt(currentSel)
                                                val destRow = sq / 8
                                                val isPromo = movingPiece.uppercaseChar() == 'P' &&
                                                    (destRow == 0 || destRow == 7)
                                                if (isPromo) {
                                                    pendingPromotion = currentSel to sq
                                                } else {
                                                    onMakeMove(currentSel, sq, 'Q')
                                                }
                                                selectedSq = null
                                            } else {
                                                val tappedPiece = state.pieceAt(sq)
                                                val whiteTurn = state.turn == "W"
                                                selectedSq = if (ChessEngine.isOwnPiece(tappedPiece, whiteTurn)) {
                                                    if (currentSel == sq) null else sq
                                                } else {
                                                    null
                                                }
                                            }
                                        },
                                ) {
                                    if (visCol == 0) {
                                        Text(
                                            text = "${8 - row}",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = coordColor,
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(start = 2.dp, top = 1.dp),
                                        )
                                    }
                                    if (visRow == 7) {
                                        Text(
                                            text = "${'a' + col}",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = coordColor,
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(end = 2.dp, bottom = 1.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Bottom player bar
        ChessPlayerBar(
            name = if (flipped) blackName else whiteName,
            isWhiteSide = !flipped,
            isTurn = !isFinished && ((flipped && state.turn == "B") || (!flipped && state.turn == "W")),
            capturedPieces = if (flipped) state.capturedByBlack else state.capturedByWhite,
            advantage = if (flipped) -materialDiff else materialDiff,
            clockMs = if (state.hasClock) (if (flipped) blackRemainingMs else whiteRemainingMs) else null,
            clockTestTag = "chess_clock_bottom",
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Status banner + optional resign button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Surface(
                color = if (state.inCheck && !isFinished) YamiErrorRed.copy(alpha = 0.22f) else surfaceElevated,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = state.lastEvent.ifBlank { "En cours" },
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = if (state.inCheck && !isFinished) Color(0xFFFCA5A5) else YamiTextPrimary,
                        fontWeight = FontWeight.Medium,
                    ),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
            if (!isFinished && !isSpectator && state.moves.isNotEmpty()) {
                OutlinedButton(
                    onClick = { showResignDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("chess_resign_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Flag,
                        contentDescription = "Abandonner",
                        tint = YamiErrorRed,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Abandonner", color = YamiErrorRed, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        if (state.moves.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            val movePairs = remember(state.moves) { state.moves.chunked(2) }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(horizontal = 2.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                itemsIndexed(movePairs) { index, pair ->
                    Surface(
                        color = surfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        val moveText = if (pair.size == 2) {
                            "${index + 1}. ${pair[0]} ${pair[1]}"
                        } else {
                            "${index + 1}. ${pair[0]}"
                        }
                        Text(
                            text = moveText,
                            style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }

    pendingPromotion?.let { (fromSq, toSq) ->
        AlertDialog(
            onDismissRequest = { pendingPromotion = null },
            containerColor = surfaceElevated,
            title = { Text("Promotion du pion", color = YamiTextPrimary) },
            text = {
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    listOf('Q' to "Dame", 'R' to "Tour", 'B' to "Fou", 'N' to "Cavalier").forEach { (code, label) ->
                        Surface(
                            color = primary.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.clickable {
                                pendingPromotion = null
                                onMakeMove(fromSq, toSq, code)
                            },
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = ChessEngine.pieceSymbol(if (state.turn == "W") code else code.lowercaseChar()),
                                    fontSize = 26.sp,
                                    color = YamiTextPrimary,
                                )
                                Text(label, style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary))
                            }
                        }
                    }
                }
            },
            confirmButton = {},
        )
    }

    if (showResignDialog) {
        AlertDialog(
            onDismissRequest = { showResignDialog = false },
            containerColor = surfaceElevated,
            title = { Text("Abandonner la partie ?", color = YamiTextPrimary) },
            text = {
                Text(
                    text = if (state.isPassAndPlay) {
                        "Les ${if (state.turn == "W") "Blancs" else "Noirs"} vont concéder la victoire."
                    } else {
                        "Votre adversaire remportera immédiatement la partie."
                    },
                    color = YamiTextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResignDialog = false
                        onResign()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = YamiErrorRed),
                ) {
                    Text("Confirmer", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResignDialog = false }) {
                    Text("Continuer", color = YamiTextPrimary)
                }
            },
        )
    }
}

private fun DrawScope.drawSculptedChessPiece(
    piece: Char,
    center: Offset,
    cellSize: Float,
    liftScale: Float = 1f,
) {
    val isWhite = ChessEngine.isWhitePiece(piece)
    val s = cellSize * 0.41f * liftScale
    val ox = center.x
    val oy = center.y

    val fillBrush = if (isWhite) {
        Brush.verticalGradient(
            colors = listOf(Color(0xFFFFFEFA), Color(0xFFF3E8D2), Color(0xFFD9C7A7)),
            startY = oy - s,
            endY = oy + s,
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(Color(0xFF47403C), Color(0xFF211C19), Color(0xFF0E0B0A)),
            startY = oy - s,
            endY = oy + s,
        )
    }
    val outlineColor = if (isWhite) Color(0xFF3E2723) else Color(0xFFD6C3A5)
    val strokeW = (cellSize * 0.04f).coerceAtLeast(1.6f)

    // Soft pedestal drop shadow
    drawOval(
        color = Color.Black.copy(alpha = 0.32f),
        topLeft = Offset(ox - s * 0.72f, oy + s * 0.62f),
        size = Size(s * 1.44f, s * 0.34f),
    )

    val path = Path()
    when (piece.uppercaseChar()) {
        'P' -> {
            // Pawn: rounded head + collar + tapered stem + wide base
            drawCircle(
                brush = fillBrush,
                radius = s * 0.33f,
                center = Offset(ox, oy - s * 0.42f),
            )
            drawCircle(
                color = outlineColor,
                radius = s * 0.33f,
                center = Offset(ox, oy - s * 0.42f),
                style = Stroke(width = strokeW),
            )
            path.moveTo(ox - s * 0.24f, oy - s * 0.14f)
            path.lineTo(ox + s * 0.24f, oy - s * 0.14f)
            path.lineTo(ox + s * 0.42f, oy + s * 0.56f)
            path.lineTo(ox - s * 0.42f, oy + s * 0.56f)
            path.close()
        }

        'R' -> {
            // Rook: crenellated battlements + tower shaft + base
            path.moveTo(ox - s * 0.52f, oy - s * 0.72f)
            path.lineTo(ox - s * 0.26f, oy - s * 0.72f)
            path.lineTo(ox - s * 0.26f, oy - s * 0.50f)
            path.lineTo(ox - s * 0.10f, oy - s * 0.50f)
            path.lineTo(ox - s * 0.10f, oy - s * 0.72f)
            path.lineTo(ox + s * 0.10f, oy - s * 0.72f)
            path.lineTo(ox + s * 0.10f, oy - s * 0.50f)
            path.lineTo(ox + s * 0.26f, oy - s * 0.50f)
            path.lineTo(ox + s * 0.26f, oy - s * 0.72f)
            path.lineTo(ox + s * 0.52f, oy - s * 0.72f)
            path.lineTo(ox + s * 0.52f, oy - s * 0.30f)
            path.lineTo(ox + s * 0.36f, oy - s * 0.18f)
            path.lineTo(ox + s * 0.46f, oy + s * 0.56f)
            path.lineTo(ox - s * 0.46f, oy + s * 0.56f)
            path.lineTo(ox - s * 0.36f, oy - s * 0.18f)
            path.lineTo(ox - s * 0.52f, oy - s * 0.30f)
            path.close()
        }

        'N' -> {
            // Knight: sculpted horse head & curved mane
            path.moveTo(ox - s * 0.50f, oy + s * 0.56f)
            path.lineTo(ox + s * 0.52f, oy + s * 0.56f)
            path.quadraticTo(ox + s * 0.58f, oy - s * 0.15f, ox + s * 0.18f, oy - s * 0.62f)
            path.lineTo(ox + s * 0.04f, oy - s * 0.80f)
            path.lineTo(ox - s * 0.10f, oy - s * 0.58f)
            path.quadraticTo(ox - s * 0.44f, oy - s * 0.44f, ox - s * 0.54f, oy - s * 0.18f)
            path.lineTo(ox - s * 0.34f, oy - s * 0.04f)
            path.quadraticTo(ox - s * 0.08f, oy - s * 0.16f, ox + s * 0.02f, oy - s * 0.04f)
            path.quadraticTo(ox - s * 0.28f, oy + s * 0.18f, ox - s * 0.50f, oy + s * 0.56f)
            path.close()
        }

        'B' -> {
            // Bishop: tall mitre + finial + collar
            drawCircle(
                brush = fillBrush,
                radius = s * 0.13f,
                center = Offset(ox, oy - s * 0.74f),
            )
            drawCircle(
                color = outlineColor,
                radius = s * 0.13f,
                center = Offset(ox, oy - s * 0.74f),
                style = Stroke(width = strokeW),
            )
            path.moveTo(ox, oy - s * 0.60f)
            path.quadraticTo(ox + s * 0.46f, oy - s * 0.14f, ox + s * 0.26f, oy + s * 0.24f)
            path.lineTo(ox + s * 0.44f, oy + s * 0.56f)
            path.lineTo(ox - s * 0.44f, oy + s * 0.56f)
            path.lineTo(ox - s * 0.26f, oy + s * 0.24f)
            path.quadraticTo(ox - s * 0.46f, oy - s * 0.14f, ox, oy - s * 0.60f)
            path.close()
        }

        'Q' -> {
            // Queen: 5-pointed royal coronet
            path.moveTo(ox - s * 0.46f, oy + s * 0.56f)
            path.lineTo(ox - s * 0.62f, oy - s * 0.44f)
            path.lineTo(ox - s * 0.28f, oy - s * 0.04f)
            path.lineTo(ox - s * 0.26f, oy - s * 0.66f)
            path.lineTo(ox, oy - s * 0.12f)
            path.lineTo(ox + s * 0.26f, oy - s * 0.66f)
            path.lineTo(ox + s * 0.28f, oy - s * 0.04f)
            path.lineTo(ox + s * 0.62f, oy - s * 0.44f)
            path.lineTo(ox + s * 0.46f, oy + s * 0.56f)
            path.close()
        }

        else -> {
            // King: regal crown + top cross
            drawLine(
                color = outlineColor,
                start = Offset(ox, oy - s * 0.86f),
                end = Offset(ox, oy - s * 0.48f),
                strokeWidth = strokeW * 1.4f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = outlineColor,
                start = Offset(ox - s * 0.20f, oy - s * 0.70f),
                end = Offset(ox + s * 0.20f, oy - s * 0.70f),
                strokeWidth = strokeW * 1.4f,
                cap = StrokeCap.Round,
            )
            path.moveTo(ox - s * 0.48f, oy + s * 0.56f)
            path.quadraticTo(ox - s * 0.68f, oy - s * 0.24f, ox - s * 0.18f, oy - s * 0.44f)
            path.lineTo(ox, oy - s * 0.24f)
            path.lineTo(ox + s * 0.18f, oy - s * 0.44f)
            path.quadraticTo(ox + s * 0.68f, oy - s * 0.24f, ox + s * 0.48f, oy + s * 0.56f)
            path.close()
        }
    }

    drawPath(path = path, brush = fillBrush)
    drawPath(
        path = path,
        color = outlineColor,
        style = Stroke(width = strokeW, join = StrokeJoin.Round, cap = StrokeCap.Round),
    )

    // Pedestal base rim common to every piece
    drawRoundRect(
        brush = fillBrush,
        topLeft = Offset(ox - s * 0.56f, oy + s * 0.54f),
        size = Size(s * 1.12f, s * 0.24f),
        cornerRadius = CornerRadius(s * 0.10f, s * 0.10f),
    )
    drawRoundRect(
        color = outlineColor,
        topLeft = Offset(ox - s * 0.56f, oy + s * 0.54f),
        size = Size(s * 1.12f, s * 0.24f),
        cornerRadius = CornerRadius(s * 0.10f, s * 0.10f),
        style = Stroke(width = strokeW),
    )

    // Subtle Bishop diagonal mitre cut or Knight eye detail
    when (piece.uppercaseChar()) {
        'B' -> {
            drawLine(
                color = outlineColor,
                start = Offset(ox - s * 0.14f, oy - s * 0.22f),
                end = Offset(ox + s * 0.14f, oy + s * 0.04f),
                strokeWidth = strokeW * 0.95f,
                cap = StrokeCap.Round,
            )
        }
        'N' -> {
            drawCircle(
                color = outlineColor,
                radius = s * 0.07f,
                center = Offset(ox - s * 0.22f, oy - s * 0.34f),
            )
        }
        'Q' -> {
            listOf(-0.62f to -0.44f, -0.26f to -0.66f, 0.26f to -0.66f, 0.62f to -0.44f).forEach { (dx, dy) ->
                drawCircle(
                    color = ChessGoldTrim,
                    radius = s * 0.07f,
                    center = Offset(ox + s * dx, oy + s * dy),
                )
            }
        }
    }
}

@Composable
private fun ChessResultCard(
    game: GroupGame,
    state: ChessState,
    whiteName: String,
    blackName: String,
    onRematch: () -> Unit,
    onBackToGames: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val isDraw = state.result == "DRAW"
    val accent = if (isDraw) YamiGoldPrimary else YamiEmeraldOnline
    val winnerLabel = when (state.result) {
        "WHITE" -> "Victoire de $whiteName (Blancs)"
        "BLACK" -> "Victoire de $blackName (Noirs)"
        "DRAW" -> "Match nul"
        else -> game.winnerName?.let { "Victoire de $it" } ?: "Partie terminée"
    }
    val reasonLabel = state.resultReason.ifBlank {
        if (isDraw) "Égalité" else "Partie terminée"
    }
    val fullMovesCount = (state.moves.size + 1) / 2
    val totalCaptures = state.capturedByWhite.length + state.capturedByBlack.length

    Surface(
        color = accent.copy(alpha = 0.14f),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
            .testTag("chess_result_card"),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.22f)),
                ) {
                    Icon(
                        imageVector = if (isDraw) Icons.Rounded.Handshake else Icons.Rounded.EmojiEvents,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = winnerLabel,
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = YamiTextPrimary,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Text(
                        text = "$reasonLabel • ${state.moves.size} demi-coups ($fullMovesCount tours) • $totalCaptures capture(s)",
                        style = MaterialTheme.typography.labelSmall.copy(color = accent, fontWeight = FontWeight.SemiBold),
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Button(
                    onClick = onRematch,
                    colors = ButtonDefaults.buttonColors(containerColor = primary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("chess_rematch_button"),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Revanche", color = Color.White, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onBackToGames,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(44.dp)
                        .testTag("chess_back_to_games_button"),
                ) {
                    Text("Jeux", color = YamiTextPrimary)
                }
            }
        }
    }
}

@Composable
private fun ChessPlayerBar(
    name: String,
    isWhiteSide: Boolean,
    isTurn: Boolean,
    capturedPieces: String,
    advantage: Int,
    clockMs: Long? = null,
    clockTestTag: String = "chess_clock",
) {
    val primary = MaterialTheme.colorScheme.primary
    val isLowTime = clockMs != null && clockMs < 20_000L
    Surface(
        color = if (isTurn) primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isTurn) 1.5.dp else 0.5.dp,
                color = if (isTurn) ChessGoldTrim else Color.White.copy(alpha = 0.1f),
                shape = RoundedCornerShape(12.dp),
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(if (isWhiteSide) ChessMarbleLight else Color(0xFF1E1B18))
                        .border(1.dp, ChessGoldTrim.copy(alpha = 0.7f), CircleShape),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = YamiTextPrimary,
                        fontWeight = if (isTurn) FontWeight.Bold else FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
                if (capturedPieces.isNotBlank()) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = capturedPieces.map { ChessEngine.pieceSymbol(it) }.joinToString(""),
                        fontSize = 12.sp,
                        color = YamiTextSecondary,
                        maxLines = 1,
                    )
                }
                if (advantage > 0) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "+$advantage",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = YamiEmeraldOnline,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }
            if (clockMs != null) {
                val clockBg = when {
                    isLowTime && isTurn -> YamiErrorRed
                    isLowTime -> YamiErrorRed.copy(alpha = 0.25f)
                    isTurn -> if (isWhiteSide) Color(0xFFF3ECE0) else Color(0xFF1F2937)
                    else -> Color.Black.copy(alpha = 0.28f)
                }
                val clockFg = when {
                    isLowTime && isTurn -> Color.White
                    isLowTime -> Color(0xFFFCA5A5)
                    isTurn -> if (isWhiteSide) Color(0xFF1E1B18) else Color.White
                    else -> YamiTextSecondary
                }
                Surface(
                    color = clockBg,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag(clockTestTag),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = "Temps restant",
                            tint = clockFg,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = ChessEngine.formatClockMs(clockMs),
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = clockFg,
                                fontWeight = FontWeight.ExtraBold,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                    }
                }
            }
        }
    }
}
