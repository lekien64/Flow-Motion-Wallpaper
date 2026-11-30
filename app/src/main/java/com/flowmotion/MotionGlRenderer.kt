package com.flowmotion

import android.graphics.BitmapFactory
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.util.Log
import android.view.SurfaceHolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Dedicated GLES2 renderer for the live wallpaper surface.
 * All methods must be called on the wallpaper render thread.
 */
internal class MotionGlRenderer(private val service: FlowWallpaperService) {
    companion object { private const val TAG = "FlowMotionGL" }

    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var surface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var program = 0
    private var texture = 0
    private var width = 1
    private var height = 1
    private var startedAt = 0L
    private var positionHandle = -1
    private var texCoordHandle = -1
    private var samplerHandle = -1
    private var timeHandle = -1
    private var intensityHandle = -1
    private var effectHandle = -1
    private var resolutionHandle = -1
    private var transitionHandle = -1

    private val vertices: FloatBuffer = floatBuffer(floatArrayOf(
        -1f, -1f, 0f, 1f,
         1f, -1f, 1f, 1f,
        -1f,  1f, 0f, 0f,
         1f,  1f, 1f, 0f
    ))

    fun attach(holder: SurfaceHolder) {
        releaseEgl()
        val d = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(d != EGL14.EGL_NO_DISPLAY) { "eglGetDisplay failed" }
        val versions = IntArray(2)
        check(EGL14.eglInitialize(d, versions, 0, versions, 1)) { "eglInitialize failed" }
        display = d

        val configAttrs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        check(EGL14.eglChooseConfig(d, configAttrs, 0, configs, 0, 1, count, 0) && count[0] > 0) {
            "No EGL ES2 window config"
        }
        val contextAttrs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
        context = EGL14.eglCreateContext(d, configs[0], EGL14.EGL_NO_CONTEXT, contextAttrs, 0)
        check(context != EGL14.EGL_NO_CONTEXT) { "eglCreateContext failed: 0x${Integer.toHexString(EGL14.eglGetError())}" }
        surface = EGL14.eglCreateWindowSurface(d, configs[0], holder.surface, intArrayOf(EGL14.EGL_NONE), 0)
        check(surface != EGL14.EGL_NO_SURFACE) { "eglCreateWindowSurface failed: 0x${Integer.toHexString(EGL14.eglGetError())}" }
        check(EGL14.eglMakeCurrent(d, surface, surface, context)) { "eglMakeCurrent failed" }
        EGL14.eglSwapInterval(d, 1)

        program = createProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
        texCoordHandle = GLES20.glGetAttribLocation(program, "aTexCoord")
        samplerHandle = GLES20.glGetUniformLocation(program, "uTexture")
        timeHandle = GLES20.glGetUniformLocation(program, "uTime")
        intensityHandle = GLES20.glGetUniformLocation(program, "uIntensity")
        effectHandle = GLES20.glGetUniformLocation(program, "uEffect")
        resolutionHandle = GLES20.glGetUniformLocation(program, "uResolution")
        transitionHandle = GLES20.glGetUniformLocation(program, "uTransition")
        loadImageTexture()
        startedAt = System.nanoTime()
        Log.i(TAG, "GLES renderer attached")
    }

    fun resize(w: Int, h: Int) {
        width = w.coerceAtLeast(1)
        height = h.coerceAtLeast(1)
        if (display != EGL14.EGL_NO_DISPLAY && surface != EGL14.EGL_NO_SURFACE) {
            EGL14.eglMakeCurrent(display, surface, surface, context)
            GLES20.glViewport(0, 0, width, height)
        }
    }

    fun draw(transitionProgress: Float = -1f) {
        if (display == EGL14.EGL_NO_DISPLAY || surface == EGL14.EGL_NO_SURFACE || program == 0) return
        if (!EGL14.eglMakeCurrent(display, surface, surface, context)) return
        GLES20.glViewport(0, 0, width, height)
        GLES20.glClearColor(0.035f, 0.04f, 0.06f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
        GLES20.glUniform1i(samplerHandle, 0)
        val elapsed = (System.nanoTime() - startedAt) / 1_000_000_000f
        val prefs = service.getSharedPreferences("flow_motion", 0)
        val effect = prefs.getInt("effect_id", 0).coerceIn(0, 5)
        val intensity = prefs.getFloat("effect_intensity", 0.75f).coerceIn(0f, 1f)
        GLES20.glUniform1f(timeHandle, elapsed)
        GLES20.glUniform1f(transitionHandle, transitionProgress)
        GLES20.glUniform1f(intensityHandle, intensity)
        GLES20.glUniform1i(effectHandle, effect)
        GLES20.glUniform2f(resolutionHandle, width.toFloat(), height.toFloat())

        vertices.position(0)
        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glVertexAttribPointer(positionHandle, 2, GLES20.GL_FLOAT, false, 16, vertices)
        vertices.position(2)
        GLES20.glEnableVertexAttribArray(texCoordHandle)
        GLES20.glVertexAttribPointer(texCoordHandle, 2, GLES20.GL_FLOAT, false, 16, vertices)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(positionHandle)
        GLES20.glDisableVertexAttribArray(texCoordHandle)
        EGL14.eglSwapBuffers(display, surface)
    }

    fun detachSurface() {
        if (display != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
            surface = EGL14.EGL_NO_SURFACE
        }
    }

    fun release() {
        if (display != EGL14.EGL_NO_DISPLAY && context != EGL14.EGL_NO_CONTEXT) {
            EGL14.eglMakeCurrent(display, surface, surface, context)
            if (texture != 0) GLES20.glDeleteTextures(1, intArrayOf(texture), 0)
            if (program != 0) GLES20.glDeleteProgram(program)
        }
        texture = 0
        program = 0
        releaseEgl()
    }

    private fun loadImageTexture() {
        val file = File(service.filesDir, "selected_wallpaper.jpg")
        val path = service.getSharedPreferences("flow_motion", 0).getString("image_file", file.absolutePath)
        val image = path?.let { BitmapFactory.decodeFile(it) }
        if (image == null) {
            Log.w(TAG, "No selected image found; renderer will show fallback background")
            return
        }
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        texture = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, image, 0)
        image.recycle()
    }

