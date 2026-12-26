package com.example.gl

import android.opengl.GLES20

/**
 * Pure OpenGL ES 2.0 GLSL shaders for textured blocks with face shading + linear horizon fog,
 * plus a minimal wireframe shader for highlighting the targeted voxel.
 */
object VoxelShaders {
  const val BLOCK_VERTEX_SHADER =
    """
    uniform mat4 uMvpMatrix;
    uniform vec3 uCameraPos;

    attribute vec3 aPosition;
    attribute vec2 aTexCoord;
    attribute float aShade;

    varying vec2 vTexCoord;
    varying float vShade;
    varying float vDist;

    void main() {
      gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
      vTexCoord = aTexCoord;
      vShade = aShade;
      vec3 d = aPosition - uCameraPos;
      vDist = length(d.xz);
    }
    """

  const val BLOCK_FRAGMENT_SHADER =
    """
    precision mediump float;

    uniform sampler2D uTexture;
    uniform vec3 uFogColor;

    varying vec2 vTexCoord;
    varying float vShade;
    varying float vDist;

    void main() {
      vec4 tex = texture2D(uTexture, vTexCoord);
      vec3 lit = tex.rgb * vShade;
      float fog = clamp((vDist - 15.0) / 10.0, 0.0, 1.0);
      vec3 finalColor = mix(lit, uFogColor, fog);
      gl_FragColor = vec4(finalColor, 1.0);
    }
    """

  const val LINE_VERTEX_SHADER =
    """
    uniform mat4 uMvpMatrix;
    attribute vec3 aPosition;

    void main() {
      gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
    }
    """

  const val LINE_FRAGMENT_SHADER =
    """
    precision mediump float;
    uniform vec4 uColor;

    void main() {
      gl_FragColor = uColor;
    }
    """

  fun createProgram(vertexSource: String, fragmentSource: String): Int {
    val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource)
    val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
    val program = GLES20.glCreateProgram()
    GLES20.glAttachShader(program, vs)
    GLES20.glAttachShader(program, fs)
    GLES20.glLinkProgram(program)

    val linkStatus = IntArray(1)
    GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
    if (linkStatus[0] == 0) {
      val log = GLES20.glGetProgramInfoLog(program)
      GLES20.glDeleteProgram(program)
      throw IllegalStateException("OpenGL program link failed: $log")
    }
    GLES20.glDeleteShader(vs)
    GLES20.glDeleteShader(fs)
    return program
  }

  private fun compileShader(type: Int, source: String): Int {
    val shader = GLES20.glCreateShader(type)
    GLES20.glShaderSource(shader, source)
    GLES20.glCompileShader(shader)

    val compiled = IntArray(1)
    GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
    if (compiled[0] == 0) {
      val log = GLES20.glGetShaderInfoLog(shader)
      GLES20.glDeleteShader(shader)
      throw IllegalStateException("OpenGL shader compile failed: $log")
    }
    return shader
  }
}
