package com.example.gl

import android.content.Context
import android.opengl.GLSurfaceView

/**
 * Lightweight OpenGL ES 2.0 GLSurfaceView preserving context across quick pauses.
 */
class VoxelGLSurfaceView(context: Context, val voxelRenderer: VoxelRenderer) :
  GLSurfaceView(context) {
  init {
    setEGLContextClientVersion(2)
    setEGLConfigChooser(8, 8, 8, 8, 16, 0)
    preserveEGLContextOnPause = true
    setRenderer(voxelRenderer)
    renderMode = RENDERMODE_CONTINUOUSLY
  }
}
