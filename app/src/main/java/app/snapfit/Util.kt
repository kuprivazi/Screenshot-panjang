package app.snapfit

import android.content.Context
import android.graphics.Bitmap
import java.io.ByteArrayOutputStream

object P {
    fun sp(c: Context) = c.getSharedPreferences("p", 0)

    /** 0=Low 100KB, 1=Medium 300KB, 2=Max 1MB, 3=Custom */
    fun targetBytes(c: Context): Long {
        val s = sp(c)
        val kb = when (s.getInt("m", 1)) {
            0 -> 100
            1 -> 300
            2 -> 1000
            else -> s.getInt("kb", 500).coerceIn(20, 5000)
        }
        return kb * 1000L - 500
    }
}

object Enc {
    private fun comp(b: Bitmap, q: Int): ByteArray {
        val out = ByteArrayOutputStream()
        b.compress(Bitmap.CompressFormat.JPEG, q, out)
        return out.toByteArray()
    }

    /** Biggest JPEG quality that fits the target; reduces dimensions if needed. */
    fun fit(src: Bitmap, target: Long): ByteArray {
        var bmp = src
        val maxDimension = maxOf(bmp.width, bmp.height)

        if (maxDimension > 16000) {
            val scale = 16000f / maxDimension
            bmp = Bitmap.createScaledBitmap(
                bmp,
                (bmp.width * scale).toInt(),
                (bmp.height * scale).toInt(),
                true
            )
        }

        while (true) {
            var low = 35
            var high = 95
            var best: ByteArray? = null

            while (low <= high) {
                val quality = (low + high) / 2
                val bytes = comp(bmp, quality)
                if (bytes.size <= target) {
                    best = bytes
                    low = quality + 1
                } else {
                    high = quality - 1
                }
            }

            if (best != null) return best

            val newWidth = (bmp.width * 0.85f).toInt()
            if (newWidth < 120) return comp(bmp, 35)

            bmp = Bitmap.createScaledBitmap(
                bmp,
                newWidth,
                maxOf(1, (bmp.height * 0.85f).toInt()),
                true
            )
        }
    }
}
