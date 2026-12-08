package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class HeroSave(
    @DocumentId val id: String = "",
    val userId: String = "",
    val heroName: String = "Aldric",
    val level: Long = 1L,
    val xp: Long = 0L,
    val xpToNext: Long = 100L,
    val hp: Long = 120L,
    val maxHp: Long = 120L,
    val mp: Long = 60L,
    val maxMp: Long = 60L,
    val gold: Long = 0L,
    val enemiesDefeated: Long = 0L,
    val posX: Double = 0.0,
    val posY: Double = 0.0,
    val posZ: Double = 0.0,
    val yaw: Double = 0.0,
    val cameraSensitivity: Double = 1.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CombatLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val enemyType: String = "",
    val xpEarned: Long = 0L,
    val goldEarned: Long = 0L,
    val heroLevelAtKill: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null
)
