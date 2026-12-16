package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        DrillSessionEntity::class,
        CalibrationProfileEntity::class,
        CrosshairPresetEntity::class,
        GameProfileEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class VanguardDatabase : RoomDatabase() {
    abstract fun vanguardDao(): VanguardDao

    companion object {
        @Volatile
        private var INSTANCE: VanguardDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `crosshair_presets` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `style` TEXT NOT NULL,
                        `colorArgb` INTEGER NOT NULL,
                        `thicknessDp` REAL NOT NULL,
                        `gapDp` REAL NOT NULL,
                        `lengthDp` REAL NOT NULL,
                        `centerDotEnabled` INTEGER NOT NULL,
                        `centerDotSizeDp` REAL NOT NULL,
                        `outlineEnabled` INTEGER NOT NULL,
                        `opacity` REAL NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `game_profiles` (
                        `packageName` TEXT NOT NULL PRIMARY KEY,
                        `title` TEXT NOT NULL,
                        `genre` TEXT NOT NULL,
                        `isAutoDetected` INTEGER NOT NULL,
                        `defaultRoutine` TEXT NOT NULL,
                        `defaultDurationMinutes` INTEGER NOT NULL,
                        `crosshairStyle` TEXT NOT NULL,
                        `crosshairColorArgb` INTEGER NOT NULL,
                        `enableHudOnLaunch` INTEGER NOT NULL,
                        `enableCenterReticle` INTEGER NOT NULL,
                        `enableCastOnLaunch` INTEGER NOT NULL,
                        `applyGameBoost` INTEGER NOT NULL,
                        `brightnessLevel` INTEGER NOT NULL,
                        `dndOnLaunch` INTEGER NOT NULL,
                        `setupCompleted` INTEGER NOT NULL,
                        `addedAtMillis` INTEGER NOT NULL,
                        `lastPlayedAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): VanguardDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VanguardDatabase::class.java,
                    "vanguard_aim_offline.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
