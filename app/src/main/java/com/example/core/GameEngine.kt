package com.example.core

import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

/**
 * Pure deterministic/JSON game state engine for Group Mini-Games:
 * - Ludo Royal (up to 4 players, 4 tokens each)
 * - Undercover (social deduction word pairs, clues & elimination voting)
 * - Morpion Rapide (fast 3x3 Tic-Tac-Toe)
 */
data class LudoState(
    val tokens: Map<String, List<Int>> = emptyMap(), // uid -> 4 positions (-1 = base, 0..50 = track, 51..55 = home lane, 56 = goal)
    val dice: Int = 0,
    val hasRolled: Boolean = false,
    val lastEvent: String = "En attente du lancer de dé",
)

data class UndercoverState(
    val phase: String = "REVEAL", // REVEAL, DISCUSS, VOTE, FINISHED
    val civilWord: String = "Café",
    val undercoverWord: String = "Thé",
    val undercoverUid: String = "",
    val eliminatedUids: List<String> = emptyList(),
    val clues: Map<String, String> = emptyMap(),
    val votes: Map<String, String> = emptyMap(),
    val round: Int = 1,
    val lastEvent: String = "Consultez votre mot secret !",
)

data class TicTacToeState(
    val gridSize: Int = 3,
    val winLength: Int = 3,
    val board: List<String> = List(9) { "" },
    val scoreX: Int = 0,
    val scoreO: Int = 0,
    val draws: Int = 0,
    val winLine: List<Int> = emptyList(),
    val lastEvent: String = "À vous de jouer !",
)

object GameEngine {

    val LUDO_SAFE_SQUARES = setOf(0, 8, 13, 21, 26, 34, 39, 47)
    private val LUDO_START_OFFSETS = listOf(0, 13, 26, 39)

    private val UNDERCOVER_PAIRS = listOf(
        "Café" to "Thé",
        "Lion" to "Tigre",
        "Avion" to "Hélicoptère",
        "Guitare" to "Violon",
        "Plage" to "Piscine",
        "Pizza" to "Burger",
        "Cinéma" to "Théâtre",
        "Soleil" to "Lune",
        "Montagne" to "Colline",
        "Football" to "Basketball",
        "Chocolat" to "Caramel",
        "Train" to "Métro",
        "Robe" to "Jupe",
        "Or" to "Argent",
        "Manga" to "Bande dessinée",
        "Instagram" to "TikTok",
    )

    // region Ludo
    fun initialLudoJson(playerUids: List<String>): String {
        val tokens = playerUids.take(4).associateWith { listOf(-1, -1, -1, -1) }
        return encodeLudo(LudoState(tokens = tokens, lastEvent = "La partie commence ! Lancez le dé."))
    }

    fun parseLudo(json: String, playerUids: List<String>): LudoState {
        return try {
            val obj = JSONObject(json)
            val tokensObj = obj.optJSONObject("tokens")
            val tokens = mutableMapOf<String, List<Int>>()
            playerUids.take(4).forEach { uid ->
                val arr = tokensObj?.optJSONArray(uid)
                val list = if (arr != null && arr.length() == 4) {
                    List(4) { i -> arr.optInt(i, -1).coerceIn(-1, 56) }
                } else {
                    listOf(-1, -1, -1, -1)
                }
                tokens[uid] = list
            }
            val safeDice = obj.optInt("dice", 0).coerceIn(0, 6)
            val safeHasRolled = obj.optBoolean("hasRolled", false) && safeDice in 1..6
            LudoState(
                tokens = tokens,
                dice = safeDice,
                hasRolled = safeHasRolled,
                lastEvent = obj.optString("lastEvent", ""),
            )
        } catch (_: Exception) {
            LudoState(tokens = playerUids.take(4).associateWith { listOf(-1, -1, -1, -1) })
        }
    }

    fun encodeLudo(state: LudoState): String {
        val obj = JSONObject()
        val tokensObj = JSONObject()
        state.tokens.forEach { (uid, list) ->
            tokensObj.put(uid, JSONArray(list))
        }
        obj.put("tokens", tokensObj)
        obj.put("dice", state.dice.coerceIn(0, 6))
        obj.put("hasRolled", state.hasRolled && state.dice in 1..6)
        obj.put("lastEvent", state.lastEvent)
        return obj.toString()
    }

