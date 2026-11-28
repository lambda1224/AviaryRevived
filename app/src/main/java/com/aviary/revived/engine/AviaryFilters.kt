package com.aviary.revived.engine

import android.graphics.*

data class AviaryFilter(
    val id: String,
    val name: String,
    val apply: (Bitmap) -> Bitmap
)

enum class EnhanceMode(val label: String) {
    NONE("Original"),
    HI_DEF("Hi-Def"),
    ILLUMINATE("Illuminate"),
    COLOR_FIX("Color Fix")
}

enum class FrameStyle(val label: String) {
    NONE("Нет"),
    CLASSIC_WHITE("Белая"),
    POLAROID("Polaroid"),
    DARK_BORDER("Тёмная"),
    CINEMA("Кино 21:9"),
    HOLO_BLUE("Holo Blue")
}

object AviaryFilters {
    val allFilters: List<AviaryFilter> = listOf(
        AviaryFilter("original", "Original") { it.copy(Bitmap.Config.ARGB_8888, true) },
        AviaryFilter("clyde", "Clyde") { applyMatrix(it, warmContrastMatrix(1.15f, 12f, -8f)) },
        AviaryFilter("dean", "Dean") { applyMatrix(it, saturationMatrix(0.75f).apply { postConcat(contrastMatrix(1.25f)) }) },
        AviaryFilter("lucky", "Lucky") { applyTintAndMatrix(it, saturationMatrix(1.35f), 0x2200C896) },
        AviaryFilter("arizona", "Arizona") { applyTintAndMatrix(it, warmContrastMatrix(1.1f, 22f, -18f), 0x24FF8C00) },
        AviaryFilter("avenue", "Avenue") { applyTintAndMatrix(it, contrastMatrix(1.2f), 0x201E90FF) },
        AviaryFilter("boardwalk", "Boardwalk") { applyTintAndMatrix(it, saturationMatrix(0.85f), 0x26FFD700) },
        AviaryFilter("cruz", "Cruz") { applyMatrix(it, bwMatrix(1.25f)) },
        AviaryFilter("metropolis", "Metropolis") { applyTintAndMatrix(it, bwMatrix(1.35f), 0x1A33B5E5) },
        AviaryFilter("sage", "Sage") { applyTintAndMatrix(it, saturationMatrix(0.9f), 0x243CB371) },
        AviaryFilter("sentosa", "Sentosa") { applyTintAndMatrix(it, contrastMatrix(1.15f), 0x22FF69B4) },
        AviaryFilter("keylime", "Keylime") { applyTintAndMatrix(it, warmContrastMatrix(1.12f, -6f, 12f), 0x20ADFF2F) },
        AviaryFilter("noir", "Noir") { applyMatrix(it, bwMatrix(1.5f, -20f)) }
    )

    fun applyEnhance(source: Bitmap, mode: EnhanceMode): Bitmap {
        return when (mode) {
            EnhanceMode.NONE -> source.copy(Bitmap.Config.ARGB_8888, true)
            EnhanceMode.HI_DEF -> applyMatrix(source, contrastMatrix(1.22f).apply { postConcat(saturationMatrix(1.15f)) })
            EnhanceMode.ILLUMINATE -> applyMatrix(source, brightnessMatrix(22f).apply { postConcat(contrastMatrix(1.08f)) })
            EnhanceMode.COLOR_FIX -> applyMatrix(source, saturationMatrix(1.28f).apply { postConcat(warmContrastMatrix(1.1f, 8f, -4f)) })
        }
    }

    private fun applyMatrix(source: Bitmap, matrix: ColorMatrix): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    private fun applyTintAndMatrix(source: Bitmap, matrix: ColorMatrix, tintColor: Int): Bitmap {
        val out = applyMatrix(source, matrix)
        val canvas = Canvas(out)
        canvas.drawColor(tintColor)
        return out
    }

    private fun saturationMatrix(sat: Float) = ColorMatrix().apply { setSaturation(sat) }

    private fun contrastMatrix(contrast: Float, brightnessOffset: Float = 0f): ColorMatrix {
        val t = (1f - contrast) * 128f + brightnessOffset
        return ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, t,
                0f, contrast, 0f, 0f, t,
                0f, 0f, contrast, 0f, t,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    private fun brightnessMatrix(offset: Float) = ColorMatrix(
        floatArrayOf(
            1f, 0f, 0f, 0f, offset,
            0f, 1f, 0f, 0f, offset,
            0f, 0f, 1f, 0f, offset,
            0f, 0f, 0f, 1f, 0f
        )
    )

    private fun warmContrastMatrix(contrast: Float, redShift: Float, blueShift: Float): ColorMatrix {
        val t = (1f - contrast) * 128f
        return ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, t + redShift,
                0f, contrast, 0f, 0f, t,
                0f, 0f, contrast, 0f, t + blueShift,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    private fun bwMatrix(contrast: Float, offset: Float = 0f): ColorMatrix {
        val bw = ColorMatrix().apply { setSaturation(0f) }
        bw.postConcat(contrastMatrix(contrast, offset))
        return bw
    }
}
