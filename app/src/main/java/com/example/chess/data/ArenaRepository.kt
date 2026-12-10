package com.example.chess.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.chess.ai.BotCatalog
import com.example.chess.ai.BotId
import com.example.chess.engine.GameOutcome
import com.example.chess.engine.PieceColor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

@Database(
    entities = [
        MatchHistoryEntity::class,
        BotStatsEntity::class,
        HeadToHeadEntity::class,
        TournamentEntity::class,
        TournamentFixtureEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class ChessArenaDatabase : RoomDatabase() {
    abstract fun matchHistoryDao(): MatchHistoryDao
    abstract fun botStatsDao(): BotStatsDao
    abstract fun headToHeadDao(): HeadToHeadDao
    abstract fun tournamentDao(): TournamentDao

    companion object {
        @Volatile
        private var INSTANCE: ChessArenaDatabase? = null

        fun getInstance(context: Context): ChessArenaDatabase? {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: runCatching {
                    Room.databaseBuilder(
                        context.applicationContext,
                        ChessArenaDatabase::class.java,
                        "chess_bot_arena.db"
                    ).fallbackToDestructiveMigration(dropAllTables = true).build()
                }.getOrNull()?.also { INSTANCE = it }
            }
        }
    }
}

class ArenaRepository(private val db: ChessArenaDatabase?) {

    val matchHistory: Flow<List<MatchHistoryEntity>> =
        db?.matchHistoryDao()?.observeHistory() ?: flowOf(emptyList())

    val botStats: Flow<List<BotStatsEntity>> =
        db?.botStatsDao()?.observeAllStats() ?: flowOf(emptyList())

    val headToHead: Flow<List<HeadToHeadEntity>> =
        db?.headToHeadDao()?.observeAll() ?: flowOf(emptyList())

    val tournaments: Flow<List<TournamentEntity>> =
        db?.tournamentDao()?.observeTournaments() ?: flowOf(emptyList())

    fun observeTournamentFixtures(tournamentId: Long): Flow<List<TournamentFixtureEntity>> =
        db?.tournamentDao()?.observeFixtures(tournamentId) ?: flowOf(emptyList())

    suspend fun recordCompletedMatch(
        whiteBot: BotId,
        blackBot: BotId,
        outcome: GameOutcome,
        totalMoves: Int,
        durationMs: Long,
        whiteAccuracy: Double,
        blackAccuracy: Double,
        whiteAcpl: Double,
        blackAcpl: Double,
        whiteBrilliants: Int,
        blackBrilliants: Int,
        whiteBlunders: Int,
        blackBlunders: Int,
        ecoCode: String?,
        openingName: String?,
        pgn: String,
        movesUci: List<String>,
        tournamentId: Long? = null
    ) {
        val database = db ?: return
        runCatching {
            val winnerId = when (outcome.winner) {
                PieceColor.WHITE -> whiteBot.name
                PieceColor.BLACK -> blackBot.name
                null -> null
            }

            database.matchHistoryDao().insertMatch(
                MatchHistoryEntity(
                    whiteBotId = whiteBot.name,
                    blackBotId = blackBot.name,
                    resultCode = outcome.pgnResult,
                    resultDetail = outcome.detail,
                    winnerBotId = winnerId,
                    totalMoves = totalMoves,
                    durationMs = durationMs,
                    whiteAccuracy = whiteAccuracy,
                    blackAccuracy = blackAccuracy,
                    whiteAcpl = whiteAcpl,
                    blackAcpl = blackAcpl,
                    whiteBrilliants = whiteBrilliants,
                    blackBrilliants = blackBrilliants,
                    whiteBlunders = whiteBlunders,
                    blackBlunders = blackBlunders,
                    ecoCode = ecoCode,
                    openingName = openingName,
                    pgn = pgn,
                    movesUciCsv = movesUci.joinToString(","),
                    tournamentId = tournamentId
                )
            )

            // Update career stats for White and Black (handle mirror match properly)
            if (whiteBot == blackBot) {
                val cur = database.botStatsDao().getById(whiteBot.name) ?: BotStatsEntity(whiteBot.name)
                val updated = when (outcome.winner) {
                    PieceColor.WHITE, PieceColor.BLACK -> cur.copy(
                        wins = cur.wins + 1,
                        losses = cur.losses + 1,
                        totalMoves = cur.totalMoves + totalMoves,
                        accuracySum = cur.accuracySum + whiteAccuracy + blackAccuracy,
                        gamesWithAccuracy = cur.gamesWithAccuracy + 2
                    )
                    null -> cur.copy(
                        draws = cur.draws + 2,
                        totalMoves = cur.totalMoves + totalMoves,
                        accuracySum = cur.accuracySum + whiteAccuracy + blackAccuracy,
                        gamesWithAccuracy = cur.gamesWithAccuracy + 2
                    )
                }
                database.botStatsDao().upsert(updated)
            } else {
                val wCur = database.botStatsDao().getById(whiteBot.name) ?: BotStatsEntity(whiteBot.name)
                val bCur = database.botStatsDao().getById(blackBot.name) ?: BotStatsEntity(blackBot.name)
                val wUpdated = wCur.copy(
                    wins = wCur.wins + if (outcome.winner == PieceColor.WHITE) 1 else 0,
                    losses = wCur.losses + if (outcome.winner == PieceColor.BLACK) 1 else 0,
                    draws = wCur.draws + if (outcome.winner == null) 1 else 0,
                    totalMoves = wCur.totalMoves + ((totalMoves + 1) / 2),
                    accuracySum = wCur.accuracySum + whiteAccuracy,
                    gamesWithAccuracy = wCur.gamesWithAccuracy + 1
                )
                val bUpdated = bCur.copy(
                    wins = bCur.wins + if (outcome.winner == PieceColor.BLACK) 1 else 0,
                    losses = bCur.losses + if (outcome.winner == PieceColor.WHITE) 1 else 0,
                    draws = bCur.draws + if (outcome.winner == null) 1 else 0,
                    totalMoves = bCur.totalMoves + (totalMoves / 2),
                    accuracySum = bCur.accuracySum + blackAccuracy,
                    gamesWithAccuracy = bCur.gamesWithAccuracy + 1
                )
                database.botStatsDao().upsert(wUpdated)
                database.botStatsDao().upsert(bUpdated)

                // Update Head-to-Head
                val (a, b) = if (whiteBot.name < blackBot.name) whiteBot.name to blackBot.name else blackBot.name to whiteBot.name
                val key = "${a}__${b}"
                val hCur = database.headToHeadDao().getByKey(key) ?: HeadToHeadEntity(key, a, b)
                val hUpdated = when (winnerId) {
                    a -> hCur.copy(botAWins = hCur.botAWins + 1)
                    b -> hCur.copy(botBWins = hCur.botBWins + 1)
                    else -> hCur.copy(draws = hCur.draws + 1)
                }
                database.headToHeadDao().upsert(hUpdated)
            }
        }
    }

    suspend fun recordCustomModeMatch(
        gameMode: String,
        whiteName: String,
        blackName: String,
        whiteBotId: String,
        blackBotId: String,
        outcome: GameOutcome,
        totalMoves: Int,
        durationMs: Long,
        whiteAccuracy: Double,
        blackAccuracy: Double,
        whiteAcpl: Double,
        blackAcpl: Double,
        ecoCode: String?,
        openingName: String?,
        pgn: String,
        movesUci: List<String>
    ) {
        val database = db ?: return
        runCatching {
            val winnerLabel = when (outcome.winner) {
                PieceColor.WHITE -> whiteName
                PieceColor.BLACK -> blackName
                null -> null
            }
            database.matchHistoryDao().insertMatch(
                MatchHistoryEntity(
                    whiteBotId = whiteBotId,
                    blackBotId = blackBotId,
                    resultCode = outcome.pgnResult,
                    resultDetail = outcome.detail,
                    winnerBotId = winnerLabel,
                    totalMoves = totalMoves,
                    durationMs = durationMs,
                    whiteAccuracy = whiteAccuracy,
                    blackAccuracy = blackAccuracy,
                    whiteAcpl = whiteAcpl,
                    blackAcpl = blackAcpl,
                    whiteBrilliants = 0,
                    blackBrilliants = 0,
                    whiteBlunders = 0,
                    blackBlunders = 0,
                    ecoCode = ecoCode,
                    openingName = openingName,
                    pgn = pgn,
                    movesUciCsv = movesUci.joinToString(","),
                    tournamentId = null,
                    gameMode = gameMode,
                    whiteDisplayName = whiteName,
                    blackDisplayName = blackName
                )
            )
        }
    }

    suspend fun createRoundRobinTournament(doubleRoundRobin: Boolean): Long? {
        val database = db ?: return null
        return runCatching {
            val bots = BotCatalog.all.map { it.id }
            val fixtures = mutableListOf<TournamentFixtureEntity>()
            var round = 1
            for (i in bots.indices) {
                for (j in i + 1 until bots.size) {
                    val swap = ((i + j) % 2 == 1)
                    val w = if (swap) bots[j] else bots[i]
                    val b = if (swap) bots[i] else bots[j]
                    fixtures += TournamentFixtureEntity(
                        tournamentId = 0L,
                        roundIndex = round++,
                        whiteBotId = w.name,
                        blackBotId = b.name
                    )
                }
            }
            if (doubleRoundRobin) {
                val reverse = fixtures.map {
                    it.copy(
                        roundIndex = round++,
                        whiteBotId = it.blackBotId,
                        blackBotId = it.whiteBotId
                    )
                }
                fixtures += reverse
            }

            val title = if (doubleRoundRobin) "Grand Double Round-Robin" else "5-Bot Round-Robin Cup"
            val tournamentId = database.tournamentDao().insertTournament(
                TournamentEntity(
                    title = title,
                    doubleRoundRobin = doubleRoundRobin,
                    totalFixtures = fixtures.size
                )
            )
            database.tournamentDao().insertFixtures(fixtures.map { it.copy(tournamentId = tournamentId) })
            tournamentId
        }.getOrNull()
    }

    suspend fun markFixtureRunning(fixture: TournamentFixtureEntity) {
        val database = db ?: return
        runCatching {
            database.tournamentDao().updateFixture(fixture.copy(status = "RUNNING"))
        }
    }

    suspend fun completeTournamentFixture(
        tournament: TournamentEntity,
        fixture: TournamentFixtureEntity,
        outcome: GameOutcome,
        totalMoves: Int,
        pgn: String
    ) {
        val database = db ?: return
        runCatching {
            database.tournamentDao().updateFixture(
                fixture.copy(
                    resultCode = outcome.pgnResult,
                    resultDetail = outcome.detail,
                    totalMoves = totalMoves,
                    pgn = pgn,
                    status = "COMPLETED"
                )
            )
            val allFixtures = database.tournamentDao().getFixturesOnce(tournament.id)
            val doneCount = allFixtures.count { it.status == "COMPLETED" }
            val finished = doneCount >= allFixtures.size
            val champion = if (finished) computeTournamentChampion(allFixtures) else null
            database.tournamentDao().updateTournament(
                tournament.copy(
                    completedFixtures = doneCount,
                    isCompleted = finished,
                    championBotId = champion
                )
            )
        }
    }

    private fun computeTournamentChampion(fixtures: List<TournamentFixtureEntity>): String? {
        val points = HashMap<String, Double>()
        val wins = HashMap<String, Int>()
        for (f in fixtures) {
            when (f.resultCode) {
                "1-0" -> {
                    points[f.whiteBotId] = (points[f.whiteBotId] ?: 0.0) + 1.0
                    wins[f.whiteBotId] = (wins[f.whiteBotId] ?: 0) + 1
                }
                "0-1" -> {
                    points[f.blackBotId] = (points[f.blackBotId] ?: 0.0) + 1.0
                    wins[f.blackBotId] = (wins[f.blackBotId] ?: 0) + 1
                }
                "1/2-1/2" -> {
                    points[f.whiteBotId] = (points[f.whiteBotId] ?: 0.0) + 0.5
                    points[f.blackBotId] = (points[f.blackBotId] ?: 0.0) + 0.5
                }
            }
        }
        return BotCatalog.all
            .map { it.id.name }
            .sortedWith(compareByDescending<String> { points[it] ?: 0.0 }.thenByDescending { wins[it] ?: 0 })
            .firstOrNull()
    }

    suspend fun resetAllStatsAndHistory() {
        val database = db ?: return
        runCatching {
            database.matchHistoryDao().clearAll()
            database.botStatsDao().clearAll()
            database.headToHeadDao().clearAll()
            database.tournamentDao().clearFixtures()
            database.tournamentDao().clearTournaments()
        }
    }
}
