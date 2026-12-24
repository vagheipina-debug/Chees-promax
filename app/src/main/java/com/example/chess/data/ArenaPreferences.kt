package com.example.chess.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.arenaDataStore: DataStore<Preferences> by preferencesDataStore(name = "chess_arena_prefs")

enum class BoardTheme(
    val displayName: String,
    val lightSquareHex: Long,
    val darkSquareHex: Long,
    val lastMoveFromHex: Long,
    val lastMoveToHex: Long,
    val borderHex: Long
) {
    COMIC_PERIWINKLE(
        displayName = "Comic Periwinkle",
        lightSquareHex = 0xFFF0F0F8,
        darkSquareHex = 0xFF7B7EB8,
        lastMoveFromHex = 0x88FFE629,
        lastMoveToHex = 0xAAFFE629,
        borderHex = 0xFF0B0A1A
    ),
    DARK_SLATE_GREEN(
        displayName = "Dark Slate & Green",
        lightSquareHex = 0xFF334155,
        darkSquareHex = 0xFF1E293B,
        lastMoveFromHex = 0x6622E584,
        lastMoveToHex = 0x9922E584,
        borderHex = 0xFF22E584
    ),
    WALNUT_WOOD(
        displayName = "Tournament Walnut",
        lightSquareHex = 0xFFDEC5A2,
        darkSquareHex = 0xFF9C6D46,
        lastMoveFromHex = 0x77FACC15,
        lastMoveToHex = 0xAA22E584,
        borderHex = 0xFFB8895C
    ),
    MIDNIGHT_CYAN(
        displayName = "Midnight Cyan",
        lightSquareHex = 0xFF284366,
        darkSquareHex = 0xFF132238,
        lastMoveFromHex = 0x6622D3EE,
        lastMoveToHex = 0x9922D3EE,
        borderHex = 0xFF22D3EE
    ),
    MINIMAL_CHARCOAL(
        displayName = "Minimal Charcoal",
        lightSquareHex = 0xFF525866,
        darkSquareHex = 0xFF272B33,
        lastMoveFromHex = 0x6638BDF8,
        lastMoveToHex = 0x9922E584,
        borderHex = 0xFF64748B
    )
}

enum class SpeedPreset(val label: String, val tag: String, val delayFactor: Double) {
    SLOW_0_5X("0.5x", "Slow", 2.0),
    NORMAL_1X("1x", "Normal", 1.0),
    FAST_2X("2x", "Fast", 0.5),
    BLITZ_5X("5x", "Blitz", 0.2),
    BULLET_10X("10x", "Bullet", 0.06)
}

data class ArenaSettings(
    val boardTheme: BoardTheme = BoardTheme.COMIC_PERIWINKLE,
    val soundEnabled: Boolean = true,
    val animationsEnabled: Boolean = true,
    val showCoordinates: Boolean = true,
    val showEvalBar: Boolean = true,
    val showTacticalArrows: Boolean = true,
    val showEvalGraph: Boolean = true,
    val claimThreefoldAndFifty: Boolean = true,
    val boardSizeScale: Float = 1.0f,
    val thinkingBudgetMs: Long = 320L,
    val baseMoveDelayMs: Long = 650L,
    val speedPreset: SpeedPreset = SpeedPreset.NORMAL_1X
)

class ArenaPreferences(private val context: Context) {
    private object Keys {
        val BOARD_THEME = stringPreferencesKey("board_theme")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val ANIMATIONS_ENABLED = booleanPreferencesKey("animations_enabled")
        val SHOW_COORDINATES = booleanPreferencesKey("show_coordinates")
        val SHOW_EVAL_BAR = booleanPreferencesKey("show_eval_bar")
        val SHOW_TACTICAL_ARROWS = booleanPreferencesKey("show_tactical_arrows")
        val SHOW_EVAL_GRAPH = booleanPreferencesKey("show_eval_graph")
        val CLAIM_DRAWS = booleanPreferencesKey("claim_draws")
        val BOARD_SIZE_SCALE = floatPreferencesKey("board_size_scale")
        val THINKING_BUDGET_MS = longPreferencesKey("thinking_budget_ms")
        val BASE_MOVE_DELAY_MS = longPreferencesKey("base_move_delay_ms")
        val SPEED_PRESET = stringPreferencesKey("speed_preset")
    }

