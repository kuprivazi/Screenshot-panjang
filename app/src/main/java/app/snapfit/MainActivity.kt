package app.snapfit

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.*

class MainActivity : Activity() {
    private lateinit var kb: EditText

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        val sp = P.sp(this)
        val d = resources.displayMetrics.density
        fun dp(x: Int) = (x * d).toInt()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(24), dp(20), dp(24)) }
        fun tv(t: String, sz: Float, bold: Boolean = false) = TextView(this).apply {
            text = t; textSize = sz; if (bold) setTypeface(null, Typeface.BOLD)
        }.also { root.addView(it) }

        tv("SnapFit", 28f, true)
        tv("Screenshot ringan dengan ukuran file yang bisa diatur.", 14f)
        tv("\nUkuran hasil", 16f, true)
        val rg = RadioGroup(this)
        listOf("Low (< 100 KB)", "Medium (< 300 KB)", "Maksimal (< 1 MB)", "Custom (isi KB di bawah)")
            .forEachIndexed { i, n -> rg.addView(RadioButton(this).apply { text = n; id = 100 + i }) }
        rg.check(100 + sp.getInt("m", 1))
        rg.setOnCheckedChangeListener { _, id -> sp.edit().putInt("m", id - 100).apply() }
        root.addView(rg)
        kb = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER; hint = "KB"; setText(sp.getInt("kb", 500).toString())
        }
        root.addView(kb)

        fun btn(t: String, f: () -> Unit) = Button(this).apply { text = t; setOnClickListener { f() } }.also { root.addView(it) }
        tv("\nLangkah", 16f, true)
        btn("1. Aktifkan SnapFit") { startActivity(Intent(this, TriggerActivity::class.java).putExtra("mode", "arm")) }
        btn("2. Aktifkan Aksesibilitas (SS panjang)") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        btn("Hentikan SnapFit") {
            if (CaptureService.running) startService(Intent(this, CaptureService::class.java).setAction("stop"))
        }
        tv("\n3. Tarik panel notifikasi, tekan ikon edit (pensil), lalu seret tile \"SnapFit\" dan \"SnapFit Panjang\" ke panel atas.\n\nScreenshot juga bisa lewat tombol di notifikasi SnapFit. Hasil tersimpan di Pictures/SnapFit.", 13f)
        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onPause() {
        super.onPause()
        kb.text.toString().toIntOrNull()?.let { P.sp(this).edit().putInt("kb", it).apply() }
    }
}
