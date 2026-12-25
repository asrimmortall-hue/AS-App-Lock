package com.asapplock.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LockedAppDao {
    @Query("SELECT * FROM locked_apps ORDER BY appName COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<LockedAppEntity>>

    @Query("SELECT packageName FROM locked_apps")
    fun observePackageNames(): Flow<List<String>>

    @Query("SELECT packageName FROM locked_apps")
    suspend fun getAllPackageNames(): List<String>

    @Query("SELECT EXISTS(SELECT 1 FROM locked_apps WHERE packageName = :packageName)")
    suspend fun isLocked(packageName: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun lockApp(entity: LockedAppEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun lockApps(entities: List<LockedAppEntity>)

    @Query("DELETE FROM locked_apps WHERE packageName = :packageName")
    suspend fun unlockApp(packageName: String)

    @Query("DELETE FROM locked_apps WHERE packageName IN (:packageNames)")
    suspend fun unlockApps(packageNames: List<String>)
}
