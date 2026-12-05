package com.example.ekranocr

import android.annotation.SuppressLint
import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.*
import android.widget.TextView
import android.widget.Toast
import kotlin.concurrent.thread
import kotlin.math.abs

class CaptureService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val windows by lazy { getSystemService(WindowManager::class.java) }
    private var projection: MediaProjection? = null
    private var mirror: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var button: View? = null
    private var cropView: CropView? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        if (projection != null) return START_NOT_STICKY

        @Suppress("DEPRECATION")
        val data = intent.getParcelableExtra<Intent>(DATA)
        if (data == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        val manager = getSystemService(MediaProjectionManager::class.java)
        val p = manager.getMediaProjection(intent.getIntExtra(CODE, Activity.RESULT_CANCELED), data)
        if (p == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        p.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() = stopSelf()
        }, main)
        projection = p

        // Android 14+: bir rugsada diňe bir VirtualDisplay döredilýär
        val m = metrics()
        mirror = p.createVirtualDisplay(
            "ocr", m.widthPixels, m.heightPixels, m.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, null, null, main
        )
        addButton()
        return START_NOT_STICKY
    }

    private fun metrics() = DisplayMetrics().also {
        @Suppress("DEPRECATION")
        getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(it)
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("ocr", "Ekran OCR", NotificationManager.IMPORTANCE_LOW)
        )
        val stop = PendingIntent.getService(
            this, 0, Intent(this, CaptureService::class.java).setAction(STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, "ocr")
            .setSmallIcon(android.R.drawable.ic_menu_crop)
            .setContentTitle("Ekran OCR işleýär")
            .addAction(Notification.Action.Builder(null, "Duruz", stop).build())
            .build()
    }

    private fun params(width: Int, height: Int) = WindowManager.LayoutParams(
        width, height,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START }

    @SuppressLint("ClickableViewAccessibility", "SetTextI18n")
    private fun addButton() {
        val dp = resources.displayMetrics.density
        val size = (52 * dp).toInt()
        val view = TextView(this).apply {
            text = "OCR"
            gravity = Gravity.CENTER
            setTextColor(Color.BLACK)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(0, 255, 102))
            }
        }
        val lp = params(size, size).apply { y = (200 * dp).toInt() }
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        view.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    startX = lp.x
                    startY = lp.y
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (abs(dx) > 8 * dp || abs(dy) > 8 * dp) moved = true
                    if (moved) {
                        lp.x = startX + dx.toInt()
                        lp.y = startY + dy.toInt()
                        windows.updateViewLayout(v, lp)
                    }
                }
                MotionEvent.ACTION_UP -> if (!moved) capture()
            }
            true
        }
        windows.addView(view, lp)
        button = view
    }

    private fun capture() {
        val vd = mirror ?: return
        if (reader != null || cropView != null) return
        button?.visibility = View.INVISIBLE

        // Düwme ekrandan ýitýänçä azajyk garaşýarys
        main.postDelayed({
            val m = metrics()
            val r = ImageReader.newInstance(m.widthPixels, m.heightPixels, PixelFormat.RGBA_8888, 2)
            reader = r
            r.setOnImageAvailableListener({ source ->
                if (source !== reader) return@setOnImageAvailableListener
                val image = source.acquireLatestImage() ?: return@setOnImageAvailableListener
                val bitmap = image.use { toBitmap(it) }
                releaseReader()
                showCrop(bitmap)
            }, main)
            vd.resize(m.widthPixels, m.heightPixels, m.densityDpi)
            vd.surface = r.surface

            main.postDelayed({
                if (reader === r) {
                    releaseReader()
                    button?.visibility = View.VISIBLE
                    toast("Ekrany alyp bolmady, täzeden synanyşyň")
                }
            }, 2000)
        }, 300)
    }

    private fun releaseReader() {
        mirror?.surface = null
        reader?.close()
        reader = null
    }

    private fun toBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val full = Bitmap.createBitmap(
            plane.rowStride / plane.pixelStride, image.height, Bitmap.Config.ARGB_8888
        )
        full.copyPixelsFromBuffer(plane.buffer)
        return Bitmap.createBitmap(full, 0, 0, image.width, image.height)
    }

    private fun showCrop(bitmap: Bitmap) {
        val view = CropView(this, bitmap, onSelect = { recognize(it) }, onClose = { closeCrop() })
        windows.addView(view, params(-1, -1))
        cropView = view
    }

    private fun recognize(part: Bitmap) {
        val current = cropView
        thread {
            val result = runCatching { Ocr.read(this, part) }
            main.post {
                if (cropView !== current) return@post
                val text = result.getOrNull()
                if (text.isNullOrEmpty()) {
                    toast(if (result.isFailure) "OCR ýalňyşlygy" else "Tekst tapylmady")
                    current?.reset()
                } else {
                    startActivity(
                        Intent(this, ResultActivity::class.java)
                            .putExtra(ResultActivity.TEXT, text.take(50_000))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    )
                    closeCrop()
                }
            }
        }
    }

    private fun closeCrop() {
        cropView?.let { windows.removeView(it) }
        cropView = null
        button?.visibility = View.VISIBLE
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        closeCrop()
        button?.let { windows.removeView(it) }
        button = null
        releaseReader()
        mirror?.release()
        mirror = null
        projection?.stop()
        projection = null
        super.onDestroy()
    }

    companion object {
        const val STOP = "stop"
        const val CODE = "code"
        const val DATA = "data"
    }
}
