package com.flowmotion

import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream

class MainActivity : Activity() {
    private val requestPick = 1001
    private lateinit var status: TextView
    private lateinit var preview: ImageView
    private lateinit var effectLabel: TextView
    private var previewAnimator: ValueAnimator? = null
    private val prefs by lazy { getSharedPreferences("flow_motion", MODE_PRIVATE) }
    private val imageFile by lazy { File(filesDir, "selected_wallpaper.jpg") }
    private val effectNames = arrayOf("Water Drop", "CRT Retro", "VHS Glitch", "Liquid Glass", "Particles", "Light Flow")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(9,11,18)
        window.navigationBarColor = Color.rgb(9,11,18)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(24), dp(22), dp(24))
            setBackgroundColor(Color.rgb(9,11,18))
        }
        root.addView(TextView(this).apply {
            text="FLOW MOTION"; textSize=28f; setTextColor(Color.WHITE); letterSpacing=.12f
        })
        root.addView(TextView(this).apply {
            text="WALLPAPER STUDIO  •  V${BuildConfig.VERSION_NAME}"; textSize=12f
            setTextColor(Color.rgb(160,157,190)); setPadding(0,dp(6),0,dp(16))
        })
        preview=ImageView(this).apply {
            setBackgroundColor(Color.rgb(23,28,41)); scaleType=ImageView.ScaleType.CENTER_CROP
            contentDescription="Xem trước chuyển động hình nền"
        }
        root.addView(preview,LinearLayout.LayoutParams(-1,dp(300)))
        effectLabel=TextView(this).apply {
            text="Hiệu ứng: ${effectNames[prefs.getInt("effect_id",0).coerceIn(0,5)]}"
            textSize=13f; setTextColor(Color.rgb(160,157,190)); setPadding(0,dp(8),0,0)
        }
        root.addView(effectLabel)
        status=TextView(this).apply {
            text="Chưa chọn ảnh"; textSize=13f; setTextColor(Color.rgb(84,220,194))
            setPadding(0,dp(8),0,dp(8))
        }
        root.addView(status)
        root.addView(button("CHỌN ẢNH TỪ THƯ VIỆN"){ openGallery() })
        root.addView(button("CHỌN HIỆU ỨNG"){ chooseEffect() })
        root.addView(button("THỜI GIAN HIỆU ỨNG MỞ KHÓA"){ chooseUnlockDuration() })
        root.addView(button("XEM / ĐẶT HÌNH NỀN ĐỘNG"){ openWallpaperPicker() })
        root.addView(TextView(this).apply {
            text="Hình nền chính hiển thị ảnh tĩnh. Hiệu ứng GPU chỉ chạy trong khoảnh khắc mở khóa."
            textSize=11f; setTextColor(Color.rgb(145,148,163)); setPadding(0,dp(16),0,0)
        })
        setContentView(root)
        showImage()
    }

    override fun onResume() {
        super.onResume()
        startPreviewMotion()
    }

    override fun onPause() {
        stopPreviewMotion()
        super.onPause()
    }

    private fun button(label:String, action:()->Unit)=Button(this).apply {
        text=label; isAllCaps=false; textSize=14f; setTextColor(Color.WHITE)
        setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(65,58,110)))
        setOnClickListener{action()}
        layoutParams=LinearLayout.LayoutParams(-1,dp(54)).also{it.topMargin=dp(10)}
    }

    private fun openGallery() {
        val intent=if(Build.VERSION.SDK_INT>=33) Intent(MediaStore.ACTION_PICK_IMAGES).apply{type="image/*"}
        else Intent(Intent.ACTION_GET_CONTENT).apply{type="image/*";addCategory(Intent.CATEGORY_OPENABLE)}
        try { startActivityForResult(intent,requestPick) }
        catch(_:Exception) {
            startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).apply{
                type="image/*";addCategory(Intent.CATEGORY_OPENABLE)
            },requestPick)
        }
    }

    @Deprecated("Prototype callback")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode!=requestPick || resultCode!=RESULT_OK) return
        val uri=data?.data ?: return
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(imageFile).use { output -> input.copyTo(output) }
            } ?: throw IllegalStateException("Không đọc được ảnh")
            prefs.edit().putString("image_file",imageFile.absolutePath).apply()
            showImage()
            Toast.makeText(this,"Đã chọn ảnh từ thư viện",Toast.LENGTH_SHORT).show()
        } catch(e:Exception) {
            Toast.makeText(this,"Lỗi đọc ảnh: ${e.localizedMessage}",Toast.LENGTH_LONG).show()
        }
    }

    private fun showImage() {
        if(!imageFile.exists()) {
            preview.setImageDrawable(null); status.text="Chưa chọn ảnh"; return
        }
        val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        BitmapFactory.decodeFile(imageFile.absolutePath,bounds)
        var sample=1
        while(bounds.outWidth/(sample*2)>=1200 && bounds.outHeight/(sample*2)>=1200) sample*=2
        val bmp=BitmapFactory.decodeFile(imageFile.absolutePath,BitmapFactory.Options().apply{inSampleSize=sample})
        if(bmp!=null) {
            preview.setImageBitmap(bmp)
            status.text="Ảnh đã sẵn sàng • ${imageFile.name}"
            startPreviewMotion()
        } else status.text="Không đọc được ảnh. Hãy chọn ảnh khác."
    }

    private fun chooseEffect() {
        AlertDialog.Builder(this).setTitle("Chọn hiệu ứng").setSingleChoiceItems(
            effectNames, prefs.getInt("effect_id",0).coerceIn(0,5)
        ) { dialog, which ->
            prefs.edit().putInt("effect_id",which).apply()
            effectLabel.text="Hiệu ứng: ${effectNames[which]}"
            resetPreviewTransform()
            startPreviewMotion()
            dialog.dismiss()
        }.setNegativeButton("Đóng",null).show()
    }


    private fun chooseUnlockDuration() {
        val current = prefs.getInt("unlock_duration_ms", 500).coerceIn(200, 1000)
        val seek = SeekBar(this).apply {
            max = 800
            progress = current - 200
        }
        val label = TextView(this).apply {
            text = "Thời gian: ${String.format("%.1f", current / 1000f)} giây"
            setTextColor(Color.WHITE)
            setPadding(dp(20), dp(12), dp(20), dp(4))
        }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                label.text = "Thời gian: ${String.format("%.1f", (progress + 200) / 1000f)} giây"
            }
            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) {}
        })
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(label)
            addView(seek, LinearLayout.LayoutParams(-1, dp(52)).apply {
                leftMargin = dp(20); rightMargin = dp(20)
            })
        }
        AlertDialog.Builder(this).setTitle("Thời gian hiệu ứng")
            .setView(content)
            .setPositiveButton("Lưu") { _, _ ->
                prefs.edit().putInt("unlock_duration_ms", seek.progress + 200).apply()
            }
            .setNegativeButton("Hủy", null).show()
    }

    private fun startPreviewMotion() {
        if(!::preview.isInitialized || !imageFile.exists()) return
        stopPreviewMotion()
        val effect=prefs.getInt("effect_id",3).coerceIn(0,3)
        previewAnimator=ValueAnimator.ofFloat(0f,1f).apply {
            duration=4200L
            repeatCount=ValueAnimator.INFINITE
            repeatMode=ValueAnimator.REVERSE
            interpolator=LinearInterpolator()
            addUpdateListener { animator ->
                val t=animator.animatedValue as Float
                when(effect) {
                    0 -> { preview.translationX=(t-.5f)*dp(72); preview.translationY=(t-.5f)*dp(16); preview.scaleX=1.16f; preview.scaleY=1.16f }
                    1 -> { val s=1.12f+t*.08f; preview.scaleX=s; preview.scaleY=s; preview.rotation=(t-.5f)*11f }
                    2 -> { preview.scaleX=1.15f+t*.08f; preview.scaleY=1.15f-t*.04f; preview.translationY=(t-.5f)*dp(30) }
                    else -> { val s=1.06f+t*.26f; preview.scaleX=s; preview.scaleY=s; preview.translationX=(t-.5f)*dp(24) }
                }
            }
            start()
        }
    }

    private fun resetPreviewTransform() {
        preview.scaleX=1f; preview.scaleY=1f; preview.translationX=0f; preview.translationY=0f; preview.rotation=0f
    }

    private fun stopPreviewMotion() {
        previewAnimator?.cancel()
        previewAnimator=null
        if(::preview.isInitialized) resetPreviewTransform()
    }

    private fun openWallpaperPicker() {
        if (!imageFile.exists()) {
            Toast.makeText(this, "Hãy chọn ảnh trước khi đặt hình nền", Toast.LENGTH_LONG).show()
            return
        }

        val component = ComponentName(this, FlowWallpaperService::class.java)
        val attempts: Array<Intent> = arrayOf(
            Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component)
            },
            Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)
        )

        var lastError: Exception? = null
        for (intent in attempts) {
            try {
                if (intent.resolveActivity(packageManager) == null) {
                    lastError = IllegalStateException("Không tìm thấy trình chọn hình nền động")
                    continue
                }
                startActivity(intent)
                Toast.makeText(this, "Đã mở yêu cầu trình chọn hình nền động. Hãy xác nhận trong màn hình hệ thống.", Toast.LENGTH_LONG).show()
                return
            } catch (e: Exception) {
                lastError = e
            }
        }

        android.app.AlertDialog.Builder(this)
            .setTitle("Không mở được trình đặt hình nền")
            .setMessage(
                "HyperOS không cung cấp trình xử lý hình nền động cho ứng dụng. " +
                "Hãy thử mở Cài đặt > Hình nền > Hình nền động và tìm Flow Motion Wallpaper.\\n\\n" +
                "Chi tiết: ${lastError?.localizedMessage ?: "Không có ứng dụng xử lý yêu cầu"}"
            )
            .setPositiveButton("Đóng", null)
            .show()
    }
    private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
}