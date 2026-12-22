package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Grid3x3
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import com.example.core.ChessEngine
import com.example.core.GameEngine
import com.example.core.TicTacToeState
import com.example.core.UndercoverState
import com.example.model.GameStatus
import com.example.model.GameType
import com.example.model.GroupGame
import com.example.ui.theme.YamiCoralAccent
import com.example.ui.theme.YamiEmeraldOnline
import com.example.ui.theme.YamiErrorRed
import com.example.ui.theme.YamiTextPrimary
import com.example.ui.theme.YamiTextSecondary
import com.example.ui.theme.YamiVioletAi
import com.example.ui.viewmodel.GroupGamesViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupGamesSheet(
    viewModel: GroupGamesViewModel,
    currentUserId: String,
    currentUserName: String,
    memberUids: List<String>,
    onDismiss: () -> Unit,
) {
    val games by viewModel.games.collectAsStateWithLifecycle()
    val aiChessThinking by viewModel.aiChessThinking.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    var selectedGameId by remember { mutableStateOf<String?>(null) }
    var selectedTttGridSize by remember { mutableIntStateOf(3) }
    var selectedChessElo by remember { mutableIntStateOf(1500) }
    var selectedChessTimeSeconds by remember { mutableIntStateOf(0) }

    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val surfaceElevated = MaterialTheme.colorScheme.surfaceVariant
    val divider = MaterialTheme.colorScheme.outline

    val activeGame = games.firstOrNull { it.id == selectedGameId }

    LaunchedEffect(activeGame?.id, activeGame?.stateJson, activeGame?.status) {
        if (activeGame?.parsedGameType == GameType.CHESS) {
            viewModel.triggerAiChessIfPending(activeGame)
        }
    }

    BackHandler(enabled = activeGame != null) {
        selectedGameId = null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = surface,
        contentColor = YamiTextPrimary,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 580.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            if (!error.isNullOrBlank()) {
                Surface(
                    color = YamiErrorRed.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(error.orEmpty(), color = Color(0xFFFCA5A5), modifier = Modifier.weight(1f))
                        TextButton(onClick = viewModel::clearError) {
                            Text("OK", color = Color.White)
                        }
                    }
                }
            }

            if (activeGame == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SportsEsports, contentDescription = null, tint = primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("Mini-jeux", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Jouez seul contre l'IA, à deux ou en groupe",
                            style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Surface(
                        color = surfaceElevated,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, YamiEmeraldOnline.copy(alpha = 0.28f), RoundedCornerShape(14.dp)),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Text(
                                text = "Cadence Échecs (durée par joueur)",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = YamiTextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            @OptIn(ExperimentalLayoutApi::class)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                ChessEngine.TIME_CONTROL_PRESETS.forEach { seconds ->
                                    val label = if (seconds == 0) "Illimité" else "${seconds / 60} min"
                                    FilterChip(
                                        selected = selectedChessTimeSeconds == seconds,
                                        onClick = { selectedChessTimeSeconds = seconds },
                                        label = { Text(label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = YamiEmeraldOnline.copy(alpha = 0.24f),
                                            selectedLabelColor = YamiEmeraldOnline,
                                        ),
                                        modifier = Modifier.testTag("chess_time_control_$seconds"),
                                    )
                                }
                            }
                        }
                    }
                    GameLaunchCard(
                        title = "Échecs Passe-et-Joue",
                        subtitle = "2 joueurs sur ce téléphone — ${if (selectedChessTimeSeconds > 0) "${selectedChessTimeSeconds / 60} min/joueur" else "sans limite"}",
                        icon = Icons.Rounded.EmojiEvents,
                        accent = Color(0xFF769656),
                        tag = "create_game_chess_pass_and_play",
                        onClick = {
                            viewModel.createPassAndPlayChessGame(
                                hostName = currentUserName,
                                memberUids = memberUids,
                                timeControlSeconds = selectedChessTimeSeconds,
                            )
                        },
                    )
                    GameLaunchCard(
                        title = "Échecs en Ligne",
                        subtitle = "Affrontez un ami à distance — ${if (selectedChessTimeSeconds > 0) "${selectedChessTimeSeconds / 60} min/joueur" else "sans limite"}",
                        icon = Icons.Rounded.EmojiEvents,
                        accent = YamiEmeraldOnline,
                        tag = "create_game_chess",
                        onClick = {
                            viewModel.createGame(
                                type = GameType.CHESS,
                                hostName = currentUserName,
                                memberUids = memberUids,
                                chessTimeControlSeconds = selectedChessTimeSeconds,
                            )
                        },
                    )
                    Surface(
                        color = surfaceElevated,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, YamiVioletAi.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Psychology, contentDescription = null, tint = YamiVioletAi, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Échecs Solo vs IA Locale",
                                        style = MaterialTheme.typography.titleSmall.copy(color = YamiTextPrimary, fontWeight = FontWeight.Bold),
                                    )
                                }
                                Button(
                                    onClick = {
                                        viewModel.createSoloAiChessGame(
                                            hostName = currentUserName,
                                            memberUids = memberUids,
                                            eloLevel = selectedChessElo,
                                            timeControlSeconds = selectedChessTimeSeconds,
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = YamiVioletAi),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("create_game_chess_ai_$selectedChessElo"),
                                ) {
                                    Text("Jouer", color = Color.White)
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                listOf(400, 1500, 3500).forEach { elo ->
                                    FilterChip(
                                        selected = selectedChessElo == elo,
                                        onClick = { selectedChessElo = elo },
                                        label = { Text("$elo ELO") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = YamiVioletAi.copy(alpha = 0.25f),
                                            selectedLabelColor = YamiVioletAi,
                                        ),
                                        modifier = Modifier.testTag("chess_ai_elo_$elo"),
                                    )
                                }
                            }
                        }
                    }

                    GameLaunchCard(
                        title = GameType.TRUTH_OR_DARE.label,
                        subtitle = GameType.TRUTH_OR_DARE.subtitle,
                        icon = Icons.Rounded.LocalFireDepartment,
                        accent = YamiCoralAccent,
                        tag = "create_game_truth_or_dare",
                        onClick = { viewModel.createGame(GameType.TRUTH_OR_DARE, currentUserName, memberUids) },
                    )
                    GameLaunchCard(
                        title = GameType.LUDO.label,
                        subtitle = GameType.LUDO.subtitle,
                        icon = Icons.Rounded.Casino,
                        accent = primary,
                        tag = "create_game_ludo",
                        onClick = { viewModel.createGame(GameType.LUDO, currentUserName, memberUids) },
                    )
                    GameLaunchCard(
                        title = GameType.UNDERCOVER.label,
                        subtitle = GameType.UNDERCOVER.subtitle,
                        icon = Icons.Rounded.Psychology,
                        accent = YamiVioletAi,
                        tag = "create_game_undercover",
                        onClick = { viewModel.createGame(GameType.UNDERCOVER, currentUserName, memberUids) },
                    )
                    GameLaunchCard(
                        title = GameType.TIC_TAC_TOE.label,
                        subtitle = "${selectedTttGridSize}×${selectedTttGridSize} • ${if (selectedTttGridSize <= 3) 3 else 4} alignés pour gagner",
                        icon = Icons.Rounded.Grid3x3,
                        accent = YamiEmeraldOnline,
                        tag = "create_game_tictactoe",
                        onClick = {
                            viewModel.createGame(
                                type = GameType.TIC_TAC_TOE,
                                hostName = currentUserName,
                                memberUids = memberUids,
                                ticTacToeGridSize = selectedTttGridSize,
                            )
                        },
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(start = 6.dp),
                    ) {
                        Text(
                            text = "Grille :",
                            style = MaterialTheme.typography.labelMedium.copy(color = YamiTextSecondary),
                        )
                        listOf(3, 4, 5).forEach { grid ->
                            FilterChip(
                                selected = selectedTttGridSize == grid,
                                onClick = { selectedTttGridSize = grid },
                                label = { Text("${grid}×${grid}") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = YamiEmeraldOnline.copy(alpha = 0.24f),
                                    selectedLabelColor = YamiEmeraldOnline,
                                ),
                                modifier = Modifier.testTag("ttt_create_size_$grid"),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = divider)
                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Parties (${games.size})",
                    style = MaterialTheme.typography.labelLarge.copy(color = YamiTextSecondary),
                )
                Spacer(modifier = Modifier.height(8.dp))

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp),
                ) {
                    if (games.isEmpty()) {
                        item {
                            Text(
                                text = "Aucune partie active. Créez-en une ci-dessus !",
                                style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                    } else {
                        items(games, key = { it.id }) { game ->
                            Surface(
                                color = surfaceElevated,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedGameId = game.id },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.padding(12.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${game.parsedGameType.label} • ${game.playerUids.size} joueur(s)",
                                            style = MaterialTheme.typography.titleSmall.copy(color = YamiTextPrimary),
                                        )
                                        Text(
                                            text = when (game.parsedStatus) {
                                                GameStatus.LOBBY -> "En attente de joueurs..."
                                                GameStatus.PLAYING -> "Partie en cours"
                                                GameStatus.FINISHED -> "Terminée (${game.winnerName ?: "Fin"})"
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(color = primary),
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Button(
                                            onClick = { selectedGameId = game.id },
                                            colors = ButtonDefaults.buttonColors(containerColor = primary),
                                            shape = RoundedCornerShape(10.dp),
                                        ) {
                                            Text("Ouvrir", color = Color.White)
                                        }
                                        if (game.hostUid == currentUserId) {
                                            IconButton(onClick = { viewModel.deleteGame(game.id) }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Supprimer", tint = YamiErrorRed)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { selectedGameId = null }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Liste des jeux", tint = YamiTextPrimary)
                            }
                            Column {
                                Text(activeGame.parsedGameType.label, style = MaterialTheme.typography.titleLarge)
                                Text(
                                    text = "${activeGame.playerUids.size} joueur(s)",
                                    style = MaterialTheme.typography.labelSmall.copy(color = primary),
                                )
                            }
                        }
                        if (activeGame.hostUid == currentUserId) {
                            IconButton(onClick = {
                                viewModel.deleteGame(activeGame.id)
                                selectedGameId = null
                            }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Supprimer la partie", tint = YamiErrorRed)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (activeGame.parsedStatus == GameStatus.LOBBY) {
                        LobbyView(
                            game = activeGame,
                            currentUserId = currentUserId,
                            onJoin = { viewModel.joinGame(activeGame, currentUserName) },
                            onStart = { viewModel.startGame(activeGame) },
                        )
                    } else {
                        when (activeGame.parsedGameType) {
                            GameType.CHESS -> {
                                val chessState = ChessEngine.parseChess(activeGame.stateJson)
                                ChessBoardSection(
                                    game = activeGame,
                                    state = chessState,
                                    currentUserId = currentUserId,
                                    isAiThinking = aiChessThinking,
                                    onMakeMove = { from, to, promo ->
                                        viewModel.makeChessMove(activeGame, from, to, promo)
                                    },
                                    onResign = { viewModel.resignChess(activeGame) },
                                    onTimeout = { timedOutColor -> viewModel.timeoutChess(activeGame, timedOutColor) },
                                    onRematch = { viewModel.rematchChess(activeGame) },
                                    onBackToGames = { selectedGameId = null },
                                )
                            }

                            GameType.LUDO -> {
                                val ludoState = GameEngine.parseLudo(activeGame.stateJson, activeGame.playerUids)
                                LudoRoyalBoardSection(
                                    game = activeGame,
                                    state = ludoState,
                                    currentUserId = currentUserId,
                                    onRollDice = { viewModel.rollLudoDice(activeGame) },
                                    onMoveToken = { idx -> viewModel.moveLudoToken(activeGame, idx) },
                                    onRematch = { viewModel.rematchLudo(activeGame) },
                                )
                            }

                            GameType.UNDERCOVER -> {
                                val ucState = GameEngine.parseUndercover(activeGame.stateJson)
                                UndercoverBoardSection(
                                    game = activeGame,
                                    state = ucState,
                                    currentUserId = currentUserId,
                                    onAdvanceToDiscuss = { viewModel.advanceUndercoverToDiscuss(activeGame) },
                                    onSubmitClue = { clue -> viewModel.submitUndercoverClue(activeGame, clue) },
                                    onVote = { target -> viewModel.voteUndercover(activeGame, target) },
                                    onRestart = { viewModel.startGame(activeGame) },
                                )
                            }

                            GameType.TIC_TAC_TOE -> {
                                val tttState = GameEngine.parseTicTacToe(activeGame.stateJson)
                                TicTacToeBoardSection(
                                    game = activeGame,
                                    state = tttState,
                                    currentUserId = currentUserId,
                                    onCellClick = { idx -> viewModel.playTicTacToeCell(activeGame, idx) },
                                    onRematch = { nextSize -> viewModel.rematchTicTacToe(activeGame, nextSize) },
                                )
                            }

                            GameType.TRUTH_OR_DARE -> {
                                val todState = GameEngine.parseTruthOrDare(activeGame.stateJson)
                                TruthOrDareBoardSection(
                                    game = activeGame,
                                    state = todState,
                                    currentUserId = currentUserId,
                                    onJoin = { viewModel.joinGame(activeGame, currentUserName) },
                                    onSelectTheme = { theme -> viewModel.changeTruthOrDareTheme(activeGame, theme) },
                                    onSpinBottle = { viewModel.spinTruthOrDareBottle(activeGame) },
                                    onSubmitOrder = { choice, order ->
                                        viewModel.submitTruthOrDareOrder(activeGame, choice, order)
                                    },
                                    onNextTurn = { viewModel.completeTruthOrDareTurn(activeGame) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TruthOrDareBoardSection(
    game: GroupGame,
    state: GameEngine.TruthOrDareState,
    currentUserId: String,
    onJoin: () -> Unit,
    onSelectTheme: (GameEngine.TruthOrDareTheme) -> Unit,
    onSpinBottle: () -> Unit,
    onSubmitOrder: (String, String) -> Unit,
    onNextTurn: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val surfaceElevated = MaterialTheme.colorScheme.surfaceVariant
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    val activeUid = game.currentTurnUid()
    val activeName = activeUid?.let { game.playerNames[it] } ?: "Joueur"
    val challengerName = state.challengerUid.takeIf { it.isNotBlank() }?.let { game.playerNames[it] } ?: activeName
    val targetName = state.targetUid.takeIf { it.isNotBlank() }?.let { game.playerNames[it] } ?: "Joueur"

    val inGame = currentUserId in game.playerUids
    val isMyTurn = inGame && (activeUid == null || activeUid == currentUserId || game.playerUids.size <= 1)
    val isChallenger = inGame && (
        state.challengerUid == currentUserId ||
            (state.challengerUid.isBlank() && isMyTurn) ||
            game.playerUids.size <= 1
        )
    val canAdvance = inGame && (
        isMyTurn ||
            state.targetUid == currentUserId ||
            state.challengerUid == currentUserId ||
            game.hostUid == currentUserId
        )

    val bottleAnim = remember(game.id) { Animatable(state.bottleAngleDeg) }
    var isBottleSpinning by remember(game.id) { mutableStateOf(false) }

    LaunchedEffect(state.spinNonce, state.bottleAngleDeg) {
        if (state.spinNonce > 0 && abs(bottleAnim.value - state.bottleAngleDeg) > 1f) {
            isBottleSpinning = true
            bottleAnim.animateTo(
                targetValue = state.bottleAngleDeg,
                animationSpec = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            )
            isBottleSpinning = false
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        } else {
            bottleAnim.snapTo(state.bottleAngleDeg)
            isBottleSpinning = false
        }
    }

    var selectedChoice by remember(state.round, state.spinNonce) {
        mutableStateOf(if (state.chosenType == "VERITE") "VERITE" else "ACTION")
    }
    var orderDraft by remember(state.round, state.spinNonce) { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        if (!inGame) {
            Button(
                onClick = onJoin,
                colors = ButtonDefaults.buttonColors(containerColor = YamiEmeraldOnline),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("tod_join_button"),
            ) {
                Text("Rejoindre la partie", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            GameEngine.TruthOrDareTheme.entries.forEach { theme ->
                val selected = state.parsedTheme == theme
                FilterChip(
                    selected = selected,
                    onClick = { onSelectTheme(theme) },
                    label = { Text(theme.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = YamiCoralAccent.copy(alpha = 0.24f),
                        selectedLabelColor = YamiCoralAccent,
                    ),
                    modifier = Modifier.testTag("tod_theme_${theme.name.lowercase()}"),
                )
            }
        }

        // Turn + status banner
        Surface(
            color = primary.copy(alpha = 0.14f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, primary.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = when {
                        isBottleSpinning -> "Tour ${state.round} • La bouteille tourne..."
                        state.phase == "SPIN" -> "Tour ${state.round} • À $activeName de tourner"
                        state.phase == "ASSIGN" -> "Tour ${state.round} • $targetName est désigné !"
                        else -> "Tour ${state.round} • $challengerName ➔ $targetName"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = YamiTextPrimary,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isBottleSpinning) "Qui la bouteille va-t-elle désigner ?" else state.lastEvent,
                    style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                )
            }
        }

        // Circular gaming tabletop with player nodes & animated spinning bottle
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth(),
        ) {
            val tableSize = minOf(maxWidth, 310.dp).coerceAtLeast(220.dp)
            val tablePx = with(density) { tableSize.toPx() }
            val ringRadiusPx = tablePx * 0.36f
            val playerCount = game.playerUids.size.coerceAtLeast(1)

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(tableSize)
                    .testTag("tod_bottle_table"),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val outerRadius = size.minDimension * 0.46f

                    // Wooden rim + emerald tabletop felt
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF5D3A22), Color(0xFF2D190C)),
                            center = center,
                            radius = outerRadius,
                        ),
                        radius = outerRadius,
                        center = center,
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF154534), Color(0xFF0A241B)),
                            center = center,
                            radius = outerRadius * 0.89f,
                        ),
                        radius = outerRadius * 0.89f,
                        center = center,
                    )
                    drawCircle(
                        color = Color(0xFFD4AF37).copy(alpha = 0.5f),
                        radius = outerRadius * 0.89f,
                        center = center,
                        style = Stroke(width = 2.5f),
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.09f),
                        radius = outerRadius * 0.52f,
                        center = center,
                        style = Stroke(width = 1.5f),
                    )

                    // Sector divider lines
                    if (playerCount > 1) {
                        for (i in 0 until playerCount) {
                            val angleDeg = (i.toFloat() / playerCount.toFloat()) * 360f - 90f + (180f / playerCount)
                            val rad = angleDeg * (PI / 180.0)
                            val edge = Offset(
                                x = center.x + (outerRadius * 0.88f * cos(rad)).toFloat(),
                                y = center.y + (outerRadius * 0.88f * sin(rad)).toFloat(),
                            )
                            drawLine(
                                color = Color.White.copy(alpha = 0.08f),
                                start = center,
                                end = edge,
                                strokeWidth = 1.2f,
                            )
                        }
                    }
                }

                // Player badges around the tabletop perimeter
                game.playerUids.forEachIndexed { idx, uid ->
                    val sectorDeg = (idx.toFloat() / playerCount.toFloat()) * 360f - 90f
                    val rad = sectorDeg * (PI / 180.0)
                    val offsetX = (ringRadiusPx * cos(rad)).roundToInt()
                    val offsetY = (ringRadiusPx * sin(rad)).roundToInt()
                    val isTargeted = !isBottleSpinning && state.targetUid == uid && state.phase != "SPIN"
                    val isSpinner = activeUid == uid && state.phase == "SPIN"
                    val name = (game.playerNames[uid] ?: "J${idx + 1}").substringBefore(" ").take(10)

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.offset { IntOffset(offsetX, offsetY) },
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isTargeted -> YamiCoralAccent
                                        isSpinner -> primary
                                        else -> Color(0xFF1F2937)
                                    }
                                )
                                .border(
                                    width = if (isTargeted || isSpinner) 2.5.dp else 1.dp,
                                    color = if (isTargeted) Color(0xFFFDE68A) else Color.White.copy(alpha = 0.7f),
                                    shape = CircleShape,
                                ),
                        ) {
                            Text(
                                text = name.take(2).uppercase(),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                ),
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Surface(
                            color = if (isTargeted) YamiCoralAccent else Color.Black.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = Color.White,
                                    fontWeight = if (isTargeted) FontWeight.Bold else FontWeight.Medium,
                                ),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                // Rotating 3D-shaded glass bottle (tip points straight UP at 0 deg)
                Canvas(
                    modifier = Modifier
                        .size(tableSize * 0.44f)
                        .graphicsLayer { rotationZ = bottleAnim.value }
                        .clickable(enabled = state.phase == "SPIN" && isMyTurn && !isBottleSpinning) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSpinBottle()
                        },
                ) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val w = size.width
                    val h = size.height

                    // Soft drop shadow
                    drawOval(
                        color = Color.Black.copy(alpha = 0.32f),
                        topLeft = Offset(cx - w * 0.14f, h * 0.14f),
                        size = Size(w * 0.30f, h * 0.78f),
                    )

                    // Bottle glass silhouette (pointing up toward 12 o'clock)
                    val bottlePath = Path().apply {
                        moveTo(cx - w * 0.055f, h * 0.12f)
                        lineTo(cx + w * 0.055f, h * 0.12f)
                        lineTo(cx + w * 0.065f, h * 0.32f)
                        cubicTo(
                            cx + w * 0.155f, h * 0.40f,
                            cx + w * 0.165f, h * 0.56f,
                            cx + w * 0.15f, h * 0.82f,
                        )
                        quadraticTo(cx + w * 0.14f, h * 0.89f, cx, h * 0.89f)
                        quadraticTo(cx - w * 0.14f, h * 0.89f, cx - w * 0.15f, h * 0.82f)
                        cubicTo(
                            cx - w * 0.165f, h * 0.56f,
                            cx - w * 0.155f, h * 0.40f,
                            cx - w * 0.065f, h * 0.32f,
                        )
                        close()
                    }
                    drawPath(
                        path = bottlePath,
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF0B4F37),
                                Color(0xFF1A8F64),
                                Color(0xFF34D399),
                                Color(0xFF0E6044),
                            )
                        ),
                    )
                    drawPath(
                        path = bottlePath,
                        color = Color.White.copy(alpha = 0.42f),
                        style = Stroke(width = 2f),
                    )

                    // Gold cap / cork pointer at neck tip
                    drawRoundRect(
                        color = Color(0xFFF59E0B),
                        topLeft = Offset(cx - w * 0.06f, h * 0.06f),
                        size = Size(w * 0.12f, h * 0.075f),
                        cornerRadius = CornerRadius(6f, 6f),
                    )

                    // Specular glass highlight
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.34f),
                        topLeft = Offset(cx - w * 0.08f, h * 0.42f),
                        size = Size(w * 0.032f, h * 0.34f),
                        cornerRadius = CornerRadius(12f, 12f),
                    )

                    // Bottle label band
                    drawRoundRect(
                        color = Color(0xFFFDE68A),
                        topLeft = Offset(cx - w * 0.125f, h * 0.52f),
                        size = Size(w * 0.25f, h * 0.17f),
                        cornerRadius = CornerRadius(6f, 6f),
                    )
                    drawCircle(
                        color = Color(0xFF1F2937),
                        radius = w * 0.028f,
                        center = Offset(cx, cy + h * 0.105f),
                    )
                }
            }
        }

        when {
            isBottleSpinning -> {
                Surface(
                    color = surfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "La bouteille tourne sur la table...",
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleSmall.copy(color = primary, fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }

            state.phase == "SPIN" -> {
                Button(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSpinBottle()
                    },
                    enabled = isMyTurn,
                    colors = ButtonDefaults.buttonColors(containerColor = YamiCoralAccent),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("tod_spin_button"),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isMyTurn) "Tourner la bouteille" else "Tour de $activeName...",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            state.phase == "ASSIGN" -> {
                if (isChallenger) {
                    Surface(
                        color = surfaceElevated,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, YamiCoralAccent.copy(alpha = 0.45f), RoundedCornerShape(18.dp)),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(14.dp),
                        ) {
                            Text(
                                text = "Posez votre ordre pour $targetName",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = YamiTextPrimary,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                FilterChip(
                                    selected = selectedChoice == "ACTION",
                                    onClick = { selectedChoice = "ACTION" },
                                    leadingIcon = { Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Action") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = YamiCoralAccent.copy(alpha = 0.25f),
                                        selectedLabelColor = YamiCoralAccent,
                                    ),
                                    modifier = Modifier.weight(1f).testTag("tod_pick_dare"),
                                )
                                FilterChip(
                                    selected = selectedChoice == "VERITE",
                                    onClick = { selectedChoice = "VERITE" },
                                    leadingIcon = { Icon(Icons.Rounded.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Vérité") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = primary.copy(alpha = 0.25f),
                                        selectedLabelColor = primary,
                                    ),
                                    modifier = Modifier.weight(1f).testTag("tod_pick_truth"),
                                )
                            }
                            OutlinedTextField(
                                value = orderDraft,
                                onValueChange = { orderDraft = it.take(240) },
                                label = {
                                    Text(
                                        if (selectedChoice == "ACTION") "Ordre d'Action à exécuter..."
                                        else "Question Vérité à poser..."
                                    )
                                },
                                minLines = 2,
                                maxLines = 4,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("tod_custom_order_input"),
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        orderDraft = GameEngine.suggestedPromptFor(
                                            theme = state.parsedTheme,
                                            choice = selectedChoice,
                                            usedPrompts = state.usedPrompts,
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.height(48.dp).testTag("tod_random_idea_button"),
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = YamiVioletAi, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Idée", color = YamiVioletAi)
                                }
                                Button(
                                    onClick = { onSubmitOrder(selectedChoice, orderDraft) },
                                    enabled = orderDraft.trim().isNotEmpty(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (selectedChoice == "ACTION") YamiCoralAccent else primary,
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("tod_send_order_button"),
                                ) {
                                    Text("Envoyer l'ordre", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else {
                    Surface(
                        color = surfaceElevated,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "$challengerName choisit Action ou Vérité et rédige le défi pour $targetName...",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextSecondary),
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }

            else -> {
                val isAction = state.chosenType == "ACTION"
                val accent = if (isAction) YamiCoralAccent else primary
                Surface(
                    color = surfaceElevated,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(20.dp)),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(20.dp),
                    ) {
                        Surface(
                            color = accent.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                text = "${if (isAction) "ACTION" else "VÉRITÉ"} • Pour $targetName",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = accent,
                                    fontWeight = FontWeight.ExtraBold,
                                ),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = state.promptText,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = YamiTextPrimary,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = onNextTurn,
                            enabled = canAdvance,
                            colors = ButtonDefaults.buttonColors(containerColor = YamiEmeraldOnline),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("tod_next_turn"),
                        ) {
                            Text(
                                text = "Défi relevé • Tour suivant",
                                color = Color.Black,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GameLaunchCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(14.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.2f)),
            ) {
                Icon(icon, contentDescription = null, tint = accent)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium.copy(color = YamiTextPrimary))
                Text(subtitle, style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary))
            }
            Icon(Icons.Rounded.PlayArrow, contentDescription = "Créer", tint = accent)
        }
    }
}

@Composable
private fun LobbyView(
    game: GroupGame,
    currentUserId: String,
    onJoin: () -> Unit,
    onStart: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val inLobby = currentUserId in game.playerUids
    val isHost = game.hostUid == currentUserId

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Salon d'attente", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Joueurs inscrits (${game.playerUids.size}) :",
                style = MaterialTheme.typography.labelMedium.copy(color = YamiTextSecondary),
            )
            Spacer(modifier = Modifier.height(6.dp))
            game.playerUids.forEachIndexed { idx, uid ->
                Text(
                    text = "${idx + 1}. ${game.playerNames[uid] ?: "Joueur"}",
                    style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextPrimary),
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                if (!inLobby) {
                    Button(
                        onClick = onJoin,
                        colors = ButtonDefaults.buttonColors(containerColor = primary),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("join_game_button"),
                    ) {
                        Text("Rejoindre", color = Color.White)
                    }
                }
                if (isHost) {
                    Button(
                        onClick = onStart,
                        enabled = game.playerUids.size >= 2,
                        colors = ButtonDefaults.buttonColors(containerColor = YamiEmeraldOnline),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("start_game_button"),
                    ) {
                        Text("Démarrer (min 2)", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun UndercoverBoardSection(
    game: GroupGame,
    state: UndercoverState,
    currentUserId: String,
    onAdvanceToDiscuss: () -> Unit,
    onSubmitClue: (String) -> Unit,
    onVote: (String) -> Unit,
    onRestart: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val surfaceElevated = MaterialTheme.colorScheme.surfaceVariant
    var revealSecret by remember { mutableStateOf(false) }
    var clueDraft by remember { mutableStateOf("") }

    val myWord = if (currentUserId == state.undercoverUid) state.undercoverWord else state.civilWord
    val isEliminated = currentUserId in state.eliminatedUids

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        Surface(color = surfaceElevated, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
            Text(
                text = state.lastEvent,
                style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextPrimary),
                modifier = Modifier.padding(12.dp),
            )
        }

        Surface(
            color = YamiVioletAi.copy(alpha = 0.16f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, YamiVioletAi.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .clickable { revealSecret = !revealSecret },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(14.dp),
            ) {
                Column {
                    Text(
                        text = if (revealSecret) "Votre mot secret :" else "Appuyez pour voir votre mot secret",
                        style = MaterialTheme.typography.labelMedium.copy(color = YamiVioletAi),
                    )
                    Text(
                        text = if (revealSecret) myWord else "••••••••",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            color = YamiTextPrimary,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
                Icon(
                    imageVector = if (revealSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = "Révéler ou masquer",
                    tint = YamiVioletAi,
                )
            }
        }

        when (state.phase) {
            "REVEAL" -> {
                if (game.hostUid == currentUserId) {
                    Button(
                        onClick = onAdvanceToDiscuss,
                        colors = ButtonDefaults.buttonColors(containerColor = primary),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Text("Passer aux indices (Manche ${state.round})", color = Color.White)
                    }
                } else {
                    Text(
                        text = "L'hôte lancera la phase d'indices dès que chacun aura lu son mot.",
                        style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                    )
                }
            }

            "DISCUSS" -> {
                if (!isEliminated && state.clues[currentUserId].isNullOrBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = clueDraft,
                            onValueChange = { clueDraft = it.take(40) },
                            label = { Text("Votre indice (1 mot)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("undercover_clue_input"),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                onSubmitClue(clueDraft)
                                clueDraft = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = primary),
                            modifier = Modifier.height(50.dp),
                        ) {
                            Text("Envoyer", color = Color.White)
                        }
                    }
                }
                state.clues.forEach { (uid, clue) ->
                    Text(
                        text = "• ${game.playerNames[uid] ?: "Joueur"} : « $clue »",
                        style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextPrimary),
                    )
                }
            }

            "VOTE" -> {
                Text("Indices de la manche :", style = MaterialTheme.typography.labelLarge.copy(color = primary))
                state.clues.forEach { (uid, clue) ->
                    Text(
                        text = "• ${game.playerNames[uid] ?: "Joueur"} : « $clue »",
                        style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextPrimary),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                val alreadyVoted = currentUserId in state.votes
                Text(
                    text = if (isEliminated) "Vous êtes éliminé." else if (alreadyVoted) "Vote enregistré ! En attente des autres..." else "Votez pour éliminer l'Undercover :",
                    style = MaterialTheme.typography.labelLarge.copy(color = YamiTextSecondary),
                )
                game.playerUids.filter { it !in state.eliminatedUids && it != currentUserId }.forEach { targetUid ->
                    OutlinedButton(
                        onClick = { onVote(targetUid) },
                        enabled = !isEliminated && !alreadyVoted,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Text("Éliminer ${game.playerNames[targetUid] ?: "Joueur"}", color = YamiErrorRed)
                    }
                }
            }

            else -> {
                Surface(color = primary.copy(alpha = 0.2f), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Mot des Civils : ${state.civilWord} • Mot Undercover : ${state.undercoverWord}",
                            style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextPrimary),
                        )
                    }
                }
                if (game.hostUid == currentUserId) {
                    Button(
                        onClick = onRestart,
                        colors = ButtonDefaults.buttonColors(containerColor = primary),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Nouvelle manche Undercover", color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun TicTacToeBoardSection(
    game: GroupGame,
    state: TicTacToeState,
    currentUserId: String,
    onCellClick: (Int) -> Unit,
    onRematch: (Int) -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val surfaceElevated = MaterialTheme.colorScheme.surfaceVariant
    val haptics = LocalHapticFeedback.current
    val turnUid = game.currentTurnUid()
    val isMyTurn = turnUid == currentUserId && game.parsedStatus == GameStatus.PLAYING
    val n = state.gridSize.coerceIn(3, 5)
    var rematchGridSize by remember(game.id, n) { mutableIntStateOf(n) }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier.fillMaxWidth(),
        ) {
            val p1 = game.playerNames[game.playerUids.getOrNull(0)] ?: "X"
            val p2 = game.playerNames[game.playerUids.getOrNull(1)] ?: "O"
            Text("$p1 (X) : ${state.scoreX}", color = primary, fontWeight = FontWeight.Bold)
            Text("Nuls : ${state.draws}", color = YamiTextSecondary)
            Text("$p2 (O) : ${state.scoreO}", color = YamiVioletAi, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Grille ${n}×${n} • ${state.winLength} alignés pour gagner",
            style = MaterialTheme.typography.labelMedium.copy(color = YamiEmeraldOnline, fontWeight = FontWeight.SemiBold),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = state.lastEvent.ifBlank { if (isMyTurn) "À vous de jouer !" else "Tour adverse..." },
            style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextPrimary),
        )
        Spacer(modifier = Modifier.height(12.dp))

        val spacing = if (n >= 5) 6.dp else 8.dp
        val cellRadius = if (n >= 5) 10.dp else if (n == 4) 13.dp else 16.dp
        val markStyle = when (n) {
            3 -> MaterialTheme.typography.headlineLarge
            4 -> MaterialTheme.typography.headlineMedium
            else -> MaterialTheme.typography.titleLarge
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(spacing),
            modifier = Modifier
                .widthIn(max = if (n == 3) 270.dp else 320.dp)
                .fillMaxWidth(),
        ) {
            for (row in 0 until n) {
                Row(horizontalArrangement = Arrangement.spacedBy(spacing), modifier = Modifier.fillMaxWidth()) {
                    for (col in 0 until n) {
                        val idx = row * n + col
                        val mark = state.board.getOrElse(idx) { "" }
                        val inWin = idx in state.winLine
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(cellRadius))
                                .background(if (inWin) YamiEmeraldOnline.copy(alpha = 0.25f) else surfaceElevated)
                                .border(
                                    width = if (inWin) 2.dp else 1.2.dp,
                                    color = if (inWin) YamiEmeraldOnline else primary.copy(alpha = 0.35f),
                                    shape = RoundedCornerShape(cellRadius),
                                )
                                .clickable(enabled = isMyTurn && mark.isEmpty()) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onCellClick(idx)
                                }
                                .testTag("ttt_cell_$idx"),
                        ) {
                            Text(
                                text = mark,
                                style = markStyle.copy(
                                    color = if (mark == "X") primary else YamiVioletAi,
                                    fontWeight = FontWeight.ExtraBold,
                                ),
                            )
                        }
                    }
                }
            }
        }

        if (game.parsedStatus == GameStatus.FINISHED) {
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(3, 4, 5).forEach { grid ->
                    FilterChip(
                        selected = rematchGridSize == grid,
                        onClick = { rematchGridSize = grid },
                        label = { Text("${grid}×${grid}") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = primary.copy(alpha = 0.24f),
                            selectedLabelColor = primary,
                        ),
                        modifier = Modifier.testTag("ttt_rematch_size_$grid"),
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = { onRematch(rematchGridSize) },
                colors = ButtonDefaults.buttonColors(containerColor = primary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ttt_rematch_button"),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Rejouer en ${rematchGridSize}×${rematchGridSize}", color = Color.White)
            }
        }
    }
}
