package com.aviary.revived.engine

import android.graphics.*

object SamplePhotoGenerator {
    fun createSamples(): List<Bitmap> = listOf(
        createSunsetSample(),
        createNeonCitySample(),
        createMountainSample(),
        createRetroGradientSample()
    )

    private fun createSunsetSample(): Bitmap {
        val size = 600
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val skyPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, size * 0.65f,
                intArrayOf(0xFF1A103D.toInt(), 0xFFB8336A.toInt(), 0xFFFF7E5F.toInt(), 0xFFFEB47B.toInt()),
                null, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size * 0.65f, skyPaint)

        val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFE066.toInt() }
        canvas.drawCircle(size * 0.5f, size * 0.52f, 75f, sunPaint)

        val seaPaint = Paint().apply {
            shader = LinearGradient(
                0f, size * 0.65f, 0f, size.toFloat(),
                intArrayOf(0xFF2B4162.toInt(), 0xFF12100E.toInt()),
                null, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, size * 0.65f, size.toFloat(), size.toFloat(), seaPaint)

        val shimmer = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66FFE066 }
        for (i in 0..8) {
            val y = size * 0.67f + i * 20f
            val w = 130f - i * 10f
            canvas.drawRoundRect(size * 0.5f - w / 2, y, size * 0.5f + w / 2, y + 6f, 3f, 3f, shimmer)
        }
        return bmp
    }

    private fun createNeonCitySample(): Bitmap {
        val size = 600
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bg = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, size.toFloat(),
                intArrayOf(0xFF0B0C10.toInt(), 0xFF1F2833.toInt(), 0xFF2D142C.toInt()),
                null, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bg)

        val buildingPaint = Paint().apply { color = 0xFF10131A.toInt() }
        val heights = listOf(220f, 340f, 180f, 410f, 290f, 360f, 240f)
        val width = size / heights.size.toFloat()
        val neonColors = listOf(0xFF33B5E5.toInt(), 0xFFFF2E63.toInt(), 0xFF08D9D6.toInt(), 0xFFFF9A00.toInt())
        val winPaint = Paint()

        heights.forEachIndexed { idx, h ->
            val left = idx * width + 4f
            val top = size - h
            canvas.drawRect(left, top, left + width - 8f, size.toFloat(), buildingPaint)
            winPaint.color = neonColors[idx % neonColors.size]
            var y = top + 20f
            while (y < size - 25f) {
                var x = left + 12f
                while (x < left + width - 24f) {
                    if (((x + y).toInt() % 3) != 0) {
                        canvas.drawRect(x, y, x + 10f, y + 14f, winPaint)
                    }
                    x += 20f
                }
                y += 28f
            }
        }
        return bmp
    }

    private fun createMountainSample(): Bitmap {
        val size = 600
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val sky = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, size.toFloat(),
                intArrayOf(0xFF0F2027.toInt(), 0xFF203A43.toInt(), 0xFF2C5364.toInt()),
                null, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), sky)

        val moon = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF4F4F8.toInt() }
        canvas.drawCircle(460f, 130f, 44f, moon)

        val backMtn = Path().apply {
            moveTo(0f, 450f); lineTo(160f, 230f); lineTo(320f, 390f)
            lineTo(470f, 200f); lineTo(600f, 380f); lineTo(600f, 600f); lineTo(0f, 600f); close()
        }
        canvas.drawPath(backMtn, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1B3B4B.toInt() })

        val frontMtn = Path().apply {
            moveTo(0f, 520f); lineTo(120f, 340f); lineTo(280f, 470f)
            lineTo(420f, 310f); lineTo(600f, 500f); lineTo(600f, 600f); lineTo(0f, 600f); close()
        }
        canvas.drawPath(frontMtn, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0D1E26.toInt() })
        return bmp
    }

    private fun createRetroGradientSample(): Bitmap {
        val size = 600
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bg = Paint().apply {
            shader = SweepGradient(
                size / 2f, size / 2f,
                intArrayOf(0xFF33B5E5.toInt(), 0xFF9933CC.toInt(), 0xFFFF8800.toInt(), 0xFF669900.toInt(), 0xFF33B5E5.toInt()),
                null
            )
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bg)
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x44FFFFFF
            style = Paint.Style.STROKE
            strokeWidth = 22f
        }
        canvas.drawCircle(size / 2f, size / 2f, 160f, ring)
        canvas.drawCircle(size / 2f, size / 2f, 95f, ring)
        return bmp
    }
}
