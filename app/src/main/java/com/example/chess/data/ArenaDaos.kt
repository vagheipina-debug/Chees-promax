package com.example.chess.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MatchHistoryDao {
    @Query("SELECT * FROM match_history ORDER BY timestampMs DESC LIMIT 100")
    fun observeHistory(): Flow<List<MatchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMatch(entity: MatchHistoryEntity): Long

    @Query("DELETE FROM match_history")
    suspend fun clearAll()
}

@Dao
interface BotStatsDao {
    @Query("SELECT * FROM bot_stats")
    fun observeAllStats(): Flow<List<BotStatsEntity>>

    @Query("SELECT * FROM bot_stats WHERE botId = :botId LIMIT 1")
    suspend fun getById(botId: String): BotStatsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: BotStatsEntity)

    @Query("DELETE FROM bot_stats")
    suspend fun clearAll()
}

@Dao
interface HeadToHeadDao {
    @Query("SELECT * FROM head_to_head")
    fun observeAll(): Flow<List<HeadToHeadEntity>>

    @Query("SELECT * FROM head_to_head WHERE pairKey = :pairKey LIMIT 1")
    suspend fun getByKey(pairKey: String): HeadToHeadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: HeadToHeadEntity)

    @Query("DELETE FROM head_to_head")
    suspend fun clearAll()
}

@Dao
interface TournamentDao {
    @Query("SELECT * FROM tournaments ORDER BY createdAtMs DESC")
    fun observeTournaments(): Flow<List<TournamentEntity>>

    @Query("SELECT * FROM tournament_fixtures WHERE tournamentId = :tournamentId ORDER BY roundIndex ASC, id ASC")
    fun observeFixtures(tournamentId: Long): Flow<List<TournamentFixtureEntity>>

    @Query("SELECT * FROM tournament_fixtures WHERE tournamentId = :tournamentId ORDER BY roundIndex ASC, id ASC")
    suspend fun getFixturesOnce(tournamentId: Long): List<TournamentFixtureEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTournament(tournament: TournamentEntity): Long

    @Update
    suspend fun updateTournament(tournament: TournamentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFixtures(fixtures: List<TournamentFixtureEntity>)

    @Update
    suspend fun updateFixture(fixture: TournamentFixtureEntity)

    @Query("DELETE FROM tournament_fixtures")
    suspend fun clearFixtures()

    @Query("DELETE FROM tournaments")
    suspend fun clearTournaments()
}
