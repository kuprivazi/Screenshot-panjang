package app.snapfit

import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.view.*
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.min

/** Gambar + kotak crop. Tarik sudut/sisi untuk memotong, geser 1 jari = pan, cubit = zoom, ketuk 2x = pas layar. */
class CropView(ctx: Context, private val bmp: Bitmap) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val bw = bmp.width.toFloat()
    private val bh = bmp.height.toFloat()
    val crop = RectF(0f, 0f, bw, bh)
    var onChange: (() -> Unit)? = null

    private var s = 1f; private var tx = 0f; private var ty = 0f; private var minS = 0.1f
    private val m = Matrix()
    private val pBmp = Paint(Paint.FILTER_BITMAP_FLAG)
    private val pLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 1.5f * d }
    private val pGrid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55FFFFFF; style = Paint.Style.STROKE; strokeWidth = d }
    private val pCor = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 4 * d; strokeCap = Paint.Cap.ROUND }
    private val slop = 32 * d
    private val minSz = 40f
    private val L = 2; private val T = 4; private val R = 8; private val B = 16
    private var drag = 0; private var lx = 0f; private var ly = 0f

    private val sd = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(e: ScaleGestureDetector): Boolean {
            val ns = (s * e.scaleFactor).coerceIn(minS, minS * 20)
            tx = e.focusX - (e.focusX - tx) * (ns / s)
            ty = e.focusY - (e.focusY - ty) * (ns / s)
            s = ns; invalidate(); return true
        }
    })
    private val gd = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDoubleTap(e: MotionEvent): Boolean { fit(); return true }
    })

    private fun fit() {
        val aw = (width - paddingLeft - paddingRight).toFloat()
        val ah = (height - paddingTop - paddingBottom).toFloat()
        if (aw <= 0 || ah <= 0) return
        s = min(aw / bw, ah / bh); minS = s * 0.5f
        tx = paddingLeft + (aw - bw * s) / 2; ty = paddingTop + (ah - bh * s) / 2
        invalidate()
    }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { fit() }

    private fun sr() = RectF(crop.left * s + tx, crop.top * s + ty, crop.right * s + tx, crop.bottom * s + ty)

    override fun onDraw(c: Canvas) {
        m.setScale(s, s); m.postTranslate(tx, ty)
        c.drawBitmap(bmp, m, pBmp)
        val r = sr()
        c.save(); c.clipRect(tx, ty, tx + bw * s, ty + bh * s); c.clipOutRect(r); c.drawColor(0xB0000000.toInt()); c.restore()
        c.drawRect(r, pLine)
        val w3 = r.width() / 3; val h3 = r.height() / 3
        for (i in 1..2) {
            c.drawLine(r.left + w3 * i, r.top, r.left + w3 * i, r.bottom, pGrid)
            c.drawLine(r.left, r.top + h3 * i, r.right, r.top + h3 * i, pGrid)
        }
        val k = min(22 * d, min(r.width(), r.height()) / 3)
        c.drawLine(r.left, r.top, r.left + k, r.top, pCor); c.drawLine(r.left, r.top, r.left, r.top + k, pCor)
        c.drawLine(r.right, r.top, r.right - k, r.top, pCor); c.drawLine(r.right, r.top, r.right, r.top + k, pCor)
        c.drawLine(r.left, r.bottom, r.left + k, r.bottom, pCor); c.drawLine(r.left, r.bottom, r.left, r.bottom - k, pCor)
        c.drawLine(r.right, r.bottom, r.right - k, r.bottom, pCor); c.drawLine(r.right, r.bottom, r.right, r.bottom - k, pCor)
        val e = 10 * d; val cx = r.centerX(); val cy = r.centerY()
        c.drawLine(cx - e, r.top, cx + e, r.top, pCor); c.drawLine(cx - e, r.bottom, cx + e, r.bottom, pCor)
        c.drawLine(r.left, cy - e, r.left, cy + e, pCor); c.drawLine(r.right, cy - e, r.right, cy + e, pCor)
    }

    private fun hit(x: Float, y: Float): Int {
        val r = sr(); val t = slop
        val inX = x > r.left - t && x < r.right + t
        val inY = y > r.top - t && y < r.bottom + t
        var mk = 0
        if (abs(x - r.left) < t && inY) mk = mk or L
        if (abs(x - r.right) < t && inY) mk = mk or R
        if (abs(y - r.top) < t && inX) mk = mk or T
        if (abs(y - r.bottom) < t && inX) mk = mk or B
        if ((mk and L) != 0 && (mk and R) != 0) mk = mk and (if (abs(x - r.left) < abs(x - r.right)) R.inv() else L.inv())
        if ((mk and T) != 0 && (mk and B) != 0) mk = mk and (if (abs(y - r.top) < abs(y - r.bottom)) B.inv() else T.inv())
        return if (mk == 0) 1 else mk
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        sd.onTouchEvent(e); gd.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { lx = e.x; ly = e.y; drag = hit(e.x, e.y); parent?.requestDisallowInterceptTouchEvent(true) }
            MotionEvent.ACTION_POINTER_DOWN -> drag = 0
            MotionEvent.ACTION_POINTER_UP -> {
                val i = if (e.actionIndex == 0) 1 else 0
                lx = e.getX(i); ly = e.getY(i); drag = 1
            }
            MotionEvent.ACTION_MOVE -> {
                if (sd.isInProgress || e.pointerCount > 1) return true
                val dx = e.x - lx; val dy = e.y - ly; lx = e.x; ly = e.y
                if (drag == 1) { tx += dx; ty += dy }
                else if (drag != 0) {
                    val ix = dx / s; val iy = dy / s
                    if ((drag and L) != 0) crop.left = (crop.left + ix).coerceIn(0f, crop.right - minSz)
                    if ((drag and R) != 0) crop.right = (crop.right + ix).coerceIn(crop.left + minSz, bw)
                    if ((drag and T) != 0) crop.top = (crop.top + iy).coerceIn(0f, crop.bottom - minSz)
                    if ((drag and B) != 0) crop.bottom = (crop.bottom + iy).coerceIn(crop.top + minSz, bh)
                    onChange?.invoke()
                }
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> drag = 0
        }
        return true
    }

    fun reset() { crop.set(0f, 0f, bw, bh); fit(); onChange?.invoke() }

    fun cropped(): Bitmap {
        val l = crop.left.toInt().coerceIn(0, bmp.width - 1)
        val t = crop.top.toInt().coerceIn(0, bmp.height - 1)
        val w = (crop.right.toInt() - l).coerceIn(1, bmp.width - l)
        val h = (crop.bottom.toInt() - t).coerceIn(1, bmp.height - t)
        return Bitmap.createBitmap(bmp, l, t, w, h)
    }
}