    fun canMoveLudoToken(currentPos: Int, dice: Int): Boolean {
        if (dice !in 1..6 || currentPos !in -1..55) return false
        if (currentPos == -1) return dice == 6
        return currentPos + dice <= 56
    }

    fun getMovableLudoTokenIndices(state: LudoState, uid: String): List<Int> {
        if (!state.hasRolled || state.dice !in 1..6) return emptyList()
        val playerTokens = state.tokens[uid] ?: return emptyList()
        return playerTokens.mapIndexedNotNull { idx, pos ->
            if (canMoveLudoToken(pos, state.dice)) idx else null
        }
    }

    fun isLudoGameWon(state: LudoState, uid: String): Boolean {
        val tokens = state.tokens[uid] ?: return false
        return tokens.size == 4 && tokens.all { it >= 56 }
    }

    fun rollLudoDice(
        state: LudoState,
        playerUids: List<String>,
        playerNames: Map<String, String>,
        currentTurnIndex: Int,
        forcedRoll: Int? = null,
    ): Pair<LudoState, Int> {
        if (playerUids.isEmpty()) return state to 0
        val idx = currentTurnIndex.mod(playerUids.size)
        val uid = playerUids[idx]
        // Prevent double-rolling when a valid roll is still waiting for a token move
        if (state.hasRolled && state.dice in 1..6) return state to idx
        // Prevent rolling after victory
        if (isLudoGameWon(state, uid)) return state to idx

        val name = playerNames[uid] ?: "Joueur"
        val rolled = forcedRoll?.coerceIn(1, 6) ?: Random.nextInt(1, 7)
        val playerTokens = state.tokens[uid] ?: listOf(-1, -1, -1, -1)
        val anyMovable = playerTokens.any { canMoveLudoToken(it, rolled) }
        return if (!anyMovable) {
            val nextTurn = if (rolled == 6) idx else (idx + 1).mod(playerUids.size)
            val nextState = state.copy(
                dice = rolled,
                hasRolled = false,
                lastEvent = if (rolled == 6) {
                    "$name a fait 6 mais aucun pion ne peut bouger — rejouez !"
                } else {
                    "$name a fait $rolled — aucun coup possible."
                },
            )
            nextState to nextTurn
        } else {
            val nextState = state.copy(
                dice = rolled,
                hasRolled = true,
                lastEvent = "$name a obtenu $rolled ! Choisissez un pion.",
            )
            nextState to idx
        }
    }

    fun moveLudoToken(
        state: LudoState,
        playerUids: List<String>,
        playerNames: Map<String, String>,
        currentTurnIndex: Int,
        tokenIndex: Int,
    ): Triple<LudoState, Int, String?> {
        if (playerUids.isEmpty()) return Triple(state, 0, null)
        val idx = currentTurnIndex.mod(playerUids.size)
        val uid = playerUids[idx]
        // Enforce roll-before-move and lock after victory
        if (!state.hasRolled || state.dice !in 1..6 || isLudoGameWon(state, uid)) {
            return Triple(state, idx, null)
        }
        val name = playerNames[uid] ?: "Joueur"
        val dice = state.dice
        val myTokens = (state.tokens[uid] ?: listOf(-1, -1, -1, -1)).toMutableList()
        if (tokenIndex !in 0..3) return Triple(state, idx, null)
        val oldPos = myTokens[tokenIndex]
        if (!canMoveLudoToken(oldPos, dice)) return Triple(state, idx, null)

        val newPos = if (oldPos == -1) 0 else oldPos + dice
        myTokens[tokenIndex] = newPos

        val updatedTokens = state.tokens.toMutableMap()
        updatedTokens[uid] = myTokens

        var capturedCount = 0
        val capturedNames = linkedSetOf<String>()
        if (newPos in 0..50) {
            val myAbs = toAbsoluteTrackIndex(idx, newPos)
            if (myAbs !in LUDO_SAFE_SQUARES) {
                playerUids.take(4).forEachIndexed { oppIdx, oppUid ->
                    if (oppUid != uid) {
                        val oppTokens = (updatedTokens[oppUid] ?: listOf(-1, -1, -1, -1)).toMutableList()
                        var changed = false
                        oppTokens.forEachIndexed { tIdx, oppPos ->
                            if (oppPos in 0..50 && toAbsoluteTrackIndex(oppIdx, oppPos) == myAbs) {
                                oppTokens[tIdx] = -1
                                changed = true
                                capturedCount++
                                capturedNames.add(playerNames[oppUid] ?: "adversaire")
                            }
                        }
                        if (changed) updatedTokens[oppUid] = oppTokens
                    }
                }
            }
        }
        val capturedMsg = when {
            capturedCount == 0 -> ""
            capturedCount == 1 -> " (capture de ${capturedNames.first()} !)"
            else -> " (capture de $capturedCount pions : ${capturedNames.joinToString(", ")} !)"
        }

        val won = myTokens.all { it >= 56 }
        val extraTurn = dice == 6 || newPos == 56 || capturedCount > 0
        val nextTurn = if (won || extraTurn) idx else (idx + 1).mod(playerUids.size)
        val event = when {
            won -> "🏆 $name remporte la partie de Ludo !"
            capturedCount > 0 -> "$name joue un pion$capturedMsg et rejoue !"
            newPos == 56 -> "$name fait rentrer un pion au but et rejoue !"
            extraTurn -> "$name joue un pion et rejoue !"
            else -> "$name avance son pion."
        }
        return Triple(
            state.copy(tokens = updatedTokens, dice = 0, hasRolled = false, lastEvent = event),
            nextTurn,
            if (won) name else null,
        )
    }

