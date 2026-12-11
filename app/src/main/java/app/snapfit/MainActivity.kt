package app.snapfit

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*

class MainActivity : Activity() {
    private lateinit var kb: EditText
    private lateinit var dot: View
    private lateinit var status: TextView
    private lateinit var enable: TextView

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val bgc = 0xFFF3F5F9.toInt()
        window.statusBarColor = bgc; window.navigationBarColor = bgc
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val d = resources.displayMetrics.density
        fun dp(x: Int) = (x * d).toInt()
        val MP = -1; val WC = -2
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(24), dp(18), dp(28)) }

        // header
        val hdr = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher)
            background = Ui.bg(Ui.PRIMARY, dp(16).toFloat()); clipToOutline = true
        }
        hdr.addView(logo, LinearLayout.LayoutParams(dp(58), dp(58)))
        val ht = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, 0, 0) }
        ht.addView(TextView(this).apply { text = "SnapFit"; textSize = 26f; setTypeface(null, Typeface.BOLD); setTextColor(0xFF11151C.toInt()) })
        ht.addView(TextView(this).apply { text = "Screenshot ringan • hasil JPG sesuai ukuran"; textSize = 13f; setTextColor(0xFF6B7280.toInt()) })
        hdr.addView(ht)
        root.addView(hdr)

        fun card(title: String?): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = Ui.bg(Color.WHITE, dp(20).toFloat()); setPadding(dp(16), dp(16), dp(16), dp(16))
            if (title != null) addView(TextView(context).apply {
                text = title; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(0xFF11151C.toInt()); setPadding(0, 0, 0, dp(10))
            })
        }.also { root.addView(it, LinearLayout.LayoutParams(MP, WC).apply { topMargin = dp(16) }) }
        fun btn(t: String, primary: Boolean, f: () -> Unit) = TextView(this).apply {
            text = t; textSize = 14f; gravity = Gravity.CENTER; setTypeface(null, Typeface.BOLD)
            setTextColor(if (primary) Color.WHITE else Ui.PRIMARY)
            background = Ui.bg(if (primary) Ui.PRIMARY else 0xFFE6F0FF.toInt(), dp(14).toFloat())
            setPadding(dp(12), dp(13), dp(12), dp(13)); setOnClickListener { f() }
        }

        // status
        val c1 = card(null)
        val sr = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        dot = View(this)
        status = TextView(this).apply { textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(0xFF11151C.toInt()); setPadding(dp(10), 0, 0, 0) }
        sr.addView(dot, LinearLayout.LayoutParams(dp(12), dp(12))); sr.addView(status)
        c1.addView(sr)
        enable = btn("Aktifkan di Aksesibilitas", true) { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        c1.addView(enable, LinearLayout.LayoutParams(MP, WC).apply { topMargin = dp(12) })

        // ukuran
        val c2 = card("Ukuran hasil (JPG)")
        kb = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER; hint = "Custom, dalam KB"; textSize = 14f
            setText(P.sp(this@MainActivity).getInt("kb", 500).toString())
            background = Ui.bg(0xFFF0F2F7.toInt(), dp(12).toFloat()); setPadding(dp(14), dp(10), dp(14), dp(10))
            visibility = if (P.sp(this@MainActivity).getInt("m", 1) == 3) View.VISIBLE else View.GONE
        }
        c2.addView(Ui.chipRow(this, false) { kb.visibility = if (it == 3) View.VISIBLE else View.GONE })
        c2.addView(kb, LinearLayout.LayoutParams(MP, WC).apply { topMargin = dp(10) })

        // cara pakai
        val c3 = card("Cara pakai")
        c3.addView(TextView(this).apply {
            textSize = 13.5f; setTextColor(0xFF4A5160.toInt()); setLineSpacing(0f, 1.2f)
            text = "1. Aktifkan SnapFit di Aksesibilitas (sekali saja, tetap aktif sampai HP di-restart).\n\n" +
                "2. Tarik panel notifikasi → ikon edit (pensil) → seret tile \"SnapFit\" dan \"SnapFit Panjang\" ke panel atas.\n\n" +
                "3. Ketuk tile. Layar menampilkan hasil; tarik sudut/sisi kotak untuk memotong, pilih ukuran file, lalu Simpan atau Bagikan.\n\n" +
                "Hasil tersimpan di Pictures/SnapFit."
        })
        val c4 = card("Agar tidak dimatikan sistem")
        c4.addView(TextView(this).apply {
            textSize = 13.5f; setTextColor(0xFF4A5160.toInt()); text = "Di HP Xiaomi/Oppo/Vivo, izinkan Autostart dan set Baterai ke \"Tanpa batasan\" untuk SnapFit."
        })
        c4.addView(btn("Buka pengaturan aplikasi", false) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }, LinearLayout.LayoutParams(MP, WC).apply { topMargin = dp(12) })

        setContentView(ScrollView(this).apply { setBackgroundColor(bgc); addView(root) })
    }

    override fun onResume() {
        super.onResume()
        val on = GestureService.inst != null
        dot.background = Ui.bg(if (on) 0xFF22C55E.toInt() else 0xFFF59E0B.toInt(), 100f)
        status.text = if (on) "Aktif — siap mengambil screenshot" else "Belum aktif"
        enable.visibility = if (on) View.GONE else View.VISIBLE
    }

    override fun onPause() {
        super.onPause()
        kb.text.toString().toIntOrNull()?.let { P.sp(this).edit().putInt("kb", it).apply() }
    }
}
