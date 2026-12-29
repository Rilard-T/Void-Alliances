package com.voidalliances.app.render

import android.opengl.GLES30
import android.opengl.Matrix
import android.util.Log
import com.voidalliances.app.debug.DevLog

/** Shader program (vertex+fragment) cached with uniform/attribute locations. */
class GlProgram(
    private val vertexSource: String,
    private val fragmentSource: String,
) {
    private var program: Int = 0
    private val uniformLocations = mutableMapOf<String, Int>()
    private val attribLocations = mutableMapOf<String, Int>()

    init {
        program = createProgram(vertexSource, fragmentSource)
        if (program == 0) {
            throw RuntimeException("Failed to create GL shader program")
        }
    }

    fun use() {
        GLES30.glUseProgram(program)
    }

    fun uniform(name: String): Int {
        return uniformLocations.getOrPut(name) {
            val loc = GLES30.glGetUniformLocation(program, name)
            if (loc < 0) {
                Log.w("GlProgram", "Uniform '$name' not found in program")
            }
            loc
        }
    }

    fun setFloat(name: String, v: Float) {
        GLES30.glUniform1f(uniform(name), v)
    }

    fun setInt(name: String, v: Int) {
        GLES30.glUniform1i(uniform(name), v)
    }

    fun setVec2(name: String, x: Float, y: Float) {
        GLES30.glUniform2f(uniform(name), x, y)
    }

    fun setVec3(name: String, x: Float, y: Float, z: Float) {
        GLES30.glUniform3f(uniform(name), x, y, z)
    }

    fun setMat4(name: String, m: FloatArray) {
        GLES30.glUniformMatrix4fv(uniform(name), 1, false, m, 0)
    }

    fun setMatrix4f(name: String, m: FloatArray) = setMat4(name, m)

    /** Clean up GL resources. */
    fun delete() {
        if (program != 0) {
            GLES30.glDeleteProgram(program)
            program = 0
        }
    }

    /** Compile and link vertex+fragment shader sources into a program. Returns program id or 0 on failure. */
    private fun createProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vertexShader = compileShader(GLES30.GL_VERTEX_SHADER, vertexSrc)
        if (vertexShader == 0) return 0
        val fragmentShader = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc)
        if (fragmentShader == 0) return 0

        val program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vertexShader)
        GLES30.glAttachShader(program, fragmentShader)
        GLES30.glLinkProgram(program)

        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, linkStatus, 0)
        GLES30.glDeleteShader(vertexShader)
        GLES30.glDeleteShader(fragmentShader)
        if (linkStatus[0] != GLES30.GL_TRUE) {
            val log = GLES30.glGetProgramInfoLog(program)
            Log.e("GlProgram", "Program link failed: $log")
            DevLog.error("GlProgram", "Program link failed: $log")
            GLES30.glDeleteProgram(program)
            return 0
        }
        return program
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)

        val compiled = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] != GLES30.GL_TRUE) {
            val log = GLES30.glGetShaderInfoLog(shader)
            val kind = if (type == GLES30.GL_VERTEX_SHADER) "VERT" else "FRAG"
            Log.e("GlProgram", "$kind shader compile failed: $log")
            DevLog.error("GlProgram", "$kind shader compile failed: $log")
            GLES30.glDeleteShader(shader)
            return 0
        }
        return shader
    }
}
