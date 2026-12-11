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
        CrosshairPresetEntity::class
    ],
    version = 2,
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

        fun getInstance(context: Context): VanguardDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VanguardDatabase::class.java,
                    "vanguard_aim_offline.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
