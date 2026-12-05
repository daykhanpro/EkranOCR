package com.example.ekranocr

import android.Manifest
import android.content.Intent
import android.graphics.ImageDecoder
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.concurrent.thread
import kotlin.math.max

class MainActivity : ComponentActivity() {

    private val captureRequest =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            if (result.resultCode == RESULT_OK && data != null) {
                startForegroundService(
                    Intent(this, CaptureService::class.java)
                        .putExtra(CaptureService.CODE, result.resultCode)
                        .putExtra(CaptureService.DATA, data)
                )
                moveTaskToBack(true)
            }
        }

    private val notificationRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { askCapture() }

    private val photoRequest =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) readPhoto(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.safeDrawingPadding().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Ekran OCR", style = MaterialTheme.typography.headlineMedium)
                        Button(::start, Modifier.fillMaxWidth()) { Text("Ýüzýän düwmäni başlat") }
                        OutlinedButton(::stop, Modifier.fillMaxWidth()) { Text("Duruz") }
                        OutlinedButton(::pickPhoto, Modifier.fillMaxWidth()) { Text("Suratdan oka") }
                    }
                }
            }
        }
    }

    private fun start() {
        if (!Settings.canDrawOverlays(this)) {
            toast("Beýleki programmalaryň üstünde görkezmäge rugsat beriň")
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        } else if (Build.VERSION.SDK_INT >= 33) {
            notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            askCapture()
        }
    }

    private fun askCapture() {
        val manager = getSystemService(MediaProjectionManager::class.java)
        val intent = if (Build.VERSION.SDK_INT >= 34) {
            manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        } else {
            manager.createScreenCaptureIntent()
        }
        captureRequest.launch(intent)
    }

    private fun stop() {
        stopService(Intent(this, CaptureService::class.java))
    }

    private fun pickPhoto() {
        photoRequest.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    private fun readPhoto(uri: Uri) {
        toast("Okalýar…")
        thread {
            val result = runCatching {
                val bitmap = ImageDecoder.decodeBitmap(
                    ImageDecoder.createSource(contentResolver, uri)
                ) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val sample = max(info.size.width, info.size.height) / 2500 + 1
                    decoder.setTargetSampleSize(sample)
                }
                Ocr.read(this, bitmap)
            }
            runOnUiThread {
                val text = result.getOrNull()
                if (text.isNullOrEmpty()) {
                    toast(if (result.isFailure) "OCR ýalňyşlygy" else "Tekst tapylmady")
                } else {
                    startActivity(
                        Intent(this, ResultActivity::class.java)
                            .putExtra(ResultActivity.TEXT, text.take(50_000))
                    )
                }
            }
        }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
