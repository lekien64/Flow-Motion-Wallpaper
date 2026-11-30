package com.flowmotion

import android.os.Handler
import android.os.HandlerThread
import android.os.Build
import android.os.SystemClock
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
        private var unlockStartedAt = 0L
        private var unlockDurationMs = 500L

        private val unlockReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action != Intent.ACTION_USER_PRESENT || destroyed) return
                unlockDurationMs = getSharedPreferences("flow_motion", 0)
                    .getInt("unlock_duration_ms", 500).coerceIn(200, 1000).toLong()
                unlockStartedAt = SystemClock.elapsedRealtime()
                renderHandler.post {
                    if (engineVisible && surfaceAvailable) startFrames()
                }
            }
        }

        init {
            val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(unlockReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(unlockReceiver, filter)
            }
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            surfaceAvailable = true
            renderHandler.post {
                try {
                    renderer.attach(holder)
                    renderer.resize(holder.surfaceFrame.width(), holder.surfaceFrame.height())
                    if (engineVisible && isUnlockAnimationActive()) startFrames() else renderer.draw(-1f)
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
                if (!visible || !surfaceAvailable) {
                    stopFrames()
                } else if (isUnlockAnimationActive()) {
                    startFrames()
                } else {
                    stopFrames()
                    renderer.draw(-1f)
                }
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
            try { unregisterReceiver(unlockReceiver) } catch (_: Exception) { }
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
                    try {
                        val progress = unlockProgress()
                        renderer.draw(progress)
                        if (progress < 0f) {
                            frameTask = null
                            return
                        }
                    } catch (e: Exception) {
                        Log.e("FlowMotionWallpaper", "GL draw failed", e)
                        frameTask = null
                        return
                    }
                    renderHandler.postDelayed(this, 16L)
                }
            }
            frameTask = task
            renderHandler.post(task)
        }

        private fun stopFrames() {
            frameTask?.let { renderHandler.removeCallbacks(it) }
            frameTask = null
        }

        private fun unlockProgress(): Float {
            if (unlockStartedAt == 0L) return -1f
            val elapsed = SystemClock.elapsedRealtime() - unlockStartedAt
            if (elapsed >= unlockDurationMs) {
                unlockStartedAt = 0L
                return -1f
            }
            return (elapsed.toFloat() / unlockDurationMs).coerceIn(0f, 1f)
        }

        private fun isUnlockAnimationActive(): Boolean =
            unlockStartedAt != 0L && SystemClock.elapsedRealtime() - unlockStartedAt < unlockDurationMs

    }
}