    private fun releaseEgl() {
        if (display != EGL14.EGL_NO_DISPLAY) {
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
            EGL14.eglTerminate(display)
        }
        display = EGL14.EGL_NO_DISPLAY
        context = EGL14.EGL_NO_CONTEXT
        surface = EGL14.EGL_NO_SURFACE
    }

    private fun createProgram(vertex: String, fragment: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertex)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragment)
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, vs)
        GLES20.glAttachShader(p, fs)
        GLES20.glLinkProgram(p)
        val status = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, status, 0)
        val log = GLES20.glGetProgramInfoLog(p)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        check(status[0] == GLES20.GL_TRUE) { "GL program link failed: $log" }
        return p
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        val log = GLES20.glGetShaderInfoLog(shader)
        check(status[0] == GLES20.GL_TRUE) { "GL shader compile failed: $log" }
        return shader
    }

    private fun floatBuffer(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(data); position(0) }

    private val VERTEX_SHADER = """
        attribute vec2 aPosition;
        attribute vec2 aTexCoord;
        varying vec2 vTexCoord;
        void main() {
            gl_Position = vec4(aPosition, 0.0, 1.0);
            vTexCoord = aTexCoord;
        }
    """.trimIndent()

    private val FRAGMENT_SHADER = """
        precision mediump float;
        uniform sampler2D uTexture;
        uniform float uTime;
        uniform float uIntensity;
        uniform int uEffect;
        uniform vec2 uResolution;
        uniform float uTransition;
        varying vec2 vTexCoord;

        float hash(vec2 p) {
            return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
        }

        void main() {
            vec2 uv = vTexCoord;
            vec2 p = uv - 0.5;
            float t = uTime;
            float k = uIntensity;
            vec4 color;

            if (uTransition < 0.0) {
                // Idle state: the home screen always shows the original static photo.
                color = texture2D(uTexture, uv);
            } else if (uEffect == 0) {
                float pulse = sin(3.14159265 * uTransition);
                vec2 delta = uv - vec2(0.5);
                float radius = length(delta);
                float ripple = sin(radius * 75.0 - uTransition * 18.0) * exp(-abs(radius - uTransition * 0.85) * 18.0);
                vec2 warped = uv + normalize(delta + vec2(0.0001)) * ripple * 0.035 * pulse * k;
                color = texture2D(uTexture, clamp(warped, 0.001, 0.999));
                color.rgb += vec3(0.18, 0.28, 0.38) * pulse * exp(-abs(radius - uTransition * 0.85) * 12.0) * k;
            } else if (uEffect == 1) {
                float pulse = sin(3.14159265 * uTransition);
                float scan = 0.82 + 0.18 * sin(uv.y * uResolution.y * 0.9 + uTransition * 22.0);
                vec2 p = uv - 0.5;
                vec2 bend = p * (1.0 + dot(p,p) * 0.12 * pulse * k);
                float shift = 0.004 * pulse * k;
                color = vec4(
                    texture2D(uTexture, clamp(bend + vec2(shift,0.0) + 0.5,0.0,1.0)).r,
                    texture2D(uTexture, clamp(bend + 0.5,0.0,1.0)).g,
                    texture2D(uTexture, clamp(bend - vec2(shift,0.0) + 0.5,0.0,1.0)).b, 1.0);
                color.rgb *= scan;
            } else if (uEffect == 2) {
                float pulse = sin(3.14159265 * uTransition);
                float tear = sin(uv.y * 65.0 + uTransition * 28.0) * 0.012 * pulse * k;
                color = vec4(
                    texture2D(uTexture, clamp(uv + vec2(tear,0.0),0.0,1.0)).r,
                    texture2D(uTexture, uv).g,
                    texture2D(uTexture, clamp(uv - vec2(tear,0.0),0.0,1.0)).b, 1.0);
            } else if (uEffect == 3) {
                float pulse = sin(3.14159265 * uTransition);
                float wave = sin(uv.y * 24.0 + uTransition * 18.0) * cos(uv.x * 17.0 - uTransition * 12.0);
                vec2 refractUV = uv + vec2(wave, -wave) * 0.025 * pulse * k;
                color = texture2D(uTexture, clamp(refractUV,0.001,0.999));
                color.rgb += vec3(0.10,0.18,0.24) * abs(wave) * pulse * k * 0.3;
            } else if (uEffect == 4) {
                float pulse = sin(3.14159265 * uTransition);
                color = texture2D(uTexture, uv);
                vec2 cell = floor(uv * vec2(34.0, 56.0));
                float sparkle = step(0.992, hash(cell + floor(uTransition * 8.0)));
                color.rgb += vec3(0.62,0.82,1.0) * sparkle * pulse * k;
            } else {
                float pulse = sin(3.14159265 * uTransition);
                color = texture2D(uTexture, uv);
                float beam = exp(-pow((uv.x - (uTransition * 1.4 - 0.2)) * 7.0, 2.0));
                color.rgb += vec3(1.0,0.55,0.25) * beam * pulse * k * 0.7;
            }
            gl_FragColor = vec4(color.rgb,1.0);
        }
    """.trimIndent()
}
