@file:Suppress("DEPRECATION")
package app.snapfit

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast

/** Invisible activity: closes the quick-settings panel, asks projection permission if needed, then starts the service. */
class TriggerActivity : Activity() {
    private var mode = "arm"
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        mode = intent.getStringExtra("mode") ?: "arm"
        if (mode == "long" && GestureService.inst == null) {
            Toast.makeText(this, "Aktifkan SnapFit di Aksesibilitas dulu", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish(); return
        }
        if (CaptureService.running) { go(0, null); finish() }
        else startActivityForResult(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent(), 1)
    }
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        if (res == RESULT_OK && data != null) go(res, data)
        finish()
    }
    private fun go(code: Int, data: Intent?) {
        startForegroundService(Intent(this, CaptureService::class.java).setAction(mode).putExtra("code", code).putExtra("data", data))
    }
}
