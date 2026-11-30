package com.flowmotion

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import java.io.File
import kotlin.math.sin

class FlowWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = MotionWallpaperEngine()

    inner class MotionWallpaperEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private var bitmap: Bitmap? = null
        private var visible = false
        private var frame = 0

        private val drawTask = object : Runnable {
            override fun run() {
                if (!visible) return
                drawFrame()
                handler.postDelayed(this, 33L)
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            loadImage()
            drawFrame()
        }

        override fun onVisibilityChanged(isVisible: Boolean) {
            super.onVisibilityChanged(isVisible)
            visible = isVisible
            handler.removeCallbacks(drawTask)
            if (visible) {
                if (bitmap == null || bitmap?.isRecycled == true) loadImage()
                handler.post(drawTask)
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            handler.removeCallbacks(drawTask)
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            visible = false
            handler.removeCallbacks(drawTask)
            bitmap?.recycle()
            bitmap = null
            super.onDestroy()
        }

        private fun loadImage() {
            val path = getSharedPreferences("flow_motion", MODE_PRIVATE)
                .getString("image_file", null) ?: File(filesDir, "selected_wallpaper.jpg").absolutePath
            val file = File(path)
            if (!file.exists()) {
                bitmap?.recycle()
                bitmap = null
                return
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val target = maxOf(surfaceHolder.surfaceFrame.width(), surfaceHolder.surfaceFrame.height(), 1080)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= target && bounds.outHeight / (sample * 2) >= target) sample *= 2
            val decoded = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            bitmap?.recycle()
            bitmap = decoded
        }

        private fun drawFrame() {
            var canvas: Canvas? = null
            try {
                canvas = surfaceHolder.lockCanvas()
                if (canvas != null) {
                    canvas.drawColor(Color.rgb(9, 11, 18))
                    val image = bitmap
                    if (image != null && !image.isRecycled) {
                        val effect = getSharedPreferences("flow_motion", MODE_PRIVATE).getInt("effect_id", 3).coerceIn(0, 3)
                        val phase = (frame % 180) / 180f
                        val wave = sin(phase * 2.0 * Math.PI).toFloat()
                        val scale = maxOf(canvas.width.toFloat() / image.width, canvas.height.toFloat() / image.height)
                        val baseW = image.width * scale
                        val baseH = image.height * scale
                        val base = RectF(
                            (canvas.width - baseW) / 2f,
                            (canvas.height - baseH) / 2f,
                            (canvas.width + baseW) / 2f,
                            (canvas.height + baseH) / 2f
                        )

                        when (effect) {
                            0 -> drawSlice(canvas, image, base, wave)
                            1 -> {
                                val zoom = 1.10f + 0.035f * wave
                                val dst = scaledRect(base, zoom, canvas.width, canvas.height)
                                val save = canvas.save()
                                canvas.rotate(wave * 5.5f, canvas.width / 2f, canvas.height / 2f)
                                canvas.drawBitmap(image, null, dst, paint)
                                canvas.restoreToCount(save)
                            }
                            2 -> drawRippleBands(canvas, image, base, wave)
                            else -> {
                                val zoom = 1.06f + 0.22f * (0.5f + 0.5f * wave)
                                val dst = scaledRect(base, zoom, canvas.width, canvas.height)
                                val panX = wave * canvas.width * 0.035f
                                val panY = -wave * canvas.height * 0.025f
                                dst.offset(panX, panY)
                                canvas.drawBitmap(image, null, dst, paint)
                            }
                        }
                        frame++
                    } else {
                        paint.color = Color.WHITE
                        paint.textSize = 42f
                        canvas.drawText("FLOW MOTION", 48f, canvas.height / 2f, paint)
                    }
                }
            } catch (_: Exception) {
                // Android/HyperOS may recreate the wallpaper surface during transitions.
            } finally {
                if (canvas != null) try { surfaceHolder.unlockCanvasAndPost(canvas) } catch (_: Exception) { }
            }
        }

        private fun scaledRect(base: RectF, factor: Float, width: Int, height: Int): RectF {
            val w = base.width() * factor
            val h = base.height() * factor
            return RectF((width - w) / 2f, (height - h) / 2f, (width + w) / 2f, (height + h) / 2f)
        }

        private fun drawSlice(canvas: Canvas, image: Bitmap, base: RectF, wave: Float) {
            val strips = 12
            for (i in 0 until strips) {
                val top = i * image.height / strips
                val bottom = if (i == strips - 1) image.height else (i + 1) * image.height / strips
                val src = Rect(0, top, image.width, bottom)
                val y1 = base.top + base.height() * i / strips
                val y2 = base.top + base.height() * (i + 1) / strips
                val direction = if (i % 2 == 0) 1f else -1f
                val offset = direction * wave * canvas.width * 0.075f
                canvas.drawBitmap(image, src, RectF(base.left + offset, y1, base.right + offset, y2), paint)
            }
        }

        private fun drawRippleBands(canvas: Canvas, image: Bitmap, base: RectF, wave: Float) {
            val bands = 18
            for (i in 0 until bands) {
                val top = i * image.height / bands
                val bottom = if (i == bands - 1) image.height else (i + 1) * image.height / bands
                val src = Rect(0, top, image.width, bottom)
                val y1 = base.top + base.height() * i / bands
                val y2 = base.top + base.height() * (i + 1) / bands
                val distanceFromCenter = kotlin.math.abs((i + 0.5f) / bands - 0.5f) * 2f
                val offset = sin((i / bands.toFloat() * 4.0 + frame * 0.045) * Math.PI).toFloat() *
                    wave * canvas.width * 0.045f * (1f - distanceFromCenter * 0.45f)
                canvas.drawBitmap(image, src, RectF(base.left + offset, y1, base.right + offset, y2), paint)
            }
        }
    }
}