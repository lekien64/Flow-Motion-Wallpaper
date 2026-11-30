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

    fun draw() {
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

            if (uEffect == 0) {
                // Animated water droplets: moving lens centers, concentric ripples and highlights.
                vec2 c1 = vec2(0.28 + 0.08*sin(t*0.42), 0.36 + 0.06*cos(t*0.31));
                vec2 c2 = vec2(0.72 + 0.07*cos(t*0.37), 0.68 + 0.05*sin(t*0.29));
                vec2 d1 = uv - c1;
                vec2 d2 = uv - c2;
                float r1 = length(d1);
                float r2 = length(d2);
                float ring1 = sin(r1*95.0 - t*3.2) * exp(-r1*13.0);
                float ring2 = sin(r2*88.0 - t*2.7) * exp(-r2*15.0);
                uv += normalize(d1 + 0.0001) * ring1 * 0.018 * k;
                uv += normalize(d2 + 0.0001) * ring2 * 0.015 * k;
                color = texture2D(uTexture, clamp(uv, 0.001, 0.999));
                float shine = smoothstep(0.045, 0.0, r1) + smoothstep(0.04, 0.0, r2);
                color.rgb += vec3(0.22, 0.28, 0.34) * shine * k * 0.28;
            } else if (uEffect == 1) {
                // CRT: scan lines, phosphor mask, vignette and subtle RGB separation.
                float bend = dot(p,p);
                vec2 cuv = p * (1.0 + bend*0.10*k) + 0.5;
                float aberration = 0.0025*k;
                float r = texture2D(uTexture, cuv + vec2(aberration,0.0)).r;
                float g = texture2D(uTexture, cuv).g;
                float b = texture2D(uTexture, cuv - vec2(aberration,0.0)).b;
                float scan = 0.88 + 0.12*sin(uv.y*uResolution.y*1.15);
                float flicker = 0.985 + 0.015*sin(t*31.0);
                float vignette = 1.0 - smoothstep(0.35,0.78,length(p))*0.38;
                color = vec4(vec3(r,g,b)*scan*flicker*vignette,1.0);
            } else if (uEffect == 2) {
                // VHS: moving tracking bands and chromatic displacement.
                float band = sin(uv.y*42.0 - t*5.0);
                float tear = smoothstep(0.94,1.0,sin(uv.y*17.0+t*1.7));
                vec2 shift = vec2((band*0.002 + tear*0.018)*k,0.0);
                color.r = texture2D(uTexture,clamp(uv+shift,0.0,1.0)).r;
                color.g = texture2D(uTexture,uv).g;
                color.b = texture2D(uTexture,clamp(uv-shift,0.0,1.0)).b;
                color.rgb *= 0.96 + 0.04*sin(uv.y*uResolution.y*0.65);
            } else if (uEffect == 3) {
                // Liquid glass: animated refraction field.
                float wave = sin(uv.y*18.0+t*1.4)*cos(uv.x*13.0-t*1.1);
                vec2 refractUV = uv + vec2(wave,cos(uv.x*16.0+t))*0.012*k;
                color = texture2D(uTexture,clamp(refractUV,0.001,0.999));
                color.rgb += vec3(0.08,0.12,0.16)*abs(wave)*k*0.12;
            } else if (uEffect == 4) {
                // Floating luminous particles over the original photo.
                color = texture2D(uTexture,uv);
                vec2 cell = floor(vec2(uv.x*38.0, (uv.y + t*0.035)*64.0));
                float sparkle = step(0.994,hash(cell));
                float pulse = 0.5 + 0.5*sin(t*2.4 + hash(cell)*6.2831);
                color.rgb += vec3(0.65,0.82,1.0)*sparkle*pulse*k;
            } else {
                // Sweeping light leak.
                color = texture2D(uTexture,uv);
                float sweep = exp(-pow((uv.x - mod(t*0.12,1.4)+0.2)*5.0,2.0));
                color.rgb += vec3(1.0,0.52,0.22)*sweep*k*0.38;
            }
            gl_FragColor = vec4(color.rgb,1.0);
        }
    """.trimIndent()
}
