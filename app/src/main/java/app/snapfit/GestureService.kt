@file:Suppress("DEPRECATION")
package app.snapfit

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Satu-satunya "mesin" SnapFit. Selama service Aksesibilitas aktif (sampai HP restart / dimatikan),
 * screenshot bisa diambil kapan saja tanpa izin rekam layar dan tanpa notifikasi.
 */
class GestureService : AccessibilityService() {
    companion object { @Volatile var inst: GestureService? = null }

    private val ui = Handler(Looper.getMainLooper())
    private var overlay: View? = null
    @Volatile private var busy = false

    override fun onServiceConnected() { inst = this }
    override fun onUnbind(intent: Intent?): Boolean { inst = null; ui.post { dismiss() }; return super.onUnbind(intent) }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    private fun toast(s: String) = ui.post { Toast.makeText(this, s, Toast.LENGTH_LONG).show() }

    /** mode: "shot" atau "long". Jeda 700 ms supaya panel notifikasi sempat menutup. */
    fun request(mode: String) {
        if (busy) return
        busy = true
        Thread {
            try {
                Thread.sleep(700)
                val bm = if (mode == "long") long() else grab()
                if (bm == null) toast("Gagal mengambil layar") else ui.post { showEditor(bm) }
            } catch (e: Throwable) { toast("Gagal: " + e.javaClass.simpleName) } finally { busy = false }
        }.start()
    }

    private fun grab(): Bitmap? {
        repeat(4) {
            val latch = CountDownLatch(1)
            var out: Bitmap? = null
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(r: AccessibilityService.ScreenshotResult) {
                    val hb = r.hardwareBuffer
                    out = Bitmap.wrapHardwareBuffer(hb, r.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                    hb.close(); latch.countDown()
                }
                override fun onFailure(code: Int) { latch.countDown() }
            })
            latch.await(3, TimeUnit.SECONDS)
            val o = out
            if (o != null) return o
            Thread.sleep(1100) // batas sistem: min. ~1 detik antar screenshot
        }
        return null
    }

    // ---------- Editor overlay ----------
    private fun showEditor(bm: Bitmap) {
        dismiss()
        val lp = WindowManager.LayoutParams(
            -1, -1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        val v = Editor(this, bm, { dismiss() }, { cropped, share -> finishShot(cropped, share) })
        getSystemService(WindowManager::class.java).addView(v, lp)
        overlay = v
        v.requestFocus()
    }

    private fun dismiss() {
        overlay?.let { try { getSystemService(WindowManager::class.java).removeView(it) } catch (_: Exception) {} }
        overlay = null
    }

    private fun finishShot(bm: Bitmap, share: Boolean) {
        Thread {
            try {
                val bytes = Enc.fit(bm, P.targetBytes(this))
                val uri = Store.saveJpeg(this, bytes)
                ui.post {
                    dismiss()
                    if (uri == null) toast("Gagal menyimpan") else {
                        toast("Tersimpan • ${bytes.size / 1000} KB")
                        if (share) share(uri)
                    }
                }
            } catch (e: Throwable) { ui.post { dismiss() }; toast("Gagal menyimpan: " + e.javaClass.simpleName) }
        }.start()
    }

    private fun share(uri: Uri) {
        try {
            val i = Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(i, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {}
    }

    // ---------- Screenshot panjang: geser, ambil, cari irisan, sambung ----------
    private fun long(): Bitmap? {
        val f = grab() ?: return null
        val w = f.width; val h = f.height
        val nav = resources.getIdentifier("navigation_bar_height", "dimen", "android")
            .let { if (it > 0) resources.getDimensionPixelSize(it) else 0 }.coerceAtMost(h / 10)
        val he = h - nav
        val strips = ArrayList<Bitmap>()
        strips.add(Bitmap.createBitmap(f, 0, 0, w, he))
        var prev = IntArray(w * h).also { f.getPixels(it, 0, w, 0, 0, w, h) }
        f.recycle()
        for (n in 1..25) {
            if (!swipe(w, h)) break
            Thread.sleep(1100)
            val f2 = grab() ?: break
            val cur = IntArray(w * h).also { f2.getPixels(it, 0, w, 0, 0, w, h) }
            val d = if (same(prev, cur, w, he)) 0 else match(prev, cur, w, he)
            if (d < 6) { f2.recycle(); break }
            strips.add(Bitmap.createBitmap(f2, 0, he - d, w, d))
            f2.recycle(); prev = cur
        }
        val out = Bitmap.createBitmap(w, strips.sumOf { it.height }, Bitmap.Config.ARGB_8888)
        val c = Canvas(out); var y = 0f
        for (s in strips) { c.drawBitmap(s, 0f, y, null); y += s.height; s.recycle() }
        return out
    }

    private fun swipe(w: Int, h: Int): Boolean {
        val p = Path().apply { moveTo(w / 2f, h * 0.72f); lineTo(w / 2f, h * 0.28f) }
        val latch = CountDownLatch(1); var ok = false
        dispatchGesture(
            GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 600)).build(),
            object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(x: GestureDescription?) { ok = true; latch.countDown() }
                override fun onCancelled(x: GestureDescription?) { latch.countDown() }
            }, null)
        latch.await(3, TimeUnit.SECONDS)
        return ok
    }

    private fun same(a: IntArray, b: IntArray, w: Int, he: Int): Boolean {
        var y = 0
        while (y < he) { var x = 0; while (x < w) { if (a[y * w + x] != b[y * w + x]) return false; x += 7 }; y += 5 }
        return true
    }

    /** Jarak scroll d (baris) sehingga cur[r] == prev[r+d]; -1 jika tidak ketemu. */
    private fun match(a: IntArray, b: IntArray, w: Int, he: Int): Int {
        val bh = 48; val xe = (w * 0.9f).toInt()
        var y0 = -1
        for (fr in floatArrayOf(0.3f, 0.4f, 0.5f, 0.2f, 0.6f)) {
            val y = (he * fr).toInt(); val set = HashSet<Int>()
            var r = 0
            while (r < bh && set.size <= 12) { var x = 0; while (x < xe) { set.add(b[(y + r) * w + x]); x += 3 }; r += 2 }
            if (set.size > 12) { y0 = y; break }
        }
        if (y0 < 0) return -1
        var d = 1
        while (y0 + d + bh <= he) {
            var ok = true; var r = 0
            loop@ while (r < bh) {
                val ao = (y0 + d + r) * w; val bo = (y0 + r) * w; var x = 0
                while (x < xe) { if (a[ao + x] != b[bo + x]) { ok = false; break@loop }; x += 3 }
                r += 2
            }
            if (ok) return d
            d++
        }
        return -1
    }
}
