package com.aviary.revived.engine

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.*
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.exifinterface.media.ExifInterface
import java.io.InputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class DrawStroke(
    val points: List<PointF>,
    val color: Int,
    val strokeWidthPx: Float = 24f,
    val isEraser: Boolean = false
)

data class StickerItem(
    val id: Long,
    val emoji: String,
    val xRatio: Float,
    val yRatio: Float,
    val scale: Float = 1f
)

data class TextOverlayItem(
    val id: Long,
    val text: String,
    val color: Int,
    val xRatio: Float,
    val yRatio: Float,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val hasBackground: Boolean = false,
    val fontIndex: Int = 0,
    val customFontPath: String? = null
)

object ImageProcessor {

    private val thumbCache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun getCachedThumbnail(uri: Uri): Bitmap? = thumbCache.get(uri.toString())

    fun queryGalleryUris(context: Context, limit: Int = 240): List<Uri> {
        val uris = mutableListOf<Uri>()
        val projection = arrayOf(MediaStore.Images.Media._ID)
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"
        try {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                while (cursor.moveToNext() && uris.size < limit) {
                    val id = cursor.getLong(idCol)
                    uris.add(ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id))
                }
            }
        } catch (_: Exception) {
        }
        return uris
    }

    fun loadThumbnail(context: Context, uri: Uri, sizePx: Int = 192): Bitmap? {
        val key = uri.toString()
        thumbCache.get(key)?.let { return it }
        val bmp = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(uri, Size(sizePx, sizePx), null)
            } else {
                loadBitmapFromUri(context, uri, maxDim = sizePx)
            }
        } catch (_: Exception) {
            null
        }
        if (bmp != null) {
            thumbCache.put(key, bmp)
        }
        return bmp
    }

    fun loadBitmapFromUri(context: Context, uri: Uri, maxDim: Int = 1440): Bitmap? {
        return try {
            decodeBitmap(context, uri, maxDim)
        } catch (_: java.io.IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    private fun decodeBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (max(bounds.outWidth, bounds.outHeight) / sampleSize > maxDim) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return null

        val orientation = resolver.openInputStream(uri)?.use { stream ->
            readExifOrientation(stream)
        } ?: ExifInterface.ORIENTATION_NORMAL

        return rotateByExif(raw, orientation)
    }

    private fun readExifOrientation(stream: InputStream): Int {
        return try {
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun rotateByExif(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_TRANSPOSE, ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(if (orientation == ExifInterface.ORIENTATION_TRANSPOSE) 90f else -90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    fun saveBitmapToGallery(context: Context, bitmap: Bitmap): Uri? {
        val filename = "Photify_${System.currentTimeMillis()}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Photify")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = try {
            resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        } catch (_: Exception) {
            return null
        }
        return try {
            val written = resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            check(written == true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                check(resolver.update(uri, values, null, null) > 0)
            }
            uri
        } catch (_: Exception) {
            try { resolver.delete(uri, null, null) } catch (_: Exception) { /* Best effort cleanup. */ }
            null
        }
    }

    fun applyColorAdjustments(
        source: Bitmap,
        brightness: Float, // -100..100
        contrast: Float,   // 0.5..1.8
        saturation: Float, // 0..2
        warmth: Float,     // -50..50
        exposure: Float = 0f, // -50..50
        fade: Float = 0f      // 0..60
    ): Bitmap {
        val cm = ColorMatrix().apply { setSaturation(saturation) }
        val effContrast = contrast * (1f - fade / 180f)
        val t = (1f - effContrast) * 128f + brightness * 1.2f + exposure * 1.1f + fade * 0.6f
        val contrastWarmth = ColorMatrix(
            floatArrayOf(
                effContrast, 0f, 0f, 0f, t + warmth,
                0f, effContrast, 0f, 0f, t,
                0f, 0f, effContrast, 0f, t - warmth,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(contrastWarmth)

        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    fun applySharpness(source: Bitmap, amount: Float): Bitmap {
        if (kotlin.math.abs(amount) < 0.05f) return source.copy(Bitmap.Config.ARGB_8888, true)
        // Fast unsharp-mask / contrast-clarity approximation
        val c = 1f + amount * 0.35f
        return applyColorAdjustments(source, brightness = 0f, contrast = c.coerceIn(0.6f, 1.5f), saturation = 1f, warmth = 0f)
    }

    fun applyTransform(source: Bitmap, roll: Float, yaw: Float, pitch: Float): Bitmap {
        if (roll == 0f && yaw == 0f && pitch == 0f) return source
        val cx = source.width / 2f
        val cy = source.height / 2f
        val distance = 1.5 * max(source.width, source.height)
        val y = Math.toRadians(yaw.toDouble())
        val x = Math.toRadians(pitch.toDouble())
        val z = Math.toRadians(roll.toDouble())
        val corners = floatArrayOf(0f, 0f, 2 * cx, 0f, 2 * cx, 2 * cy, 0f, 2 * cy)
        val projected = FloatArray(8)
        for (i in corners.indices step 2) {
            val u = corners[i] - cx
            val v = corners[i + 1] - cy
            val horizontal = u * Math.cos(y) + v * Math.sin(x) * Math.sin(y)
            val vertical = v * Math.cos(x)
            val depth = -u * Math.sin(y) + v * Math.sin(x) * Math.cos(y)
            val scale = distance / (distance - depth)
            projected[i] = cx + ((horizontal * Math.cos(z) - vertical * Math.sin(z)) * scale).toFloat()
            projected[i + 1] = cy + ((horizontal * Math.sin(z) + vertical * Math.cos(z)) * scale).toFloat()
        }
        val matrix = Matrix()
        if (!matrix.setPolyToPoly(corners, 0, projected, 0, 4)) return source
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(source, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return out
    }

    fun applyOverlay(source: Bitmap, style: OverlayStyle): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        if (style == OverlayStyle.NONE) return out
        val canvas = Canvas(out)
        val w = out.width.toFloat()
        val h = out.height.toFloat()
        val minDim = min(w, h)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xAAFFFFFF.toInt()
            this.style = Paint.Style.STROKE
            strokeWidth = minDim * 0.06f
        }
        when (style) {
            OverlayStyle.CIRCLE -> canvas.drawCircle(w / 2f, h / 2f, minDim * 0.34f, paint)
            OverlayStyle.SQUARE -> {
                val r = minDim * 0.32f
                canvas.drawRect(w / 2f - r, h / 2f - r, w / 2f + r, h / 2f + r, paint)
            }
            OverlayStyle.DIAMOND -> {
                val r = minDim * 0.36f
                val path = Path().apply {
                    moveTo(w / 2f, h / 2f - r); lineTo(w / 2f + r, h / 2f)
                    lineTo(w / 2f, h / 2f + r); lineTo(w / 2f - r, h / 2f); close()
                }
                canvas.drawPath(path, paint)
            }
            OverlayStyle.STRIPES -> {
                canvas.drawLine(0f, h * 0.25f, w, h * 0.25f, paint)
                canvas.drawLine(0f, h * 0.75f, w, h * 0.75f, paint)
            }
            OverlayStyle.NONE -> Unit
        }
        return out
    }

    fun applyTiltFocus(source: Bitmap, isRadial: Boolean, cxRatio: Float, cyRatio: Float, radiusRatio: Float): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val blurred = fastSmoothBlur(source, radius = 14)
        val canvas = Canvas(out)
        val w = out.width.toFloat()
        val h = out.height.toFloat()
        val cx = cxRatio * w
        val cy = cyRatio * h
        val r = radiusRatio * min(w, h)

        val mask = Bitmap.createBitmap(out.width, out.height, Bitmap.Config.ARGB_8888)
        val mCanvas = Canvas(mask)
        val gradPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (isRadial) {
            gradPaint.shader = RadialGradient(
                cx, cy, (r * 1.65f).coerceAtLeast(10f),
                intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.BLACK),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        } else {
            gradPaint.shader = LinearGradient(
                0f, cy - r * 1.4f, 0f, cy + r * 1.4f,
                intArrayOf(Color.BLACK, Color.TRANSPARENT, Color.TRANSPARENT, Color.BLACK),
                floatArrayOf(0f, 0.32f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        mCanvas.drawRect(0f, 0f, w, h, gradPaint)

        val maskedBlur = Bitmap.createBitmap(out.width, out.height, Bitmap.Config.ARGB_8888)
        val mbCanvas = Canvas(maskedBlur)
        mbCanvas.drawBitmap(mask, 0f, 0f, null)
        mbCanvas.drawBitmap(blurred, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        })
        canvas.drawBitmap(maskedBlur, 0f, 0f, null)
        return out
    }

    private fun fastSmoothBlur(source: Bitmap, radius: Int): Bitmap {
        // Work on half-res for speed, then 2-pass box blur (smooth Gaussian look, no blocky pixels)
        val w = (source.width / 2).coerceAtLeast(32)
        val h = (source.height / 2).coerceAtLeast(32)
        val bmp = Bitmap.createScaledBitmap(source, w, h, true)
        val pixels = IntArray(w * h)
        val temp = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        val r = radius.coerceIn(2, 20)
        val div = r * 2 + 1

        repeat(2) {
            // Horizontal pass
            for (y in 0 until h) {
                val rowOffset = y * w
                var rSum = 0; var gSum = 0; var bSum = 0
                for (i in -r..r) {
                    val px = pixels[rowOffset + i.coerceIn(0, w - 1)]
                    rSum += (px shr 16) and 0xFF
                    gSum += (px shr 8) and 0xFF
                    bSum += px and 0xFF
                }
                for (x in 0 until w) {
                    temp[rowOffset + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                    val outIdx = (x - r).coerceIn(0, w - 1)
                    val inIdx = (x + r + 1).coerceIn(0, w - 1)
                    val pOut = pixels[rowOffset + outIdx]
                    val pIn = pixels[rowOffset + inIdx]
                    rSum += ((pIn shr 16) and 0xFF) - ((pOut shr 16) and 0xFF)
                    gSum += ((pIn shr 8) and 0xFF) - ((pOut shr 8) and 0xFF)
                    bSum += (pIn and 0xFF) - (pOut and 0xFF)
                }
            }
            // Vertical pass
            for (x in 0 until w) {
                var rSum = 0; var gSum = 0; var bSum = 0
                for (i in -r..r) {
                    val px = temp[i.coerceIn(0, h - 1) * w + x]
                    rSum += (px shr 16) and 0xFF
                    gSum += (px shr 8) and 0xFF
                    bSum += px and 0xFF
                }
                for (y in 0 until h) {
                    pixels[y * w + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                    val outIdx = (y - r).coerceIn(0, h - 1)
                    val inIdx = (y + r + 1).coerceIn(0, h - 1)
                    val pOut = temp[outIdx * w + x]
                    val pIn = temp[inIdx * w + x]
                    rSum += ((pIn shr 16) and 0xFF) - ((pOut shr 16) and 0xFF)
                    gSum += ((pIn shr 8) and 0xFF) - ((pOut shr 8) and 0xFF)
                    bSum += (pIn and 0xFF) - (pOut and 0xFF)
                }
            }
        }
        bmp.setPixels(pixels, 0, w, 0, 0, w, h)
        return Bitmap.createScaledBitmap(bmp, source.width, source.height, true)
    }

    fun applyOrientation(source: Bitmap, rotationDeg: Int, flipH: Boolean, flipV: Boolean): Bitmap {
        val matrix = Matrix()
        matrix.postRotate(rotationDeg.toFloat())
        matrix.postScale(if (flipH) -1f else 1f, if (flipV) -1f else 1f)
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    fun applyCrop(source: Bitmap, left: Float, top: Float, right: Float, bottom: Float): Bitmap {
        val x = (left.coerceIn(0f, 0.95f) * source.width).roundToInt().coerceAtMost(source.width - 1)
        val y = (top.coerceIn(0f, 0.95f) * source.height).roundToInt().coerceAtMost(source.height - 1)
        val r = (right.coerceIn(0.05f, 1f) * source.width).roundToInt()
        val b = (bottom.coerceIn(0.05f, 1f) * source.height).roundToInt()
        val w = max(16, r - x)
        val h = max(16, b - y)
        return Bitmap.createBitmap(source, x, y, min(w, source.width - x), min(h, source.height - y))
    }

    fun applyVignette(source: Bitmap, intensity: Float): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        if (intensity <= 0.01f) return out
        val canvas = Canvas(out)
        val cx = out.width / 2f
        val cy = out.height / 2f
        val radius = max(cx, cy) * 1.15f
        val alpha = (intensity.coerceIn(0f, 1f) * 210).roundToInt()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, radius,
                intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(alpha, 0, 0, 0)),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, out.width.toFloat(), out.height.toFloat(), paint)
        return out
    }

    fun applyFrame(source: Bitmap, style: FrameStyle): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        if (style == FrameStyle.NONE) return out
        val canvas = Canvas(out)
        val w = out.width.toFloat()
        val h = out.height.toFloat()
        val minDim = min(w, h)
        val border = minDim * 0.05f

        when (style) {
            FrameStyle.CLASSIC_WHITE -> {
                val p = Paint().apply {
                    color = Color.WHITE
                    this.style = Paint.Style.STROKE
                    strokeWidth = border * 2f
                }
                canvas.drawRect(0f, 0f, w, h, p)
            }
            FrameStyle.THIN_WHITE -> {
                val p = Paint().apply {
                    color = Color.WHITE
                    this.style = Paint.Style.STROKE
                    strokeWidth = border * 0.7f
                }
                canvas.drawRect(0f, 0f, w, h, p)
            }
            FrameStyle.DARK_BORDER -> {
                val p = Paint().apply {
                    color = 0xFF111111.toInt()
                    this.style = Paint.Style.STROKE
                    strokeWidth = border * 2.2f
                }
                canvas.drawRect(0f, 0f, w, h, p)
            }
            FrameStyle.POLAROID -> {
                val p = Paint().apply { color = Color.WHITE }
                canvas.drawRect(0f, 0f, w, border, p)
                canvas.drawRect(0f, 0f, border, h, p)
                canvas.drawRect(w - border, 0f, w, h, p)
                canvas.drawRect(0f, h - border * 3.5f, w, h, p)
            }
            FrameStyle.CINEMA -> {
                val bar = h * 0.12f
                val p = Paint().apply { color = Color.BLACK }
                canvas.drawRect(0f, 0f, w, bar, p)
                canvas.drawRect(0f, h - bar, w, h, p)
            }
            FrameStyle.NONE -> Unit
        }
        return out
    }

    fun applyDrawStrokes(source: Bitmap, strokes: List<DrawStroke>): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        if (strokes.isEmpty()) return out
        out.setHasAlpha(true)
        val overlayCanvas = Canvas(out)
        val w = out.width.toFloat()
        val h = out.height.toFloat()

        strokes.forEach { stroke ->
            if (stroke.points.isEmpty()) return@forEach
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (stroke.isEraser) Color.TRANSPARENT else stroke.color
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = stroke.strokeWidthPx.coerceIn(1f, 1000f)
                if (stroke.isEraser) {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                }
            }
            if (stroke.points.size == 1) {
                val pt = stroke.points.first()
                overlayCanvas.drawPoint(pt.x * w, pt.y * h, paint)
            } else {
                val path = Path().apply {
                    moveTo(stroke.points[0].x * w, stroke.points[0].y * h)
                    for (i in 1 until stroke.points.size) {
                        lineTo(stroke.points[i].x * w, stroke.points[i].y * h)
                    }
                }
                overlayCanvas.drawPath(path, paint)
            }
        }
        return out
    }

    fun fitLayer(image: Bitmap, width: Int, height: Int): Bitmap {
        if (image.width == width && image.height == height) return image
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val scale = minOf(width.toFloat() / image.width, height.toFloat() / image.height)
        val dx = (width - image.width * scale) / 2f
        val dy = (height - image.height * scale) / 2f
        Canvas(result).drawBitmap(image, null, RectF(dx, dy, width - dx, height - dy), Paint(Paint.FILTER_BITMAP_FLAG))
        return result
    }

    fun applyStickers(source: Bitmap, stickers: List<StickerItem>): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val minDim = min(out.width, out.height).toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
        }
        stickers.forEach { s ->
            paint.textSize = minDim * 0.16f * s.scale
            val x = s.xRatio * out.width
            val y = s.yRatio * out.height - (paint.descent() + paint.ascent()) / 2f
            canvas.drawText(s.emoji, x, y, paint)
        }
        return out
    }

    fun applyTextOverlays(source: Bitmap, items: List<TextOverlayItem>): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val minDim = min(out.width, out.height).toFloat()
        items.forEach { item ->
            val size = minDim * 0.085f * item.scale
            val customTf = item.customFontPath?.let { path ->
                try {
                    val f = java.io.File(path)
                    if (f.exists()) Typeface.createFromFile(f) else null
                } catch (_: Exception) {
                    null
                }
            }
            val tf = customTf ?: when (item.fontIndex % 3) {
                1 -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
                2 -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                else -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = item.color
                textSize = size
                textAlign = Paint.Align.CENTER
                typeface = tf
            }
            val shadow = Paint(fill).apply {
                color = 0xAA000000.toInt()
                style = Paint.Style.STROKE
                strokeWidth = size * 0.10f
            }
            val x = item.xRatio * out.width
            val y = item.yRatio * out.height
            canvas.save()
            canvas.rotate(item.rotationDeg, x, y)
            if (item.hasBackground) {
                val tw = fill.measureText(item.text)
                val padX = size * 0.4f
                val padY = size * 0.25f
                val bgColor = if (item.color == Color.BLACK) 0xCCFFFFFF.toInt() else 0xCC111111.toInt()
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
                canvas.drawRoundRect(
                    x - tw / 2f - padX,
                    y - size / 2f - padY,
                    x + tw / 2f + padX,
                    y + size / 2f + padY,
                    size * 0.2f, size * 0.2f, bgPaint
                )
            }
            val textY = y - (fill.descent() + fill.ascent()) / 2f
            if (!item.hasBackground) {
                canvas.drawText(item.text, x, textY, shadow)
            }
            canvas.drawText(item.text, x, textY, fill)
            canvas.restore()
        }
        return out
    }
}
