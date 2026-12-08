package com.example.engine

import android.content.Context
import android.opengl.GLSurfaceView

class AethelgardGLSurfaceView(
    context: Context,
    val renderer: AethelgardRenderer
) : GLSurfaceView(context) {
    init {
        setEGLContextClientVersion(3)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }
}
