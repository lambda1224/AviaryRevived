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
    val strokeWidthRatio: Float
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
    val scale: Float = 1f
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
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        } catch (_: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }

    fun applyColorAdjustments(
        source: Bitmap,
        brightness: Float, // -100..100
        contrast: Float,   // 0.5..1.8
        saturation: Float, // 0..2
        warmth: Float      // -50..50
    ): Bitmap {
        val cm = ColorMatrix().apply { setSaturation(saturation) }
        val t = (1f - contrast) * 128f + brightness * 1.2f
        val contrastWarmth = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, t + warmth,
                0f, contrast, 0f, 0f, t,
                0f, 0f, contrast, 0f, t - warmth,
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

    fun applyOrientation(source: Bitmap, rotationDeg: Int, flipH: Boolean, flipV: Boolean): Bitmap {
        val matrix = Matrix()
        matrix.postRotate(rotationDeg.toFloat())
        matrix.postScale(if (flipH) -1f else 1f, if (flipV) -1f else 1f)
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    fun applyCrop(source: Bitmap, left: Float, top: Float, right: Float, bottom: Float): Bitmap {
        val x = (left.coerceIn(0f, 0.95f) * source.width).roundToInt()
        val y = (top.coerceIn(0f, 0.95f) * source.height).roundToInt()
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
            FrameStyle.HOLO_BLUE -> {
                val p = Paint().apply {
                    color = 0xFF33B5E5.toInt()
                    this.style = Paint.Style.STROKE
                    strokeWidth = border * 1.4f
                }
                canvas.drawRect(0f, 0f, w, h, p)
            }
            FrameStyle.NONE -> Unit
        }
        return out
    }

    fun applyDrawStrokes(source: Bitmap, strokes: List<DrawStroke>): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val w = out.width.toFloat()
        val h = out.height.toFloat()
        val minDim = min(w, h)

        strokes.forEach { stroke ->
            if (stroke.points.isEmpty()) return@forEach
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = stroke.color
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = max(4f, stroke.strokeWidthRatio * minDim)
            }
            if (stroke.points.size == 1) {
                val pt = stroke.points.first()
                canvas.drawPoint(pt.x * w, pt.y * h, paint)
            } else {
                val path = Path().apply {
                    moveTo(stroke.points[0].x * w, stroke.points[0].y * h)
                    for (i in 1 until stroke.points.size) {
                        lineTo(stroke.points[i].x * w, stroke.points[i].y * h)
                    }
                }
                canvas.drawPath(path, paint)
            }
        }
        return out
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
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = item.color
                textSize = size
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val shadow = Paint(fill).apply {
                color = 0xAA000000.toInt()
                style = Paint.Style.STROKE
                strokeWidth = size * 0.12f
            }
            val x = item.xRatio * out.width
            val y = item.yRatio * out.height - (fill.descent() + fill.ascent()) / 2f
            canvas.drawText(item.text, x, y, shadow)
            canvas.drawText(item.text, x, y, fill)
        }
        return out
    }

    fun applyMemeText(source: Bitmap, topText: String, bottomText: String): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val minDim = min(out.width, out.height).toFloat()
        val textSize = minDim * 0.11f

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            this.textSize = textSize
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val strokePaint = Paint(fillPaint).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = textSize * 0.15f
            strokeJoin = Paint.Join.ROUND
        }

        val cx = out.width / 2f
        if (topText.isNotBlank()) {
            val top = topText.uppercase()
            val y = out.height * 0.08f - fillPaint.ascent()
            canvas.drawText(top, cx, y, strokePaint)
            canvas.drawText(top, cx, y, fillPaint)
        }
        if (bottomText.isNotBlank()) {
            val bottom = bottomText.uppercase()
            val y = out.height * 0.92f - fillPaint.descent()
            canvas.drawText(bottom, cx, y, strokePaint)
            canvas.drawText(bottom, cx, y, fillPaint)
        }
        return out
    }
}