    fun toAbsoluteTrackIndex(playerIndex: Int, relativePos: Int): Int {
        val offset = LUDO_START_OFFSETS[playerIndex.mod(4)]
        return (offset + relativePos).mod(52)
    }
    // endregion

    // region Undercover
    fun initialUndercoverJson(playerUids: List<String>): String {
        val pair = UNDERCOVER_PAIRS.random()
        val undercover = if (playerUids.size >= 2) playerUids.random() else ""
        return encodeUndercover(
            UndercoverState(
                phase = "REVEAL",
                civilWord = pair.first,
                undercoverWord = pair.second,
                undercoverUid = undercover,
                lastEvent = "Chaque joueur découvre son mot secret en privé.",
            )
        )
    }

    fun parseUndercover(json: String): UndercoverState {
        return try {
            val obj = JSONObject(json)
            val elimArr = obj.optJSONArray("eliminatedUids") ?: JSONArray()
            val eliminated = List(elimArr.length()) { i -> elimArr.optString(i) }.filter { it.isNotBlank() }
            val cluesObj = obj.optJSONObject("clues") ?: JSONObject()
            val clues = mutableMapOf<String, String>()
            cluesObj.keys().forEach { k -> clues[k] = cluesObj.optString(k) }
            val votesObj = obj.optJSONObject("votes") ?: JSONObject()
            val votes = mutableMapOf<String, String>()
            votesObj.keys().forEach { k -> votes[k] = votesObj.optString(k) }
            UndercoverState(
                phase = obj.optString("phase", "REVEAL"),
                civilWord = obj.optString("civilWord", "Café"),
                undercoverWord = obj.optString("undercoverWord", "Thé"),
                undercoverUid = obj.optString("undercoverUid", ""),
                eliminatedUids = eliminated,
                clues = clues,
                votes = votes,
                round = obj.optInt("round", 1),
                lastEvent = obj.optString("lastEvent", ""),
            )
        } catch (_: Exception) {
            UndercoverState()
        }
    }

    fun encodeUndercover(state: UndercoverState): String {
        return JSONObject().apply {
            put("phase", state.phase)
            put("civilWord", state.civilWord)
            put("undercoverWord", state.undercoverWord)
            put("undercoverUid", state.undercoverUid)
            put("eliminatedUids", JSONArray(state.eliminatedUids))
            put("clues", JSONObject(state.clues))
            put("votes", JSONObject(state.votes))
            put("round", state.round)
            put("lastEvent", state.lastEvent)
        }.toString()
    }
    // endregion

