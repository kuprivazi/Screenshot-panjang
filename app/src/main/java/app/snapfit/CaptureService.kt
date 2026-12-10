@file:Suppress("DEPRECATION")
package app.snapfit

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.*
import android.content.ContentValues
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.*
import android.graphics.drawable.Icon
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import android.util.DisplayMetrics
import android.view.WindowManager
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class CaptureService : Service() {
    companion object { @Volatile var running = false }

    private val lock = Any()
    private val ui = Handler(Looper.getMainLooper())
    private var mp: MediaProjection? = null
    private var vd: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var last: Image? = null
    @Volatile private var busy = false

    override fun onBind(i: Intent?): IBinder? = null
    override fun onCreate() { running = true }

    override fun onDestroy() {
        running = false
        vd?.release(); reader?.close()
        synchronized(lock) { last?.close(); last = null }
        try { mp?.stop() } catch (_: Exception) {}
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val act = i?.action ?: "arm"
        if (act == "stop") { stopSelf(); return START_NOT_STICKY }
        val data = i?.getParcelableExtra<Intent>("data")
        if (mp == null && (i == null || data == null)) { stopSelf(); return START_NOT_STICKY }
        startFg()
        if (mp == null && i != null && data != null) setup(i.getIntExtra("code", 0), data)
        when (act) {
            "shot" -> Thread { Thread.sleep(800); shot() }.start()
            "long" -> Thread { Thread.sleep(800); long() }.start()
        }
        return START_NOT_STICKY
    }

    private fun startFg() {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("c", "SnapFit", NotificationManager.IMPORTANCE_LOW))
        fun act(a: String, t: String): Notification.Action {
            val pi = PendingIntent.getService(this, a.hashCode(), Intent(this, CaptureService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE)
            return Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_tile), t, pi).build()
        }
        val n = Notification.Builder(this, "c").setSmallIcon(R.drawable.ic_tile)
            .setContentTitle("SnapFit aktif").setContentText("Siap mengambil screenshot").setOngoing(true)
            .addAction(act("shot", "Screenshot")).addAction(act("long", "Panjang")).addAction(act("stop", "Stop")).build()
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
    }

    private fun setup(code: Int, data: Intent) {
        val m = getSystemService(MediaProjectionManager::class.java).getMediaProjection(code, data)
        m.registerCallback(object : MediaProjection.Callback() { override fun onStop() { ui.post { stopSelf() } } }, ui)
        val dm = DisplayMetrics()
        getSystemService(WindowManager::class.java).defaultDisplay.getRealMetrics(dm)
        val r = ImageReader.newInstance(dm.widthPixels, dm.heightPixels, PixelFormat.RGBA_8888, 3)
        r.setOnImageAvailableListener({ x ->
            synchronized(lock) {
                val n = try { x.acquireLatestImage() } catch (_: Exception) { null }
                if (n != null) { last?.close(); last = n }
            }
        }, ui)
        vd = m.createVirtualDisplay("snapfit", dm.widthPixels, dm.heightPixels, dm.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, null)
        mp = m; reader = r
    }

    private fun grab(): Bitmap? {
        repeat(10) {
            synchronized(lock) {
                val img = last
                if (img != null) {
                    val p = img.planes[0]
                    val pad = (p.rowStride - p.pixelStride * img.width) / p.pixelStride
                    val b = Bitmap.createBitmap(img.width + pad, img.height, Bitmap.Config.ARGB_8888)
                    b.copyPixelsFromBuffer(p.buffer)
                    return if (pad == 0) b else Bitmap.createBitmap(b, 0, 0, img.width, img.height).also { b.recycle() }
                }
            }
            Thread.sleep(150)
        }
        return null
    }

    private fun toast(s: String) {
        ui.post { Toast.makeText(this, s, Toast.LENGTH_LONG).show() }
    }

    private fun save(bm: Bitmap) {
        val bytes = Enc.fit(bm, P.targetBytes(this))
        val cv = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "SS_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".webp")
            put(MediaStore.Images.Media.MIME_TYPE, "image/webp")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SnapFit")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: return toast("Gagal menyimpan")
        contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
        cv.clear(); cv.put(MediaStore.Images.Media.IS_PENDING, 0)
        contentResolver.update(uri, cv, null, null)
        toast("Tersimpan: ${bytes.size / 1000} KB")
    }

    private fun shot() {
        if (busy) return
        busy = true
        try {
            val b = grab()
            if (b == null) toast("Gagal mengambil layar") else save(b)
        } catch (e: Throwable) { toast("Gagal: " + e.javaClass.simpleName) } finally { busy = false }
    }

    // ---- Long screenshot: swipe up, grab, find overlap, stitch ----
    private fun long() {
        if (busy) return
        busy = true
        try {
            val g = GestureService.inst ?: return
            val f = grab() ?: return
            val w = f.width; val h = f.height
            val nav = resources.getIdentifier("navigation_bar_height", "dimen", "android")
                .let { if (it > 0) resources.getDimensionPixelSize(it) else 0 }.coerceAtMost(h / 10)
            val he = h - nav
            val strips = ArrayList<Bitmap>()
            strips.add(Bitmap.createBitmap(f, 0, 0, w, he))
            var prev = IntArray(w * h).also { f.getPixels(it, 0, w, 0, 0, w, h) }
            f.recycle()
            for (n in 1..25) {
                if (!swipe(g, w, h)) break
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
            save(out)
        } catch (e: Throwable) { toast("Gagal: " + e.javaClass.simpleName) } finally { busy = false }
    }

    private fun swipe(g: GestureService, w: Int, h: Int): Boolean {
        val p = Path().apply { moveTo(w / 2f, h * 0.72f); lineTo(w / 2f, h * 0.28f) }
        val latch = CountDownLatch(1); var ok = false
        g.dispatchGesture(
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

    /** Scroll distance d (rows) such that cur[r] == prev[r+d]; -1 if not found. */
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
