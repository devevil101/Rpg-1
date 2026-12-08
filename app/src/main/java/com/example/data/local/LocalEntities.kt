package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "hero_saves")
data class HeroSaveEntity(
    @PrimaryKey val userId: String,
    val heroName: String = "Aldric",
    val level: Int = 1,
    val xp: Int = 0,
    val xpToNext: Int = 100,
    val hp: Int = 120,
    val maxHp: Int = 120,
    val mp: Int = 60,
    val maxMp: Int = 60,
    val gold: Int = 0,
    val enemiesDefeated: Int = 0,
    val posX: Float = 0f,
    val posY: Float = 0f,
    val posZ: Float = 0f,
    val yaw: Float = 0f,
    val cameraSensitivity: Float = 1.0f,
    val lastSyncedEpochMs: Long = 0L,
    val updatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "combat_logs")
data class CombatLogEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0L,
    val userId: String,
    val enemyType: String,
    val xpEarned: Int,
    val goldEarned: Int,
    val heroLevelAtKill: Int,
    val createdEpochMs: Long = System.currentTimeMillis()
)
