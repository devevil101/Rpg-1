package com.example.engine

enum class EnemyArchetype(
    val displayName: String,
    val maxHp: Int,
    val moveSpeed: Float,
    val aggroRange: Float,
    val attackRange: Float,
    val attackDamage: Int,
    val windupDuration: Float,
    val xpReward: Int,
    val goldReward: Int,
    val radius: Float,
    val hpBarHeight: Float
) {
    VERDANT_SLIME(
        displayName = "Verdant Slime",
        maxHp = 55,
        moveSpeed = 3.2f,
        aggroRange = 13f,
        attackRange = 2.1f,
        attackDamage = 11,
        windupDuration = 0.55f,
        xpReward = 35,
        goldReward = 15,
        radius = 0.65f,
        hpBarHeight = 1.45f
    ),
    EMBER_GOBLIN(
        displayName = "Ember Goblin",
        maxHp = 95,
        moveSpeed = 4.5f,
        aggroRange = 15f,
        attackRange = 2.4f,
        attackDamage = 18,
        windupDuration = 0.62f,
        xpReward = 65,
        goldReward = 32,
        radius = 0.6f,
        hpBarHeight = 2.15f
    ),
    RUNE_GOLEM(
        displayName = "Rune Guardian",
        maxHp = 210,
        moveSpeed = 3.1f,
        aggroRange = 18f,
        attackRange = 3.1f,
        attackDamage = 28,
        windupDuration = 0.85f,
        xpReward = 150,
        goldReward = 85,
        radius = 1.05f,
        hpBarHeight = 3.1f
    )
}

enum class EnemyAiState {
    PATROL,
    CHASE,
    WINDUP,
    ATTACK,
    STUNNED,
    DEAD
}

data class Obstacle(
    val x: Float,
    val z: Float,
    val radius: Float
)

data class TreeProp(
    val x: Float,
    val y: Float,
    val z: Float,
    val scale: Float,
    val rotDeg: Float
)

data class RockProp(
    val x: Float,
    val y: Float,
    val z: Float,
    val scale: Float,
    val rotX: Float,
    val rotY: Float
)

data class PillarProp(
    val x: Float,
    val y: Float,
    val z: Float,
    val height: Float
)

data class CloudProp(
    var x: Float,
    val y: Float,
    val z: Float,
    val scale: Float,
    val speed: Float
)

class EnemyInstance(
    val id: Int,
    val archetype: EnemyArchetype,
    val spawnX: Float,
    val spawnZ: Float
) {
    val position = Vec3(spawnX, Terrain.getHeight(spawnX, spawnZ), spawnZ)
    val velocity = Vec3()
    var rotationY: Float = 0f
    var hp: Int = archetype.maxHp
    var state: EnemyAiState = EnemyAiState.PATROL
    var stateTimer: Float = 0f
    var attackCooldown: Float = 0f
    var hitFlashTimer: Float = 0f
    var animTime: Float = (id * 1.37f)
    var patrolAngle: Float = id * 0.9f
    var respawnTimer: Float = 0f
}

class HitParticle(
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    var r: Float,
    var g: Float,
    var b: Float,
    var size: Float,
    var life: Float,
    var maxLife: Float
)

class SlashArc(
    val x: Float,
    val y: Float,
    val z: Float,
    val yawDeg: Float,
    val rollDeg: Float,
    val scale: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    var life: Float,
    val maxLife: Float
)

class FloatingPopup(
    val id: Long,
    var worldX: Float,
    var worldY: Float,
    var worldZ: Float,
    val text: String,
    val style: PopupStyle,
    var life: Float,
    val maxLife: Float
)

enum class PopupStyle {
    DAMAGE,
    CRIT,
    HERO_HURT,
    XP_GOLD,
    LEVEL_UP
}

data class ProjectedEnemyMarker(
    val id: Int,
    val name: String,
    val hp: Int,
    val maxHp: Int,
    val screenX: Float,
    val screenY: Float,
    val isWindingUp: Boolean,
    val isBoss: Boolean
)

data class ProjectedPopup(
    val id: Long,
    val text: String,
    val style: PopupStyle,
    val screenX: Float,
    val screenY: Float,
    val progress: Float
)

data class RadarBlip(
    val relX: Float,
    val relZ: Float,
    val isBoss: Boolean,
    val isShrine: Boolean = false
)

data class HudSnapshot(
    val heroName: String = "Aldric",
    val level: Int = 1,
    val xp: Int = 0,
    val xpToNext: Int = 100,
    val hp: Int = 120,
    val maxHp: Int = 120,
    val mp: Int = 60,
    val maxMp: Int = 60,
    val stamina: Float = 100f,
    val maxStamina: Float = 100f,
    val gold: Int = 0,
    val enemiesDefeated: Int = 0,
    val posX: Float = 0f,
    val posY: Float = 0f,
    val posZ: Float = 0f,
    val heroYaw: Float = 0f,
    val cameraYaw: Float = 0f,
    val fps: Int = 60,
    val zoneName: String = "Sanctuary Clearing",
    val comboStage: Int = 0,
    val dodgeCooldownFraction: Float = 0f,
    val isGuarding: Boolean = false,
    val isSprinting: Boolean = false,
    val levelUpBannerTimer: Float = 0f,
    val screenHurtFlash: Float = 0f,
    val enemyMarkers: List<ProjectedEnemyMarker> = emptyList(),
    val popups: List<ProjectedPopup> = emptyList(),
    val radarBlips: List<RadarBlip> = emptyList()
)

sealed interface EngineEvent {
    data class EnemyDefeated(
        val enemyType: String,
        val xpEarned: Int,
        val goldEarned: Int,
        val heroLevel: Int
    ) : EngineEvent

    data class LevelUp(val newLevel: Int) : EngineEvent
}
