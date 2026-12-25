package com.asapplock.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [LockedAppEntity::class, IntruderEventEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AsAppLockDatabase : RoomDatabase() {
    abstract fun lockedAppDao(): LockedAppDao
    abstract fun intruderEventDao(): IntruderEventDao

    companion object {
        @Volatile
        private var instance: AsAppLockDatabase? = null

        fun getInstance(context: Context): AsAppLockDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AsAppLockDatabase::class.java,
                    "as_app_lock.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}