    // region TicTacToe (3x3, 4x4, 5x5)
    fun initialTicTacToeJson(gridSize: Int = 3): String {
        val size = gridSize.coerceIn(3, 5)
        val winLen = if (size <= 3) 3 else 4
        return encodeTicTacToe(
            TicTacToeState(
                gridSize = size,
                winLength = winLen,
                board = List(size * size) { "" },
                lastEvent = "Grille ${size}×${size} ($winLen alignés) — À vous de jouer !",
            )
        )
    }

    fun parseTicTacToe(json: String): TicTacToeState {
        return try {
            val obj = JSONObject(json)
            val rawSize = obj.optInt("gridSize", 3).coerceIn(3, 5)
            val total = rawSize * rawSize
            val boardArr = obj.optJSONArray("board")
            val board = if (boardArr != null && boardArr.length() == total) {
                List(total) { i -> boardArr.optString(i, "") }
            } else {
                List(total) { "" }
            }
            val winLen = obj.optInt("winLength", if (rawSize <= 3) 3 else 4)
                .coerceIn(3, rawSize)
            val winArr = obj.optJSONArray("winLine")
            val winLine = if (winArr != null) List(winArr.length()) { i -> winArr.optInt(i) } else emptyList()
            TicTacToeState(
                gridSize = rawSize,
                winLength = winLen,
                board = board,
                scoreX = obj.optInt("scoreX", 0),
                scoreO = obj.optInt("scoreO", 0),
                draws = obj.optInt("draws", 0),
                winLine = winLine,
                lastEvent = obj.optString("lastEvent", ""),
            )
        } catch (_: Exception) {
            TicTacToeState()
        }
    }

    fun encodeTicTacToe(state: TicTacToeState): String {
        return JSONObject().apply {
            put("gridSize", state.gridSize)
            put("winLength", state.winLength)
            put("board", JSONArray(state.board))
            put("scoreX", state.scoreX)
            put("scoreO", state.scoreO)
            put("draws", state.draws)
            put("winLine", JSONArray(state.winLine))
            put("lastEvent", state.lastEvent)
        }.toString()
    }

    private fun findTicTacToeWinLine(board: List<String>, gridSize: Int, winLen: Int): List<Int> {
        val dirs = listOf(0 to 1, 1 to 0, 1 to 1, 1 to -1)
        for (r in 0 until gridSize) {
            for (c in 0 until gridSize) {
                val startIdx = r * gridSize + c
                val mark = board[startIdx]
                if (mark.isEmpty()) continue
                for ((dr, dc) in dirs) {
                    val endR = r + dr * (winLen - 1)
                    val endC = c + dc * (winLen - 1)
                    if (endR !in 0 until gridSize || endC !in 0 until gridSize) continue
                    val line = (0 until winLen).map { k -> (r + dr * k) * gridSize + (c + dc * k) }
                    if (line.all { board[it] == mark }) return line
                }
            }
        }
        return emptyList()
    }

    fun playTicTacToeCell(
        state: TicTacToeState,
        playerUids: List<String>,
        playerNames: Map<String, String>,
        currentTurnIndex: Int,
        cellIndex: Int,
    ): Triple<TicTacToeState, Int, String?> {
        val size = state.gridSize.coerceIn(3, 5)
        val total = size * size
        if (playerUids.size < 2 || cellIndex !in 0 until total) return Triple(state, currentTurnIndex, null)
        if (state.board.getOrNull(cellIndex)?.isNotEmpty() == true || state.winLine.isNotEmpty()) {
            return Triple(state, currentTurnIndex, null)
        }
        val idx = currentTurnIndex.mod(2)
        val mark = if (idx == 0) "X" else "O"
        val nextBoard = state.board.toMutableList()
        nextBoard[cellIndex] = mark

        val winLine = findTicTacToeWinLine(nextBoard, size, state.winLength.coerceIn(3, size))

        val playerName = playerNames[playerUids[idx]] ?: "Joueur $mark"
        if (winLine.isNotEmpty()) {
            val nextState = state.copy(
                board = nextBoard,
                scoreX = if (mark == "X") state.scoreX + 1 else state.scoreX,
                scoreO = if (mark == "O") state.scoreO + 1 else state.scoreO,
                winLine = winLine,
                lastEvent = "🏆 $playerName ($mark) gagne la manche !",
            )
            return Triple(nextState, idx, playerName)
        }
        if (nextBoard.none { it.isEmpty() }) {
            val nextState = state.copy(
                board = nextBoard,
                draws = state.draws + 1,
                lastEvent = "Match nul ! Relancez une manche.",
            )
            return Triple(nextState, (idx + 1).mod(2), "Égalité")
        }
        val nextTurn = (idx + 1).mod(2)
        val nextName = playerNames[playerUids[nextTurn]] ?: "Adversaire"
        return Triple(
            state.copy(board = nextBoard, lastEvent = "Au tour de $nextName"),
            nextTurn,
            null,
        )
    }
    // endregion

