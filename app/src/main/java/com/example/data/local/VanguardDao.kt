package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VanguardDao {
    @Query("SELECT * FROM drill_sessions ORDER BY timestampMillis DESC")
    fun observeAllSessions(): Flow<List<DrillSessionEntity>>

    @Query("SELECT * FROM drill_sessions ORDER BY timestampMillis DESC LIMIT :limit")
    fun observeRecentSessions(limit: Int): Flow<List<DrillSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: DrillSessionEntity): Long

    @Query("DELETE FROM drill_sessions WHERE id = :id")
    suspend fun deleteSessionById(id: Long)

    @Query("DELETE FROM drill_sessions")
    suspend fun clearAllSessions()

    @Query("SELECT * FROM calibration_profiles ORDER BY updatedAtMillis DESC")
    fun observeCalibrationProfiles(): Flow<List<CalibrationProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCalibrationProfile(profile: CalibrationProfileEntity): Long

    @Query("DELETE FROM calibration_profiles WHERE id = :id")
    suspend fun deleteCalibrationProfile(id: Long)

    @Query("SELECT * FROM crosshair_presets ORDER BY updatedAtMillis DESC")
    fun observeCrosshairPresets(): Flow<List<CrosshairPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCrosshairPreset(preset: CrosshairPresetEntity): Long

    @Query("DELETE FROM crosshair_presets WHERE id = :id")
    suspend fun deleteCrosshairPreset(id: Long)

    @Query("SELECT * FROM game_profiles ORDER BY lastPlayedAtMillis DESC, addedAtMillis DESC")
    fun observeGameProfiles(): Flow<List<GameProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGameProfile(profile: GameProfileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGameProfiles(profiles: List<GameProfileEntity>)

    @Query("DELETE FROM game_profiles WHERE packageName = :packageName")
    suspend fun deleteGameProfile(packageName: String)

    @Query("UPDATE game_profiles SET lastPlayedAtMillis = :playedAtMillis WHERE packageName = :packageName")
    suspend fun markGamePlayed(packageName: String, playedAtMillis: Long)
}
