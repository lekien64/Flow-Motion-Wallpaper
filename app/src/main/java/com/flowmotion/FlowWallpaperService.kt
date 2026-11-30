package com.flowmotion

import android.service.wallpaper.WallpaperService
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.SurfaceHolder

/**
 * V0.1 live wallpaper integration.
 * This first service draws the selected still image reliably through the
 * WallpaperService surface. The GLSL files are included for the next EGL
 * integration milestone; this service does not yet run those shaders.
 */
class FlowWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = MotionWallpaperEngine()

    inner class MotionWallpaperEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private var visible = false
        private var bitmap: android.graphics.Bitmap? = null

        private val drawRunnable = object : Runnable {
            override fun run() {
                if (!visible) return
                drawFrame()
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            loadSelectedImage()
            drawFrame()
        }

        override fun onVisibilityChanged(isVisible: Boolean) {
            visible = isVisible
            handler.removeCallbacks(drawRunnable)
            if (visible) drawFrame()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            handler.removeCallbacks(drawRunnable)
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            visible = false
            handler.removeCallbacks(drawRunnable)
            bitmap?.recycle()
            bitmap = null
            super.onDestroy()
        }

        private fun loadSelectedImage() {
            val uriText = getSharedPreferences("flow_motion", MODE_PRIVATE)
                .getString("image_uri", null) ?: return
            try {
                contentResolver.openInputStream(Uri.parse(uriText))?.use {
                    bitmap?.recycle()
                    bitmap = BitmapFactory.decodeStream(it)
                }
            } catch (_: Exception) {
                bitmap = null
            }
        }

        private fun drawFrame() {
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas()
                if (canvas != null) {
                    canvas.drawColor(Color.rgb(9, 11, 18))
                    val image = bitmap
                    if (image != null && !image.isRecycled) {
                        val scale = maxOf(
                            canvas.width.toFloat() / image.width,
                            canvas.height.toFloat() / image.height
                        )
                        val w = image.width * scale
                        val h = image.height * scale
                        val left = (canvas.width - w) / 2f
                        val top = (canvas.height - h) / 2f
                        canvas.drawBitmap(image, null,
                            android.graphics.RectF(left, top, left + w, top + h), paint)
                    } else {
                        paint.color = Color.WHITE
                        paint.textSize = 42f
                        canvas.drawText("FLOW MOTION", 48f, canvas.height / 2f, paint)
                        paint.color = Color.GRAY
                        paint.textSize = 24f
                        canvas.drawText("Open app and select an image", 48f, canvas.height / 2f + 48f, paint)
                    }
                }
            } catch (_: Exception) {
            } finally {
                if (canvas != null) {
                    try { holder.unlockCanvasAndPost(canvas) } catch (_: Exception) { }
                }
            }
        }
    }
}
