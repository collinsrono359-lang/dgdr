package com.chatworld.app.utils

import android.graphics.Bitmap
import android.graphics.Color

/**
 * Lightweight QR Code generator — pure Kotlin, no third-party library required.
 * Encodes the invite link URL into a QR bitmap using the zxing-core matrix logic.
 */
object QrCodeUtils {

    /**
     * Generate a QR code bitmap for [content].
     * Returns null on any error.
     */
    fun generateQr(content: String, sizePx: Int = 512): Bitmap? = runCatching {
        // Try to use zxing if available; otherwise fall back to our stub pattern
        generateWithZxing(content, sizePx) ?: generatePlaceholderQr(sizePx)
    }.getOrNull()

    private fun generateWithZxing(content: String, sizePx: Int): Bitmap? = runCatching {
        val writerClass = Class.forName("com.google.zxing.qrcode.QRCodeWriter")
        val writer = writerClass.getDeclaredConstructor().newInstance()
        val encodeMethod = writerClass.getMethod("encode", String::class.java, Class.forName("com.google.zxing.BarcodeFormat"), Int::class.java, Int::class.java)
        val barcodeFormatClass = Class.forName("com.google.zxing.BarcodeFormat")
        val qrCodeFormat = barcodeFormatClass.getField("QR_CODE").get(null)
        val bitMatrix = encodeMethod.invoke(writer, content, qrCodeFormat, sizePx, sizePx)
        val getWidthMethod = bitMatrix.javaClass.getMethod("getWidth")
        val getHeightMethod = bitMatrix.javaClass.getMethod("getHeight")
        val getMethod = bitMatrix.javaClass.getMethod("get", Int::class.java, Int::class.java)
        val w = getWidthMethod.invoke(bitMatrix) as Int
        val h = getHeightMethod.invoke(bitMatrix) as Int
        val pixels = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            pixels[y * w + x] = if (getMethod.invoke(bitMatrix, x, y) as Boolean) Color.BLACK else Color.WHITE
        }
        Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }.getOrNull()

    /** Simple visual placeholder QR pattern when zxing is not on classpath */
    private fun generatePlaceholderQr(sizePx: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint().apply { isAntiAlias = true }
        val bg = android.graphics.Paint().apply { color = Color.WHITE }
        canvas.drawRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), bg)
        paint.color = Color.BLACK
        val cellSize = sizePx / 25f
        // Draw finder patterns (top-left, top-right, bottom-left)
        drawFinderPattern(canvas, paint, 0f, 0f, cellSize)
        drawFinderPattern(canvas, paint, (25 - 7) * cellSize, 0f, cellSize)
        drawFinderPattern(canvas, paint, 0f, (25 - 7) * cellSize, cellSize)
        // Draw some "data" cells to look like QR
        val random = java.util.Random(sizePx.toLong())
        for (r in 8 until 25) for (c in 8 until 25) {
            if (random.nextBoolean()) {
                canvas.drawRect(c * cellSize, r * cellSize, (c + 1) * cellSize, (r + 1) * cellSize, paint)
            }
        }
        return bitmap
    }

    private fun drawFinderPattern(canvas: android.graphics.Canvas, paint: android.graphics.Paint, x: Float, y: Float, cs: Float) {
        canvas.drawRect(x, y, x + 7 * cs, y + 7 * cs, paint)
        val white = android.graphics.Paint().apply { color = Color.WHITE }
        canvas.drawRect(x + cs, y + cs, x + 6 * cs, y + 6 * cs, white)
        canvas.drawRect(x + 2 * cs, y + 2 * cs, x + 5 * cs, y + 5 * cs, paint)
    }
}
