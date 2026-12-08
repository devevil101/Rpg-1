package com.example.engine

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

class AethelgardRenderer(
    private val simulation: WorldSimulation,
    private val onHudTick: () -> Unit
) : GLSurfaceView.Renderer {

    private lateinit var worldProg: GlShaders.WorldProgram
    private lateinit var unlitProg: GlShaders.UnlitProgram

    private lateinit var terrainMesh: GlMesh
    private lateinit var shrineBaseMesh: GlMesh
    private lateinit var pillarMesh: GlMesh
    private lateinit var crystalMesh: GlMesh
    private lateinit var treeMesh: GlMesh
    private lateinit var boulderMesh: GlMesh
    private lateinit var cloudMesh: GlMesh

    private lateinit var heroTorsoMesh: GlMesh
    private lateinit var heroHeadMesh: GlMesh
    private lateinit var heroArmMesh: GlMesh
    private lateinit var heroLegMesh: GlMesh
    private lateinit var heroCapeMesh: GlMesh
    private lateinit var swordMesh: GlMesh
    private lateinit var shieldMesh: GlMesh

    private lateinit var slimeMesh: GlMesh
    private lateinit var goblinBodyMesh: GlMesh
    private lateinit var goblinArmMesh: GlMesh
    private lateinit var golemMesh: GlMesh
    private lateinit var shadowDiskMesh: GlMesh
    private lateinit var slashArcMesh: GlMesh
    private lateinit var particleMesh: GlMesh

    private val modelMat = FloatArray(16)
    private val heroRootMat = FloatArray(16)
    private val partMat = FloatArray(16)
    private val armMat = FloatArray(16)
    private val viewProjMat = FloatArray(16)

    private var lastFrameNs = 0L
    @Volatile var isPaused: Boolean = false

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.54f, 0.77f, 0.96f, 1.0f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)

        worldProg = GlShaders.WorldProgram()
        unlitProg = GlShaders.UnlitProgram()

        terrainMesh = MeshBuilder.buildTerrainMesh()
        shrineBaseMesh = MeshBuilder.buildShrineBase()
        pillarMesh = MeshBuilder.buildBoxMesh(0.95f, 1f, 0.95f, 0.56f, 0.62f, 0.70f, cy = 0.5f)
        crystalMesh = MeshBuilder.buildCrystal()
        treeMesh = MeshBuilder.buildPineTree()
        boulderMesh = MeshBuilder.buildBoulder()
        cloudMesh = MeshBuilder.buildCloudPuff()

        heroTorsoMesh = MeshBuilder.buildHeroTorso()
        heroHeadMesh = MeshBuilder.buildHeroHead()
        heroArmMesh = MeshBuilder.buildHeroLimb(0.20f, 0.62f, 0.22f, isArm = true)
        heroLegMesh = MeshBuilder.buildHeroLimb(0.23f, 0.72f, 0.25f, isArm = false)
        heroCapeMesh = MeshBuilder.buildHeroCape()
        swordMesh = MeshBuilder.buildBroadsword()
        shieldMesh = MeshBuilder.buildHeaterShield()

        slimeMesh = MeshBuilder.buildSlime()
        goblinBodyMesh = MeshBuilder.buildGoblinBody()
        goblinArmMesh = MeshBuilder.buildGoblinClubArm()
        golemMesh = MeshBuilder.buildRuneGolem()
        shadowDiskMesh = MeshBuilder.buildShadowDisk()
        slashArcMesh = MeshBuilder.buildSlashArc()
        particleMesh = MeshBuilder.buildBoxMesh(1f, 1f, 1f, 1f, 1f, 1f)

        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
        simulation.setViewport(width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNs = now

        simulation.step(dt, isPaused)
        onHudTick()

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        simulation.withRenderLock { sim ->
            sim.getViewProjMatrixCopy(viewProjMat)

            GLES30.glUseProgram(worldProg.programId)
            GLES30.glUniformMatrix4fv(worldProg.uViewProj, 1, false, viewProjMat, 0)
            GLES30.glUniform3f(worldProg.uCameraPos, sim.cameraPos.x, sim.cameraPos.y, sim.cameraPos.z)
            GLES30.glUniform3f(worldProg.uSunDir, 0.55f, 0.85f, 0.42f)
            GLES30.glUniform3f(worldProg.uTint, 1f, 1f, 1f)
            GLES30.glUniform3f(worldProg.uEmissive, 0f, 0f, 0f)
            GLES30.glUniform3f(worldProg.uRimColor, 0.65f, 0.85f, 1.0f)
            GLES30.glUniform1f(worldProg.uFlash, 0f)
            GLES30.glUniform1f(worldProg.uSpecular, 0.05f)
            GLES30.glUniform1f(worldProg.uAlpha, 1f)

            // 1. Terrain
            Matrix.setIdentityM(modelMat, 0)
            drawWorldMesh(terrainMesh, modelMat)

            // 2. Sanctuary Shrine & Glowing Crystal
            Math3D.setTransformMatrix(modelMat, 0f, Terrain.getHeight(0f, -9f), -9f)
            GLES30.glUniform1f(worldProg.uSpecular, 0.18f)
            drawWorldMesh(shrineBaseMesh, modelMat)

            for (pillar in sim.pillars) {
                Math3D.setTransformMatrix(modelMat, pillar.x, pillar.y, pillar.z, sy = pillar.height)
                drawWorldMesh(pillarMesh, modelMat)
            }

            val crystalY = Terrain.getHeight(0f, -9f) + 2.4f + sin(sim.elapsedTime * 2.4f) * 0.24f
            Math3D.setTransformMatrix(modelMat, 0f, crystalY, -9f, ryDeg = sim.elapsedTime * 68f)
            GLES30.glUniform3f(worldProg.uEmissive, 0.18f, 0.55f, 0.82f)
            GLES30.glUniform3f(worldProg.uRimColor, 0.35f, 0.92f, 1.0f)
            GLES30.glUniform1f(worldProg.uSpecular, 0.65f)
            drawWorldMesh(crystalMesh, modelMat)

            // Reset environment material uniforms
            GLES30.glUniform3f(worldProg.uEmissive, 0f, 0f, 0f)
            GLES30.glUniform3f(worldProg.uRimColor, 0.60f, 0.82f, 0.95f)
            GLES30.glUniform1f(worldProg.uSpecular, 0.04f)

            // 3. Trees & Boulders
            for (tree in sim.trees) {
                Math3D.setTransformMatrix(
                    modelMat,
                    tree.x, tree.y, tree.z,
                    ryDeg = tree.rotDeg,
                    sx = tree.scale, sy = tree.scale, sz = tree.scale
                )
                drawWorldMesh(treeMesh, modelMat)
            }
            for (rock in sim.rocks) {
                Math3D.setTransformMatrix(
                    modelMat,
                    rock.x, rock.y, rock.z,
                    rxDeg = rock.rotX, ryDeg = rock.rotY,
                    sx = rock.scale, sy = rock.scale, sz = rock.scale
                )
                drawWorldMesh(boulderMesh, modelMat)
            }

            // 4. Sky Clouds
            GLES30.glUniform3f(worldProg.uEmissive, 0.22f, 0.24f, 0.26f)
            for (c in sim.clouds) {
                Math3D.setTransformMatrix(modelMat, c.x, c.y, c.z, sx = c.scale, sy = c.scale, sz = c.scale)
                drawWorldMesh(cloudMesh, modelMat)
            }
            GLES30.glUniform3f(worldProg.uEmissive, 0f, 0f, 0f)

            // 5. Enemies
            drawEnemies(sim)

            // 6. Articulated Hero
            drawHero(sim)

            // 7. Ground Contact Shadow Blobs + Slash Arcs + Particles (alpha blended)
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glDisable(GLES30.GL_CULL_FACE)
            GLES30.glDepthMask(false)

            GLES30.glUseProgram(unlitProg.programId)
            GLES30.glUniformMatrix4fv(unlitProg.uViewProj, 1, false, viewProjMat, 0)

            // Hero shadow
            val heroGround = Terrain.getHeight(sim.heroPos.x, sim.heroPos.z)
            val heroHeightAbove = max(0f, sim.heroPos.y - heroGround)
            val shadowScale = Math3D.clamp(0.75f - heroHeightAbove * 0.08f, 0.28f, 0.75f)
            Math3D.setTransformMatrix(modelMat, sim.heroPos.x, heroGround + 0.04f, sim.heroPos.z, sx = shadowScale, sz = shadowScale)
            GLES30.glUniform3f(unlitProg.uTint, 1f, 1f, 1f)
            GLES30.glUniform1f(unlitProg.uAlpha, 0.38f)
            GLES30.glUniformMatrix4fv(unlitProg.uModel, 1, false, modelMat, 0)
            shadowDiskMesh.draw()

            // Enemy shadows
            for (e in sim.enemies) {
                if (e.state == EnemyAiState.DEAD) continue
                val s = e.archetype.radius * 1.15f
                Math3D.setTransformMatrix(modelMat, e.position.x, e.position.y + 0.04f, e.position.z, sx = s, sz = s)
                GLES30.glUniformMatrix4fv(unlitProg.uModel, 1, false, modelMat, 0)
                shadowDiskMesh.draw()
            }

            // Sword Slash Arcs
            for (arc in sim.slashArcs) {
                val alpha = Math3D.clamp(arc.life / arc.maxLife, 0f, 1f) * 0.85f
                val grow = 0.85f + (1f - arc.life / arc.maxLife) * 0.35f
                Math3D.setTransformMatrix(
                    modelMat,
                    arc.x, arc.y, arc.z,
                    ryDeg = arc.yawDeg,
                    rzDeg = arc.rollDeg,
                    sx = arc.scale * grow,
                    sz = arc.scale * grow
                )
                GLES30.glUniform3f(unlitProg.uTint, arc.r, arc.g, arc.b)
                GLES30.glUniform1f(unlitProg.uAlpha, alpha)
                GLES30.glUniformMatrix4fv(unlitProg.uModel, 1, false, modelMat, 0)
                slashArcMesh.draw()
            }

            // Combat & Level-Up Particles
            for (p in sim.particles) {
                val alpha = Math3D.clamp(p.life / p.maxLife, 0f, 1f)
                Math3D.setTransformMatrix(modelMat, p.x, p.y, p.z, sx = p.size, sy = p.size, sz = p.size)
                GLES30.glUniform3f(unlitProg.uTint, p.r, p.g, p.b)
                GLES30.glUniform1f(unlitProg.uAlpha, alpha)
                GLES30.glUniformMatrix4fv(unlitProg.uModel, 1, false, modelMat, 0)
                particleMesh.draw()
            }

            GLES30.glDepthMask(true)
            GLES30.glEnable(GLES30.GL_CULL_FACE)
            GLES30.glDisable(GLES30.GL_BLEND)
        }
    }

    private fun drawWorldMesh(mesh: GlMesh, matrix: FloatArray) {
        GLES30.glUniformMatrix4fv(worldProg.uModel, 1, false, matrix, 0)
        mesh.draw()
    }

    private fun drawHero(sim: WorldSimulation) {
        val speed = hypot(sim.heroVel.x, sim.heroVel.z)
        val isMoving = speed > 0.6f
        val heroYawDeg = sim.heroYaw * 180f / PI.toFloat()

        // Root matrix including dodge roll flip & walk bob
        val bobY = if (sim.isGrounded && isMoving && sim.dodgeTimer <= 0f) {
            abs(cos(sim.heroAnimTime)) * (if (sim.isSprinting) 0.09f else 0.05f)
        } else if (sim.isGrounded) {
            sin(sim.heroAnimTime) * 0.015f
        } else {
            0f
        }
        val dodgePitchDeg = if (sim.dodgeTimer > 0f) {
            (1f - sim.dodgeTimer / 0.36f) * 360f
        } else {
            0f
        }

        // Body yaw twists during 3-hit sword combo
        val comboTwistDeg = if (sim.comboStage > 0) {
            val t = Math3D.clamp(sim.attackTimer / sim.attackDuration, 0f, 1f)
            when (sim.comboStage) {
                1 -> Math3D.lerp(-40f, 55f, t)
                2 -> Math3D.lerp(55f, -45f, t)
                else -> t * 360f
            }
        } else {
            0f
        }

        Matrix.setIdentityM(heroRootMat, 0)
        Matrix.translateM(heroRootMat, 0, sim.heroPos.x, sim.heroPos.y + bobY, sim.heroPos.z)
        Matrix.rotateM(heroRootMat, 0, heroYawDeg + comboTwistDeg, 0f, 1f, 0f)
        if (dodgePitchDeg != 0f) {
            Matrix.translateM(heroRootMat, 0, 0f, 0.85f, 0f)
            Matrix.rotateM(heroRootMat, 0, dodgePitchDeg, 1f, 0f, 0f)
            Matrix.translateM(heroRootMat, 0, 0f, -0.85f, 0f)
        }

        GLES30.glUniform3f(worldProg.uRimColor, 0.96f, 0.82f, 0.42f)
        GLES30.glUniform1f(worldProg.uSpecular, 0.35f)
        GLES30.glUniform1f(worldProg.uFlash, sim.heroHitFlash)
        GLES30.glUniform3f(worldProg.uEmissive, 0f, 0f, 0f)

        // Torso
        drawWorldMesh(heroTorsoMesh, heroRootMat)

        // Head
        Matrix.setIdentityM(partMat, 0)
        Matrix.translateM(partMat, 0, 0f, 1.69f, 0f)
        Matrix.multiplyMM(partMat, 0, heroRootMat, 0, partMat, 0)
        drawWorldMesh(heroHeadMesh, partMat)

        // Cape (sways backward with speed)
        val capeTilt = when {
            !sim.isGrounded -> 42f
            isMoving && sim.isSprinting -> 38f + sin(sim.heroAnimTime * 2f) * 6f
            isMoving -> 22f + sin(sim.heroAnimTime * 2f) * 4f
            else -> 7f + sin(sim.heroAnimTime) * 2.5f
        }
        Matrix.setIdentityM(partMat, 0)
        Matrix.translateM(partMat, 0, 0f, 1.44f, -0.21f)
        Matrix.rotateM(partMat, 0, capeTilt, 1f, 0f, 0f)
        Matrix.multiplyMM(partMat, 0, heroRootMat, 0, partMat, 0)
        drawWorldMesh(heroCapeMesh, partMat)

        // Compute limb swings
        val swingRad = if (!sim.isGrounded) 0.45f else if (isMoving) sin(sim.heroAnimTime) * (if (sim.isSprinting) 0.85f else 0.55f) else 0f
        val swingDeg = swingRad * 180f / PI.toFloat()

        // Left & Right Legs
        Matrix.setIdentityM(partMat, 0)
        Matrix.translateM(partMat, 0, 0.16f, 0.74f, 0f)
        Matrix.rotateM(partMat, 0, swingDeg, 1f, 0f, 0f)
        Matrix.multiplyMM(partMat, 0, heroRootMat, 0, partMat, 0)
        drawWorldMesh(heroLegMesh, partMat)

        Matrix.setIdentityM(partMat, 0)
        Matrix.translateM(partMat, 0, -0.16f, 0.74f, 0f)
        Matrix.rotateM(partMat, 0, -swingDeg, 1f, 0f, 0f)
        Matrix.multiplyMM(partMat, 0, heroRootMat, 0, partMat, 0)
        drawWorldMesh(heroLegMesh, partMat)

        // Right Arm (-X side) + Broadsword
        val rightArmPitch: Float
        val rightArmRoll: Float
        if (sim.comboStage > 0) {
            val t = Math3D.clamp(sim.attackTimer / sim.attackDuration, 0f, 1f)
            when (sim.comboStage) {
                1 -> {
                    rightArmPitch = Math3D.lerp(-105f, -35f, t)
                    rightArmRoll = Math3D.lerp(-55f, 45f, t)
                }
                2 -> {
                    rightArmPitch = Math3D.lerp(-35f, -110f, t)
                    rightArmRoll = Math3D.lerp(45f, -55f, t)
                }
                else -> {
                    rightArmPitch = -85f
                    rightArmRoll = 70f
                }
            }
        } else {
            rightArmPitch = if (!sim.isGrounded) -45f else swingDeg * 0.85f - 18f
            rightArmRoll = 0f
        }

        Matrix.setIdentityM(armMat, 0)
        Matrix.translateM(armMat, 0, -0.44f, 1.40f, 0f)
        Matrix.rotateM(armMat, 0, rightArmPitch, 1f, 0f, 0f)
        Matrix.rotateM(armMat, 0, rightArmRoll, 0f, 0f, 1f)
        Matrix.multiplyMM(armMat, 0, heroRootMat, 0, armMat, 0)
        drawWorldMesh(heroArmMesh, armMat)

        // Broadsword mounted in right hand
        Matrix.setIdentityM(partMat, 0)
        Matrix.translateM(partMat, 0, 0f, -0.54f, 0.08f)
        Matrix.rotateM(partMat, 0, 12f, 1f, 0f, 0f)
        Matrix.multiplyMM(partMat, 0, armMat, 0, partMat, 0)
        GLES30.glUniform3f(worldProg.uEmissive, 0.12f, 0.36f, 0.56f)
        GLES30.glUniform1f(worldProg.uSpecular, 0.75f)
        drawWorldMesh(swordMesh, partMat)
        GLES30.glUniform3f(worldProg.uEmissive, 0f, 0f, 0f)
        GLES30.glUniform1f(worldProg.uSpecular, 0.35f)

        // Left Arm (+X side) + Heater Shield
        val leftArmPitch = Math3D.lerp(
            if (!sim.isGrounded) -45f else -swingDeg * 0.85f,
            -65f,
            sim.guardBlend
        )
        val leftArmYaw = Math3D.lerp(0f, -55f, sim.guardBlend)
        Matrix.setIdentityM(armMat, 0)
        Matrix.translateM(armMat, 0, 0.44f, 1.40f, 0f)
        Matrix.rotateM(armMat, 0, leftArmYaw, 0f, 1f, 0f)
        Matrix.rotateM(armMat, 0, leftArmPitch, 1f, 0f, 0f)
        Matrix.multiplyMM(armMat, 0, heroRootMat, 0, armMat, 0)
        drawWorldMesh(heroArmMesh, armMat)

        Matrix.setIdentityM(partMat, 0)
        Matrix.translateM(partMat, 0, 0.12f, -0.34f, 0.08f)
        Matrix.multiplyMM(partMat, 0, armMat, 0, partMat, 0)
        if (sim.isGuarding) {
            GLES30.glUniform3f(worldProg.uEmissive, 0.10f, 0.35f, 0.55f)
        }
        drawWorldMesh(shieldMesh, partMat)

        GLES30.glUniform1f(worldProg.uFlash, 0f)
        GLES30.glUniform3f(worldProg.uEmissive, 0f, 0f, 0f)
    }

    private fun drawEnemies(sim: WorldSimulation) {
        for (e in sim.enemies) {
            if (e.state == EnemyAiState.DEAD) continue

            val yawDeg = e.rotationY * 180f / PI.toFloat()
            val windupGlow = if (e.state == EnemyAiState.WINDUP) {
                0.45f + 0.35f * sin(sim.elapsedTime * 22f)
            } else {
                0f
            }

            GLES30.glUniform1f(worldProg.uFlash, e.hitFlashTimer * 3.8f)
            GLES30.glUniform3f(worldProg.uEmissive, windupGlow, windupGlow * 0.25f, 0f)

            when (e.archetype) {
                EnemyArchetype.VERDANT_SLIME -> {
                    val bounce = abs(sin(e.animTime))
                    val sy = 0.82f + bounce * 0.32f
                    val sxz = 1.12f - bounce * 0.18f
                    val jumpY = if (e.state == EnemyAiState.ATTACK) 0.45f else bounce * 0.22f
                    Math3D.setTransformMatrix(
                        modelMat,
                        e.position.x, e.position.y + jumpY, e.position.z,
                        ryDeg = yawDeg,
                        sx = sxz, sy = sy, sz = sxz
                    )
                    GLES30.glUniform3f(worldProg.uRimColor, 0.45f, 1.0f, 0.62f)
                    GLES30.glUniform1f(worldProg.uSpecular, 0.72f)
                    drawWorldMesh(slimeMesh, modelMat)
                }
                EnemyArchetype.EMBER_GOBLIN -> {
                    val bob = abs(sin(e.animTime * 1.4f)) * 0.06f
                    Math3D.setTransformMatrix(modelMat, e.position.x, e.position.y + bob, e.position.z, ryDeg = yawDeg)
                    GLES30.glUniform3f(worldProg.uRimColor, 1.0f, 0.52f, 0.25f)
                    GLES30.glUniform1f(worldProg.uSpecular, 0.22f)
                    drawWorldMesh(goblinBodyMesh, modelMat)

                    val clubPitch = when (e.state) {
                        EnemyAiState.WINDUP -> -125f
                        EnemyAiState.ATTACK -> 25f
                        else -> sin(e.animTime * 1.4f) * 28f - 15f
                    }
                    Matrix.setIdentityM(partMat, 0)
                    Matrix.translateM(partMat, 0, -0.38f, 1.15f, 0f)
                    Matrix.rotateM(partMat, 0, clubPitch, 1f, 0f, 0f)
                    Matrix.multiplyMM(partMat, 0, modelMat, 0, partMat, 0)
                    drawWorldMesh(goblinArmMesh, partMat)
                }
                EnemyArchetype.RUNE_GOLEM -> {
                    val stomp = abs(sin(e.animTime * 0.9f)) * 0.08f
                    Math3D.setTransformMatrix(modelMat, e.position.x, e.position.y + stomp, e.position.z, ryDeg = yawDeg)
                    GLES30.glUniform3f(worldProg.uRimColor, 0.35f, 0.85f, 1.0f)
                    GLES30.glUniform1f(worldProg.uSpecular, 0.38f)
                    drawWorldMesh(golemMesh, modelMat)

                    val slamPitch = when (e.state) {
                        EnemyAiState.WINDUP -> -135f
                        EnemyAiState.ATTACK -> 30f
                        else -> sin(e.animTime * 0.9f) * 18f
                    }
                    // Heavy golem arms
                    for (side in floatArrayOf(-0.84f, 0.84f)) {
                        Matrix.setIdentityM(partMat, 0)
                        Matrix.translateM(partMat, 0, side, 1.85f, 0f)
                        Matrix.rotateM(partMat, 0, slamPitch, 1f, 0f, 0f)
                        Matrix.multiplyMM(partMat, 0, modelMat, 0, partMat, 0)
                        drawWorldMesh(goblinArmMesh, partMat)
                    }
                }
            }
        }

        GLES30.glUniform1f(worldProg.uFlash, 0f)
        GLES30.glUniform3f(worldProg.uEmissive, 0f, 0f, 0f)
    }
}
