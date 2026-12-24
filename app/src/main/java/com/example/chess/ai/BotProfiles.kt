package com.example.chess.ai

enum class BotId {
    ROOKIE,
    TACTICIAN,
    FORTRESS,
    SPEED_DEMON,
    GRANDMASTER,
    THE_DIPANSHU
}

data class EvalWeights(
    val materialScale: Float = 1.0f,
    val pstScale: Float = 1.0f,
    val centerControl: Float = 1.0f,
    val kingSafety: Float = 1.0f,
    val kingAttack: Float = 1.0f,
    val pawnStructure: Float = 1.0f,
    val bishopPair: Float = 1.0f,
    val mobility: Float = 1.0f,
    val endgameKingActivity: Float = 1.0f,
    val captureGreed: Float = 0.0f
)

data class BotProfile(
    val id: BotId,
    val name: String,
    val shortName: String,
    val estimatedElo: Int,
    val estimatedEloLabel: String,
    val targetDepthLabel: String,
    val maxDepth: Int,
    val minDepth: Int,
    val defaultTimeBudgetMs: Long,
    val personalityTagline: String,
    val description: String,
    val accentHex: Long,
    val useOpeningBook: Boolean,
    val openingBookMaxPly: Int,
    val blunderChance: Double,
    val noiseCp: Int,
    val useQuiescence: Boolean,
    val weights: EvalWeights,
    val useExternalStockfish: Boolean = false
)

data class MatchupPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val whiteBot: BotId,
    val blackBot: BotId
)

object BotCatalog {
    val ROOKIE = BotProfile(
        id = BotId.ROOKIE,
        name = "Rookie Bot",
        shortName = "Rookie",
        estimatedElo = 800,
        estimatedEloLabel = "~800 Est.",
        targetDepthLabel = "Depth 1–2",
        maxDepth = 2,
        minDepth = 1,
        defaultTimeBudgetMs = 120L,
        personalityTagline = "Greedy & Unpredictable",
        description = "Chases immediate captures, makes beginner positional slips, and occasionally misses simple tactics.",
        accentHex = 0xFF94A3B8,
        useOpeningBook = false,
        openingBookMaxPly = 0,
        blunderChance = 0.24,
        noiseCp = 110,
        useQuiescence = false,
        weights = EvalWeights(
            materialScale = 1.0f,
            pstScale = 0.35f,
            centerControl = 0.3f,
            kingSafety = 0.25f,
            kingAttack = 0.5f,
            pawnStructure = 0.2f,
            bishopPair = 0.2f,
            mobility = 0.25f,
            endgameKingActivity = 0.2f,
            captureGreed = 45f
        )
    )

    val TACTICIAN = BotProfile(
        id = BotId.TACTICIAN,
        name = "Aggressive Tactician",
        shortName = "Tactician",
        estimatedElo = 1300,
        estimatedEloLabel = "~1300 Est.",
        targetDepthLabel = "Depth 3",
        maxDepth = 3,
        minDepth = 2,
        defaultTimeBudgetMs = 260L,
        personalityTagline = "King Hunter & Pawn Storms",
        description = "Prioritizes relentless attacks near the enemy king, checks, pawn storms, and sharp tactical sacrifices.",
        accentHex = 0xFFF97316,
        useOpeningBook = true,
        openingBookMaxPly = 6,
        blunderChance = 0.05,
        noiseCp = 28,
        useQuiescence = true,
        weights = EvalWeights(
            materialScale = 0.96f,
            pstScale = 1.05f,
            centerControl = 1.15f,
            kingSafety = 0.65f,
            kingAttack = 2.15f,
            pawnStructure = 0.7f,
            bishopPair = 1.0f,
            mobility = 1.45f,
            endgameKingActivity = 0.9f,
            captureGreed = 18f
        )
    )

    val FORTRESS = BotProfile(
        id = BotId.FORTRESS,
        name = "Positional Fortress",
        shortName = "Fortress",
        estimatedElo = 1500,
        estimatedEloLabel = "~1500 Est.",
        targetDepthLabel = "Depth 3",
        maxDepth = 3,
        minDepth = 2,
        defaultTimeBudgetMs = 300L,
        personalityTagline = "Iron Structure & Center",
        description = "Builds impregnable king shelter, fights for central squares, cherishes the bishop pair, and squeezes pawn structure.",
        accentHex = 0xFF3B82F6,
        useOpeningBook = true,
        openingBookMaxPly = 10,
        blunderChance = 0.02,
        noiseCp = 14,
        useQuiescence = true,
        weights = EvalWeights(
            materialScale = 1.0f,
            pstScale = 1.25f,
            centerControl = 1.75f,
            kingSafety = 1.85f,
            kingAttack = 0.75f,
            pawnStructure = 1.9f,
            bishopPair = 1.75f,
            mobility = 1.1f,
            endgameKingActivity = 1.2f
        )
    )

