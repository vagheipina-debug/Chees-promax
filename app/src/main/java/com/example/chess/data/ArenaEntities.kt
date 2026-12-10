package com.example.chess.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "match_history")
data class MatchHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val whiteBotId: String,
    val blackBotId: String,
    val resultCode: String, // "1-0", "0-1", "1/2-1/2"
    val resultDetail: String,
    val winnerBotId: String?,
    val totalMoves: Int,
    val durationMs: Long,
    val whiteAccuracy: Double,
    val blackAccuracy: Double,
    val whiteAcpl: Double,
    val blackAcpl: Double,
    val whiteBrilliants: Int,
    val blackBrilliants: Int,
    val whiteBlunders: Int,
    val blackBlunders: Int,
    val ecoCode: String?,
    val openingName: String?,
    val pgn: String,
    val movesUciCsv: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val tournamentId: Long? = null,
    val gameMode: String = "BOT_VS_BOT", // BOT_VS_BOT, HUMAN_VS_BOT, FRIENDS_LOCAL
    val whiteDisplayName: String = "",
    val blackDisplayName: String = ""
)

@Entity(tableName = "bot_stats")
data class BotStatsEntity(
    @PrimaryKey val botId: String,
    val wins: Int = 0,
    val losses: Int = 0,
    val draws: Int = 0,
    val totalMoves: Int = 0,
    val accuracySum: Double = 0.0,
    val gamesWithAccuracy: Int = 0
) {
    val totalGames: Int get() = wins + losses + draws
    val winRatePct: Double get() = if (totalGames == 0) 0.0 else (wins * 100.0) / totalGames
    val drawRatePct: Double get() = if (totalGames == 0) 0.0 else (draws * 100.0) / totalGames
    val averageAccuracy: Double get() = if (gamesWithAccuracy == 0) 0.0 else accuracySum / gamesWithAccuracy
    val leaderboardPoints: Double get() = wins + (draws * 0.5)
}

@Entity(tableName = "head_to_head")
data class HeadToHeadEntity(
    @PrimaryKey val pairKey: String, // Sorted "BOTA__BOTB"
    val botAId: String,
    val botBId: String,
    val botAWins: Int = 0,
    val botBWins: Int = 0,
    val draws: Int = 0
)

@Entity(tableName = "tournaments")
data class TournamentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val doubleRoundRobin: Boolean,
    val championBotId: String? = null,
    val completedFixtures: Int = 0,
    val totalFixtures: Int = 10,
    val isCompleted: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "tournament_fixtures")
data class TournamentFixtureEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tournamentId: Long,
    val roundIndex: Int,
    val whiteBotId: String,
    val blackBotId: String,
    val resultCode: String? = null,
    val resultDetail: String? = null,
    val totalMoves: Int = 0,
    val pgn: String? = null,
    val status: String = "PENDING" // PENDING, RUNNING, COMPLETED
)
