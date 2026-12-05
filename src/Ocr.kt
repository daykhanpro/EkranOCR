package com.example.ekranocr

import android.content.Context
import android.graphics.*
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

object Ocr {
    private var tess: TessBaseAPI? = null

    @Synchronized
    fun read(context: Context, source: Bitmap): String {
        val api = tess ?: create(context.applicationContext).also { tess = it }
        val image = prepare(source)
        api.setImage(image)
        val text = api.getUTF8Text().orEmpty().trim()
        api.clear()
        image.recycle()
        return text
    }

    private fun create(context: Context): TessBaseAPI {
        val dir = File(context.filesDir, "tessdata").apply { mkdirs() }
        val model = File(dir, "Latin.traineddata")
        if (!model.exists()) {
            val tmp = File(dir, "Latin.tmp")
            context.assets.open("tessdata/Latin.traineddata").use { input ->
                tmp.outputStream().use { input.copyTo(it) }
            }
            check(tmp.renameTo(model)) { "Model göçürilmedi" }
        }
        val api = TessBaseAPI()
        check(api.init(context.filesDir.absolutePath, "Latin")) { "OCR açylmady" }
        api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
        return api
    }

    // Kiçi ýazgyny ulaltmak, ak-gara etmek we garaňky fony öwürmek takyklygy gowulandyrýar
    private fun prepare(src: Bitmap): Bitmap {
        val scale = if (src.width.toLong() * src.height < 1_500_000) 2 else 1
        val out = Bitmap.createBitmap(src.width * scale, src.height * scale, Bitmap.Config.ARGB_8888)

        val sample = Bitmap.createScaledBitmap(src, 32, 32, true)
        var sum = 0
        for (x in 0 until 32) for (y in 0 until 32) {
            val c = sample.getPixel(x, y)
            sum += (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10
        }
        val dark = sum / (32 * 32) < 110

        val matrix = ColorMatrix().apply { setSaturation(0f) }
        if (dark) matrix.postConcat(
            ColorMatrix(
                floatArrayOf(
                    -1f, 0f, 0f, 0f, 255f,
                    0f, -1f, 0f, 0f, 255f,
                    0f, 0f, -1f, 0f, 255f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(matrix) }
        Canvas(out).drawBitmap(src, null, Rect(0, 0, out.width, out.height), paint)
        return out
    }
}
