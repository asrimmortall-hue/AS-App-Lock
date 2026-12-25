package com.asapplock.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "locked_apps")
data class LockedAppEntity(
    @PrimaryKey val packageName: String,
    val appName: String,
    val lockedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "intruder_events")
data class IntruderEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val targetPackage: String,
    val targetAppName: String,
    val timestamp: Long = System.currentTimeMillis(),
    val failedAttempts: Int,
    val photoPath: String? = null
)