    // region Action ou Vérité (Cartes intégrées par thèmes, sans IA)
    enum class TruthOrDareTheme(val label: String) {
        CLASSIQUE("Classique"),
        SOIREE("Soirée"),
        AMIS("Entre Amis"),
        BRISE_GLACE("Brise-glace"),
        DEFIS("Défis Fun");

        companion object {
            fun fromRaw(raw: String?): TruthOrDareTheme =
                entries.firstOrNull { it.name == raw } ?: CLASSIQUE
        }
    }

    data class TruthOrDareState(
        val theme: String = TruthOrDareTheme.CLASSIQUE.name,
        val phase: String = "SPIN", // SPIN, ASSIGN, REVEAL
        val challengerUid: String = "",
        val targetUid: String = "",
        val chosenType: String = "", // ACTION, VERITE
        val promptText: String = "",
        val bottleAngleDeg: Float = 0f,
        val spinNonce: Int = 0,
        val round: Int = 1,
        val usedPrompts: List<String> = emptyList(),
        val lastEvent: String = "Faites tourner la bouteille !",
    ) {
        val parsedTheme: TruthOrDareTheme get() = TruthOrDareTheme.fromRaw(theme)
    }

    private val TRUTH_DECKS: Map<TruthOrDareTheme, List<String>> = mapOf(
        TruthOrDareTheme.CLASSIQUE to listOf(
            "Quel est ton plus grand fou rire récent ?",
            "Quelle est la dernière chose que tu as cherchée en ligne ?",
            "Quel talent caché aimerais-tu maîtriser du jour au lendemain ?",
            "As-tu déjà envoyé un message à la mauvaise personne ? Raconte !",
            "Quelle chanson écoutes-tu en boucle en cachette ?",
            "Si tu devais effacer une appli de ton téléphone sauf une, laquelle garderais-tu ?",
            "Quelle est la chose la plus spontanée que tu aies faite cette année ?",
            "Quel plat pourrais-tu manger tous les jours pendant un mois ?",
        ),
        TruthOrDareTheme.SOIREE to listOf(
            "Qui dans ce groupe ferait le pire colocataire et pourquoi ?",
            "Quel est ton pire rendez-vous ou moment gênant en sortie ?",
            "Quelle rumeur drôle à ton sujet est pourtant vraie ?",
            "Si on regardait ta galerie photo maintenant, quelle photo faudrait-il expliquer ?",
            "À qui as-tu envoyé ton tout dernier vocal ?",
            "Quel est le mensonge le plus créatif que tu aies utilisé pour annuler une sortie ?",
            "Quelle musique met instantanément l'ambiance selon toi ?",
            "Qui dans ce groupe appellerais-tu en premier en cas d'urgence loufoque ?",
        ),
        TruthOrDareTheme.AMIS to listOf(
            "Quel est ton meilleur souvenir avec quelqu'un de cette discussion ?",
            "Quelle qualité admires-tu le plus chez la personne qui vient de jouer ?",
            "Quel surnom d'enfance préfères-tu qu'on oublie ?",
            "Quelle promesse t'es-tu faite cette année et veux-tu tenir ?",
            "Quel voyage de rêve voudrais-tu faire avec ce groupe ?",
            "Quelle est ta manie que tes amis remarquent toujours ?",
            "As-tu déjà gardé un secret difficile à tenir ? Sans tout révéler, c'était drôle ou sérieux ?",
            "Quel film ou série tu obligerais tout le groupe à regarder ?",
        ),
        TruthOrDareTheme.BRISE_GLACE to listOf(
            "Si tu pouvais dîner avec n'importe quelle personnalité historique, qui choisirais-tu ?",
            "Plutôt matin calme ou nuit blanche créative ?",
            "Quel pays rêves-tu de visiter pour la première fois ?",
            "Quelle compétence inutile maîtrises-tu parfaitement ?",
            "Quel était ton métier de rêve quand tu avais 8 ans ?",
            "Si tu gagnais un billet d'avion gratuit demain, où irais-tu ?",
            "Quelle petite chose améliore toujours ta journée ?",
            "Préfères-tu vivre sans musique ou sans films pendant un an ?",
        ),
        TruthOrDareTheme.DEFIS to listOf(
            "Quel est le pari le plus ridicule que tu aies perdu ?",
            "As-tu déjà ri à un moment où il ne fallait surtout pas rire ?",
            "Quelle est la pire excuse que tu aies donnée pour un retard ?",
            "Quel défi sportif ou fou n'oserais-tu jamais tenter ?",
            "As-tu déjà triché gentiment à un jeu de société ?",
            "Quelle note tu te donnes en cuisine sur 10 avec honnêteté ?",
            "Quelle est la chose la plus étrange que tu aies goûtée ?",
            "Si tu devais passer une semaine sans téléphone, combien de jours tiendrais-tu ?",
        ),
    )

