package com.example.engine

import android.opengl.GLES30
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object GlShaders {
    private const val WORLD_VERTEX_SHADER = """#version 300 es
        layout(location = 0) in vec3 aPosition;
        layout(location = 1) in vec3 aNormal;
        layout(location = 2) in vec3 aColor;

        uniform mat4 uViewProj;
        uniform mat4 uModel;

        out vec3 vWorldPos;
        out vec3 vNormal;
        out vec3 vColor;

        void main() {
            vec4 worldPos = uModel * vec4(aPosition, 1.0);
            vWorldPos = worldPos.xyz;
            vNormal = normalize(mat3(uModel) * aNormal);
            vColor = aColor;
            gl_Position = uViewProj * worldPos;
        }
    """

    private const val WORLD_FRAGMENT_SHADER = """#version 300 es
        precision mediump float;

        in vec3 vWorldPos;
        in vec3 vNormal;
        in vec3 vColor;

        uniform vec3 uCameraPos;
        uniform vec3 uSunDir;
        uniform vec3 uTint;
        uniform vec3 uEmissive;
        uniform vec3 uRimColor;
        uniform float uFlash;
        uniform float uSpecular;
        uniform float uAlpha;

        out vec4 fragColor;

        void main() {
            vec3 N = normalize(vNormal);
            vec3 L = normalize(uSunDir);
            vec3 V = normalize(uCameraPos - vWorldPos);

            // Stylized soft-stepped diffuse + hemisphere fill
            float ndl = dot(N, L);
            float sunFactor = smoothstep(-0.18, 0.72, ndl);
            vec3 skyAmb = vec3(0.42, 0.58, 0.78);
            vec3 groundAmb = vec3(0.18, 0.24, 0.14);
            vec3 hemi = mix(groundAmb, skyAmb, N.y * 0.5 + 0.5) * 0.62;
            vec3 sunLight = vec3(1.05, 0.98, 0.86) * sunFactor * 0.82;

            // Specular highlight
            vec3 H = normalize(L + V);
            float spec = pow(max(dot(N, H), 0.0), 28.0) * uSpecular;

            // Stylized rim light for crisp 3D silhouette separation
            float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0) * 0.42;

            vec3 baseColor = vColor * uTint;
            vec3 litColor = baseColor * (hemi + sunLight) + vec3(spec) + uRimColor * rim + uEmissive;
            litColor = mix(litColor, vec3(1.0, 0.96, 0.88), uFlash);

            // Atmospheric sky fog
            float dist = length(uCameraPos - vWorldPos);
            float fogFactor = clamp(1.0 - exp(-pow(dist * 0.0085, 2.0)), 0.0, 0.92);
            vec3 fogColor = vec3(0.54, 0.77, 0.96);
            vec3 finalRgb = mix(litColor, fogColor, fogFactor);

            fragColor = vec4(finalRgb, uAlpha);
        }
    """

    private const val UNLIT_VERTEX_SHADER = """#version 300 es
        layout(location = 0) in vec3 aPosition;
        layout(location = 1) in vec3 aNormal;
        layout(location = 2) in vec3 aColor;

        uniform mat4 uViewProj;
        uniform mat4 uModel;

        out vec3 vColor;

        void main() {
            vColor = aColor;
            gl_Position = uViewProj * uModel * vec4(aPosition, 1.0);
        }
    """

    private const val UNLIT_FRAGMENT_SHADER = """#version 300 es
        precision mediump float;
        in vec3 vColor;
        uniform vec3 uTint;
        uniform float uAlpha;
        out vec4 fragColor;

        void main() {
            fragColor = vec4(vColor * uTint, uAlpha);
        }
    """

    class WorldProgram {
        val programId: Int = linkProgram(WORLD_VERTEX_SHADER, WORLD_FRAGMENT_SHADER)
        val uViewProj = GLES30.glGetUniformLocation(programId, "uViewProj")
        val uModel = GLES30.glGetUniformLocation(programId, "uModel")
        val uCameraPos = GLES30.glGetUniformLocation(programId, "uCameraPos")
        val uSunDir = GLES30.glGetUniformLocation(programId, "uSunDir")
        val uTint = GLES30.glGetUniformLocation(programId, "uTint")
        val uEmissive = GLES30.glGetUniformLocation(programId, "uEmissive")
        val uRimColor = GLES30.glGetUniformLocation(programId, "uRimColor")
        val uFlash = GLES30.glGetUniformLocation(programId, "uFlash")
        val uSpecular = GLES30.glGetUniformLocation(programId, "uSpecular")
        val uAlpha = GLES30.glGetUniformLocation(programId, "uAlpha")
    }

    class UnlitProgram {
        val programId: Int = linkProgram(UNLIT_VERTEX_SHADER, UNLIT_FRAGMENT_SHADER)
        val uViewProj = GLES30.glGetUniformLocation(programId, "uViewProj")
        val uModel = GLES30.glGetUniformLocation(programId, "uModel")
        val uTint = GLES30.glGetUniformLocation(programId, "uTint")
        val uAlpha = GLES30.glGetUniformLocation(programId, "uAlpha")
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            Log.e("GlShaders", "Shader compile error: ${GLES30.glGetShaderInfoLog(shader)}")
            GLES30.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    private fun linkProgram(vsSrc: String, fsSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vsSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fsSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        val linked = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, linked, 0)
        if (linked[0] == 0) {
            Log.e("GlShaders", "Program link error: ${GLES30.glGetProgramInfoLog(prog)}")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }
}

class GlMesh(vertices: FloatArray) {
    val vertexCount: Int = vertices.size / 9
    private val vaoId: Int
    private val vboId: Int

    init {
        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        vaoId = vaos[0]
        vboId = vbos[0]

        val buffer: FloatBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(vertices)
        buffer.position(0)

        GLES30.glBindVertexArray(vaoId)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertices.size * 4, buffer, GLES30.GL_STATIC_DRAW)

        val strideBytes = 9 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, strideBytes, 0)

        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, strideBytes, 3 * 4)

        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, strideBytes, 6 * 4)

        GLES30.glBindVertexArray(0)
    }

    fun draw() {
        GLES30.glBindVertexArray(vaoId)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, vertexCount)
    }
}

