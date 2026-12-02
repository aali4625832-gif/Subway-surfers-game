package com.example.game

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class MeshBuffer(
    val vertexBuffer: FloatBuffer,
    val vertexCount: Int
) {
    companion object {
        const val FLOATS_PER_VERTEX = 6 // x, y, z, nx, ny, nz
        const val STRIDE_BYTES = FLOATS_PER_VERTEX * 4
    }
}

class MetroShader {
    val programId: Int
    val aPosLoc: Int
    val aNormalLoc: Int
    val uMvpLoc: Int
    val uModelLoc: Int
    val uColorLoc: Int
    val uEmissiveLoc: Int
    val uFogColorLoc: Int
    val uCamPosLoc: Int

    init {
        val vertexSrc = """
            uniform mat4 uMVP;
            uniform mat4 uModel;
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            varying vec3 vNormal;
            varying vec3 vWorldPos;
            void main() {
                vec4 worldPos = uModel * vec4(aPosition, 1.0);
                vWorldPos = worldPos.xyz;
                vNormal = normalize(mat3(uModel) * aNormal);
                gl_Position = uMVP * vec4(aPosition, 1.0);
            }
        """.trimIndent()

        val fragmentSrc = """
            precision mediump float;
            uniform vec3 uColor;
            uniform float uEmissive;
            uniform vec3 uFogColor;
            uniform vec3 uCamPos;
            varying vec3 vNormal;
            varying vec3 vWorldPos;
            void main() {
                vec3 sunDir = normalize(vec3(0.45, 0.85, -0.35));
                vec3 norm = normalize(vNormal);
                float diff = max(dot(norm, sunDir), 0.0);
                float hemi = norm.y * 0.5 + 0.5;
                vec3 skyFill = mix(vec3(0.18, 0.22, 0.36), vec3(0.52, 0.66, 0.92), hemi);
                vec3 lit = uColor * (skyFill * 0.62 + diff * 0.78) + uColor * uEmissive;
                float dist = length(vWorldPos - uCamPos);
                float fogFactor = clamp((dist - 42.0) / 86.0, 0.0, 1.0);
                vec3 finalColor = mix(lit, uFogColor, fogFactor * fogFactor);
                gl_FragColor = vec4(finalColor, 1.0);
            }
        """.trimIndent()

        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertexSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
        programId = GLES20.glCreateProgram().also { prog ->
            GLES20.glAttachShader(prog, vs)
            GLES20.glAttachShader(prog, fs)
            GLES20.glLinkProgram(prog)
        }
        aPosLoc = GLES20.glGetAttribLocation(programId, "aPosition")
        aNormalLoc = GLES20.glGetAttribLocation(programId, "aNormal")
        uMvpLoc = GLES20.glGetUniformLocation(programId, "uMVP")
        uModelLoc = GLES20.glGetUniformLocation(programId, "uModel")
        uColorLoc = GLES20.glGetUniformLocation(programId, "uColor")
        uEmissiveLoc = GLES20.glGetUniformLocation(programId, "uEmissive")
        uFogColorLoc = GLES20.glGetUniformLocation(programId, "uFogColor")
        uCamPosLoc = GLES20.glGetUniformLocation(programId, "uCamPos")
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        return shader
    }
}

object GlMeshLibrary {
    fun createUnitCube(): MeshBuffer {
        // Unit cube centered at (0, 0, 0) from -0.5 to +0.5
        val data = floatArrayOf(
            // Front (+Z)
            -0.5f, -0.5f, 0.5f, 0f, 0f, 1f,
            0.5f, -0.5f, 0.5f, 0f, 0f, 1f,
            0.5f, 0.5f, 0.5f, 0f, 0f, 1f,
            -0.5f, -0.5f, 0.5f, 0f, 0f, 1f,
            0.5f, 0.5f, 0.5f, 0f, 0f, 1f,
            -0.5f, 0.5f, 0.5f, 0f, 0f, 1f,
            // Back (-Z)
            0.5f, -0.5f, -0.5f, 0f, 0f, -1f,
            -0.5f, -0.5f, -0.5f, 0f, 0f, -1f,
            -0.5f, 0.5f, -0.5f, 0f, 0f, -1f,
            0.5f, -0.5f, -0.5f, 0f, 0f, -1f,
            -0.5f, 0.5f, -0.5f, 0f, 0f, -1f,
            0.5f, 0.5f, -0.5f, 0f, 0f, -1f,
            // Left (-X)
            -0.5f, -0.5f, -0.5f, -1f, 0f, 0f,
            -0.5f, -0.5f, 0.5f, -1f, 0f, 0f,
            -0.5f, 0.5f, 0.5f, -1f, 0f, 0f,
            -0.5f, -0.5f, -0.5f, -1f, 0f, 0f,
            -0.5f, 0.5f, 0.5f, -1f, 0f, 0f,
            -0.5f, 0.5f, -0.5f, -1f, 0f, 0f,
            // Right (+X)
            0.5f, -0.5f, 0.5f, 1f, 0f, 0f,
            0.5f, -0.5f, -0.5f, 1f, 0f, 0f,
            0.5f, 0.5f, -0.5f, 1f, 0f, 0f,
            0.5f, -0.5f, 0.5f, 1f, 0f, 0f,
            0.5f, 0.5f, -0.5f, 1f, 0f, 0f,
            0.5f, 0.5f, 0.5f, 1f, 0f, 0f,
            // Top (+Y)
            -0.5f, 0.5f, 0.5f, 0f, 1f, 0f,
            0.5f, 0.5f, 0.5f, 0f, 1f, 0f,
            0.5f, 0.5f, -0.5f, 0f, 1f, 0f,
            -0.5f, 0.5f, 0.5f, 0f, 1f, 0f,
            0.5f, 0.5f, -0.5f, 0f, 1f, 0f,
            -0.5f, 0.5f, -0.5f, 0f, 1f, 0f,
            // Bottom (-Y)
            -0.5f, -0.5f, -0.5f, 0f, -1f, 0f,
            0.5f, -0.5f, -0.5f, 0f, -1f, 0f,
            0.5f, -0.5f, 0.5f, 0f, -1f, 0f,
            -0.5f, -0.5f, -0.5f, 0f, -1f, 0f,
            0.5f, -0.5f, 0.5f, 0f, -1f, 0f,
            -0.5f, -0.5f, 0.5f, 0f, -1f, 0f
        )
        return toMeshBuffer(data)
    }

