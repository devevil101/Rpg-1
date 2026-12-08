package com.example.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Query("SELECT * FROM hero_saves WHERE userId = :userId LIMIT 1")
    fun observeHeroSave(userId: String): Flow<HeroSaveEntity?>

    @Query("SELECT * FROM hero_saves WHERE userId = :userId LIMIT 1")
    suspend fun getHeroSave(userId: String): HeroSaveEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHeroSave(save: HeroSaveEntity)

    @Query("SELECT * FROM combat_logs WHERE userId = :userId ORDER BY createdEpochMs DESC LIMIT 20")
    fun observeCombatLogs(userId: String): Flow<List<CombatLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCombatLog(log: CombatLogEntity)
}

@Database(
    entities = [HeroSaveEntity::class, CombatLogEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AethelgardDatabase : RoomDatabase() {
    abstract fun gameDao(): GameDao
}