object MeshBuilder {
    private class VertexCollector {
        private val data = ArrayList<Float>(1024)

        fun addVertex(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, r: Float, g: Float, b: Float) {
            data.add(x); data.add(y); data.add(z)
            data.add(nx); data.add(ny); data.add(nz)
            data.add(r); data.add(g); data.add(b)
        }

        fun addTri(
            x1: Float, y1: Float, z1: Float, r1: Float, g1: Float, b1: Float,
            x2: Float, y2: Float, z2: Float, r2: Float, g2: Float, b2: Float,
            x3: Float, y3: Float, z3: Float, r3: Float, g3: Float, b3: Float
        ) {
            val ux = x2 - x1; val uy = y2 - y1; val uz = z2 - z1
            val vx = x3 - x1; val vy = y3 - y1; val vz = z3 - z1
            var nx = uy * vz - uz * vy
            var ny = uz * vx - ux * vz
            var nz = ux * vy - uy * vx
            val len = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
            nx /= len; ny /= len; nz /= len
            addVertex(x1, y1, z1, nx, ny, nz, r1, g1, b1)
            addVertex(x2, y2, z2, nx, ny, nz, r2, g2, b2)
            addVertex(x3, y3, z3, nx, ny, nz, r3, g3, b3)
        }

        fun addBox(
            cx: Float, cy: Float, cz: Float,
            w: Float, h: Float, d: Float,
            r: Float, g: Float, b: Float
        ) {
            val hx = w * 0.5f; val hy = h * 0.5f; val hz = d * 0.5f
            val x0 = cx - hx; val x1 = cx + hx
            val y0 = cy - hy; val y1 = cy + hy
            val z0 = cz - hz; val z1 = cz + hz

            // Front (+Z)
            addQuad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0f, 0f, 1f, r, g, b)
            // Back (-Z)
            addQuad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0f, 0f, -1f, r, g, b)
            // Right (+X)
            addQuad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1f, 0f, 0f, r, g, b)
            // Left (-X)
            addQuad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1f, 0f, 0f, r, g, b)
            // Top (+Y)
            addQuad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0f, 1f, 0f, r, g, b)
            // Bottom (-Y)
            addQuad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0f, -1f, 0f, r, g, b)
        }

        fun addQuad(
            x1: Float, y1: Float, z1: Float,
            x2: Float, y2: Float, z2: Float,
            x3: Float, y3: Float, z3: Float,
            x4: Float, y4: Float, z4: Float,
            nx: Float, ny: Float, nz: Float,
            r: Float, g: Float, b: Float
        ) {
            addVertex(x1, y1, z1, nx, ny, nz, r, g, b)
            addVertex(x2, y2, z2, nx, ny, nz, r, g, b)
            addVertex(x3, y3, z3, nx, ny, nz, r, g, b)
            addVertex(x1, y1, z1, nx, ny, nz, r, g, b)
            addVertex(x3, y3, z3, nx, ny, nz, r, g, b)
            addVertex(x4, y4, z4, nx, ny, nz, r, g, b)
        }

        fun addCone(
            cx: Float, baseY: Float, cz: Float,
            radiusBottom: Float, radiusTop: Float, height: Float,
            segments: Int, r: Float, g: Float, b: Float
        ) {
            val topY = baseY + height
            for (i in 0 until segments) {
                val a0 = (i.toFloat() / segments) * 2f * PI.toFloat()
                val a1 = ((i + 1).toFloat() / segments) * 2f * PI.toFloat()
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)

                val bx0 = cx + c0 * radiusBottom; val bz0 = cz + s0 * radiusBottom
                val bx1 = cx + c1 * radiusBottom; val bz1 = cz + s1 * radiusBottom
                val tx0 = cx + c0 * radiusTop; val tz0 = cz + s0 * radiusTop
                val tx1 = cx + c1 * radiusTop; val tz1 = cz + s1 * radiusTop

                if (radiusTop <= 0.001f) {
                    addTri(bx0, baseY, bz0, r, g, b, cx, topY, cz, r, g, b, bx1, baseY, bz1, r, g, b)
                } else {
                    addTri(bx0, baseY, bz0, r, g, b, tx0, topY, tz0, r, g, b, tx1, topY, tz1, r, g, b)
                    addTri(bx0, baseY, bz0, r, g, b, tx1, topY, tz1, r, g, b, bx1, baseY, bz1, r, g, b)
                    addTri(cx, topY, cz, r, g, b, tx1, topY, tz1, r, g, b, tx0, topY, tz0, r, g, b)
                }
            }
        }

        fun addSphere(
            cx: Float, cy: Float, cz: Float,
            rx: Float, ry: Float, rz: Float,
            rings: Int, sectors: Int,
            r: Float, g: Float, b: Float
        ) {
            for (ring in 0 until rings) {
                val phi0 = PI.toFloat() * ring / rings - PI.toFloat() * 0.5f
                val phi1 = PI.toFloat() * (ring + 1) / rings - PI.toFloat() * 0.5f
                for (sec in 0 until sectors) {
                    val th0 = 2f * PI.toFloat() * sec / sectors
                    val th1 = 2f * PI.toFloat() * (sec + 1) / sectors

                    val p1 = spherePt(cx, cy, cz, rx, ry, rz, phi0, th0)
                    val p2 = spherePt(cx, cy, cz, rx, ry, rz, phi0, th1)
                    val p3 = spherePt(cx, cy, cz, rx, ry, rz, phi1, th1)
                    val p4 = spherePt(cx, cy, cz, rx, ry, rz, phi1, th0)

                    addVertex(p1[0], p1[1], p1[2], p1[3], p1[4], p1[5], r, g, b)
                    addVertex(p2[0], p2[1], p2[2], p2[3], p2[4], p2[5], r, g, b)
                    addVertex(p3[0], p3[1], p3[2], p3[3], p3[4], p3[5], r, g, b)

                    addVertex(p1[0], p1[1], p1[2], p1[3], p1[4], p1[5], r, g, b)
                    addVertex(p3[0], p3[1], p3[2], p3[3], p3[4], p3[5], r, g, b)
                    addVertex(p4[0], p4[1], p4[2], p4[3], p4[4], p4[5], r, g, b)
                }
            }
        }

        private fun spherePt(
            cx: Float, cy: Float, cz: Float,
            rx: Float, ry: Float, rz: Float,
            phi: Float, theta: Float
        ): FloatArray {
            val nx = cos(phi) * cos(theta)
            val ny = sin(phi)
            val nz = cos(phi) * sin(theta)
            return floatArrayOf(cx + nx * rx, cy + ny * ry, cz + nz * rz, nx, ny, nz)
        }

        fun build(): GlMesh = GlMesh(data.toFloatArray())
    }

    fun buildTerrainMesh(): GlMesh {
        val vc = VertexCollector()
        val segs = 96
        val size = Terrain.WORLD_SIZE
        val half = size * 0.5f
        val step = size / segs

        val n00 = Vec3(); val n10 = Vec3(); val n11 = Vec3(); val n01 = Vec3()
        val c00 = FloatArray(3); val c10 = FloatArray(3); val c11 = FloatArray(3); val c01 = FloatArray(3)

        for (iz in 0 until segs) {
            val z0 = -half + iz * step
            val z1 = z0 + step
            for (ix in 0 until segs) {
                val x0 = -half + ix * step
                val x1 = x0 + step

                val y00 = Terrain.getHeight(x0, z0)
                val y10 = Terrain.getHeight(x1, z0)
                val y11 = Terrain.getHeight(x1, z1)
                val y01 = Terrain.getHeight(x0, z1)

                Terrain.getNormal(x0, z0, n00)
                Terrain.getNormal(x1, z0, n10)
                Terrain.getNormal(x1, z1, n11)
                Terrain.getNormal(x0, z1, n01)

                terrainColor(y00, n00.y, c00)
                terrainColor(y10, n10.y, c10)
                terrainColor(y11, n11.y, c11)
                terrainColor(y01, n01.y, c01)

                vc.addVertex(x0, y00, z0, n00.x, n00.y, n00.z, c00[0], c00[1], c00[2])
                vc.addVertex(x0, y01, z1, n01.x, n01.y, n01.z, c01[0], c01[1], c01[2])
                vc.addVertex(x1, y11, z1, n11.x, n11.y, n11.z, c11[0], c11[1], c11[2])

                vc.addVertex(x0, y00, z0, n00.x, n00.y, n00.z, c00[0], c00[1], c00[2])
                vc.addVertex(x1, y11, z1, n11.x, n11.y, n11.z, c11[0], c11[1], c11[2])
                vc.addVertex(x1, y10, z0, n10.x, n10.y, n10.z, c10[0], c10[1], c10[2])
            }
        }
        return vc.build()
    }

    private fun terrainColor(y: Float, ny: Float, out: FloatArray) {
        // Low emerald -> bright meadow -> slate rock -> alpine snow
        val r: Float; val g: Float; val b: Float
        if (ny < 0.72f || y > 5.5f) {
            if (y > 9.5f) {
                val t = Math3D.clamp((y - 9.5f) / 6f, 0f, 1f)
                r = Math3D.lerp(0.42f, 0.89f, t)
                g = Math3D.lerp(0.47f, 0.92f, t)
                b = Math3D.lerp(0.55f, 0.96f, t)
            } else {
                val t = Math3D.clamp((y - 2.5f) / 4f, 0f, 1f)
                r = Math3D.lerp(0.36f, 0.42f, t)
                g = Math3D.lerp(0.58f, 0.47f, t)
                b = Math3D.lerp(0.12f, 0.55f, t)
            }
        } else {
            val t = Math3D.clamp((y + 2f) / 6f, 0f, 1f)
            r = Math3D.lerp(0.24f, 0.40f, t)
            g = Math3D.lerp(0.49f, 0.66f, t)
            b = Math3D.lerp(0.08f, 0.10f, t)
        }
        out[0] = r; out[1] = g; out[2] = b
    }

    fun buildBoxMesh(w: Float, h: Float, d: Float, r: Float, g: Float, b: Float, cy: Float = 0f): GlMesh {
        val vc = VertexCollector()
        vc.addBox(0f, cy, 0f, w, h, d, r, g, b)
        return vc.build()
    }

    fun buildHeroTorso(): GlMesh {
        val vc = VertexCollector()
        // Royal cobalt tunic
        vc.addBox(0f, 1.12f, 0f, 0.62f, 0.72f, 0.36f, 0.12f, 0.33f, 0.85f)
        // Gold chest crest
        vc.addBox(0f, 1.24f, 0.19f, 0.28f, 0.24f, 0.05f, 0.96f, 0.72f, 0.18f)
        // Leather belt + buckle
        vc.addBox(0f, 0.82f, 0f, 0.66f, 0.13f, 0.40f, 0.45f, 0.22f, 0.08f)
        vc.addBox(0f, 0.82f, 0.21f, 0.14f, 0.12f, 0.04f, 0.96f, 0.75f, 0.22f)
        // Shoulder pauldrons
        vc.addBox(0.38f, 1.44f, 0f, 0.22f, 0.16f, 0.32f, 0.38f, 0.45f, 0.56f)
        vc.addBox(-0.38f, 1.44f, 0f, 0.22f, 0.16f, 0.32f, 0.38f, 0.45f, 0.56f)
        return vc.build()
    }

    fun buildHeroHead(): GlMesh {
        val vc = VertexCollector()
        // Skin head
        vc.addBox(0f, 0f, 0f, 0.42f, 0.42f, 0.42f, 0.95f, 0.76f, 0.50f)
        // Chestnut hair & crown
        vc.addBox(0f, 0.18f, -0.02f, 0.46f, 0.16f, 0.46f, 0.28f, 0.11f, 0.03f)
        vc.addBox(0f, 0.04f, -0.20f, 0.44f, 0.30f, 0.08f, 0.28f, 0.11f, 0.03f)
        // Eyes (+Z is forward)
        vc.addBox(0.10f, 0.02f, 0.215f, 0.06f, 0.07f, 0.03f, 0.08f, 0.12f, 0.22f)
        vc.addBox(-0.10f, 0.02f, 0.215f, 0.06f, 0.07f, 0.03f, 0.08f, 0.12f, 0.22f)
        return vc.build()
    }

    fun buildHeroLimb(w: Float, len: Float, d: Float, isArm: Boolean): GlMesh {
        val vc = VertexCollector()
        // Upper armor + lower glove/boot accent
        vc.addBox(0f, -len * 0.32f, 0f, w, len * 0.64f, d, 0.24f, 0.30f, 0.40f)
        val accentR = if (isArm) 0.42f else 0.36f
        val accentG = if (isArm) 0.22f else 0.20f
        val accentB = if (isArm) 0.10f else 0.10f
        vc.addBox(0f, -len * 0.80f, 0f, w * 1.04f, len * 0.36f, d * 1.06f, accentR, accentG, accentB)
        return vc.build()
    }

    fun buildHeroCape(): GlMesh {
        val vc = VertexCollector()
        // Crimson cape hanging downward from shoulder anchor (0,0,0)
        vc.addBox(0f, -0.45f, 0f, 0.56f, 0.90f, 0.04f, 0.78f, 0.12f, 0.15f)
        vc.addBox(0f, -0.87f, 0f, 0.56f, 0.08f, 0.05f, 0.95f, 0.72f, 0.18f)
        return vc.build()
    }

    fun buildBroadsword(): GlMesh {
        val vc = VertexCollector()
        // Grip + pommel + crossguard
        vc.addBox(0f, 0f, 0.08f, 0.06f, 0.06f, 0.26f, 0.42f, 0.20f, 0.08f)
        vc.addBox(0f, 0f, -0.06f, 0.10f, 0.10f, 0.08f, 0.96f, 0.74f, 0.18f)
        vc.addBox(0f, 0f, 0.22f, 0.34f, 0.08f, 0.08f, 0.96f, 0.74f, 0.18f)
        // Glowing runic blade extending forward (+Z)
        vc.addBox(0f, 0f, 0.74f, 0.09f, 0.03f, 0.98f, 0.76f, 0.89f, 0.99f)
        vc.addBox(0f, 0f, 0.72f, 0.04f, 0.045f, 0.78f, 0.22f, 0.78f, 0.98f)
        return vc.build()
    }

    fun buildHeaterShield(): GlMesh {
        val vc = VertexCollector()
        // Royal blue shield face + gold rim + cyan crystal core
        vc.addBox(0f, 0f, 0f, 0.10f, 0.64f, 0.50f, 0.12f, 0.30f, 0.78f)
        vc.addBox(0.02f, 0.30f, 0f, 0.11f, 0.07f, 0.52f, 0.95f, 0.72f, 0.18f)
        vc.addBox(0.02f, -0.30f, 0f, 0.11f, 0.07f, 0.44f, 0.95f, 0.72f, 0.18f)
        vc.addBox(0.05f, 0f, 0f, 0.06f, 0.20f, 0.16f, 0.22f, 0.82f, 0.98f)
        return vc.build()
    }

    fun buildPineTree(): GlMesh {
        val vc = VertexCollector()
        vc.addCone(0f, 0f, 0f, 0.34f, 0.20f, 2.1f, 7, 0.44f, 0.22f, 0.08f)
        vc.addCone(0f, 1.5f, 0f, 1.65f, 0.0f, 2.6f, 7, 0.09f, 0.50f, 0.22f)
        vc.addCone(0f, 2.9f, 0f, 1.25f, 0.0f, 2.2f, 7, 0.12f, 0.58f, 0.26f)
        return vc.build()
    }

    fun buildBoulder(): GlMesh {
        val vc = VertexCollector()
        vc.addSphere(0f, 0.45f, 0f, 1.15f, 0.85f, 1.0f, 4, 6, 0.42f, 0.48f, 0.56f)
        vc.addSphere(0f, 0.82f, 0f, 0.75f, 0.35f, 0.65f, 3, 6, 0.28f, 0.56f, 0.18f)
        return vc.build()
    }

    fun buildShrineBase(): GlMesh {
        val vc = VertexCollector()
        vc.addCone(0f, 0f, 0f, 7.0f, 6.6f, 0.35f, 18, 0.56f, 0.62f, 0.70f)
        vc.addCone(0f, 0.35f, 0f, 4.4f, 4.2f, 0.22f, 18, 0.45f, 0.52f, 0.62f)
        vc.addCone(0f, 0.57f, 0f, 1.6f, 1.4f, 0.30f, 8, 0.22f, 0.75f, 0.96f)
        return vc.build()
    }

    fun buildCrystal(): GlMesh {
        val vc = VertexCollector()
        vc.addCone(0f, 0f, 0f, 0.65f, 0f, 1.15f, 6, 0.22f, 0.82f, 0.99f)
        vc.addCone(0f, 0f, 0f, 0.65f, 0f, -0.95f, 6, 0.08f, 0.62f, 0.92f)
        return vc.build()
    }

    fun buildCloudPuff(): GlMesh {
        val vc = VertexCollector()
        vc.addSphere(0f, 0f, 0f, 3.2f, 1.4f, 2.4f, 4, 7, 0.96f, 0.98f, 1.0f)
        vc.addSphere(2.4f, 0.2f, 0.4f, 2.2f, 1.1f, 1.8f, 4, 6, 0.95f, 0.97f, 1.0f)
        vc.addSphere(-2.3f, -0.1f, -0.3f, 2.0f, 1.0f, 1.7f, 4, 6, 0.94f, 0.96f, 0.99f)
        return vc.build()
    }

    fun buildSlime(): GlMesh {
        val vc = VertexCollector()
        vc.addSphere(0f, 0.45f, 0f, 0.72f, 0.58f, 0.72f, 6, 10, 0.16f, 0.82f, 0.36f)
        vc.addSphere(0f, 0.42f, 0f, 0.42f, 0.34f, 0.42f, 4, 8, 0.45f, 0.96f, 0.62f)
        vc.addBox(0.22f, 0.58f, 0.58f, 0.12f, 0.16f, 0.08f, 0.08f, 0.10f, 0.14f)
        vc.addBox(-0.22f, 0.58f, 0.58f, 0.12f, 0.16f, 0.08f, 0.08f, 0.10f, 0.14f)
        return vc.build()
    }

    fun buildGoblinBody(): GlMesh {
        val vc = VertexCollector()
        // Torso & leather vest
        vc.addBox(0f, 0.95f, 0f, 0.56f, 0.62f, 0.34f, 0.85f, 0.32f, 0.14f)
        vc.addBox(0f, 0.95f, 0.02f, 0.60f, 0.42f, 0.36f, 0.38f, 0.20f, 0.10f)
        // Head + pointed ears + glowing eyes
        vc.addBox(0f, 1.48f, 0f, 0.42f, 0.38f, 0.38f, 0.42f, 0.74f, 0.24f)
        vc.addBox(0.32f, 1.52f, 0f, 0.22f, 0.10f, 0.10f, 0.42f, 0.74f, 0.24f)
        vc.addBox(-0.32f, 1.52f, 0f, 0.22f, 0.10f, 0.10f, 0.42f, 0.74f, 0.24f)
        vc.addBox(0.10f, 1.50f, 0.20f, 0.07f, 0.07f, 0.04f, 0.99f, 0.82f, 0.18f)
        vc.addBox(-0.10f, 1.50f, 0.20f, 0.07f, 0.07f, 0.04f, 0.99f, 0.82f, 0.18f)
        return vc.build()
    }

    fun buildGoblinClubArm(): GlMesh {
        val vc = VertexCollector()
        vc.addBox(0f, -0.24f, 0f, 0.18f, 0.52f, 0.18f, 0.42f, 0.74f, 0.24f)
        vc.addBox(0f, -0.52f, 0.32f, 0.16f, 0.16f, 0.75f, 0.46f, 0.26f, 0.12f)
        vc.addBox(0f, -0.52f, 0.68f, 0.24f, 0.24f, 0.28f, 0.32f, 0.36f, 0.42f)
        return vc.build()
    }

    fun buildRuneGolem(): GlMesh {
        val vc = VertexCollector()
        // Massive stone torso + glowing core
        vc.addBox(0f, 1.45f, 0f, 1.25f, 1.20f, 0.78f, 0.34f, 0.40f, 0.50f)
        vc.addBox(0f, 1.50f, 0.40f, 0.36f, 0.36f, 0.08f, 0.22f, 0.84f, 0.99f)
        // Golem head + visor
        vc.addBox(0f, 2.32f, 0f, 0.62f, 0.52f, 0.56f, 0.38f, 0.45f, 0.55f)
        vc.addBox(0f, 2.34f, 0.29f, 0.40f, 0.10f, 0.05f, 0.98f, 0.36f, 0.24f)
        // Heavy legs
        vc.addBox(0.36f, 0.45f, 0f, 0.40f, 0.90f, 0.44f, 0.28f, 0.33f, 0.42f)
        vc.addBox(-0.36f, 0.45f, 0f, 0.40f, 0.90f, 0.44f, 0.28f, 0.33f, 0.42f)
        return vc.build()
    }

    fun buildShadowDisk(): GlMesh {
        val vc = VertexCollector()
        val segs = 14
        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segs) * 2f * PI.toFloat()
            vc.addVertex(0f, 0f, 0f, 0f, 1f, 0f, 0.04f, 0.07f, 0.12f)
            vc.addVertex(cos(a1), 0f, sin(a1), 0f, 1f, 0f, 0.04f, 0.07f, 0.12f)
            vc.addVertex(cos(a0), 0f, sin(a0), 0f, 1f, 0f, 0.04f, 0.07f, 0.12f)
        }
        return vc.build()
    }

    fun buildSlashArc(): GlMesh {
        val vc = VertexCollector()
        val segs = 12
        val innerR = 1.25f
        val outerR = 2.45f
        val startAngle = -1.15f
        val endAngle = 1.15f
        for (i in 0 until segs) {
            val t0 = i.toFloat() / segs
            val t1 = (i + 1).toFloat() / segs
            val a0 = Math3D.lerp(startAngle, endAngle, t0)
            val a1 = Math3D.lerp(startAngle, endAngle, t1)

            val ix0 = sin(a0) * innerR; val iz0 = cos(a0) * innerR
            val ox0 = sin(a0) * outerR; val oz0 = cos(a0) * outerR
            val ix1 = sin(a1) * innerR; val iz1 = cos(a1) * innerR
            val ox1 = sin(a1) * outerR; val oz1 = cos(a1) * outerR

            vc.addVertex(ix0, 0f, iz0, 0f, 1f, 0f, 0.45f, 0.90f, 1.0f)
            vc.addVertex(ox0, 0f, oz0, 0f, 1f, 0f, 0.96f, 0.99f, 1.0f)
            vc.addVertex(ox1, 0f, oz1, 0f, 1f, 0f, 0.96f, 0.99f, 1.0f)

            vc.addVertex(ix0, 0f, iz0, 0f, 1f, 0f, 0.45f, 0.90f, 1.0f)
            vc.addVertex(ox1, 0f, oz1, 0f, 1f, 0f, 0.96f, 0.99f, 1.0f)
            vc.addVertex(ix1, 0f, iz1, 0f, 1f, 0f, 0.45f, 0.90f, 1.0f)
        }
        return vc.build()
    }
}