    fun createCoinDisc(segments: Int = 12): MeshBuffer {
        val verts = ArrayList<Float>(segments * 12 * 6)
        val r = 0.5f
        val halfT = 0.14f
        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val x0 = cos(a0) * r
            val y0 = sin(a0) * r
            val x1 = cos(a1) * r
            val y1 = sin(a1) * r

            // Front face (+Z)
            addTri(verts, 0f, 0f, halfT, x0, y0, halfT, x1, y1, halfT, 0f, 0f, 1f)
            // Back face (-Z)
            addTri(verts, 0f, 0f, -halfT, x1, y1, -halfT, x0, y0, -halfT, 0f, 0f, -1f)
            // Rim
            val nx = cos((a0 + a1) * 0.5f)
            val ny = sin((a0 + a1) * 0.5f)
            addTri(verts, x0, y0, -halfT, x1, y1, -halfT, x1, y1, halfT, nx, ny, 0f)
            addTri(verts, x0, y0, -halfT, x1, y1, halfT, x0, y0, halfT, nx, ny, 0f)
        }
        return toMeshBuffer(verts.toFloatArray())
    }

    fun createRampWedge(): MeshBuffer {
        // Slopes UP from z = -0.5 (y = -0.5) to z = +0.5 (y = +0.5)
        val nSlopeY = 0.7071f
        val nSlopeZ = -0.7071f
        val data = floatArrayOf(
            // Sloped top surface
            -0.5f, -0.5f, -0.5f, 0f, nSlopeY, nSlopeZ,
            0.5f, -0.5f, -0.5f, 0f, nSlopeY, nSlopeZ,
            0.5f, 0.5f, 0.5f, 0f, nSlopeY, nSlopeZ,
            -0.5f, -0.5f, -0.5f, 0f, nSlopeY, nSlopeZ,
            0.5f, 0.5f, 0.5f, 0f, nSlopeY, nSlopeZ,
            -0.5f, 0.5f, 0.5f, 0f, nSlopeY, nSlopeZ,
            // Back vertical face (+Z)
            -0.5f, -0.5f, 0.5f, 0f, 0f, 1f,
            0.5f, -0.5f, 0.5f, 0f, 0f, 1f,
            0.5f, 0.5f, 0.5f, 0f, 0f, 1f,
            -0.5f, -0.5f, 0.5f, 0f, 0f, 1f,
            0.5f, 0.5f, 0.5f, 0f, 0f, 1f,
            -0.5f, 0.5f, 0.5f, 0f, 0f, 1f,
            // Left triangle (-X)
            -0.5f, -0.5f, -0.5f, -1f, 0f, 0f,
            -0.5f, 0.5f, 0.5f, -1f, 0f, 0f,
            -0.5f, -0.5f, 0.5f, -1f, 0f, 0f,
            // Right triangle (+X)
            0.5f, -0.5f, -0.5f, 1f, 0f, 0f,
            0.5f, -0.5f, 0.5f, 1f, 0f, 0f,
            0.5f, 0.5f, 0.5f, 1f, 0f, 0f,
            // Bottom (-Y)
            -0.5f, -0.5f, -0.5f, 0f, -1f, 0f,
            0.5f, -0.5f, 0.5f, 0f, -1f, 0f,
            0.5f, -0.5f, -0.5f, 0f, -1f, 0f,
            -0.5f, -0.5f, -0.5f, 0f, -1f, 0f,
            -0.5f, -0.5f, 0.5f, 0f, -1f, 0f,
            0.5f, -0.5f, 0.5f, 0f, -1f, 0f
        )
        return toMeshBuffer(data)
    }

    private fun addTri(
        list: MutableList<Float>,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        nx: Float, ny: Float, nz: Float
    ) {
        list.add(x1); list.add(y1); list.add(z1); list.add(nx); list.add(ny); list.add(nz)
        list.add(x2); list.add(y2); list.add(z2); list.add(nx); list.add(ny); list.add(nz)
        list.add(x3); list.add(y3); list.add(z3); list.add(nx); list.add(ny); list.add(nz)
    }

    private fun toMeshBuffer(data: FloatArray): MeshBuffer {
        val bb = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder())
        val fb = bb.asFloatBuffer()
        fb.put(data)
        fb.position(0)
        return MeshBuffer(fb, data.size / MeshBuffer.FLOATS_PER_VERTEX)
    }
}