    private val DARE_DECKS: Map<TruthOrDareTheme, List<String>> = mapOf(
        TruthOrDareTheme.CLASSIQUE to listOf(
            "Envoie un message vocal en chantant le refrain de ta chanson préférée.",
            "Prends une photo de ton environnement actuel et partage-la dans la discussion.",
            "Écris un compliment très théâtral de 2 lignes pour le prochain joueur.",
            "Parle uniquement avec des emojis pendant tes 3 prochains messages.",
            "Change ton humeur de profil en une phrase humoristique pour 10 minutes.",
            "Envoie un sticker qui résume ta journée actuelle.",
            "Raconte une mini-histoire en 3 phrases avec les mots : mangue, fusée, parapluie.",
            "Fais un quiz éclair : pose une énigme au groupe maintenant.",
        ),
        TruthOrDareTheme.SOIREE to listOf(
            "Envoie un vocal de 5 secondes en imitant un commentateur sportif survolté.",
            "Propose immédiatement le titre d'un film qui résume ta semaine.",
            "Envoie ta dernière photo amusante ou un selfie grimace.",
            "Lance une partie d'Undercover ou de Morpion avec quelqu'un du groupe.",
            "Fais une déclaration d'amitié digne des Oscars au groupe.",
            "Écris ton prochain message à l'envers (lettre par lettre) !",
            "Raconte une blague nulle en vocal sans rire.",
            "Donne 3 qualités de la personne au-dessus de toi dans le chat.",
        ),
        TruthOrDareTheme.AMIS to listOf(
            "Tag un ami de la discussion et donne-lui un défi gentil pour demain.",
            "Partage un vieux souvenir drôle dans le chat en 2 phrases.",
            "Envoie un vocal où tu félicites le groupe avec une voix de présentateur télé.",
            "Crée un nouveau slogan officiel pour cette discussion de groupe.",
            "Partage une recommandation de musique ou de série au groupe.",
            "Envoie un sticker ou dessine quelque chose dans le Studio Labo.",
            "Note les pseudos de 2 amis sous forme d'emoji uniquement.",
            "Lance un sondage rapide dans le chat : sucré ou salé ?",
        ),
        TruthOrDareTheme.BRISE_GLACE to listOf(
            "Présente-toi en 10 mots maximum comme dans une bande-annonce de cinéma.",
            "Partage une photo d'un objet posé juste à côté de toi.",
            "Envoie 3 emojis qui décrivent ton plat préféré et laisse les autres deviner.",
            "Partage un conseil ou une citation que tu aimes vraiment.",
            "Écris une phrase de bienvenue originale pour le joueur suivant.",
            "Envoie un vocal avec un « Bonjour ! » dans une autre langue.",
            "Décris ton endroit préféré dans ta ville en 2 phrases.",
            "Choisis une couleur d'accentuation différente ou un emoji fétiche pour le chat.",
        ),
        TruthOrDareTheme.DEFIS to listOf(
            "Écris un message complet sans utiliser la lettre 'e' !",
            "Envoie un vocal de 6 secondes en parlant au ralenti comme dans un film.",
            "Mets-toi au défi de répondre en moins de 5 secondes au prochain message du chat.",
            "Invente un virelangue et essaie de le dire vite en message vocal.",
            "Fais deviner un animal au groupe en 3 indices sans le nommer.",
            "Envoie un poème de 4 vers improvisé sur le thème du café ou du soleil.",
            "Propose un défi créatif que tout le groupe doit relever aujourd'hui.",
            "Prends une photo avec un angle super original et partage-la.",
        ),
    )

