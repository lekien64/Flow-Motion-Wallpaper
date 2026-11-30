package com.flowmotion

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
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream

class MainActivity : Activity() {
    private val requestPick = 1001
    private lateinit var status: TextView
    private lateinit var preview: ImageView
    private val prefs by lazy { getSharedPreferences("flow_motion", MODE_PRIVATE) }
    private val imageFile by lazy { File(filesDir, "selected_wallpaper.jpg") }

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
            text="WALLPAPER STUDIO  •  V0.2"; textSize=12f
            setTextColor(Color.rgb(160,157,190)); setPadding(0,dp(6),0,dp(20))
        })
        preview=ImageView(this).apply {
            setBackgroundColor(Color.rgb(23,28,41)); scaleType=ImageView.ScaleType.CENTER_CROP
            contentDescription="Ảnh xem trước hình nền"
        }
        root.addView(preview,LinearLayout.LayoutParams(-1,dp(260)))
        status=TextView(this).apply {
            text="Chưa chọn ảnh"; textSize=13f; setTextColor(Color.rgb(84,220,194))
            setPadding(0,dp(12),0,dp(8))
        }
        root.addView(status)
        root.addView(button("CHỌN ẢNH TỪ THƯ VIỆN"){ openGallery() })
        root.addView(button("CHỌN HIỆU ỨNG"){ chooseEffect() })
        root.addView(button("XEM / ĐẶT HÌNH NỀN ĐỘNG"){ openWallpaperPicker() })
        root.addView(TextView(this).apply {
            text="Ảnh được lưu riêng trong ứng dụng để Wallpaper Engine đọc ổn định.\nV0.2 • Photo Picker + WallpaperService"
            textSize=11f; setTextColor(Color.rgb(145,148,163)); setPadding(0,dp(18),0,0)
        })
        setContentView(root)
        showImage()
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
            prefs.edit().putString("image_file",imageFile.absolutePath).remove("image_uri").apply()
            showImage()
            Toast.makeText(this,"Đã chọn ảnh từ thư viện",Toast.LENGTH_SHORT).show()
        } catch(e:Exception) {
            Toast.makeText(this,"Lỗi đọc ảnh: ${e.localizedMessage}",Toast.LENGTH_LONG).show()
        }
    }

    private fun showImage() {
        if(!imageFile.exists()) { preview.setImageDrawable(null);status.text="Chưa chọn ảnh";return }
        val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        BitmapFactory.decodeFile(imageFile.absolutePath,bounds)
        var sample=1
        while(bounds.outWidth/(sample*2)>=1200 && bounds.outHeight/(sample*2)>=1200) sample*=2
        val bmp=BitmapFactory.decodeFile(imageFile.absolutePath,BitmapFactory.Options().apply{inSampleSize=sample})
        if(bmp!=null){preview.setImageBitmap(bmp);status.text="Đã chọn ảnh • ${imageFile.name}"}
        else status.text="Không tạo được ảnh xem trước. Hãy chọn ảnh khác."
    }

    private fun chooseEffect() {
        val names=arrayOf("Vertical Slice","Circular Warp","Liquid Ripple","Dynamic Zoom")
        AlertDialog.Builder(this).setTitle("Chọn hiệu ứng").setItems(names){_,which->
            prefs.edit().putInt("effect_id",which).apply()
            Toast.makeText(this,"Đã chọn: ${names[which]}",Toast.LENGTH_SHORT).show()
        }.show()
    }

    private fun openWallpaperPicker() {
        if(!imageFile.exists()){Toast.makeText(this,"Hãy chọn ảnh trước",Toast.LENGTH_LONG).show();return}
        val component=ComponentName(this,FlowWallpaperService::class.java)
        val intent=Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply{
            putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,component)
        }
        try { startActivity(intent) }
        catch(e:Exception) {
            try { startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)) }
            catch(ex:Exception){Toast.makeText(this,"Không mở được trình đặt hình nền: ${ex.localizedMessage}",Toast.LENGTH_LONG).show()}
        }
    }
    private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
}