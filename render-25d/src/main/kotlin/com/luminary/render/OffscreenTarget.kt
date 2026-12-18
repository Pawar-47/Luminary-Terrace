package com.luminary.render

import android.opengl.GLES30

/**
 * Optional offscreen target used only while thermal throttling asks for a lower
 * render scale. The scene is drawn into this FBO, then linearly blitted to the
 * surface, so the compositor still receives a full-size image.
 */
internal class OffscreenTarget {
    var isReady: Boolean = false
        private set
    var framebufferId: Int = 0
        private set
    var width: Int = 0
        private set
    var height: Int = 0
        private set

    private var colorTexture: Int = 0
    private var depthRenderbuffer: Int = 0

    fun ensure(targetWidth: Int, targetHeight: Int) {
        if (targetWidth <= 0 || targetHeight <= 0) return
        if (isReady && width == targetWidth && height == targetHeight) return
        release()
        width = targetWidth
        height = targetHeight

        val framebufferIds = IntArray(1)
        GLES30.glGenFramebuffers(1, framebufferIds, 0)
        framebufferId = framebufferIds[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebufferId)

        val textureIds = IntArray(1)
        GLES30.glGenTextures(1, textureIds, 0)
        colorTexture = textureIds[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, colorTexture)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_RGBA8,
            width,
            height,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            null
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER,
            GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D,
            colorTexture,
            0
        )

        val renderbufferIds = IntArray(1)
        GLES30.glGenRenderbuffers(1, renderbufferIds, 0)
        depthRenderbuffer = renderbufferIds[0]
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, depthRenderbuffer)
        GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT16, width, height)
        GLES30.glFramebufferRenderbuffer(
            GLES30.GL_FRAMEBUFFER,
            GLES30.GL_DEPTH_ATTACHMENT,
            GLES30.GL_RENDERBUFFER,
            depthRenderbuffer
        )

        isReady = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
        if (!isReady) release()
    }

    fun bind() {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebufferId)
        GLES30.glViewport(0, 0, width, height)
    }

    fun release() {
        if (framebufferId != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(framebufferId), 0)
        if (colorTexture != 0) GLES30.glDeleteTextures(1, intArrayOf(colorTexture), 0)
        if (depthRenderbuffer != 0) GLES30.glDeleteRenderbuffers(1, intArrayOf(depthRenderbuffer), 0)
        framebufferId = 0
        colorTexture = 0
        depthRenderbuffer = 0
        width = 0
        height = 0
        isReady = false
    }
}