    fun initialTruthOrDareJson(theme: TruthOrDareTheme = TruthOrDareTheme.CLASSIQUE): String =
        encodeTruthOrDare(
            TruthOrDareState(
                theme = theme.name,
                phase = "SPIN",
                lastEvent = "Thème ${theme.label} — Tournez la bouteille !",
            )
        )

    fun parseTruthOrDare(json: String): TruthOrDareState {
        return try {
            val obj = JSONObject(json)
            val usedArr = obj.optJSONArray("usedPrompts") ?: JSONArray()
            val used = List(usedArr.length()) { i -> usedArr.optString(i) }.filter { it.isNotBlank() }
            val rawPhase = obj.optString("phase", "SPIN")
            val normalizedPhase = if (rawPhase == "CHOOSE") "SPIN" else rawPhase
            TruthOrDareState(
                theme = obj.optString("theme", TruthOrDareTheme.CLASSIQUE.name),
                phase = normalizedPhase,
                challengerUid = obj.optString("challengerUid", ""),
                targetUid = obj.optString("targetUid", ""),
                chosenType = obj.optString("chosenType", ""),
                promptText = obj.optString("promptText", ""),
                bottleAngleDeg = obj.optDouble("bottleAngleDeg", 0.0).toFloat(),
                spinNonce = obj.optInt("spinNonce", 0),
                round = obj.optInt("round", 1),
                usedPrompts = used,
                lastEvent = obj.optString("lastEvent", "Faites tourner la bouteille !"),
            )
        } catch (_: Exception) {
            TruthOrDareState()
        }
    }

    fun encodeTruthOrDare(state: TruthOrDareState): String {
        return JSONObject().apply {
            put("theme", state.theme)
            put("phase", state.phase)
            put("challengerUid", state.challengerUid)
            put("targetUid", state.targetUid)
            put("chosenType", state.chosenType)
            put("promptText", state.promptText)
            put("bottleAngleDeg", state.bottleAngleDeg.toDouble())
            put("spinNonce", state.spinNonce)
            put("round", state.round)
            put("usedPrompts", JSONArray(state.usedPrompts.takeLast(60)))
            put("lastEvent", state.lastEvent)
        }.toString()
    }

    fun suggestedPromptFor(
        theme: TruthOrDareTheme,
        choice: String,
        usedPrompts: List<String> = emptyList(),
    ): String {
        val cleanChoice = if (choice.uppercase() == "ACTION") "ACTION" else "VERITE"
        val deck = if (cleanChoice == "ACTION") DARE_DECKS[theme].orEmpty() else TRUTH_DECKS[theme].orEmpty()
        val available = deck.filter { it !in usedPrompts }.ifEmpty { deck }
        return available.randomOrNull() ?: "Raconte un secret amusant au groupe !"
    }

    fun spinTruthOrDareBottle(
        state: TruthOrDareState,
        playerUids: List<String>,
        playerNames: Map<String, String>,
        currentTurnIndex: Int,
        spinnerUid: String,
    ): TruthOrDareState {
        if (playerUids.isEmpty()) return state
        val spinnerIdx = playerUids.indexOf(spinnerUid).takeIf { it >= 0 }
            ?: currentTurnIndex.mod(playerUids.size)
        val candidateIndices = playerUids.indices.filter { it != spinnerIdx }.ifEmpty { listOf(spinnerIdx) }
        val targetIdx = candidateIndices.random()
        val targetUid = playerUids[targetIdx]
        val spinnerName = playerNames[playerUids[spinnerIdx]] ?: "Joueur"
        val targetName = playerNames[targetUid] ?: "Joueur"

        val sectorAngle = (targetIdx.toFloat() / playerUids.size.toFloat()) * 360f
        val currentMod = ((state.bottleAngleDeg % 360f) + 360f) % 360f
        val delta = ((sectorAngle - currentMod) % 360f + 360f) % 360f
        val extraSpins = (4 + Random.nextInt(3)) * 360f
        val nextAngle = state.bottleAngleDeg + extraSpins + delta

        return state.copy(
            phase = "ASSIGN",
            challengerUid = playerUids[spinnerIdx],
            targetUid = targetUid,
            chosenType = "",
            promptText = "",
            bottleAngleDeg = nextAngle,
            spinNonce = state.spinNonce + 1,
            lastEvent = "La bouteille s'arrête sur $targetName ! $spinnerName choisit Action ou Vérité et pose l'ordre.",
        )
    }

