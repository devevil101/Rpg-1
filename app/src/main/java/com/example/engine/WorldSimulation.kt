package com.example.engine

import android.opengl.Matrix
import com.example.data.local.HeroSaveEntity
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class WorldSimulation {
    private val lock = Any()
    private val eventQueue = ConcurrentLinkedQueue<EngineEvent>()

    // Hero persistent stats
    var heroName: String = "Aldric"
    var level: Int = 1
    var xp: Int = 0
    var xpToNext: Int = 100
    var hp: Int = 120
    var maxHp: Int = 120
    var mp: Int = 60
    var maxMp: Int = 60
    var gold: Int = 0
    var enemiesDefeated: Int = 0

    // Hero runtime kinematics
    val heroPos = Vec3(0f, Terrain.getHeight(0f, 0f), 2f)
    val heroVel = Vec3()
    var heroYaw: Float = PI.toFloat() // Facing -Z toward the Shrine initially
    var stamina: Float = 100f
    var maxStamina: Float = 100f
    var staminaExhausted: Boolean = false
    var isGrounded: Boolean = true
    var isSprinting: Boolean = false
    var heroAnimTime: Float = 0f
    var heroHitFlash: Float = 0f

    // Combat state
    var comboStage: Int = 0 // 0 = idle, 1..3 = combo swings
    var attackTimer: Float = 0f
    var attackDuration: Float = 0.34f
    private var attackHitApplied: Boolean = false
    private var comboQueued: Boolean = false
    var dodgeTimer: Float = 0f
    var dodgeCooldown: Float = 0f
    var iFramesTimer: Float = 0f
    var isGuarding: Boolean = false
        private set
    var guardBlend: Float = 0f
    private var hitStopTimer: Float = 0f

    // Camera state
    var cameraYaw: Float = 0f
    var cameraPitch: Float = 0.38f
    var cameraDistance: Float = 9.2f
    var cameraSensitivity: Float = 1.0f
        private set
    val cameraTarget = Vec3(0f, 1.5f, 2f)
    val cameraPos = Vec3(0f, 5f, 11f)

    // Input state (written from UI thread, read under lock)
    private var joyX: Float = 0f
    private var joyY: Float = 0f
    private var pendingAttack: Boolean = false
    private var pendingDodge: Boolean = false
    private var pendingJump: Boolean = false
    private var pendingGuarding: Boolean = false

    // World entities & props
    val obstacles = ArrayList<Obstacle>(220)
    val trees = ArrayList<TreeProp>(140)
    val rocks = ArrayList<RockProp>(60)
    val pillars = ArrayList<PillarProp>(4)
    val clouds = ArrayList<CloudProp>(16)
    val enemies = ArrayList<EnemyInstance>(12)
    val particles = ArrayList<HitParticle>(120)
    val slashArcs = ArrayList<SlashArc>(8)
    private val popups = ArrayList<FloatingPopup>(24)
    private var nextPopupId = 1L

    // Diagnostics & feedback
    var elapsedTime: Float = 0f
    var levelUpBannerTimer: Float = 0f
    var screenHurtFlash: Float = 0f
    private var hpRegenAccum: Float = 0f
    private var fpsFrames: Int = 0
    private var fpsTimer: Float = 0f
    var currentFps: Int = 60

    // Projection matrices for 3D->2D HUD markers
    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val viewProjMatrix = FloatArray(16)
    private val projOut = FloatArray(2)
    private var viewportWidth = 1080
    private var viewportHeight = 1920

    init {
        buildWorld()
        spawnEnemies()
    }

    private fun buildWorld() {
        // Shrine pillars around (0, -9)
        val shrineX = 0f
        val shrineZ = -9f
        val angles = floatArrayOf(0.6f, 2.45f, 3.85f, 5.68f)
        angles.forEachIndexed { idx, a ->
            val px = shrineX + cos(a) * 5.4f
            val pz = shrineZ + sin(a) * 5.4f
            val h = 2.8f + (idx % 2) * 1.1f
            pillars.add(PillarProp(px, Terrain.getHeight(px, pz), pz, h))
            obstacles.add(Obstacle(px, pz, 0.72f))
        }

        val rng = Random(4219)
        val bound = Terrain.HALF_WORLD - 22f

        for (i in 0 until 130) {
            val x = (rng.nextFloat() * 2f - 1f) * bound
            val z = (rng.nextFloat() * 2f - 1f) * bound
            if (hypot(x, z) < 13f) continue
            if (hypot(x - shrineX, z - shrineZ) < 10f) continue
            if (Terrain.getHeight(x, z) > 6.8f) continue
            val scale = 0.78f + rng.nextFloat() * 0.65f
            trees.add(TreeProp(x, Terrain.getHeight(x, z), z, scale, rng.nextFloat() * 360f))
            obstacles.add(Obstacle(x, z, 0.45f * scale))
        }

        for (i in 0 until 55) {
            val x = (rng.nextFloat() * 2f - 1f) * bound
            val z = (rng.nextFloat() * 2f - 1f) * bound
            if (hypot(x, z) < 11f) continue
            val scale = 0.7f + rng.nextFloat() * 1.25f
            rocks.add(RockProp(x, Terrain.getHeight(x, z), z, scale, rng.nextFloat() * 40f, rng.nextFloat() * 360f))
            obstacles.add(Obstacle(x, z, 0.92f * scale))
        }

        for (i in 0 until 16) {
            clouds.add(
                CloudProp(
                    x = (rng.nextFloat() * 2f - 1f) * 110f,
                    y = 32f + rng.nextFloat() * 14f,
                    z = (rng.nextFloat() * 2f - 1f) * 110f,
                    scale = 0.85f + rng.nextFloat() * 0.9f,
                    speed = 0.6f + rng.nextFloat() * 0.9f
                )
            )
        }
    }

    private fun spawnEnemies() {
        val spawns = listOf(
            Triple(EnemyArchetype.VERDANT_SLIME, -10f, -18f),
            Triple(EnemyArchetype.VERDANT_SLIME, 11f, -16f),
            Triple(EnemyArchetype.VERDANT_SLIME, -16f, 6f),
            Triple(EnemyArchetype.VERDANT_SLIME, 16f, 8f),
            Triple(EnemyArchetype.VERDANT_SLIME, 6f, 18f),
            Triple(EnemyArchetype.EMBER_GOBLIN, -24f, -24f),
            Triple(EnemyArchetype.EMBER_GOBLIN, 24f, -22f),
            Triple(EnemyArchetype.EMBER_GOBLIN, -26f, 20f),
            Triple(EnemyArchetype.EMBER_GOBLIN, 25f, 24f),
            Triple(EnemyArchetype.RUNE_GOLEM, 0f, -42f)
        )
        spawns.forEachIndexed { idx, (type, sx, sz) ->
            enemies.add(EnemyInstance(idx + 1, type, sx, sz))
        }
    }

    fun setViewport(width: Int, height: Int) {
        synchronized(lock) {
            viewportWidth = width.coerceAtLeast(1)
            viewportHeight = height.coerceAtLeast(1)
            val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
            Matrix.perspectiveM(projMatrix, 0, 58f, aspect, 0.2f, 280f)
        }
    }

    fun applyLoadedSave(save: HeroSaveEntity) {
        synchronized(lock) {
            heroName = save.heroName.ifBlank { "Aldric" }
            level = save.level.coerceAtLeast(1)
            xp = save.xp.coerceAtLeast(0)
            xpToNext = save.xpToNext.coerceAtLeast(100)
            maxHp = save.maxHp.coerceAtLeast(100)
            hp = save.hp.coerceIn(1, maxHp)
            maxMp = save.maxMp.coerceAtLeast(50)
            mp = save.mp.coerceIn(0, maxMp)
            gold = save.gold.coerceAtLeast(0)
            enemiesDefeated = save.enemiesDefeated.coerceAtLeast(0)
            val safeX = Math3D.clamp(save.posX, -Terrain.HALF_WORLD + 6f, Terrain.HALF_WORLD - 6f)
            val safeZ = Math3D.clamp(save.posZ, -Terrain.HALF_WORLD + 6f, Terrain.HALF_WORLD - 6f)
            val groundY = Terrain.getHeight(safeX, safeZ)
            heroPos.set(safeX, max(save.posY, groundY), safeZ)
            heroYaw = save.yaw
            cameraSensitivity = save.cameraSensitivity.coerceIn(0.3f, 2.5f)
            cameraTarget.set(heroPos.x, heroPos.y + 1.45f, heroPos.z)
        }
    }

    fun exportSaveSnapshot(base: HeroSaveEntity): HeroSaveEntity = synchronized(lock) {
        base.copy(
            heroName = heroName,
            level = level,
            xp = xp,
            xpToNext = xpToNext,
            hp = hp.coerceIn(0, maxHp),
            maxHp = maxHp,
            mp = mp.coerceIn(0, maxMp),
            maxMp = maxMp,
            gold = gold,
            enemiesDefeated = enemiesDefeated,
            posX = heroPos.x,
            posY = heroPos.y,
            posZ = heroPos.z,
            yaw = heroYaw,
            cameraSensitivity = cameraSensitivity
        )
    }

    fun respawnAtShrine() {
        synchronized(lock) {
            val spawnZ = -3.5f
            heroPos.set(0f, Terrain.getHeight(0f, spawnZ), spawnZ)
            heroVel.set(0f, 0f, 0f)
            hp = maxHp
            mp = maxMp
            stamina = maxStamina
            comboStage = 0
            dodgeTimer = 0f
            spawnPopup(heroPos.x, heroPos.y + 2.1f, heroPos.z, "SANCTUARY RESTORED", PopupStyle.LEVEL_UP)
        }
    }

    fun setCameraSensitivity(value: Float) {
        synchronized(lock) {
            cameraSensitivity = value.coerceIn(0.3f, 2.5f)
        }
    }

    fun setJoystickInput(x: Float, y: Float) {
        synchronized(lock) {
            joyX = Math3D.clamp(x, -1f, 1f)
            joyY = Math3D.clamp(y, -1f, 1f)
        }
    }

    fun onCameraDrag(deltaPxX: Float, deltaPxY: Float) {
        synchronized(lock) {
            val sens = 0.0042f * cameraSensitivity
            cameraYaw -= deltaPxX * sens
            cameraPitch = Math3D.clamp(cameraPitch + deltaPxY * sens, 0.14f, 1.25f)
        }
    }

    fun onCameraZoom(scaleFactor: Float) {
        synchronized(lock) {
            cameraDistance = Math3D.clamp(cameraDistance / scaleFactor, 4.2f, 16.5f)
        }
    }

    fun triggerAttack() {
        synchronized(lock) { pendingAttack = true }
    }

    fun triggerDodge() {
        synchronized(lock) { pendingDodge = true }
    }

    fun triggerJump() {
        synchronized(lock) { pendingJump = true }
    }

    fun setGuarding(guarding: Boolean) {
        synchronized(lock) { pendingGuarding = guarding }
    }

    fun pollEvents(): List<EngineEvent> {
        val out = ArrayList<EngineEvent>()
        while (true) {
            val ev = eventQueue.poll() ?: break
            out.add(ev)
        }
        return out
    }

    fun step(rawDt: Float, paused: Boolean) {
        synchronized(lock) {
            val dt = rawDt.coerceIn(0.001f, 0.05f)

            fpsFrames++
            fpsTimer += dt
            if (fpsTimer >= 0.4f) {
                currentFps = (fpsFrames / fpsTimer).toInt().coerceIn(1, 120)
                fpsFrames = 0
                fpsTimer = 0f
            }

            if (paused) {
                pendingAttack = false
                pendingDodge = false
                pendingJump = false
                updateCamera(dt)
                return
            }

            elapsedTime += dt
            if (levelUpBannerTimer > 0f) levelUpBannerTimer = max(0f, levelUpBannerTimer - dt)
            if (screenHurtFlash > 0f) screenHurtFlash = max(0f, screenHurtFlash - dt * 2.5f)
            if (heroHitFlash > 0f) heroHitFlash = max(0f, heroHitFlash - dt * 5f)

            // Hit-stop micro freeze for crisp melee impact
            if (hitStopTimer > 0f) {
                hitStopTimer = max(0f, hitStopTimer - dt)
                updateParticlesAndPopups(dt * 0.35f)
                updateCamera(dt)
                return
            }

            updateClouds(dt)
            updateHero(dt)
            updateEnemies(dt)
            updateParticlesAndPopups(dt)
            updateCamera(dt)
        }
    }

    private fun updateClouds(dt: Float) {
        for (c in clouds) {
            c.x += c.speed * dt
            if (c.x > 130f) c.x = -130f
        }
    }

    private fun updateHero(dt: Float) {
        if (dodgeCooldown > 0f) dodgeCooldown = max(0f, dodgeCooldown - dt)
        if (iFramesTimer > 0f) iFramesTimer = max(0f, iFramesTimer - dt)

        // Gentle out-of-combat passive regeneration near Shrine or over time
        val distShrine = hypot(heroPos.x, heroPos.z + 9f)
        val regenRate = if (distShrine < 7.5f) 8.0f else 1.5f
        hpRegenAccum += regenRate * dt
        if (hpRegenAccum >= 1f) {
            val heal = hpRegenAccum.toInt()
            hpRegenAccum -= heal
            if (hp < maxHp) hp = min(maxHp, hp + heal)
        }

        // Guarding
        isGuarding = pendingGuarding && dodgeTimer <= 0f && comboStage == 0
        guardBlend = Math3D.lerp(guardBlend, if (isGuarding) 1f else 0f, dt * 12f)

        // Handle pending Jump
        if (pendingJump) {
            pendingJump = false
            if (isGrounded && dodgeTimer <= 0f) {
                heroVel.y = 11.4f
                isGrounded = false
                comboStage = 0
            }
        }

        // Handle pending Dodge Roll
        if (pendingDodge) {
            pendingDodge = false
            if (dodgeTimer <= 0f && dodgeCooldown <= 0f && stamina >= 18f) {
                stamina -= 18f
                dodgeTimer = 0.36f
                dodgeCooldown = 0.80f
                iFramesTimer = 0.44f
                comboStage = 0
                val rollDirYaw = computeDesiredMoveYaw() ?: heroYaw
                heroYaw = rollDirYaw
                heroVel.x = sin(rollDirYaw) * 15.5f
                heroVel.z = cos(rollDirYaw) * 15.5f
                spawnParticleBurst(heroPos.x, heroPos.y + 0.3f, heroPos.z, 0.7f, 0.85f, 1.0f, 8)
            }
        }

        // Handle pending Sword Attack (3-hit combo!)
        if (pendingAttack) {
            pendingAttack = false
            if (dodgeTimer <= 0f) {
                if (comboStage == 0) {
                    startComboStage(1)
                } else if (attackTimer >= attackDuration * 0.32f && comboStage < 3) {
                    comboQueued = true
                }
            }
        }

        // Update active attack swing
        if (comboStage > 0) {
            attackTimer += dt
            if (!attackHitApplied && attackTimer >= attackDuration * 0.34f) {
                attackHitApplied = true
                executeMeleeHitbox(comboStage)
            }
            if (attackTimer >= attackDuration) {
                if (comboQueued && comboStage < 3) {
                    startComboStage(comboStage + 1)
                } else {
                    comboStage = 0
                    attackTimer = 0f
                    comboQueued = false
                }
            }
        }

        // Movement & stamina
        val joyMag = hypot(joyX, joyY)
        val isMoving = joyMag > 0.12f

        if (dodgeTimer > 0f) {
            dodgeTimer = max(0f, dodgeTimer - dt)
            isSprinting = false
        } else {
            val wantsSprint = joyMag > 0.80f && !isGuarding && comboStage == 0
            if (stamina <= 0.5f) staminaExhausted = true
            if (staminaExhausted && stamina >= 24f) staminaExhausted = false

            isSprinting = wantsSprint && !staminaExhausted
            if (isSprinting) {
                stamina = max(0f, stamina - 22f * dt)
            } else {
                stamina = min(maxStamina, stamina + 18f * dt)
            }

            val baseSpeed = when {
                comboStage > 0 -> 2.4f
                isGuarding -> 3.6f
                isSprinting -> 11.8f
                else -> 7.2f
            }

            if (isMoving) {
                val moveYaw = computeDesiredMoveYaw() ?: heroYaw
                val turnRate = if (comboStage > 0) 6f else 14f
                heroYaw = Math3D.lerpAngle(heroYaw, moveYaw, turnRate * dt)
                val throttle = Math3D.clamp(joyMag, 0f, 1f)
                heroVel.x = sin(moveYaw) * baseSpeed * throttle
                heroVel.z = cos(moveYaw) * baseSpeed * throttle
            } else {
                heroVel.x = Math3D.lerp(heroVel.x, 0f, 14f * dt)
                heroVel.z = Math3D.lerp(heroVel.z, 0f, 14f * dt)
            }
        }

        // Gravity
        heroVel.y += -27f * dt
        heroPos.x += heroVel.x * dt
        heroPos.z += heroVel.z * dt
        heroPos.y += heroVel.y * dt

        val maxBound = Terrain.HALF_WORLD - 5f
        heroPos.x = Math3D.clamp(heroPos.x, -maxBound, maxBound)
        heroPos.z = Math3D.clamp(heroPos.z, -maxBound, maxBound)

        // Obstacle push-out
        resolveObstacleCollisions(heroPos, 0.45f)

        // Terrain landing
        val groundY = Terrain.getHeight(heroPos.x, heroPos.z)
        if (heroPos.y <= groundY) {
            heroPos.y = groundY
            heroVel.y = 0f
            isGrounded = true
        } else if (heroPos.y > groundY + 0.18f) {
            isGrounded = false
        }

        // Animation clock
        val speedHoriz = hypot(heroVel.x, heroVel.z)
        heroAnimTime += if (isMoving && isGrounded) {
            dt * (if (isSprinting) 13.5f else 8.8f) * (0.5f + 0.5f * min(1f, speedHoriz / 7f))
        } else {
            dt * 2.4f
        }
    }

    private fun computeDesiredMoveYaw(): Float? {
        val joyMag = hypot(joyX, joyY)
        if (joyMag <= 0.12f) return null
        val fwdX = -sin(cameraYaw)
        val fwdZ = -cos(cameraYaw)
        val rightX = cos(cameraYaw)
        val rightZ = -sin(cameraYaw)
        val wx = fwdX * joyY + rightX * joyX
        val wz = fwdZ * joyY + rightZ * joyX
        return atan2(wx, wz)
    }

    private fun startComboStage(stage: Int) {
        comboStage = stage
        attackTimer = 0f
        attackDuration = if (stage == 3) 0.44f else 0.32f
        attackHitApplied = false
        comboQueued = false

        // Soft auto-aim toward closest living enemy within 5m
        var nearest: EnemyInstance? = null
        var bestDist = 5.0f
        for (e in enemies) {
            if (e.state == EnemyAiState.DEAD) continue
            val d = hypot(e.position.x - heroPos.x, e.position.z - heroPos.z)
            if (d < bestDist) {
                bestDist = d
                nearest = e
            }
        }
        if (nearest != null) {
            heroYaw = atan2(nearest.position.x - heroPos.x, nearest.position.z - heroPos.z)
        }
        // Small forward combat step
        heroVel.x = sin(heroYaw) * (if (stage == 3) 7.5f else 4.5f)
        heroVel.z = cos(heroYaw) * (if (stage == 3) 7.5f else 4.5f)
    }

    private fun executeMeleeHitbox(stage: Int) {
        val heroYawDeg = heroYaw * 180f / PI.toFloat()
        val rollDeg = when (stage) {
            1 -> 12f
            2 -> -18f
            else -> 4f
        }
        val arcR = if (stage == 3) 1.0f else 0.35f
        val arcG = if (stage == 3) 0.80f else 0.88f
        val arcB = if (stage == 3) 0.25f else 1.0f
        slashArcs.add(
            SlashArc(
                x = heroPos.x,
                y = heroPos.y + 1.05f,
                z = heroPos.z,
                yawDeg = heroYawDeg,
                rollDeg = rollDeg,
                scale = if (stage == 3) 1.32f else 1.0f,
                r = arcR,
                g = arcG,
                b = arcB,
                life = 0.22f,
                maxLife = 0.22f
            )
        )

        val fwdX = sin(heroYaw)
        val fwdZ = cos(heroYaw)
        val reach = if (stage == 3) 3.4f else 2.95f
        val baseDmg = when (stage) {
            1 -> 20
            2 -> 25
            else -> 38
        } + (level - 1) * 5

        var landedAny = false
        for (e in enemies) {
            if (e.state == EnemyAiState.DEAD) continue
            val dx = e.position.x - heroPos.x
            val dz = e.position.z - heroPos.z
            val dist = hypot(dx, dz)
            if (dist > reach + e.archetype.radius) continue

            if (stage < 3 && dist > 0.01f) {
                val dot = (dx / dist) * fwdX + (dz / dist) * fwdZ
                if (dot < -0.15f) continue
            }

            // Damage & Crit
            val isCrit = stage == 3 || Random.nextFloat() < 0.22f
            val dmg = if (isCrit) (baseDmg * 1.45f).toInt() else baseDmg
            e.hp = max(0, e.hp - dmg)
            e.hitFlashTimer = 0.22f
            landedAny = true

            // Knockback away from hero
            val nx = if (dist > 0.01f) dx / dist else fwdX
            val nz = if (dist > 0.01f) dz / dist else fwdZ
            val kb = if (stage == 3) 10.5f else 6.5f
            e.velocity.x = nx * kb
            e.velocity.z = nz * kb

            spawnParticleBurst(
                e.position.x,
                e.position.y + 0.9f,
                e.position.z,
                if (isCrit) 1.0f else 0.35f,
                if (isCrit) 0.78f else 0.88f,
                if (isCrit) 0.2f else 1.0f,
                if (isCrit) 14 else 9
            )

            spawnPopup(
                e.position.x,
                e.position.y + e.archetype.hpBarHeight + 0.25f,
                e.position.z,
                if (isCrit) "CRIT -$dmg!" else "-$dmg",
                if (isCrit) PopupStyle.CRIT else PopupStyle.DAMAGE
            )

            if (e.hp <= 0) {
                onEnemyKilled(e)
            } else {
                e.state = EnemyAiState.STUNNED
                e.stateTimer = 0.28f
            }
        }

        if (landedAny) {
            hitStopTimer = 0.042f
        }
    }

    private fun onEnemyKilled(enemy: EnemyInstance) {
        enemy.state = EnemyAiState.DEAD
        enemy.respawnTimer = 16f
        enemiesDefeated += 1

        val xpGain = enemy.archetype.xpReward
        val goldGain = enemy.archetype.goldReward
        xp += xpGain
        gold += goldGain

        spawnParticleBurst(enemy.position.x, enemy.position.y + 0.8f, enemy.position.z, 1.0f, 0.84f, 0.22f, 18)
        spawnPopup(
            enemy.position.x,
            enemy.position.y + 1.4f,
            enemy.position.z,
            "+$xpGain XP  +${goldGain}G",
            PopupStyle.XP_GOLD
        )

        while (xp >= xpToNext) {
            xp -= xpToNext
            level += 1
            xpToNext = (xpToNext * 1.35f).toInt()
            maxHp += 20
            maxMp += 10
            hp = maxHp
            mp = maxMp
            levelUpBannerTimer = 3.2f
            spawnParticleBurst(heroPos.x, heroPos.y + 1.2f, heroPos.z, 1.0f, 0.88f, 0.28f, 26)
            spawnPopup(heroPos.x, heroPos.y + 2.4f, heroPos.z, "LEVEL UP! LVL $level", PopupStyle.LEVEL_UP)
            eventQueue.add(EngineEvent.LevelUp(level))
        }

        eventQueue.add(
            EngineEvent.EnemyDefeated(
                enemyType = enemy.archetype.displayName,
                xpEarned = xpGain,
                goldEarned = goldGain,
                heroLevel = level
            )
        )
    }

    private fun updateEnemies(dt: Float) {
        for (e in enemies) {
            if (e.hitFlashTimer > 0f) e.hitFlashTimer = max(0f, e.hitFlashTimer - dt)
            if (e.attackCooldown > 0f) e.attackCooldown = max(0f, e.attackCooldown - dt)

            if (e.state == EnemyAiState.DEAD) {
                e.respawnTimer -= dt
                if (e.respawnTimer <= 0f) {
                    e.hp = e.archetype.maxHp
                    e.state = EnemyAiState.PATROL
                    e.position.set(e.spawnX, Terrain.getHeight(e.spawnX, e.spawnZ), e.spawnZ)
                    e.velocity.set(0f, 0f, 0f)
                }
                continue
            }

            e.animTime += dt * 4.2f
            val dx = heroPos.x - e.position.x
            val dz = heroPos.z - e.position.z
            val distToHero = hypot(dx, dz)

            when (e.state) {
                EnemyAiState.STUNNED -> {
                    e.stateTimer -= dt
                    e.velocity.x = Math3D.lerp(e.velocity.x, 0f, 8f * dt)
                    e.velocity.z = Math3D.lerp(e.velocity.z, 0f, 8f * dt)
                    if (e.stateTimer <= 0f) {
                        e.state = if (distToHero <= e.archetype.aggroRange) EnemyAiState.CHASE else EnemyAiState.PATROL
                    }
                }
                EnemyAiState.PATROL -> {
                    e.patrolAngle += dt * 0.6f
                    val tx = e.spawnX + cos(e.patrolAngle) * 4.5f
                    val tz = e.spawnZ + sin(e.patrolAngle) * 4.5f
                    val pdx = tx - e.position.x
                    val pdz = tz - e.position.z
                    val pDist = hypot(pdx, pdz).coerceAtLeast(0.01f)
                    val targetYaw = atan2(pdx, pdz)
                    e.rotationY = Math3D.lerpAngle(e.rotationY, targetYaw, 6f * dt)
                    val patrolSpeed = e.archetype.moveSpeed * 0.45f
                    e.velocity.x = (pdx / pDist) * patrolSpeed
                    e.velocity.z = (pdz / pDist) * patrolSpeed

                    if (distToHero <= e.archetype.aggroRange) {
                        e.state = EnemyAiState.CHASE
                    }
                }
                EnemyAiState.CHASE -> {
                    if (distToHero > e.archetype.aggroRange * 1.65f) {
                        e.state = EnemyAiState.PATROL
                    } else if (distToHero <= e.archetype.attackRange && e.attackCooldown <= 0f) {
                        e.state = EnemyAiState.WINDUP
                        e.stateTimer = e.archetype.windupDuration
                        e.velocity.x = 0f
                        e.velocity.z = 0f
                    } else if (distToHero > 0.1f) {
                        val targetYaw = atan2(dx, dz)
                        e.rotationY = Math3D.lerpAngle(e.rotationY, targetYaw, 9f * dt)
                        e.velocity.x = (dx / distToHero) * e.archetype.moveSpeed
                        e.velocity.z = (dz / distToHero) * e.archetype.moveSpeed
                    }
                }
                EnemyAiState.WINDUP -> {
                    e.stateTimer -= dt
                    e.velocity.x = Math3D.lerp(e.velocity.x, 0f, 10f * dt)
                    e.velocity.z = Math3D.lerp(e.velocity.z, 0f, 10f * dt)
                    if (distToHero > 0.1f) {
                        e.rotationY = Math3D.lerpAngle(e.rotationY, atan2(dx, dz), 10f * dt)
                    }
                    if (e.stateTimer <= 0f) {
                        e.state = EnemyAiState.ATTACK
                        e.stateTimer = 0.25f
                        e.attackCooldown = 1.6f
                        if (distToHero <= e.archetype.attackRange + 0.75f) {
                            applyEnemyHitOnHero(e)
                        }
                    }
                }
                EnemyAiState.ATTACK -> {
                    e.stateTimer -= dt
                    if (e.stateTimer <= 0f) {
                        e.state = EnemyAiState.CHASE
                    }
                }
                EnemyAiState.DEAD -> Unit
            }

            e.position.x += e.velocity.x * dt
            e.position.z += e.velocity.z * dt
            resolveObstacleCollisions(e.position, e.archetype.radius)
            e.position.y = Terrain.getHeight(e.position.x, e.position.z)
        }
    }

    private fun applyEnemyHitOnHero(enemy: EnemyInstance) {
        if (iFramesTimer > 0f) {
            spawnPopup(heroPos.x, heroPos.y + 1.9f, heroPos.z, "DODGED!", PopupStyle.XP_GOLD)
            return
        }

        val rawDamage = enemy.archetype.attackDamage
        val actualDamage = if (isGuarding) max(2, (rawDamage * 0.25f).toInt()) else rawDamage
        hp = max(0, hp - actualDamage)

        if (isGuarding) {
            spawnParticleBurst(heroPos.x, heroPos.y + 1.1f, heroPos.z, 0.25f, 0.82f, 1.0f, 10)
            spawnPopup(heroPos.x, heroPos.y + 2.0f, heroPos.z, "BLOCKED -$actualDamage", PopupStyle.DAMAGE)
        } else {
            heroHitFlash = 0.55f
            screenHurtFlash = 0.65f
            val dx = heroPos.x - enemy.position.x
            val dz = heroPos.z - enemy.position.z
            val d = hypot(dx, dz).coerceAtLeast(0.01f)
            heroVel.x = (dx / d) * 7f
            heroVel.z = (dz / d) * 7f
            spawnPopup(heroPos.x, heroPos.y + 2.0f, heroPos.z, "-$actualDamage", PopupStyle.HERO_HURT)
        }

        if (hp <= 0) {
            respawnAtShrine()
        }
    }

    private fun resolveObstacleCollisions(pos: Vec3, entityRadius: Float) {
        for (i in 0 until obstacles.size) {
            val obs = obstacles[i]
            val dx = pos.x - obs.x
            val dz = pos.z - obs.z
            val dist = hypot(dx, dz)
            val minDist = entityRadius + obs.radius
            if (dist < minDist && dist > 0.0001f) {
                val push = (minDist - dist) / dist
                pos.x += dx * push
                pos.z += dz * push
            }
        }
    }

    private fun spawnParticleBurst(
        x: Float,
        y: Float,
        z: Float,
        r: Float,
        g: Float,
        b: Float,
        count: Int
    ) {
        repeat(count) {
            if (particles.size >= 110) particles.removeAt(0)
            val angle = Random.nextFloat() * 2f * PI.toFloat()
            val speed = 2.2f + Random.nextFloat() * 5.2f
            val vy = 2.0f + Random.nextFloat() * 4.5f
            val life = 0.32f + Random.nextFloat() * 0.34f
            particles.add(
                HitParticle(
                    x = x,
                    y = y,
                    z = z,
                    vx = cos(angle) * speed,
                    vy = vy,
                    vz = sin(angle) * speed,
                    r = r,
                    g = g,
                    b = b,
                    size = 0.09f + Random.nextFloat() * 0.09f,
                    life = life,
                    maxLife = life
                )
            )
        }
    }

    private fun spawnPopup(x: Float, y: Float, z: Float, text: String, style: PopupStyle) {
        if (popups.size >= 18) popups.removeAt(0)
        val maxLife = if (style == PopupStyle.LEVEL_UP) 1.75f else 1.05f
        popups.add(FloatingPopup(nextPopupId++, x, y, z, text, style, maxLife, maxLife))
    }

    private fun updateParticlesAndPopups(dt: Float) {
        val pIter = particles.iterator()
        while (pIter.hasNext()) {
            val p = pIter.next()
            p.life -= dt
            if (p.life <= 0f) {
                pIter.remove()
                continue
            }
            p.vy -= 14f * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += p.vz * dt
        }

        val sIter = slashArcs.iterator()
        while (sIter.hasNext()) {
            val arc = sIter.next()
            arc.life -= dt
            if (arc.life <= 0f) sIter.remove()
        }

        val popIter = popups.iterator()
        while (popIter.hasNext()) {
            val pop = popIter.next()
            pop.life -= dt
            pop.worldY += 1.25f * dt
            if (pop.life <= 0f) popIter.remove()
        }
    }

    private fun updateCamera(dt: Float) {
        val targetX = heroPos.x
        val targetY = heroPos.y + 1.48f
        val targetZ = heroPos.z

        cameraTarget.x = Math3D.lerp(cameraTarget.x, targetX, 14f * dt)
        cameraTarget.y = Math3D.lerp(cameraTarget.y, targetY, 14f * dt)
        cameraTarget.z = Math3D.lerp(cameraTarget.z, targetZ, 14f * dt)

        val horizDist = cos(cameraPitch) * cameraDistance
        val vertDist = sin(cameraPitch) * cameraDistance

        val cx = cameraTarget.x + sin(cameraYaw) * horizDist
        val cz = cameraTarget.z + cos(cameraYaw) * horizDist
        val floorY = Terrain.getHeight(cx, cz) + 0.9f
        val cy = max(cameraTarget.y + vertDist, floorY)

        cameraPos.set(cx, cy, cz)

        Matrix.setLookAtM(
            viewMatrix, 0,
            cameraPos.x, cameraPos.y, cameraPos.z,
            cameraTarget.x, cameraTarget.y, cameraTarget.z,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(viewProjMatrix, 0, projMatrix, 0, viewMatrix, 0)
    }

    fun getViewProjMatrixCopy(out: FloatArray) {
        synchronized(lock) {
            System.arraycopy(viewProjMatrix, 0, out, 0, 16)
        }
    }

    fun buildHudSnapshot(): HudSnapshot = synchronized(lock) {
        val markers = ArrayList<ProjectedEnemyMarker>(enemies.size)
        val blips = ArrayList<RadarBlip>(enemies.size + 1)

        // Shrine radar blip at (0, -9)
        blips.add(
            RadarBlip(
                relX = 0f - heroPos.x,
                relZ = -9f - heroPos.z,
                isBoss = false,
                isShrine = true
            )
        )

        for (e in enemies) {
            if (e.state == EnemyAiState.DEAD) continue
            val dist = hypot(e.position.x - heroPos.x, e.position.z - heroPos.z)
            if (dist < 42f) {
                blips.add(
                    RadarBlip(
                        relX = e.position.x - heroPos.x,
                        relZ = e.position.z - heroPos.z,
                        isBoss = e.archetype == EnemyArchetype.RUNE_GOLEM
                    )
                )
            }
            if (dist < 22f && (e.hp < e.archetype.maxHp || e.state == EnemyAiState.CHASE || e.state == EnemyAiState.WINDUP || e.state == EnemyAiState.ATTACK)) {
                if (Math3D.projectWorldToScreen(
                        e.position.x,
                        e.position.y + e.archetype.hpBarHeight,
                        e.position.z,
                        viewProjMatrix,
                        projOut
                    )
                ) {
                    markers.add(
                        ProjectedEnemyMarker(
                            id = e.id,
                            name = e.archetype.displayName,
                            hp = e.hp,
                            maxHp = e.archetype.maxHp,
                            screenX = projOut[0],
                            screenY = projOut[1],
                            isWindingUp = e.state == EnemyAiState.WINDUP,
                            isBoss = e.archetype == EnemyArchetype.RUNE_GOLEM
                        )
                    )
                }
            }
        }

        val projectedPopups = ArrayList<ProjectedPopup>(popups.size)
        for (p in popups) {
            if (Math3D.projectWorldToScreen(p.worldX, p.worldY, p.worldZ, viewProjMatrix, projOut)) {
                projectedPopups.add(
                    ProjectedPopup(
                        id = p.id,
                        text = p.text,
                        style = p.style,
                        screenX = projOut[0],
                        screenY = projOut[1],
                        progress = 1f - (p.life / p.maxLife)
                    )
                )
            }
        }

        val zone = when {
            hypot(heroPos.x, heroPos.z + 9f) < 12f -> "Runestone Sanctuary"
            heroPos.z < -26f -> "Guardian's Ridge"
            hypot(heroPos.x, heroPos.z) < 28f -> "Emerald Valley"
            else -> "Whispering Pines"
        }

        HudSnapshot(
            heroName = heroName,
            level = level,
            xp = xp,
            xpToNext = xpToNext,
            hp = hp,
            maxHp = maxHp,
            mp = mp,
            maxMp = maxMp,
            stamina = stamina,
            maxStamina = maxStamina,
            gold = gold,
            enemiesDefeated = enemiesDefeated,
            posX = heroPos.x,
            posY = heroPos.y,
            posZ = heroPos.z,
            heroYaw = heroYaw,
            cameraYaw = cameraYaw,
            fps = currentFps,
            zoneName = zone,
            comboStage = comboStage,
            dodgeCooldownFraction = Math3D.clamp(dodgeCooldown / 0.80f, 0f, 1f),
            isGuarding = isGuarding,
            isSprinting = isSprinting,
            levelUpBannerTimer = levelUpBannerTimer,
            screenHurtFlash = screenHurtFlash,
            enemyMarkers = markers,
            popups = projectedPopups,
            radarBlips = blips
        )
    }

    fun withRenderLock(block: (WorldSimulation) -> Unit) {
        synchronized(lock) {
            block(this)
        }
    }
}
