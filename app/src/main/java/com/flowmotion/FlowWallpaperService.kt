package com.flowmotion

import android.os.Handler
import android.os.HandlerThread
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.SurfaceHolder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class FlowWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = MotionWallpaperEngine()

    inner class MotionWallpaperEngine : Engine() {
        private val renderThread = HandlerThread("FlowMotion-GL").apply { start() }
        private val renderHandler = Handler(renderThread.looper)
        private val renderer = MotionGlRenderer(this@FlowWallpaperService)
        private var frameTask: Runnable? = null
        private var surfaceAvailable = false
        private var engineVisible = false
        private var destroyed = false

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            surfaceAvailable = true
            renderHandler.post {
                try {
                    renderer.attach(holder)
                    renderer.resize(holder.surfaceFrame.width(), holder.surfaceFrame.height())
                    if (engineVisible) startFrames()
                } catch (e: Exception) {
                    Log.e("FlowMotionWallpaper", "GL attach failed", e)
                }
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            renderHandler.post {
                renderer.resize(width, height)
                renderer.draw()
            }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            engineVisible = visible
            renderHandler.post {
                if (visible && surfaceAvailable) startFrames() else stopFrames()
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            surfaceAvailable = false
            renderHandler.post {
                stopFrames()
                renderer.release()
            }
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            destroyed = true
            surfaceAvailable = false
            val latch = CountDownLatch(1)
            renderHandler.post {
                stopFrames()
                renderer.release()
                latch.countDown()
            }
            try { latch.await(700, TimeUnit.MILLISECONDS) } catch (_: InterruptedException) { }
            renderThread.quitSafely()
            super.onDestroy()
        }

        private fun startFrames() {
            stopFrames()
            if (destroyed || !surfaceAvailable) return
            val task = object : Runnable {
                override fun run() {
                    if (!engineVisible || !surfaceAvailable || destroyed) return
                    try { renderer.draw() }
                    catch (e: Exception) { Log.e("FlowMotionWallpaper", "GL draw failed", e) }
                    renderHandler.postDelayed(this, 33L)
                }
            }
            frameTask = task
            renderHandler.post(task)
        }

        private fun stopFrames() {
            frameTask?.let { renderHandler.removeCallbacks(it) }
            frameTask = null
        }
    }
}
