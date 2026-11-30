package com.flowmotion

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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
        private val handler=Handler(Looper.getMainLooper())
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private var bitmap:Bitmap?=null
        private var visible=false
        private var frame=0
        private val drawTask=object:Runnable {
            override fun run() {
                if(!visible) return
                drawFrame()
                handler.postDelayed(this,33L)
            }
        }

        override fun onSurfaceChanged(holder:SurfaceHolder,format:Int,width:Int,height:Int) {
            super.onSurfaceChanged(holder,format,width,height)
            loadImage()
            drawFrame()
        }

        override fun onVisibilityChanged(isVisible:Boolean) {
            super.onVisibilityChanged(isVisible)
            visible=isVisible
            handler.removeCallbacks(drawTask)
            if(visible) {
                if(bitmap==null || bitmap?.isRecycled==true) loadImage()
                handler.post(drawTask)
            }
        }

        override fun onSurfaceDestroyed(holder:SurfaceHolder) {
            visible=false
            handler.removeCallbacks(drawTask)
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            visible=false
            handler.removeCallbacks(drawTask)
            bitmap?.recycle(); bitmap=null
            super.onDestroy()
        }

        private fun loadImage() {
            val path=getSharedPreferences("flow_motion",MODE_PRIVATE)
                .getString("image_file",null) ?: File(filesDir,"selected_wallpaper.jpg").absolutePath
            val file=File(path)
            if(!file.exists()) { bitmap?.recycle(); bitmap=null; return }
            val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
            BitmapFactory.decodeFile(file.absolutePath,bounds)
            val target=maxOf(surfaceHolder.surfaceFrame.width(),surfaceHolder.surfaceFrame.height(),1080)
            var sample=1
            while(bounds.outWidth/(sample*2)>=target && bounds.outHeight/(sample*2)>=target) sample*=2
            val decoded=BitmapFactory.decodeFile(file.absolutePath,BitmapFactory.Options().apply{inSampleSize=sample})
            bitmap?.recycle(); bitmap=decoded
        }

        private fun drawFrame() {
            var canvas:Canvas?=null
            try {
                canvas=surfaceHolder.lockCanvas()
                if(canvas!=null) {
                    canvas.drawColor(Color.rgb(9,11,18))
                    val image=bitmap
                    if(image!=null && !image.isRecycled) {
                        val scale=maxOf(canvas.width.toFloat()/image.width,canvas.height.toFloat()/image.height)
                        val baseW=image.width*scale
                        val baseH=image.height*scale
                        val effect=getSharedPreferences("flow_motion",MODE_PRIVATE).getInt("effect_id",3)
                        val phase=(frame%240)/240f
                        val wave=sin(phase*2.0*Math.PI).toFloat()
                        val zoom=when(effect) {
                            0 -> 1.08f
                            1 -> 1.05f+0.035f*wave
                            2 -> 1.07f+0.02f*wave
                            else -> 1.04f+0.10f*(0.5f+0.5f*wave)
                        }
                        val w=baseW*zoom
                        val h=baseH*zoom
                        val shiftX=if(effect==0) wave*canvas.width*0.025f else 0f
                        val shiftY=if(effect==2) wave*canvas.height*0.012f else 0f
                        val left=(canvas.width-w)/2f+shiftX
                        val top=(canvas.height-h)/2f+shiftY
                        canvas.drawBitmap(image,null,RectF(left,top,left+w,top+h),paint)
                        frame++
                    } else {
                        paint.color=Color.WHITE;paint.textSize=42f
                        canvas.drawText("FLOW MOTION",48f,canvas.height/2f,paint)
                    }
                }
            } catch(_:Exception) {
                // Surface can be recreated by Android/HyperOS while switching screens.
            } finally {
                if(canvas!=null)try{surfaceHolder.unlockCanvasAndPost(canvas)}catch(_:Exception){}
            }
        }
    }
}