    fun submitTruthOrDareOrder(
        state: TruthOrDareState,
        playerNames: Map<String, String>,
        choice: String,
        orderText: String,
    ): TruthOrDareState {
        val cleanOrder = orderText.trim().take(240)
        if (cleanOrder.isEmpty()) return state
        val cleanChoice = if (choice.uppercase() == "ACTION") "ACTION" else "VERITE"
        val challengerName = playerNames[state.challengerUid] ?: "Le lanceur"
        val targetName = playerNames[state.targetUid] ?: "Le joueur ciblé"
        val label = if (cleanChoice == "ACTION") "Action" else "Vérité"
        return state.copy(
            phase = "REVEAL",
            chosenType = cleanChoice,
            promptText = cleanOrder,
            usedPrompts = (state.usedPrompts + cleanOrder).takeLast(60),
            lastEvent = "$challengerName impose une $label à $targetName !",
        )
    }

    fun pickTruthOrDareChoice(
        state: TruthOrDareState,
        playerUids: List<String>,
        playerNames: Map<String, String>,
        currentTurnIndex: Int,
        choice: String, // "ACTION" or "VERITE"
    ): TruthOrDareState {
        val cleanChoice = if (choice.uppercase() == "ACTION") "ACTION" else "VERITE"
        val theme = state.parsedTheme
        val picked = suggestedPromptFor(theme, cleanChoice, state.usedPrompts)
        val idx = if (playerUids.isEmpty()) 0 else currentTurnIndex.mod(playerUids.size)
        val actorUid = playerUids.getOrNull(idx).orEmpty()
        val actorName = playerNames[actorUid] ?: "Joueur"
        val label = if (cleanChoice == "ACTION") "Action" else "Vérité"
        return state.copy(
            phase = "REVEAL",
            challengerUid = state.challengerUid.ifBlank { actorUid },
            targetUid = state.targetUid.ifBlank { actorUid },
            chosenType = cleanChoice,
            promptText = picked,
            usedPrompts = (state.usedPrompts + picked).takeLast(60),
            lastEvent = "$actorName a choisi $label (${theme.label})",
        )
    }

    fun completeTruthOrDareTurn(
        state: TruthOrDareState,
        playerUids: List<String>,
        playerNames: Map<String, String>,
        currentTurnIndex: Int,
    ): Pair<TruthOrDareState, Int> {
        val nextTurn = if (playerUids.isEmpty()) {
            0
        } else {
            val targetIdx = playerUids.indexOf(state.targetUid)
            if (targetIdx >= 0 && targetIdx != currentTurnIndex.mod(playerUids.size)) {
                targetIdx
            } else {
                (currentTurnIndex + 1).mod(playerUids.size)
            }
        }
        val nextName = playerUids.getOrNull(nextTurn)?.let { playerNames[it] } ?: "Joueur suivant"
        val nextState = state.copy(
            phase = "SPIN",
            challengerUid = "",
            targetUid = "",
            chosenType = "",
            promptText = "",
            round = state.round + 1,
            lastEvent = "Tour ${state.round + 1} • À $nextName de faire tourner la bouteille !",
        )
        return nextState to nextTurn
    }

    fun changeTruthOrDareTheme(
        state: TruthOrDareState,
        theme: TruthOrDareTheme,
    ): TruthOrDareState {
        return state.copy(
            theme = theme.name,
            lastEvent = "Thème changé pour « ${theme.label} »",
        )
    }
    // endregion
}
