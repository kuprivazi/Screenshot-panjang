package app.snapfit

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import java.io.ByteArrayOutputStream

object P {
    fun sp(c: Context) = c.getSharedPreferences("p", 0)
    /** 0=Low 100KB, 1=Medium 300KB, 2=Max 1MB, 3=Custom */
    fun targetBytes(c: Context): Long {
        val s = sp(c)
        val kb = when (s.getInt("m", 1)) {
            0 -> 100; 1 -> 300; 2 -> 1000
            else -> s.getInt("kb", 500).coerceIn(20, 5000)
        }
        return kb * 1000L - 500
    }
}

object Enc {
    @Suppress("DEPRECATION")
    private fun comp(b: Bitmap, q: Int): ByteArray {
        val o = ByteArrayOutputStream()
        val f = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        b.compress(f, q, o)
        return o.toByteArray()
    }

    /** Biggest quality that fits [target]; shrinks dimensions only if quality 35 is still too big. */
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
