package app.snapfit

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.MediaStore
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object P {
    fun sp(c: Context) = c.getSharedPreferences("p", 0)
    /** 0=Low 100KB, 1=Medium 300KB, 2=Tinggi 1MB, 3=Custom */
    fun targetBytes(c: Context): Long {
        val s = sp(c)
        val kb = when (s.getInt("m", 1)) {
            0 -> 100; 1 -> 300; 2 -> 1000
            else -> s.getInt("kb", 500).coerceIn(20, 5000)
        }
        return kb * 1000L - 500
    }
}

object Ui {
    val PRIMARY = 0xFF006EFF.toInt()
    fun bg(c: Int, r: Float) = GradientDrawable().apply { setColor(c); cornerRadius = r }

    /** Chip pilihan ukuran file (Low / Medium / Tinggi / Custom). */
    fun chipRow(ctx: Context, dark: Boolean, onPick: (Int) -> Unit): LinearLayout {
        val d = ctx.resources.displayMetrics.density
        val sp = P.sp(ctx)
        val row = LinearLayout(ctx)
        val tvs = ArrayList<TextView>()
        fun paint() {
            val sel = sp.getInt("m", 1)
            tvs.forEachIndexed { i, t ->
                val on = i == sel
                t.background = bg(if (on) PRIMARY else if (dark) 0xFF2A2E38.toInt() else 0xFFE8ECF3.toInt(), 14 * d)
                t.setTextColor(if (on) Color.WHITE else if (dark) 0xFFB8BECC.toInt() else 0xFF4A5160.toInt())
            }
        }
        listOf("Low\n<100 KB", "Medium\n<300 KB", "Tinggi\n<1 MB", "Custom\n${sp.getInt("kb", 500)} KB").forEachIndexed { i, l ->
            val t = TextView(ctx).apply {
                text = l; gravity = Gravity.CENTER; textSize = 12f
                setPadding(0, (10 * d).toInt(), 0, (10 * d).toInt())
                setOnClickListener { sp.edit().putInt("m", i).apply(); paint(); onPick(i) }
            }
            tvs.add(t)
            row.addView(t, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins((3 * d).toInt(), 0, (3 * d).toInt(), 0)
            })
        }
        paint()
        return row
    }
}

object Enc {
    private fun comp(b: Bitmap, q: Int): ByteArray {
        val o = ByteArrayOutputStream()
        b.compress(Bitmap.CompressFormat.JPEG, q, o)
        return o.toByteArray()
    }

    /** JPG dengan kualitas setinggi mungkin yang masih muat di [target]; resolusi baru dikecilkan jika kualitas 35 pun terlalu besar. */
    fun fit(src: Bitmap, target: Long): ByteArray {
        var bmp = src
        val m = maxOf(bmp.width, bmp.height)
        if (m > 16000) {
            val s = 16000f / m
            bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt(), (bmp.height * s).toInt(), true)
        }
        while (true) {
            var lo = 35; var hi = 95; var ok: ByteArray? = null
            while (lo <= hi) {
                val q = (lo + hi) / 2
                val b = comp(bmp, q)
                if (b.size <= target) { ok = b; lo = q + 1 } else hi = q - 1
            }
            if (ok != null) return ok
            val nw = (bmp.width * 0.85f).toInt()
            if (nw < 120) return comp(bmp, 35)
            bmp = Bitmap.createScaledBitmap(bmp, nw, maxOf(1, (bmp.height * 0.85f).toInt()), true)
        }
    }
}

object Store {
    fun saveJpeg(c: Context, bytes: ByteArray): Uri? {
        val cv = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "SS_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SnapFit")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = c.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: return null
        c.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
        cv.clear(); cv.put(MediaStore.Images.Media.IS_PENDING, 0)
        c.contentResolver.update(uri, cv, null, null)
        return uri
    }
}
