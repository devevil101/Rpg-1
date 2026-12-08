package com.example.engine

import android.opengl.Matrix
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

data class Vec3(
    var x: Float = 0f,
    var y: Float = 0f,
    var z: Float = 0f
) {
    fun set(nx: Float, ny: Float, nz: Float) {
        x = nx
        y = ny
        z = nz
    }

    fun copyFrom(other: Vec3) {
        x = other.x
        y = other.y
        z = other.z
    }
}

object Math3D {
    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * clamp(t, 0f, 1f)

    fun clamp(value: Float, minVal: Float, maxVal: Float): Float =
        when {
            value < minVal -> minVal
            value > maxVal -> maxVal
            else -> value
        }

    fun lerpAngle(a: Float, b: Float, t: Float): Float {
        var diff = (b - a) % (2f * PI.toFloat())
        if (diff > PI.toFloat()) diff -= 2f * PI.toFloat()
        if (diff < -PI.toFloat()) diff += 2f * PI.toFloat()
        return a + diff * clamp(t, 0f, 1f)
    }

    fun projectWorldToScreen(
        worldX: Float,
        worldY: Float,
        worldZ: Float,
        viewProjMatrix: FloatArray,
        outNormScreen: FloatArray
    ): Boolean {
        val m = viewProjMatrix
        val clipX = m[0] * worldX + m[4] * worldY + m[8] * worldZ + m[12]
        val clipY = m[1] * worldX + m[5] * worldY + m[9] * worldZ + m[13]
        val clipW = m[3] * worldX + m[7] * worldY + m[11] * worldZ + m[15]
        if (clipW <= 0.05f) return false

        val ndcX = clipX / clipW
        val ndcY = clipY / clipW
        if (ndcX < -1.2f || ndcX > 1.2f || ndcY < -1.2f || ndcY > 1.2f) return false

        outNormScreen[0] = (ndcX + 1f) * 0.5f
        outNormScreen[1] = (1f - ndcY) * 0.5f
        return true
    }

    fun setTransformMatrix(
        out: FloatArray,
        tx: Float,
        ty: Float,
        tz: Float,
        rxDeg: Float = 0f,
        ryDeg: Float = 0f,
        rzDeg: Float = 0f,
        sx: Float = 1f,
        sy: Float = 1f,
        sz: Float = 1f
    ) {
        Matrix.setIdentityM(out, 0)
        Matrix.translateM(out, 0, tx, ty, tz)
        if (ryDeg != 0f) Matrix.rotateM(out, 0, ryDeg, 0f, 1f, 0f)
        if (rxDeg != 0f) Matrix.rotateM(out, 0, rxDeg, 1f, 0f, 0f)
        if (rzDeg != 0f) Matrix.rotateM(out, 0, rzDeg, 0f, 0f, 1f)
        if (sx != 1f || sy != 1f || sz != 1f) Matrix.scaleM(out, 0, sx, sy, sz)
    }
}

object Terrain {
    const val WORLD_SIZE = 220f
    const val HALF_WORLD = WORLD_SIZE * 0.5f

    fun getHeight(x: Float, z: Float): Float {
        val distFromCenter = hypot(x, z)
        val flatBlend = Math3D.clamp((distFromCenter - 11f) / 13f, 0f, 1f)

        val h1 = sin(x * 0.038f) * cos(z * 0.038f) * 4.2f
        val h2 = sin(x * 0.095f + 1.2f) * sin(z * 0.085f - 0.6f) * 1.45f
        val h3 = cos((x + z) * 0.16f) * 0.35f

        val edgeDist = max(kotlin.math.abs(x), kotlin.math.abs(z))
        val rim = max(0f, (edgeDist - (HALF_WORLD - 22f)) / 22f)
        val mountain = rim * rim * 17f

        return (h1 + h2 + h3) * flatBlend + mountain
    }

    fun getNormal(x: Float, z: Float, out: Vec3) {
        val eps = 0.6f
        val hL = getHeight(x - eps, z)
        val hR = getHeight(x + eps, z)
        val hD = getHeight(x, z - eps)
        val hU = getHeight(x, z + eps)
        val nx = hL - hR
        val ny = 2f * eps
        val nz = hD - hU
        val len = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.001f)
        out.set(nx / len, ny / len, nz / len)
    }
}
