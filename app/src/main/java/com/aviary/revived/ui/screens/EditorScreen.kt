package com.aviary.revived.ui.screens

import android.graphics.Bitmap
import android.graphics.PointF
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aviary.revived.engine.*
import com.aviary.revived.ui.theme.AviaryColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class AviaryTool(val title: String, val icon: ImageVector) {
    ENHANCE("Enhance", Icons.Default.AutoAwesome),
    EFFECTS("Effects", Icons.Default.FilterVintage),
    FRAMES("Frames", Icons.Default.CropOriginal),
    STICKERS("Stickers", Icons.Default.EmojiEmotions),
    ORIENTATION("Rotate", Icons.Default.RotateRight),
    CROP("Crop", Icons.Default.Crop),
    ADJUST("Adjust", Icons.Default.Tune),
    VIGNETTE("Vignette", Icons.Default.Vignette),
    DRAW("Draw", Icons.Default.Brush),
    TEXT("Text", Icons.Default.Title),
    MEME("Meme", Icons.Default.FormatQuote)
}

@Composable
fun EditorScreen(
    initialBitmap: Bitmap,
    onBack: () -> Unit,
    onSave: (Bitmap) -> Unit
) {
    val history = remember { mutableStateListOf(initialBitmap) }
    var historyIndex by remember { mutableIntStateOf(0) }
    val currentBitmap = history[historyIndex]

    var activeTool by remember { mutableStateOf<AviaryTool?>(null) }

    // Tool temporary states
    var enhanceMode by remember { mutableStateOf(EnhanceMode.NONE) }
    var selectedFilterId by remember { mutableStateOf("original") }
    var selectedFrame by remember { mutableStateOf(FrameStyle.NONE) }

    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(1f) }
    var saturation by remember { mutableFloatStateOf(1f) }
    var warmth by remember { mutableFloatStateOf(0f) }
    var activeAdjustTab by remember { mutableIntStateOf(0) }

    var rotationDeg by remember { mutableIntStateOf(0) }
    var flipH by remember { mutableStateOf(false) }
    var flipV by remember { mutableStateOf(false) }

    var cropPreset by remember { mutableStateOf("Free") }
    var vignetteIntensity by remember { mutableFloatStateOf(0.45f) }

    // Draw state
    val drawStrokes = remember { mutableStateListOf<DrawStroke>() }
    var currentStrokePoints by remember { mutableStateOf<List<PointF>>(emptyList()) }
    var brushColor by remember { mutableStateOf(AviaryColors.HoloBlue) }
    var brushSizeRatio by remember { mutableFloatStateOf(0.015f) }

    // Stickers state
    var pendingSticker by remember { mutableStateOf<StickerItem?>(null) }

    // Text state
    var pendingText by remember { mutableStateOf("Photify") }
    var pendingTextColor by remember { mutableStateOf(Color.White) }
    var textXRatio by remember { mutableFloatStateOf(0.5f) }
    var textYRatio by remember { mutableFloatStateOf(0.5f) }

    // Meme state
    var memeTop by remember { mutableStateOf("") }
    var memeBottom by remember { mutableStateOf("") }

    fun pushBitmap(bmp: Bitmap) {
        while (history.size - 1 > historyIndex) {
            history.removeAt(history.lastIndex)
        }
        history.add(bmp)
        historyIndex = history.lastIndex
    }

    fun resetToolState() {
        enhanceMode = EnhanceMode.NONE
        selectedFilterId = "original"
        selectedFrame = FrameStyle.NONE
        brightness = 0f
        contrast = 1f
        saturation = 1f
        warmth = 0f
        rotationDeg = 0
        flipH = false
        flipV = false
        cropPreset = "Free"
        vignetteIntensity = 0.45f
        drawStrokes.clear()
        currentStrokePoints = emptyList()
        pendingSticker = null
        pendingText = "Photify"
        textXRatio = 0.5f
        textYRatio = 0.5f
        memeTop = ""
        memeBottom = ""
    }

    // Fast downscaled source (max 720px) for instant live previews
    val previewSource = remember(currentBitmap) {
        val maxDim = maxOf(currentBitmap.width, currentBitmap.height)
        if (maxDim <= 720) currentBitmap
        else {
            val scale = 720f / maxDim
            Bitmap.createScaledBitmap(
                currentBitmap,
                (currentBitmap.width * scale).toInt().coerceAtLeast(1),
                (currentBitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        }
    }

    // GPU ColorFilter for zero-lag ADJUST slider dragging
    val adjustColorFilter = remember(activeTool, brightness, contrast, saturation, warmth) {
        if (activeTool != AviaryTool.ADJUST) null
        else {
            val cm = ColorMatrix().apply { setToSaturation(saturation) }
            val t = (1f - contrast) * 128f + brightness * 1.2f
            val cw = ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, t + warmth,
                    0f, contrast, 0f, 0f, t,
                    0f, 0f, contrast, 0f, t - warmth,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            cm.timesAssign(cw)
            ColorFilter.colorMatrix(cm)
        }
    }

    // Live preview bitmap for non-overlay tools (uses fast 720px previewSource)
    val previewBitmap = remember(
        previewSource, currentBitmap, activeTool, enhanceMode, selectedFilterId, selectedFrame,
        rotationDeg, flipH, flipV, vignetteIntensity, memeTop, memeBottom
    ) {
        when (activeTool) {
            AviaryTool.ENHANCE -> AviaryFilters.applyEnhance(previewSource, enhanceMode)
            AviaryTool.EFFECTS -> {
                val filter = AviaryFilters.allFilters.firstOrNull { it.id == selectedFilterId }
                filter?.apply?.invoke(previewSource) ?: previewSource
            }
            AviaryTool.FRAMES -> ImageProcessor.applyFrame(previewSource, selectedFrame)
            AviaryTool.ORIENTATION -> ImageProcessor.applyOrientation(
                previewSource, rotationDeg, flipH, flipV
            )
            AviaryTool.VIGNETTE -> ImageProcessor.applyVignette(previewSource, vignetteIntensity)
            AviaryTool.MEME -> ImageProcessor.applyMemeText(previewSource, memeTop, memeBottom)
            else -> currentBitmap
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AviaryColors.Background)
    ) {
        // Top ActionBar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AviaryColors.SurfaceDark)
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                if (activeTool != null) {
                    resetToolState()
                    activeTool = null
                } else {
                    onBack()
                }
            }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Назад",
                    tint = AviaryColors.TextPrimary
                )
            }

            Text(
                text = activeTool?.title ?: "Photify",
                color = AviaryColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )

            if (activeTool == null) {
                IconButton(
                    onClick = { if (historyIndex > 0) historyIndex-- },
                    enabled = historyIndex > 0
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Отменить",
                        tint = if (historyIndex > 0) AviaryColors.TextPrimary else AviaryColors.Divider
                    )
                }
                IconButton(
                    onClick = { if (historyIndex < history.lastIndex) historyIndex++ },
                    enabled = historyIndex < history.lastIndex
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Redo,
                        contentDescription = "Повторить",
                        tint = if (historyIndex < history.lastIndex) AviaryColors.TextPrimary else AviaryColors.Divider
                    )
                }
                TextButton(onClick = { onSave(currentBitmap) }) {
                    Text(
                        text = "ГОТОВО",
                        color = AviaryColors.HoloBlue,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
        HorizontalDivider(color = AviaryColors.HoloBlue, thickness = 1.5.dp)

        // Center Image Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color(0xFF121212))
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }
            val aspect = previewBitmap.width.toFloat() / previewBitmap.height.coerceAtLeast(1).toFloat()

            Box(
                modifier = Modifier
                    .aspectRatio(aspect, matchHeightConstraintsFirst = aspect < 1f)
                    .onSizeChanged { canvasSize = it }
            ) {
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = "Фото",
                    contentScale = ContentScale.Fit,
                    colorFilter = adjustColorFilter,
                    modifier = Modifier.fillMaxSize()
                )

                // Interactive Draw Overlay
                if (activeTool == AviaryTool.DRAW) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(brushColor, brushSizeRatio) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        val pt = PointF(
                                            (offset.x / canvasSize.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                                            (offset.y / canvasSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        )
                                        currentStrokePoints = listOf(pt)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val pt = PointF(
                                            (change.position.x / canvasSize.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                                            (change.position.y / canvasSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        )
                                        currentStrokePoints = currentStrokePoints + pt
                                    },
                                    onDragEnd = {
                                        if (currentStrokePoints.isNotEmpty()) {
                                            drawStrokes.add(
                                                DrawStroke(
                                                    points = currentStrokePoints,
                                                    color = brushColor.toArgb(),
                                                    strokeWidthRatio = brushSizeRatio
                                                )
                                            )
                                            currentStrokePoints = emptyList()
                                        }
                                    }
                                )
                            }
                    ) {
                        val minDim = size.minDimension
                        fun drawStrokeList(points: List<PointF>, c: Color, widthRatio: Float) {
                            if (points.size < 2) return
                            val path = Path().apply {
                                moveTo(points[0].x * size.width, points[0].y * size.height)
                                for (i in 1 until points.size) {
                                    lineTo(points[i].x * size.width, points[i].y * size.height)
                                }
                            }
                            drawPath(
                                path = path,
                                color = c,
                                style = Stroke(width = (widthRatio * minDim).coerceAtLeast(4f))
                            )
                        }
                        drawStrokes.forEach { s ->
                            drawStrokeList(s.points, Color(s.color), s.strokeWidthRatio)
                        }
                        drawStrokeList(currentStrokePoints, brushColor, brushSizeRatio)
                    }
                }

                // Interactive Sticker Overlay
                if (activeTool == AviaryTool.STICKERS && pendingSticker != null) {
                    val s = pendingSticker!!
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    pendingSticker = s.copy(
                                        xRatio = (change.position.x / canvasSize.width.coerceAtLeast(1)).coerceIn(0.05f, 0.95f),
                                        yRatio = (change.position.y / canvasSize.height.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
                                    )
                                }
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawCircle(
                                color = AviaryColors.HoloBlue,
                                radius = 26f,
                                center = Offset(s.xRatio * size.width, s.yRatio * size.height),
                                style = Stroke(width = 3f)
                            )
                        }
                        Text(
                            text = s.emoji,
                            fontSize = (42 * s.scale).sp,
                            modifier = Modifier
                                .offset(
                                    x = ((s.xRatio * canvasSize.width) / LocalDensityProvider() - 24).dp,
                                    y = ((s.yRatio * canvasSize.height) / LocalDensityProvider() - 24).dp
                                )
                        )
                    }
                }

                // Interactive Text Overlay
                if (activeTool == AviaryTool.TEXT) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    textXRatio = (change.position.x / canvasSize.width.coerceAtLeast(1)).coerceIn(0.1f, 0.9f)
                                    textYRatio = (change.position.y / canvasSize.height.coerceAtLeast(1)).coerceIn(0.1f, 0.9f)
                                }
                            }
                    ) {
                        Text(
                            text = pendingText,
                            color = pendingTextColor,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }

                // Crop Grid Overlay
                if (activeTool == AviaryTool.CROP) {
                    val (cw, ch) = cropDimensions(cropPreset, previewBitmap.width, previewBitmap.height)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val rectW = size.width * cw
                        val rectH = size.height * ch
                        val left = (size.width - rectW) / 2f
                        val top = (size.height - rectH) / 2f
                        drawRect(
                            color = Color(0x88000000),
                            size = size
                        )
                        drawRect(
                            color = AviaryColors.HoloBlue,
                            topLeft = Offset(left, top),
                            size = Size(rectW, rectH),
                            style = Stroke(width = 4f)
                        )
                    }
                }
            }
        }

        // Bottom Tool Tray or Active Tool Panel (smooth slide + fade)
        AnimatedContent(
            targetState = activeTool,
            transitionSpec = {
                (fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 3 }) togetherWith
                    (fadeOut(tween(140)) + slideOutVertically(tween(160)) { it / 3 })
            },
            label = "editorBottomPanel"
        ) { currentTool ->
            if (currentTool == null) {
                Column {
                    HorizontalDivider(color = AviaryColors.Divider, thickness = 1.dp)
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(AviaryColors.SurfaceDark)
                            .navigationBarsPadding()
                            .padding(vertical = 10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(AviaryTool.entries) { tool ->
                            Column(
                                modifier = Modifier
                                    .width(72.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable {
                                        resetToolState()
                                        if (tool == AviaryTool.STICKERS) {
                                            pendingSticker = StickerItem(1L, "😎", 0.5f, 0.5f, 1f)
                                        }
                                        activeTool = tool
                                    }
                                    .padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = tool.icon,
                                    contentDescription = tool.title,
                                    tint = AviaryColors.TextPrimary,
                                    modifier = Modifier.size(26.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = tool.title,
                                    color = AviaryColors.TextSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            } else {
                ToolSubPanel(
                    tool = currentTool,
                    onCancel = {
                        resetToolState()
                        activeTool = null
                    },
                    onApply = {
                        val result: Bitmap = when (currentTool) {
                            AviaryTool.ENHANCE -> AviaryFilters.applyEnhance(currentBitmap, enhanceMode)
                            AviaryTool.EFFECTS -> {
                                val filter = AviaryFilters.allFilters.firstOrNull { it.id == selectedFilterId }
                                filter?.apply?.invoke(currentBitmap) ?: currentBitmap
                            }
                            AviaryTool.FRAMES -> ImageProcessor.applyFrame(currentBitmap, selectedFrame)
                            AviaryTool.ADJUST -> ImageProcessor.applyColorAdjustments(
                                currentBitmap, brightness, contrast, saturation, warmth
                            )
                            AviaryTool.ORIENTATION -> ImageProcessor.applyOrientation(
                                currentBitmap, rotationDeg, flipH, flipV
                            )
                            AviaryTool.VIGNETTE -> ImageProcessor.applyVignette(currentBitmap, vignetteIntensity)
                            AviaryTool.MEME -> ImageProcessor.applyMemeText(currentBitmap, memeTop, memeBottom)
                            AviaryTool.CROP -> {
                                val (cw, ch) = cropDimensions(cropPreset, currentBitmap.width, currentBitmap.height)
                                val left = (1f - cw) / 2f
                                val top = (1f - ch) / 2f
                                ImageProcessor.applyCrop(currentBitmap, left, top, left + cw, top + ch)
                            }
                            AviaryTool.DRAW -> ImageProcessor.applyDrawStrokes(currentBitmap, drawStrokes)
                            AviaryTool.STICKERS -> {
                                pendingSticker?.let { ImageProcessor.applyStickers(currentBitmap, listOf(it)) }
                                    ?: currentBitmap
                            }
                            AviaryTool.TEXT -> {
                                if (pendingText.isNotBlank()) {
                                    ImageProcessor.applyTextOverlays(
                                        currentBitmap,
                                        listOf(TextOverlayItem(1L, pendingText, pendingTextColor.toArgb(), textXRatio, textYRatio))
                                    )
                                } else currentBitmap
                            }
                        }
                        pushBitmap(result)
                        resetToolState()
                        activeTool = null
                    },
                    content = {
                        when (currentTool) {
                            AviaryTool.ENHANCE -> EnhancePanel(enhanceMode) { enhanceMode = it }
                            AviaryTool.EFFECTS -> EffectsPanel(currentBitmap, selectedFilterId) { selectedFilterId = it }
                            AviaryTool.FRAMES -> FramesPanel(selectedFrame) { selectedFrame = it }
                            AviaryTool.STICKERS -> StickersPanel(pendingSticker) { pendingSticker = it }
                            AviaryTool.ORIENTATION -> OrientationPanel(
                                onRotateLeft = { rotationDeg = (rotationDeg - 90) % 360 },
                                onRotateRight = { rotationDeg = (rotationDeg + 90) % 360 },
                                onFlipH = { flipH = !flipH },
                                onFlipV = { flipV = !flipV }
                            )
                            AviaryTool.CROP -> CropPanel(cropPreset) { cropPreset = it }
                            AviaryTool.ADJUST -> AdjustPanel(
                                activeTab = activeAdjustTab,
                                onTabChange = { activeAdjustTab = it },
                                brightness = brightness, onBrightness = { brightness = it },
                                contrast = contrast, onContrast = { contrast = it },
                                saturation = saturation, onSaturation = { saturation = it },
                                warmth = warmth, onWarmth = { warmth = it }
                            )
                            AviaryTool.VIGNETTE -> VignettePanel(vignetteIntensity) { vignetteIntensity = it }
                            AviaryTool.DRAW -> DrawPanel(
                                selectedColor = brushColor,
                                onColorChange = { brushColor = it },
                                brushSize = brushSizeRatio,
                                onBrushSize = { brushSizeRatio = it },
                                onClear = { drawStrokes.clear() }
                            )
                            AviaryTool.TEXT -> TextPanel(
                                text = pendingText,
                                onTextChange = { pendingText = it },
                                color = pendingTextColor,
                                onColorChange = { pendingTextColor = it }
                            )
                            AviaryTool.MEME -> MemePanel(
                                topText = memeTop, onTopChange = { memeTop = it },
                                bottomText = memeBottom, onBottomChange = { memeBottom = it }
                            )
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun LocalDensityProvider(): Float {
    return androidx.compose.ui.platform.LocalDensity.current.density
}

private fun cropDimensions(preset: String, w: Int, h: Int): Pair<Float, Float> {
    val imgAspect = w.toFloat() / h.coerceAtLeast(1).toFloat()
    val targetAspect = when (preset) {
        "1:1" -> 1f
        "4:3" -> 4f / 3f
        "3:2" -> 3f / 2f
        "16:9" -> 16f / 9f
        else -> return 0.8f to 0.8f
    }
    return if (targetAspect > imgAspect) {
        0.9f to (0.9f * imgAspect / targetAspect).coerceIn(0.2f, 0.9f)
    } else {
        (0.9f * targetAspect / imgAspect).coerceIn(0.2f, 0.9f) to 0.9f
    }
}

@Composable
private fun ToolSubPanel(
    tool: AviaryTool,
    onCancel: () -> Unit,
    onApply: () -> Unit,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AviaryColors.SurfaceDark)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(color = AviaryColors.Divider, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AviaryColors.SurfacePanel)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onCancel) {
                Icon(Icons.Default.Close, contentDescription = "Отмена", tint = AviaryColors.TextSecondary)
            }
            Text(
                text = tool.title.uppercase(),
                color = AviaryColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onApply) {
                Icon(Icons.Default.Check, contentDescription = "Применить", tint = AviaryColors.HoloBlue)
            }
        }
        Box(modifier = Modifier.padding(12.dp)) {
            content()
        }
    }
}

@Composable
private fun EnhancePanel(selected: EnhanceMode, onSelect: (EnhanceMode) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        EnhanceMode.entries.forEach { mode ->
            val isSel = mode == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isSel) AviaryColors.HoloBlue else AviaryColors.SurfaceElevated)
                    .clickable { onSelect(mode) }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = mode.label,
                    color = if (isSel) Color.Black else AviaryColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun EffectsPanel(source: Bitmap, selectedId: String, onSelect: (String) -> Unit) {
    val thumbSource = remember(source) { Bitmap.createScaledBitmap(source, 72, 72, true) }
    var thumbs by remember(thumbSource) { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }

    LaunchedEffect(thumbSource) {
        thumbs = withContext(Dispatchers.Default) {
            AviaryFilters.allFilters.associate { it.id to it.apply(thumbSource) }
        }
    }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(AviaryFilters.allFilters, key = { it.id }) { filter ->
            val thumb = thumbs[filter.id] ?: thumbSource
            val isSel = filter.id == selectedId
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clickable { onSelect(filter.id) }
            ) {
                Image(
                    bitmap = thumb.asImageBitmap(),
                    contentDescription = filter.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .border(
                            width = if (isSel) 2.5.dp else 1.dp,
                            color = if (isSel) AviaryColors.HoloBlue else AviaryColors.Divider,
                            shape = RoundedCornerShape(3.dp)
                        )
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = filter.name,
                    color = if (isSel) AviaryColors.HoloBlue else AviaryColors.TextSecondary,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun FramesPanel(selected: FrameStyle, onSelect: (FrameStyle) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(FrameStyle.entries) { frame ->
            val isSel = frame == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isSel) AviaryColors.HoloBlue else AviaryColors.SurfaceElevated)
                    .clickable { onSelect(frame) }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = frame.label,
                    color = if (isSel) Color.Black else AviaryColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun StickersPanel(current: StickerItem?, onChange: (StickerItem) -> Unit) {
    val emojis = listOf("😎", "🔥", "❤️", "⭐", "👑", "🎉", "💬", "⚡", "🌈", "🐱", "🚀", "✨")
    Column {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(emojis) { emoji ->
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (current?.emoji == emoji) AviaryColors.HoloBlue.copy(alpha = 0.25f)
                            else AviaryColors.SurfaceElevated
                        )
                        .clickable {
                            onChange((current ?: StickerItem(1L, emoji, 0.5f, 0.5f, 1f)).copy(emoji = emoji))
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = emoji, fontSize = 24.sp)
                }
            }
        }
        if (current != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Размер", color = AviaryColors.TextSecondary, fontSize = 12.sp)
                Slider(
                    value = current.scale,
                    onValueChange = { onChange(current.copy(scale = it)) },
                    valueRange = 0.5f..2.2f,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun OrientationPanel(
    onRotateLeft: () -> Unit,
    onRotateRight: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        OrientButton("Влево 90°", Icons.Default.RotateLeft, onRotateLeft)
        OrientButton("Вправо 90°", Icons.Default.RotateRight, onRotateRight)
        OrientButton("Отразить Г", Icons.Default.Flip, onFlipH)
        OrientButton("Отразить В", Icons.Default.SwapVert, onFlipV)
    }
}

@Composable
private fun OrientButton(label: String, icon: ImageVector, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(8.dp)
    ) {
        Icon(icon, contentDescription = label, tint = AviaryColors.TextPrimary)
        Spacer(modifier = Modifier.height(4.dp))
        Text(label, color = AviaryColors.TextSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun CropPanel(selected: String, onSelect: (String) -> Unit) {
    val presets = listOf("Free", "1:1", "4:3", "3:2", "16:9")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        presets.forEach { preset ->
            val isSel = preset == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isSel) AviaryColors.HoloBlue else AviaryColors.SurfaceElevated)
                    .clickable { onSelect(preset) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = preset,
                    color = if (isSel) Color.Black else AviaryColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun AdjustPanel(
    activeTab: Int,
    onTabChange: (Int) -> Unit,
    brightness: Float, onBrightness: (Float) -> Unit,
    contrast: Float, onContrast: (Float) -> Unit,
    saturation: Float, onSaturation: (Float) -> Unit,
    warmth: Float, onWarmth: (Float) -> Unit
) {
    val tabs = listOf("Яркость", "Контраст", "Насыщен.", "Теплота")
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            tabs.forEachIndexed { idx, label ->
                val isSel = idx == activeTab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (isSel) AviaryColors.HoloBlue else AviaryColors.SurfaceElevated)
                        .clickable { onTabChange(idx) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (isSel) Color.Black else AviaryColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        when (activeTab) {
            0 -> Slider(value = brightness, onValueChange = onBrightness, valueRange = -80f..80f)
            1 -> Slider(value = contrast, onValueChange = onContrast, valueRange = 0.5f..1.8f)
            2 -> Slider(value = saturation, onValueChange = onSaturation, valueRange = 0f..2f)
            else -> Slider(value = warmth, onValueChange = onWarmth, valueRange = -45f..45f)
        }
    }
}

@Composable
private fun VignettePanel(intensity: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Интенсивность", color = AviaryColors.TextSecondary, fontSize = 12.sp)
        Slider(
            value = intensity,
            onValueChange = onChange,
            valueRange = 0f..1f,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
        )
    }
}

@Composable
private fun DrawPanel(
    selectedColor: Color,
    onColorChange: (Color) -> Unit,
    brushSize: Float,
    onBrushSize: (Float) -> Unit,
    onClear: () -> Unit
) {
    val colors = listOf(
        AviaryColors.HoloBlue, Color.White, Color.Black,
        Color(0xFFFF4444), Color(0xFF99CC00), Color(0xFFFFBB33), Color(0xFFAA66CC)
    )
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                colors.forEach { c ->
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(c)
                            .border(
                                width = if (c == selectedColor) 2.5.dp else 1.dp,
                                color = if (c == selectedColor) Color.White else AviaryColors.Divider,
                                shape = CircleShape
                            )
                            .clickable { onColorChange(c) }
                    )
                }
            }
            TextButton(onClick = onClear) {
                Text("Очистить", color = AviaryColors.DangerRed, fontSize = 12.sp)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Кисть", color = AviaryColors.TextSecondary, fontSize = 12.sp)
            Slider(
                value = brushSize,
                onValueChange = onBrushSize,
                valueRange = 0.005f..0.05f,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
        }
    }
}

@Composable
private fun TextPanel(
    text: String,
    onTextChange: (String) -> Unit,
    color: Color,
    onColorChange: (Color) -> Unit
) {
    val colors = listOf(Color.White, Color.Black, AviaryColors.HoloBlue, Color(0xFFFF4444), Color(0xFFFFBB33))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            singleLine = true,
            label = { Text("Текст на фото") },
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            colors.forEach { c ->
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(c)
                        .border(
                            width = if (c == color) 2.5.dp else 1.dp,
                            color = if (c == color) AviaryColors.HoloBlue else AviaryColors.Divider,
                            shape = CircleShape
                        )
                        .clickable { onColorChange(c) }
                )
            }
        }
    }
}

@Composable
private fun MemePanel(
    topText: String,
    onTopChange: (String) -> Unit,
    bottomText: String,
    onBottomChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = topText,
            onValueChange = onTopChange,
            singleLine = true,
            label = { Text("Верхний текст") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = bottomText,
            onValueChange = onBottomChange,
            singleLine = true,
            label = { Text("Нижний текст") },
            modifier = Modifier.fillMaxWidth()
        )
    }
}
