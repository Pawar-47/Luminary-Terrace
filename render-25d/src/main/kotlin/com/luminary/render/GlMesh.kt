package com.luminary.render

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

internal class Mesh private constructor(
    private val vbo: Int,
    private val vertexCount: Int
) {
    fun draw() {
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, STRIDE, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, STRIDE, NORMAL_OFFSET)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, vertexCount)
    }

    fun release() {
        GLES30.glDeleteBuffers(1, intArrayOf(vbo), 0)
    }

    companion object {
        private const val STRIDE = 24
        private const val NORMAL_OFFSET = 12

        fun create(vertices: FloatArray): Mesh {
            val ids = IntArray(1)
            GLES30.glGenBuffers(1, ids, 0)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, ids[0])
            val buffer = ByteBuffer.allocateDirect(vertices.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply {
                    put(vertices)
                    position(0)
                }
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertices.size * 4, buffer, GLES30.GL_STATIC_DRAW)
            return Mesh(ids[0], vertices.size / 6)
        }
    }
}

internal class DynamicPosUvMesh {
    private val vbo: Int
    private var vertexCount: Int = 0

    init {
        val ids = IntArray(1)
        GLES30.glGenBuffers(1, ids, 0)
        vbo = ids[0]
    }

    fun upload(vertices: FloatArray) {
        vertexCount = vertices.size / 5
        if (vertexCount == 0) return
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        val buffer = ByteBuffer.allocateDirect(vertices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(vertices)
                position(0)
            }
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertices.size * 4, buffer, GLES30.GL_DYNAMIC_DRAW)
    }

    fun draw() {
        if (vertexCount == 0) return
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, STRIDE, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, STRIDE, UV_OFFSET)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, vertexCount)
    }

    fun release() {
        GLES30.glDeleteBuffers(1, intArrayOf(vbo), 0)
    }

    private companion object {
        private const val STRIDE = 20
        private const val UV_OFFSET = 12
    }
}

internal object Geometry {

    fun cube(): FloatArray {
        val out = ArrayList<Float>(216)
        face(
            out,
            floatArrayOf(-0.5f, 0.5f, -0.5f),
            floatArrayOf(0.5f, 0.5f, -0.5f),
            floatArrayOf(0.5f, 0.5f, 0.5f),
            floatArrayOf(-0.5f, 0.5f, 0.5f),
            floatArrayOf(0f, 1f, 0f)
        )
        face(
            out,
            floatArrayOf(-0.5f, -0.5f, -0.5f),
            floatArrayOf(-0.5f, -0.5f, 0.5f),
            floatArrayOf(0.5f, -0.5f, 0.5f),
            floatArrayOf(0.5f, -0.5f, -0.5f),
            floatArrayOf(0f, -1f, 0f)
        )
        face(
            out,
            floatArrayOf(-0.5f, -0.5f, 0.5f),
            floatArrayOf(-0.5f, 0.5f, 0.5f),
            floatArrayOf(0.5f, 0.5f, 0.5f),
            floatArrayOf(0.5f, -0.5f, 0.5f),
            floatArrayOf(0f, 0f, 1f)
        )
        face(
            out,
            floatArrayOf(0.5f, -0.5f, -0.5f),
            floatArrayOf(0.5f, 0.5f, -0.5f),
            floatArrayOf(-0.5f, 0.5f, -0.5f),
            floatArrayOf(-0.5f, -0.5f, -0.5f),
            floatArrayOf(0f, 0f, -1f)
        )
        face(
            out,
            floatArrayOf(0.5f, -0.5f, 0.5f),
            floatArrayOf(0.5f, 0.5f, 0.5f),
            floatArrayOf(0.5f, 0.5f, -0.5f),
            floatArrayOf(0.5f, -0.5f, -0.5f),
            floatArrayOf(1f, 0f, 0f)
        )
        face(
            out,
            floatArrayOf(-0.5f, -0.5f, -0.5f),
            floatArrayOf(-0.5f, 0.5f, -0.5f),
            floatArrayOf(-0.5f, 0.5f, 0.5f),
            floatArrayOf(-0.5f, -0.5f, 0.5f),
            floatArrayOf(-1f, 0f, 0f)
        )
        return out.toFloatArray()
    }

    fun octahedron(): FloatArray {
        val out = ArrayList<Float>(144)
        val top = floatArrayOf(0f, 1f, 0f)
        val bottom = floatArrayOf(0f, -1f, 0f)
        val ring = arrayOf(
            floatArrayOf(1f, 0f, 0f),
            floatArrayOf(0f, 0f, 1f),
            floatArrayOf(-1f, 0f, 0f),
            floatArrayOf(0f, 0f, -1f)
        )
        for (i in ring.indices) {
            val a = ring[i]
            val b = ring[(i + 1) % ring.size]
            triangle(out, top, a, b)
            triangle(out, bottom, b, a)
        }
        return out.toFloatArray()
    }

    private fun face(
        out: MutableList<Float>,
        a: FloatArray,
        b: FloatArray,
        c: FloatArray,
        d: FloatArray,
        normal: FloatArray
    ) {
        vertex(out, a, normal)
        vertex(out, b, normal)
        vertex(out, c, normal)
        vertex(out, a, normal)
        vertex(out, c, normal)
        vertex(out, d, normal)
    }

    private fun triangle(out: MutableList<Float>, a: FloatArray, b: FloatArray, c: FloatArray) {
        val ux = b[0] - a[0]
        val uy = b[1] - a[1]
        val uz = b[2] - a[2]
        val vx = c[0] - a[0]
        val vy = c[1] - a[1]
        val vz = c[2] - a[2]
        val nx = uy * vz - uz * vy
        val ny = uz * vx - ux * vz
        val nz = ux * vy - uy * vx
        val length = sqrt(nx * nx + ny * ny + nz * nz)
        val normal = if (length < 1e-6f) {
            floatArrayOf(0f, 1f, 0f)
        } else {
            floatArrayOf(nx / length, ny / length, nz / length)
        }
        vertex(out, a, normal)
        vertex(out, b, normal)
        vertex(out, c, normal)
    }

    private fun vertex(out: MutableList<Float>, position: FloatArray, normal: FloatArray) {
        out.add(position[0])
        out.add(position[1])
        out.add(position[2])
        out.add(normal[0])
        out.add(normal[1])
        out.add(normal[2])
    }
}
