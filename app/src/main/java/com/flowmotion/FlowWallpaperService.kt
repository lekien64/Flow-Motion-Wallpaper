package com.flowmotion

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import java.io.File

class FlowWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = MotionWallpaperEngine()

    inner class MotionWallpaperEngine : Engine() {
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private var bitmap:Bitmap?=null
        private var surfaceWidth=0
        private var surfaceHeight=0

        override fun onSurfaceChanged(holder:SurfaceHolder,format:Int,width:Int,height:Int) {
            super.onSurfaceChanged(holder,format,width,height)
            surfaceWidth=width;surfaceHeight=height
            loadImage();drawFrame()
        }

        override fun onVisibilityChanged(visible:Boolean) {
            super.onVisibilityChanged(visible)
            if(visible){if(bitmap==null || bitmap?.isRecycled==true)loadImage();drawFrame()}
        }

        override fun onDestroy() {
            bitmap?.recycle();bitmap=null
            super.onDestroy()
        }

        private fun loadImage() {
            val path=getSharedPreferences("flow_motion",MODE_PRIVATE)
                .getString("image_file",null) ?: File(filesDir,"selected_wallpaper.jpg").absolutePath
            val file=File(path)
            if(!file.exists()){bitmap?.recycle();bitmap=null;return}
            val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
            BitmapFactory.decodeFile(file.absolutePath,bounds)
            val target=maxOf(surfaceWidth,surfaceHeight,1080)
            var sample=1
            while(bounds.outWidth/(sample*2)>=target && bounds.outHeight/(sample*2)>=target)sample*=2
            val decoded=BitmapFactory.decodeFile(file.absolutePath,BitmapFactory.Options().apply{inSampleSize=sample})
            bitmap?.recycle();bitmap=decoded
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
                        val w=image.width*scale;val h=image.height*scale
                        val l=(canvas.width-w)/2f;val t=(canvas.height-h)/2f
                        canvas.drawBitmap(image,null,RectF(l,t,l+w,t+h),paint)
                    } else {
                        paint.color=Color.WHITE;paint.textSize=42f
                        canvas.drawText("FLOW MOTION",48f,canvas.height/2f,paint)
                    }
                }
            } catch(_:Exception) {
                // Surface may be recreated by the system during wallpaper preview.
            } finally {
                if(canvas!=null)try{surfaceHolder.unlockCanvasAndPost(canvas)}catch(_:Exception){}
            }
        }
    }
}