package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DriverSourceEntity::class,
        RemoteReleaseEntity::class,
        InstalledDriverEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class TurnipDatabase : RoomDatabase() {
    abstract fun turnipDao(): TurnipDao

    companion object {
        @Volatile
        private var instance: TurnipDatabase? = null

        fun getInstance(context: Context): TurnipDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    TurnipDatabase::class.java,
                    "turnip_vault.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