    val SPEED_DEMON = BotProfile(
        id = BotId.SPEED_DEMON,
        name = "Speed Demon",
        shortName = "Speed",
        estimatedElo = 1700,
        estimatedEloLabel = "~1700 Est.",
        targetDepthLabel = "Depth 4",
        maxDepth = 4,
        minDepth = 3,
        defaultTimeBudgetMs = 340L,
        personalityTagline = "High-Tempo & Endgame Ace",
        description = "Uses aggressive MVV-LVA, killer, and history pruning with swift calculation and relentless endgame king activation.",
        accentHex = 0xFF22D3EE,
        useOpeningBook = true,
        openingBookMaxPly = 10,
        blunderChance = 0.0,
        noiseCp = 8,
        useQuiescence = true,
        weights = EvalWeights(
            materialScale = 1.0f,
            pstScale = 1.15f,
            centerControl = 1.2f,
            kingSafety = 1.15f,
            kingAttack = 1.15f,
            pawnStructure = 1.15f,
            bishopPair = 1.2f,
            mobility = 1.35f,
            endgameKingActivity = 1.95f
        )
    )

    val GRANDMASTER = BotProfile(
        id = BotId.GRANDMASTER,
        name = "Grandmaster Engine",
        shortName = "Grandmaster",
        estimatedElo = 2000,
        estimatedEloLabel = "~2000+ Target",
        targetDepthLabel = "Adaptive 4+",
        maxDepth = 5,
        minDepth = 3,
        defaultTimeBudgetMs = 520L,
        personalityTagline = "Complete Balanced Mastery",
        description = "Iterative deepening Alpha-Beta with transposition tables, quiescence search, deep opening book variety, and harmonized strategy.",
        accentHex = 0xFF22E584,
        useOpeningBook = true,
        openingBookMaxPly = 14,
        blunderChance = 0.0,
        noiseCp = 0,
        useQuiescence = true,
        weights = EvalWeights(
            materialScale = 1.0f,
            pstScale = 1.2f,
            centerControl = 1.35f,
            kingSafety = 1.35f,
            kingAttack = 1.3f,
            pawnStructure = 1.35f,
            bishopPair = 1.4f,
            mobility = 1.3f,
            endgameKingActivity = 1.55f
        )
    )

    val THE_DIPANSHU = BotProfile(
        id = BotId.THE_DIPANSHU,
        name = "The Dipanshu",
        shortName = "Dipanshu",
        estimatedElo = 3100,
        estimatedEloLabel = "3000+ Elo",
        targetDepthLabel = "SF / Max 6+",
        maxDepth = 6,
        minDepth = 4,
        defaultTimeBudgetMs = 850L,
        personalityTagline = "Apex Master • Stockfish-Powered",
        description = "Supreme 3000+ Elo boss engine. Uses native Stockfish-master NNUE automatically when installed; falls back to deep zero-blunder Kotlin Alpha-Beta offline.",
        accentHex = 0xFFFFE629,
        useOpeningBook = true,
        openingBookMaxPly = 18,
        blunderChance = 0.0,
        noiseCp = 0,
        useQuiescence = true,
        useExternalStockfish = true,
        weights = EvalWeights(
            materialScale = 1.0f,
            pstScale = 1.3f,
            centerControl = 1.55f,
            kingSafety = 1.6f,
            kingAttack = 1.5f,
            pawnStructure = 1.55f,
            bishopPair = 1.6f,
            mobility = 1.55f,
            endgameKingActivity = 1.8f
        )
    )

    val all: List<BotProfile> = listOf(ROOKIE, TACTICIAN, FORTRESS, SPEED_DEMON, GRANDMASTER, THE_DIPANSHU)

    fun byId(id: BotId): BotProfile = when (id) {
        BotId.ROOKIE -> ROOKIE
        BotId.TACTICIAN -> TACTICIAN
        BotId.FORTRESS -> FORTRESS
        BotId.SPEED_DEMON -> SPEED_DEMON
        BotId.GRANDMASTER -> GRANDMASTER
        BotId.THE_DIPANSHU -> THE_DIPANSHU
    }

    fun byNameOrDefault(name: String): BotProfile =
        all.firstOrNull { it.id.name == name } ?: GRANDMASTER

    val presets: List<MatchupPreset> = listOf(
        MatchupPreset(
            id = "dipanshu_boss",
            title = "The Dipanshu Boss Trial",
            subtitle = "3000+ Elo apex challenger vs Grandmaster Engine",
            whiteBot = BotId.THE_DIPANSHU,
            blackBot = BotId.GRANDMASTER
        ),
        MatchupPreset(
            id = "featured_clash",
            title = "Featured Broadcast",
            subtitle = "Grandmaster precision vs Tactician aggression",
            whiteBot = BotId.GRANDMASTER,
            blackBot = BotId.TACTICIAN
        ),
        MatchupPreset(
            id = "attack_vs_defense",
            title = "Spear vs Shield",
            subtitle = "Aggressive Tactician storms Positional Fortress",
            whiteBot = BotId.TACTICIAN,
            blackBot = BotId.FORTRESS
        ),
        MatchupPreset(
            id = "clash_of_titans",
            title = "Clash of Titans",
            subtitle = "Grandmaster Engine vs Speed Demon",
            whiteBot = BotId.GRANDMASTER,
            blackBot = BotId.SPEED_DEMON
        ),
        MatchupPreset(
            id = "david_goliath",
            title = "David vs Goliath",
            subtitle = "Can Rookie Bot survive Grandmaster Engine?",
            whiteBot = BotId.ROOKIE,
            blackBot = BotId.GRANDMASTER
        ),
        MatchupPreset(
            id = "gm_mirror",
            title = "Grandmaster Mirror",
            subtitle = "Identical engines collide in a battle of theory",
            whiteBot = BotId.GRANDMASTER,
            blackBot = BotId.GRANDMASTER
        )
    )
}