    val settingsFlow: Flow<ArenaSettings> = context.arenaDataStore.data
        .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
        .map { p ->
            ArenaSettings(
                boardTheme = p[Keys.BOARD_THEME]?.let { name ->
                    BoardTheme.entries.firstOrNull { it.name == name }
                } ?: BoardTheme.COMIC_PERIWINKLE,
                soundEnabled = p[Keys.SOUND_ENABLED] ?: true,
                animationsEnabled = p[Keys.ANIMATIONS_ENABLED] ?: true,
                showCoordinates = p[Keys.SHOW_COORDINATES] ?: true,
                showEvalBar = p[Keys.SHOW_EVAL_BAR] ?: true,
                showTacticalArrows = p[Keys.SHOW_TACTICAL_ARROWS] ?: true,
                showEvalGraph = p[Keys.SHOW_EVAL_GRAPH] ?: true,
                claimThreefoldAndFifty = p[Keys.CLAIM_DRAWS] ?: true,
                boardSizeScale = (p[Keys.BOARD_SIZE_SCALE] ?: 1.0f).coerceIn(0.8f, 1.0f),
                thinkingBudgetMs = (p[Keys.THINKING_BUDGET_MS] ?: 320L).coerceIn(100L, 1200L),
                baseMoveDelayMs = (p[Keys.BASE_MOVE_DELAY_MS] ?: 650L).coerceIn(150L, 2000L),
                speedPreset = p[Keys.SPEED_PRESET]?.let { name ->
                    SpeedPreset.entries.firstOrNull { it.name == name }
                } ?: SpeedPreset.NORMAL_1X
            )
        }

    suspend fun update(transform: (ArenaSettings) -> ArenaSettings) {
        runCatching {
            context.arenaDataStore.edit { prefs ->
                val cur = ArenaSettings(
                    boardTheme = prefs[Keys.BOARD_THEME]?.let { n -> BoardTheme.entries.firstOrNull { it.name == n } }
                        ?: BoardTheme.COMIC_PERIWINKLE,
                    soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
                    animationsEnabled = prefs[Keys.ANIMATIONS_ENABLED] ?: true,
                    showCoordinates = prefs[Keys.SHOW_COORDINATES] ?: true,
                    showEvalBar = prefs[Keys.SHOW_EVAL_BAR] ?: true,
                    showTacticalArrows = prefs[Keys.SHOW_TACTICAL_ARROWS] ?: true,
                    showEvalGraph = prefs[Keys.SHOW_EVAL_GRAPH] ?: true,
                    claimThreefoldAndFifty = prefs[Keys.CLAIM_DRAWS] ?: true,
                    boardSizeScale = prefs[Keys.BOARD_SIZE_SCALE] ?: 1.0f,
                    thinkingBudgetMs = prefs[Keys.THINKING_BUDGET_MS] ?: 320L,
                    baseMoveDelayMs = prefs[Keys.BASE_MOVE_DELAY_MS] ?: 650L,
                    speedPreset = prefs[Keys.SPEED_PRESET]?.let { n -> SpeedPreset.entries.firstOrNull { it.name == n } }
                        ?: SpeedPreset.NORMAL_1X
                )
                val next = transform(cur)
                prefs[Keys.BOARD_THEME] = next.boardTheme.name
                prefs[Keys.SOUND_ENABLED] = next.soundEnabled
                prefs[Keys.ANIMATIONS_ENABLED] = next.animationsEnabled
                prefs[Keys.SHOW_COORDINATES] = next.showCoordinates
                prefs[Keys.SHOW_EVAL_BAR] = next.showEvalBar
                prefs[Keys.SHOW_TACTICAL_ARROWS] = next.showTacticalArrows
                prefs[Keys.SHOW_EVAL_GRAPH] = next.showEvalGraph
                prefs[Keys.CLAIM_DRAWS] = next.claimThreefoldAndFifty
                prefs[Keys.BOARD_SIZE_SCALE] = next.boardSizeScale
                prefs[Keys.THINKING_BUDGET_MS] = next.thinkingBudgetMs
                prefs[Keys.BASE_MOVE_DELAY_MS] = next.baseMoveDelayMs
                prefs[Keys.SPEED_PRESET] = next.speedPreset.name
            }
        }
    }
}
