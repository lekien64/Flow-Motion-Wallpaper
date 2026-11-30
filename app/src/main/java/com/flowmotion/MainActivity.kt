package com.flowmotion

import android.app.Activity
import android.app.WallpaperManager
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val pickImage = 1001
    private lateinit var status: TextView
    private val prefs by lazy { getSharedPreferences("flow_motion", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(9, 11, 18)
        window.navigationBarColor = Color.rgb(9, 11, 18)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(30), dp(22), dp(24))
            setBackgroundColor(Color.rgb(9, 11, 18))
        }

        val title = TextView(this).apply {
            text = "FLOW MOTION"
            textSize = 28f
            setTextColor(Color.WHITE)
            letterSpacing = 0.12f
        }
        root.addView(title)

        val subtitle = TextView(this).apply {
            text = "WALLPAPER STUDIO  •  V0.1"
            textSize = 12f
            setTextColor(Color.rgb(160, 157, 190))
            setPadding(0, dp(6), 0, dp(24))
        }
        root.addView(subtitle)

        val preview = TextView(this).apply {
            text = "Chọn một bức ảnh để bắt đầu\n\nẢnh của bạn sẽ được dùng làm hình nền động."
            gravity = Gravity.CENTER
            textSize = 17f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(23, 28, 41))
            setPadding(dp(18), dp(45), dp(18), dp(45))
        }
        root.addView(preview, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(210)
        ))

        status = TextView(this).apply {
            text = if (MotionNative.available) "Rust Motion Engine: đã nạp" else "Rust Motion Engine: chưa nạp"
            textSize = 12f
            setTextColor(Color.rgb(84, 220, 194))
            setPadding(0, dp(16), 0, dp(12))
        }
        root.addView(status)

        root.addView(actionButton("CHỌN ẢNH") { openImagePicker() })
        root.addView(actionButton("CHỌN HIỆU ỨNG") { chooseEffect() })
        root.addView(actionButton("ĐẶT HÌNH NỀN ĐỘNG") { openWallpaperPicker() })

        val note = TextView(this).apply {
            text = "Prototype V0.1 • Kotlin + Rust JNI + OpenGL ES shader samples\nBản đầu tập trung kiểm tra luồng chọn ảnh và cài live wallpaper."
            textSize = 11f
            setTextColor(Color.rgb(145, 148, 163))
            setPadding(0, dp(20), 0, 0)
        }
        root.addView(note)
        setContentView(root)

        prefs.getString("image_uri", null)?.let {
            status.text = "Đã chọn ảnh: ${displayName(Uri.parse(it))}"
        }
    }

    private fun actionButton(label: String, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 14f
            setTextColor(Color.WHITE)
            setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(65, 58, 110)))
            setOnClickListener { action() }
            val p = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54))
            p.topMargin = dp(10)
            layoutParams = p
        }

    private fun openImagePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, pickImage)
    }

    @Deprecated("Use Activity Result API in a later iteration")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == pickImage && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) { }
            prefs.edit().putString("image_uri", uri.toString()).apply()
            status.text = "Đã chọn ảnh: ${displayName(uri)}"
            Toast.makeText(this, "Đã lưu ảnh. Hãy đặt hình nền động.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun displayName(uri: Uri): String {
        return contentResolver.query(uri, null, null, null, null)?.use { c ->
            val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (i >= 0 && c.moveToFirst()) c.getString(i) else "Ảnh đã chọn"
        } ?: "Ảnh đã chọn"
    }

    private fun chooseEffect() {
        val names = arrayOf("Vertical Slice", "Circular Warp", "Liquid Ripple", "Dynamic Zoom")
        AlertDialog.Builder(this)
            .setTitle("Chọn hiệu ứng")
            .setItems(names) { _, which ->
                prefs.edit().putInt("effect_id", which).apply()
                status.text = "Hiệu ứng: ${names[which]}"
            }
            .show()
    }

    private fun openWallpaperPicker() {
        val component = ComponentName(this, FlowWallpaperService::class.java)
        val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
            putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component)
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
            startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
