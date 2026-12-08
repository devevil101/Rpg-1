package com.example.data.repository

import com.example.data.local.CombatLogEntity
import com.example.data.local.GameDao
import com.example.data.local.HeroSaveEntity
import com.example.data.model.CombatLog
import com.example.data.model.HeroSave
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class GameSaveRepository(
    private val db: FirebaseFirestore,
    private val dao: GameDao,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing cloud saves.")
    }

    fun observeLocalHeroSave(userId: String): Flow<HeroSaveEntity?> = dao.observeHeroSave(userId)

    fun observeLocalCombatLogs(userId: String): Flow<List<CombatLogEntity>> = dao.observeCombatLogs(userId)

    fun observeCloudCombatLogs(userId: String): Flow<List<CombatLog>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed." }
        val path = "users/$uid/combatLogs"
        emitAll(
            db.collection("users").document(uid).collection("combatLogs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(15)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CombatLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun loadOrInitializeHero(userId: String, defaultHeroName: String): Result<HeroSaveEntity> {
        val cleanName = defaultHeroName.trim().take(30).ifBlank { "Aldric" }
        val docPath = "users/$userId/saves/$PRIMARY_SAVE_ID"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed." }

            val localSave = dao.getHeroSave(uid)
            val docRef = db.collection("users").document(uid).collection("saves").document(PRIMARY_SAVE_ID)

            val remoteSnapshot = try {
                docRef.get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.GET, docPath)
                null
            }

            val remoteSave = if (remoteSnapshot != null && remoteSnapshot.exists()) {
                remoteSnapshot.toObject(HeroSave::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }

            val resolved = when {
                remoteSave != null && localSave != null -> {
                    val remoteTime = remoteSave.updatedAt?.toDate()?.time ?: 0L
                    val remoteIsAhead = remoteSave.level > localSave.level ||
                        (remoteSave.level.toInt() == localSave.level && remoteSave.xp > localSave.xp) ||
                        remoteTime > localSave.updatedEpochMs
                    if (remoteIsAhead) {
                        remoteSave.toLocalEntity(uid)
                    } else {
                        localSave
                    }
                }
                remoteSave != null -> remoteSave.toLocalEntity(uid)
                localSave != null -> localSave
                else -> HeroSaveEntity(
                    userId = uid,
                    heroName = cleanName
                )
            }

            val sanitized = sanitizeForRules(resolved)
            dao.upsertHeroSave(sanitized)

            if (remoteSave == null || sanitized.updatedEpochMs > (remoteSave.updatedAt?.toDate()?.time ?: 0L)) {
                pushToCloud(uid, sanitized)
            }

            Result.success(sanitized)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            val fallback = dao.getHeroSave(userId) ?: HeroSaveEntity(userId = userId, heroName = cleanName)
            Result.success(fallback)
        }
    }

    suspend fun saveProgress(save: HeroSaveEntity): Result<HeroSaveEntity> {
        val sanitized = sanitizeForRules(save).copy(updatedEpochMs = System.currentTimeMillis())
        dao.upsertHeroSave(sanitized)

        var docPath = "users/${sanitized.userId}/saves/$PRIMARY_SAVE_ID"
        return try {
            val uid = requireUserId()
            check(uid == sanitized.userId) { "Signed-in user mismatch." }
            docPath = "users/$uid/saves/$PRIMARY_SAVE_ID"
            pushToCloud(uid, sanitized)
            val synced = sanitized.copy(lastSyncedEpochMs = System.currentTimeMillis())
            dao.upsertHeroSave(synced)
            Result.success(synced)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordCombatVictory(
        userId: String,
        enemyType: String,
        xpEarned: Int,
        goldEarned: Int,
        heroLevel: Int
    ): Result<Unit> {
        val cleanEnemy = enemyType.trim().take(30).ifBlank { "Monster" }
        val safeXp = xpEarned.coerceIn(0, 100_000)
        val safeGold = goldEarned.coerceIn(0, 100_000)
        val safeLevel = heroLevel.coerceIn(1, 999)

        dao.insertCombatLog(
            CombatLogEntity(
                userId = userId,
                enemyType = cleanEnemy,
                xpEarned = safeXp,
                goldEarned = safeGold,
                heroLevelAtKill = safeLevel
            )
        )

        var docPath = "users/$userId/combatLogs"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val docRef = db.collection("users").document(uid).collection("combatLogs").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "enemyType" to cleanEnemy,
                "xpEarned" to safeXp,
                "goldEarned" to safeGold,
                "heroLevelAtKill" to safeLevel,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun pushToCloud(uid: String, save: HeroSaveEntity) {
        val docRef = db.collection("users").document(uid).collection("saves").document(PRIMARY_SAVE_ID)
        val updateFields = mapOf(
            "heroName" to save.heroName,
            "level" to save.level,
            "xp" to save.xp,
            "xpToNext" to save.xpToNext,
            "hp" to save.hp,
            "maxHp" to save.maxHp,
            "mp" to save.mp,
            "maxMp" to save.maxMp,
            "gold" to save.gold,
            "enemiesDefeated" to save.enemiesDefeated,
            "posX" to save.posX.toDouble(),
            "posY" to save.posY.toDouble(),
            "posZ" to save.posZ.toDouble(),
            "yaw" to save.yaw.toDouble(),
            "cameraSensitivity" to save.cameraSensitivity.toDouble(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            docRef.update(updateFields).await()
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                val createFields = updateFields + mapOf(
                    "userId" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createFields).await()
            } else {
                throw e
            }
        }
    }

    private fun sanitizeForRules(save: HeroSaveEntity): HeroSaveEntity {
        val safeMaxHp = save.maxHp.coerceIn(1, 100_000)
        val safeMaxMp = save.maxMp.coerceIn(1, 100_000)
        return save.copy(
            heroName = save.heroName.trim().take(30).ifBlank { "Aldric" },
            level = save.level.coerceIn(1, 999),
            xp = save.xp.coerceIn(0, 100_000_000),
            xpToNext = save.xpToNext.coerceIn(1, 100_000_000),
            maxHp = safeMaxHp,
            hp = save.hp.coerceIn(0, safeMaxHp),
            maxMp = safeMaxMp,
            mp = save.mp.coerceIn(0, safeMaxMp),
            gold = save.gold.coerceIn(0, 100_000_000),
            enemiesDefeated = save.enemiesDefeated.coerceIn(0, 100_000_000),
            posX = save.posX.coerceIn(-490f, 490f),
            posY = save.posY.coerceIn(-90f, 490f),
            posZ = save.posZ.coerceIn(-490f, 490f),
            yaw = save.yaw.coerceIn(-90f, 90f),
            cameraSensitivity = save.cameraSensitivity.coerceIn(0.2f, 3.0f)
        )
    }

    private fun HeroSave.toLocalEntity(uid: String): HeroSaveEntity {
        val safeMaxHp = maxHp.toInt().coerceIn(1, 100_000)
        val safeMaxMp = maxMp.toInt().coerceIn(1, 100_000)
        val nowMs = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
        return HeroSaveEntity(
            userId = uid,
            heroName = heroName.ifBlank { "Aldric" },
            level = level.toInt().coerceIn(1, 999),
            xp = xp.toInt().coerceIn(0, 100_000_000),
            xpToNext = xpToNext.toInt().coerceIn(1, 100_000_000),
            maxHp = safeMaxHp,
            hp = hp.toInt().coerceIn(0, safeMaxHp),
            maxMp = safeMaxMp,
            mp = mp.toInt().coerceIn(0, safeMaxMp),
            gold = gold.toInt().coerceIn(0, 100_000_000),
            enemiesDefeated = enemiesDefeated.toInt().coerceIn(0, 100_000_000),
            posX = posX.toFloat(),
            posY = posY.toFloat(),
            posZ = posZ.toFloat(),
            yaw = yaw.toFloat(),
            cameraSensitivity = cameraSensitivity.toFloat().coerceIn(0.2f, 3.0f),
            lastSyncedEpochMs = nowMs,
            updatedEpochMs = nowMs
        )
    }

    companion object {
        const val PRIMARY_SAVE_ID = "primary"
    }
}
