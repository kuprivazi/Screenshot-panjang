package app.snapfit

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast

/** Activity transparan: dipakai tile agar panel notifikasi menutup, lalu menyuruh service mengambil screenshot. */
class TriggerActivity : Activity() {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val svc = GestureService.inst
        if (svc == null) {
            Toast.makeText(this, "Aktifkan SnapFit di Aksesibilitas dulu", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } else svc.request(intent.getStringExtra("mode") ?: "shot")
        finish()
    }
}