/** Layar edit hasil screenshot (ditampilkan sebagai overlay penuh). */
class Editor(
    ctx: Context, bmp: Bitmap,
    private val onClose: () -> Unit,
    private val onDone: (Bitmap, Boolean) -> Unit
) : FrameLayout(ctx) {
    init {
        val d = ctx.resources.displayMetrics.density
        fun dp(x: Int) = (x * d).toInt()
        fun res(n: String) = ctx.resources.getIdentifier(n, "dimen", "android")
            .let { if (it > 0) ctx.resources.getDimensionPixelSize(it) else 0 }
        val MP = -1; val WC = -2
        val sb = res("status_bar_height"); val nb = res("navigation_bar_height")
        setBackgroundColor(0xF2101216.toInt())
        isFocusableInTouchMode = true

        val cv = CropView(ctx, bmp).apply { setPadding(dp(14), sb + dp(64), dp(14), nb + dp(200)) }
        addView(cv, FrameLayout.LayoutParams(MP, MP))

        fun pill(t: String, c: Int, bgc: Int = 0xFF23262E.toInt()) = TextView(ctx).apply {
            text = t; textSize = 14f; setTextColor(c); gravity = Gravity.CENTER
            setPadding(dp(16), dp(10), dp(16), dp(10)); background = Ui.bg(bgc, dp(22).toFloat())
        }
        val top = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), sb + dp(10), dp(16), dp(6)) }
        val dims = TextView(ctx).apply { textSize = 13f; setTextColor(0xFFB8BECC.toInt()); gravity = Gravity.CENTER }
        top.addView(pill("✕", Color.WHITE).apply { setOnClickListener { onClose() } })
        top.addView(dims, LinearLayout.LayoutParams(0, WC, 1f))
        top.addView(pill("Reset", 0xFF6FA8FF.toInt()).apply { setOnClickListener { cv.reset() } })
        addView(top, FrameLayout.LayoutParams(MP, WC, Gravity.TOP))
        cv.onChange = { dims.text = "${cv.crop.width().toInt()} × ${cv.crop.height().toInt()} px" }
        cv.onChange?.invoke()

        val rad = dp(26).toFloat()
        val panel = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), nb + dp(16))
            background = GradientDrawable().apply { setColor(0xFF1B1E25.toInt()); cornerRadii = floatArrayOf(rad, rad, rad, rad, 0f, 0f, 0f, 0f) }
        }
        panel.addView(TextView(ctx).apply { text = "Ukuran file (JPG)"; textSize = 12f; setTextColor(0xFF8B92A3.toInt()); setPadding(dp(4), 0, 0, dp(8)) })
        panel.addView(Ui.chipRow(ctx, true) {})
        val share = pill("Bagikan", Color.WHITE, 0xFF2A2E38.toInt())
        val save = pill("Simpan", Color.WHITE, Ui.PRIMARY).apply { setTypeface(null, Typeface.BOLD) }
        fun go(sh: Boolean) {
            save.text = "Menyimpan…"; save.isEnabled = false; share.isEnabled = false
            onDone(cv.cropped(), sh)
        }
        share.setOnClickListener { go(true) }
        save.setOnClickListener { go(false) }
        val row = LinearLayout(ctx)
        row.addView(share, LinearLayout.LayoutParams(0, WC, 1f).apply { setMargins(dp(3), 0, dp(6), 0) })
        row.addView(save, LinearLayout.LayoutParams(0, WC, 1.5f).apply { setMargins(dp(6), 0, dp(3), 0) })
        panel.addView(row, LinearLayout.LayoutParams(MP, WC).apply { topMargin = dp(14) })
        addView(panel, FrameLayout.LayoutParams(MP, WC, Gravity.BOTTOM))

        // animasi masuk: kilat putih, gambar mengecil ke tempat, panel naik
        val flash = View(ctx).apply { setBackgroundColor(Color.WHITE) }
        addView(flash, FrameLayout.LayoutParams(MP, MP))
        flash.animate().alpha(0f).setDuration(300).withEndAction { removeView(flash) }.start()
        cv.scaleX = 1.07f; cv.scaleY = 1.07f
        cv.animate().scaleX(1f).scaleY(1f).setDuration(260).start()
        panel.translationY = dp(320).toFloat()
        panel.animate().translationY(0f).setDuration(300).start()
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode == KeyEvent.KEYCODE_BACK) { if (e.action == KeyEvent.ACTION_UP) onClose(); return true }
        return super.dispatchKeyEvent(e)
    }
}
