package app.snapfit

import android.app.Activity
import android.content.ContentValues
import android.graphics.*
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CropActivity : Activity() {
    private lateinit var bitmap: Bitmap
    private lateinit var cropView: CropView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra("image_path")
        if (path.isNullOrBlank()) { finish(); return }
        bitmap = BitmapFactory.decodeFile(path) ?: run { finish(); return }
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(12), dp(12), dp(12)) }
        root.addView(TextView(this).apply { text = "Atur area screenshot"; textSize = 20f })
        root.addView(TextView(this).apply { text = "Geser bingkai untuk memindahkan. Tarik sudut kanan bawah untuk mengubah ukuran."; textSize = 13f })
        cropView = CropView(this, bitmap)
        root.addView(cropView, LinearLayout.LayoutParams(-1, 0, 1f))
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(Button(this).apply { text = "Asli"; setOnClickListener { cropView.resetCrop() } }, LinearLayout.LayoutParams(0, dp(52), 1f))
        actions.addView(Button(this).apply { text = "Simpan JPG"; setOnClickListener { saveCrop() } }, LinearLayout.LayoutParams(0, dp(52), 1f))
        root.addView(actions); setContentView(root)
    }
    private fun saveCrop() {
        try {
            val r = cropView.getBitmapCrop()
            val result = Bitmap.createBitmap(bitmap, r.left, r.top, r.width(), r.height())
            val bytes = Enc.fit(result, P.targetBytes(this)); result.recycle()
            val name = "SS_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name); put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SnapFit"); put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri: Uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: throw IllegalStateException("Tidak bisa membuat file")
            contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: throw IllegalStateException("Tidak bisa menulis file")
            values.clear(); values.put(MediaStore.Images.Media.IS_PENDING, 0); contentResolver.update(uri, values, null, null)
            Toast.makeText(this, "Tersimpan JPG: ${bytes.size / 1000} KB", Toast.LENGTH_LONG).show(); finish()
        } catch (e: Throwable) { Toast.makeText(this, "Gagal menyimpan: ${e.javaClass.simpleName}", Toast.LENGTH_LONG).show() }
    }
    override fun onDestroy() { super.onDestroy(); if (::bitmap.isInitialized && !bitmap.isRecycled) bitmap.recycle() }
}

private class CropView(context: android.content.Context, private val bitmap: Bitmap) : View(context) {
    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadePaint = Paint().apply { color = 0x99000000.toInt() }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 3f }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val rect = RectF(); private val imageRect = RectF()
    private var scale = 1f; private var offsetX = 0f; private var offsetY = 0f
    private var downX = 0f; private var downY = 0f; private var resize = false
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        scale = minOf(w.toFloat() / bitmap.width, h.toFloat() / bitmap.height)
        val dw = bitmap.width * scale; val dh = bitmap.height * scale
        offsetX = (w - dw) / 2f; offsetY = (h - dh) / 2f
        imageRect.set(offsetX, offsetY, offsetX + dw, offsetY + dh); resetCrop()
    }
    fun resetCrop() { if (imageRect.width() > 0f) rect.set(imageRect); invalidate() }
    override fun onDraw(canvas: Canvas) {
        canvas.drawBitmap(bitmap, null, imageRect, imagePaint)
        val outside = Path().apply { addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW); addRect(rect, Path.Direction.CCW) }
        canvas.drawPath(outside, shadePaint); canvas.drawRect(rect, borderPaint)
        listOf(rect.left to rect.top, rect.right to rect.top, rect.left to rect.bottom, rect.right to rect.bottom).forEach { canvas.drawCircle(it.first, it.second, 12f, handlePaint) }
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.action) {
            MotionEvent.ACTION_DOWN -> { downX=e.x; downY=e.y; resize=kotlin.math.abs(e.x-rect.right)<55f && kotlin.math.abs(e.y-rect.bottom)<55f; return true }
            MotionEvent.ACTION_MOVE -> {
                val dx=e.x-downX; val dy=e.y-downY
                if (resize) { rect.right=(rect.right+dx).coerceIn(rect.left+40f,imageRect.right); rect.bottom=(rect.bottom+dy).coerceIn(rect.top+40f,imageRect.bottom) }
                else { val rw=rect.width(); val rh=rect.height(); val l=(rect.left+dx).coerceIn(imageRect.left,imageRect.right-rw); val t=(rect.top+dy).coerceIn(imageRect.top,imageRect.bottom-rh); rect.set(l,t,l+rw,t+rh) }
                downX=e.x; downY=e.y; invalidate(); return true
            }
            MotionEvent.ACTION_UP -> return true
        }; return true
    }
    fun getBitmapCrop(): Rect {
        val l=((rect.left-offsetX)/scale).toInt().coerceIn(0,bitmap.width-1); val t=((rect.top-offsetY)/scale).toInt().coerceIn(0,bitmap.height-1)
        val r=((rect.right-offsetX)/scale).toInt().coerceIn(l+1,bitmap.width); val b=((rect.bottom-offsetY)/scale).toInt().coerceIn(t+1,bitmap.height)
        return Rect(l,t,r,b)
    }
}
