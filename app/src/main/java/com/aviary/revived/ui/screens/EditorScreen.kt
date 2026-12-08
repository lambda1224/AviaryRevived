package com.aviary.revived.ui.screens

import android.graphics.Bitmap
import android.graphics.PointF
import android.graphics.Typeface
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aviary.revived.engine.*
import com.aviary.revived.ui.theme.AviaryColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class AviaryTool(val title: String, val icon: ImageVector) {
    ENHANCE("Улучшить", Icons.Default.AutoFixHigh),
    EFFECTS("Эффекты", Icons.Default.FilterVintage),
    FRAMES("Рамки", Icons.Default.CropOriginal),
    STICKERS("Стикеры", Icons.Default.Stars),
    OVERLAYS("Наложения", Icons.Default.BlurCircular),
    CROP("Кадр.", Icons.Default.Crop),
    ADJUST("Регулир.", Icons.Default.Tune),
    SHARPNESS("Резкость", Icons.Default.Details),
    FOCUS("Фокус", Icons.Default.CenterFocusStrong),
    VIGNETTE("Виньетка", Icons.Default.Vignette),
    ORIENTATION("Ориентация", Icons.Default.RotateRight),
    TRANSFORM("Трансформ.", Icons.Default.Transform),
    DRAW("Рисовать", Icons.Default.Edit),
    TEXT("Текст", Icons.Default.Title)
}

data class EditorLayer(
    val id: Long,
    val name: String,
    val bitmap: Bitmap,
    val visible: Boolean = true,
    val opacity: Float = 1f,
    val history: androidx.compose.runtime.snapshots.SnapshotStateList<Bitmap> = mutableStateListOf(bitmap),
    val cursor: MutableIntState = mutableIntStateOf(0)
)

@Composable
fun EditorScreen(
    initialBitmap: Bitmap,
    onBack: () -> Unit,
    onSave: (Bitmap) -> Unit
) {
    val layers = remember { mutableStateListOf(EditorLayer(1L, "Слой 1", initialBitmap)) }
    var activeLayerIndex by remember { mutableIntStateOf(0) }
    var showLayersDialog by remember { mutableStateOf(false) }
    var nextLayerId by remember { mutableLongStateOf(2L) }

    val activeLayer = layers[activeLayerIndex]
    val history = activeLayer.history
    var historyIndex by activeLayer.cursor
    val currentBitmap = activeLayer.bitmap
    val documentWidth = layers.first().bitmap.width
    val documentHeight = layers.first().bitmap.height

    var activeTool by remember { mutableStateOf<AviaryTool?>(null) }

    // Enhance / Effects / Frames / Overlays
    var enhanceMode by remember { mutableStateOf(EnhanceMode.NONE) }
    var selectedFilterId by remember { mutableStateOf("original") }
    var selectedFrame by remember { mutableStateOf(FrameStyle.NONE) }
    var selectedOverlay by remember { mutableStateOf(OverlayStyle.NONE) }

    // Adjust (with sub-slider mode!)
    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(1f) }
    var exposure by remember { mutableFloatStateOf(0f) }
    var warmth by remember { mutableFloatStateOf(0f) }
    var saturation by remember { mutableFloatStateOf(1f) }
    var fade by remember { mutableFloatStateOf(0f) }
    var activeAdjustSub by remember { mutableIntStateOf(-1) }

    // Sharpness
    var sharpness by remember { mutableFloatStateOf(0f) }

    // Focus (Tilt-Shift)
    var focusRadial by remember { mutableStateOf(true) }
    var focusCx by remember { mutableFloatStateOf(0.5f) }
    var focusCy by remember { mutableFloatStateOf(0.5f) }
    var focusRadius by remember { mutableFloatStateOf(0.28f) }

    // Orientation & Transform
    var rotationDeg by remember { mutableIntStateOf(0) }
    var flipH by remember { mutableStateOf(false) }
    var flipV by remember { mutableStateOf(false) }
    var transformTab by remember { mutableIntStateOf(-1) }
    var roll by remember { mutableFloatStateOf(0f) }
    var yaw by remember { mutableFloatStateOf(0f) }
    var pitch by remember { mutableFloatStateOf(0f) }

    // Interactive Crop box
    var cropPreset by remember { mutableStateOf("Польз.") }
    var cropLeft by remember { mutableFloatStateOf(0.1f) }
    var cropTop by remember { mutableFloatStateOf(0.1f) }
    var cropRight by remember { mutableFloatStateOf(0.9f) }
    var cropBottom by remember { mutableFloatStateOf(0.9f) }

    // Vignette
    var vignetteIntensity by remember { mutableFloatStateOf(0.45f) }

    // Draw
    val drawStrokes = remember { mutableStateListOf<DrawStroke>() }
    val currentStrokePoints = remember { mutableStateListOf<PointF>() }
    var brushColor by remember { mutableStateOf(Color.Black) }
    var brushWidthPx by remember { mutableFloatStateOf(24f) }
    var drawEraser by remember { mutableStateOf(false) }

    // ibisPaint X style canvas zoom / pan / rotate
    var canvasScale by remember { mutableFloatStateOf(1f) }
    var canvasRotation by remember { mutableFloatStateOf(0f) }
    var canvasPan by remember { mutableStateOf(Offset.Zero) }

    // Stickers
    var pendingSticker by remember { mutableStateOf<StickerItem?>(null) }

    // Text & Custom Fonts
    val context = LocalContext.current
    val customFontsDir = remember { File(context.filesDir, "custom_fonts").apply { mkdirs() } }
    val customFonts = remember {
        mutableStateListOf<Pair<String, File>>().apply {
            customFontsDir.listFiles()?.sortedBy { it.name }?.forEach { f ->
                add(f.nameWithoutExtension to f)
            }
        }
    }
    var selectedCustomFontPath by remember { mutableStateOf<String?>(null) }
    var showFontRow by remember { mutableStateOf(false) }

    val fontPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val displayName = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "font_${System.currentTimeMillis()}.ttf"
                val safeName = if (displayName.endsWith(".ttf", true) || displayName.endsWith(".otf", true)) displayName else "$displayName.ttf"
                val dest = File(customFontsDir, safeName)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
                // Verify valid font
                Typeface.createFromFile(dest)
                if (customFonts.none { it.second.absolutePath == dest.absolutePath }) {
                    customFonts.add(dest.nameWithoutExtension to dest)
                }
                selectedCustomFontPath = dest.absolutePath
                Toast.makeText(context, "Шрифт ${dest.nameWithoutExtension} добавлен!", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(context, "Не удалось загрузить шрифт (.ttf/.otf)", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val scope = rememberCoroutineScope()
    val layerPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) {
                    ImageProcessor.loadBitmapFromUri(context, uri)?.let { ImageProcessor.fitLayer(it, documentWidth, documentHeight) }
                }
                if (bmp != null) {
                    val num = nextLayerId++
                    val insertAt = activeLayerIndex + 1
                    layers.add(insertAt, EditorLayer(num, "Фото $num", bmp))
                    activeLayerIndex = insertAt
                } else {
                    Toast.makeText(context, "Не удалось загрузить фото", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    var pendingText by remember { mutableStateOf("Photify") }
    var pendingTextColor by remember { mutableStateOf(Color.Black) }
    var textXRatio by remember { mutableFloatStateOf(0.5f) }
    var textYRatio by remember { mutableFloatStateOf(0.5f) }
    var textScale by remember { mutableFloatStateOf(1f) }
    var textRotation by remember { mutableFloatStateOf(0f) }
    var textHasBg by remember { mutableStateOf(false) }
    var textFontIdx by remember { mutableIntStateOf(0) }
    var showTextColorRow by remember { mutableStateOf(false) }
    var showTextDialog by remember { mutableStateOf(false) }

    fun pushBitmap(result: Bitmap) {
        val bmp = if (layers.size == 1) result else ImageProcessor.fitLayer(result, documentWidth, documentHeight)
        while (history.size - 1 > historyIndex) {
            history.removeAt(history.lastIndex)
        }
        history.add(bmp)
        historyIndex = history.lastIndex
        if (activeLayerIndex in layers.indices) {
            layers[activeLayerIndex] = layers[activeLayerIndex].copy(bitmap = bmp)
        }
    }

    fun resetToolState() {
        enhanceMode = EnhanceMode.NONE
        selectedFilterId = "original"
        selectedFrame = FrameStyle.NONE
        selectedOverlay = OverlayStyle.NONE
        brightness = 0f; contrast = 1f; exposure = 0f; warmth = 0f; saturation = 1f; fade = 0f
        activeAdjustSub = -1
        sharpness = 0f
        focusRadial = true; focusCx = 0.5f; focusCy = 0.5f; focusRadius = 0.28f
        rotationDeg = 0; flipH = false; flipV = false
        transformTab = -1; roll = 0f; yaw = 0f; pitch = 0f
        cropPreset = "Польз."; cropLeft = 0.1f; cropTop = 0.1f; cropRight = 0.9f; cropBottom = 0.9f
        vignetteIntensity = 0.45f
        drawStrokes.clear(); currentStrokePoints.clear(); drawEraser = false
        canvasScale = 1f; canvasRotation = 0f; canvasPan = Offset.Zero
        pendingSticker = null
        pendingText = "Photify"; textXRatio = 0.5f; textYRatio = 0.5f; textScale = 1f
        textRotation = 0f; textHasBg = false; textFontIdx = 0; showTextColorRow = false
        showFontRow = false
    }

    val toolTrayState = rememberLazyListState()

    fun handleBackAction() {
        when {
            activeTool == AviaryTool.ADJUST && activeAdjustSub >= 0 -> activeAdjustSub = -1
            activeTool == AviaryTool.TRANSFORM && transformTab >= 0 -> transformTab = -1
            activeTool != null -> {
                resetToolState()
                activeTool = null
            }
            else -> onBack()
        }
    }

    BackHandler(enabled = true) {
        handleBackAction()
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

    // GPU ColorFilter for zero-lag ADJUST & SHARPNESS sliders
    val gpuColorFilter = remember(
        activeTool, brightness, contrast, exposure, warmth, saturation, fade, sharpness
    ) {
        when (activeTool) {
            AviaryTool.ADJUST -> {
                val cm = ColorMatrix().apply { setToSaturation(saturation) }
                val effContrast = contrast * (1f - fade / 180f)
                val t = (1f - effContrast) * 128f + brightness * 1.2f + exposure * 1.1f + fade * 0.6f
                val cw = ColorMatrix(
                    floatArrayOf(
                        effContrast, 0f, 0f, 0f, t + warmth,
                        0f, effContrast, 0f, 0f, t,
                        0f, 0f, effContrast, 0f, t - warmth,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                cm.timesAssign(cw)
                ColorFilter.colorMatrix(cm)
            }
            AviaryTool.SHARPNESS -> {
                val c = (1f + sharpness * 0.35f).coerceIn(0.6f, 1.5f)
                val t = (1f - c) * 128f
                ColorFilter.colorMatrix(
                    ColorMatrix(
                        floatArrayOf(
                            c, 0f, 0f, 0f, t,
                            0f, c, 0f, 0f, t,
                            0f, 0f, c, 0f, t,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            else -> null
        }
    }

    // Live preview bitmap for non-GPU tools (VIGNETTE uses GPU Canvas below for 120fps!)
    val previewBitmap = remember(
        previewSource, currentBitmap, activeTool, enhanceMode, selectedFilterId, selectedFrame,
        selectedOverlay, rotationDeg, flipH, flipV, roll, yaw, pitch,
        focusRadial, focusCx, focusCy, focusRadius,
        drawStrokes.size
    ) {
        when (activeTool) {
            AviaryTool.ENHANCE -> AviaryFilters.applyEnhance(previewSource, enhanceMode)
            AviaryTool.EFFECTS -> {
                val filter = AviaryFilters.allFilters.firstOrNull { it.id == selectedFilterId }
                filter?.apply?.invoke(previewSource) ?: previewSource
            }
            AviaryTool.FRAMES -> ImageProcessor.applyFrame(previewSource, selectedFrame)
            AviaryTool.OVERLAYS -> ImageProcessor.applyOverlay(previewSource, selectedOverlay)
            AviaryTool.ORIENTATION -> ImageProcessor.applyOrientation(previewSource, rotationDeg, flipH, flipV)
            AviaryTool.TRANSFORM -> ImageProcessor.applyTransform(previewSource, roll, yaw, pitch)
            AviaryTool.FOCUS -> ImageProcessor.applyTiltFocus(previewSource, focusRadial, focusCx, focusCy, focusRadius)
            else -> currentBitmap
        }
    }

    if (showLayersDialog) {
        val countText = if (layers.size > 100) "∞" else layers.size.toString()
        AlertDialog(
            onDismissRequest = { showLayersDialog = false },
            containerColor = AviaryColors.SurfaceDark,
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Слои ($countText)", color = AviaryColors.TextPrimary, fontSize = 17.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            layerPhotoLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }) {
                            Text("+ Фото", color = AviaryColors.HoloBlue, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = {
                            val num = nextLayerId++
                            val base = Bitmap.createBitmap(currentBitmap.width, currentBitmap.height, Bitmap.Config.ARGB_8888)
                            val insertAt = activeLayerIndex + 1
                            layers.add(insertAt, EditorLayer(num, "Слой $num", base))
                            activeLayerIndex = insertAt
                        }) {
                            Text("+ Слой", color = AviaryColors.CoralRed, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Непрозрачность: ${(activeLayer.opacity * 100).roundToInt()}%")
                    Slider(value = activeLayer.opacity, onValueChange = { opacity ->
                        layers[activeLayerIndex] = layers[activeLayerIndex].copy(opacity = opacity)
                    })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        fun moveLayer(to: Int) {
                            val moved = layers.removeAt(activeLayerIndex)
                            layers.add(to, moved)
                            activeLayerIndex = to
                        }
                        IconButton(enabled = activeLayerIndex < layers.lastIndex, onClick = { moveLayer(activeLayerIndex + 1) }) {
                            Icon(Icons.Default.ArrowUpward, "Поднять слой")
                        }
                        IconButton(enabled = activeLayerIndex > 0, onClick = { moveLayer(activeLayerIndex - 1) }) {
                            Icon(Icons.Default.ArrowDownward, "Опустить слой")
                        }
                        TextButton(onClick = {
                            val num = nextLayerId++
                            val insertAt = activeLayerIndex + 1
                            layers.add(insertAt, EditorLayer(num, "Копия $num", activeLayer.bitmap, activeLayer.visible, activeLayer.opacity))
                            activeLayerIndex = insertAt
                        }) { Text("Копия") }
                    }
                    androidx.compose.foundation.lazy.LazyColumn {
                    items(layers.asReversed(), key = { it.id }) { layer ->
                        val idx = layers.indexOfFirst { it.id == layer.id }
                        val isActive = idx == activeLayerIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isActive) AviaryColors.CoralRed.copy(alpha = 0.25f) else AviaryColors.SurfaceElevated)
                                .clickable {
                                    activeLayerIndex = idx
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(layer.bitmap.asImageBitmap(), null, Modifier.size(36.dp), contentScale = ContentScale.Fit)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = layer.name,
                                color = AviaryColors.TextPrimary,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { layers[idx] = layer.copy(visible = !layer.visible) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = if (layer.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = "Видимость",
                                    tint = AviaryColors.TextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (layers.size > 1) {
                                IconButton(
                                    onClick = {
                                        layers.removeAt(idx)
                                        if (idx < activeLayerIndex) {
                                            activeLayerIndex--
                                        } else if (activeLayerIndex >= layers.size) {
                                            activeLayerIndex = layers.lastIndex
                                        }
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Удалить",
                                        tint = AviaryColors.CoralRed,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLayersDialog = false }) {
                    Text("Закрыть", color = AviaryColors.TextPrimary)
                }
            }
        )
    }

    // Dialog for Text input
    if (showTextDialog) {
        var draft by remember { mutableStateOf(pendingText) }
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            containerColor = AviaryColors.SurfaceDark,
            title = { Text("Введите текст", color = AviaryColors.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingText = draft
                    showTextDialog = false
                }) { Text("ОК", color = AviaryColors.CoralRed) }
            },
            dismissButton = {
                TextButton(onClick = { showTextDialog = false }) {
                    Text("Отмена", color = AviaryColors.TextSecondary)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AviaryColors.Background)
    ) {
        // Classic Top Bar (#263238)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AviaryColors.SurfaceDark)
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { handleBackAction() }) {
                Icon(
                    imageVector = Icons.Default.ArrowBack,
                    contentDescription = "Назад",
                    tint = AviaryColors.TextPrimary
                )
            }

            val topTitle = when {
                activeTool == AviaryTool.ADJUST && activeAdjustSub >= 0 ->
                    listOf("Яркость", "Контраст", "Экспозиция", "Тепло", "Насыщение", "Затемнение")[activeAdjustSub]
                activeTool == AviaryTool.TRANSFORM && transformTab >= 0 ->
                    listOf("Поворот Y", "Поворот Z", "Наклон X")[transformTab]
                activeTool != null -> activeTool!!.title
                else -> "Фоторедактор"
            }

            Text(
                text = topTitle,
                color = AviaryColors.TextPrimary,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (activeTool == null) {
                val layerBadge = if (layers.size > 100) "∞" else "${activeLayerIndex + 1}"
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(AviaryColors.SurfaceElevated)
                        .clickable { showLayersDialog = true }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Layers,
                        contentDescription = "Слои",
                        tint = AviaryColors.TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Слой $layerBadge",
                        color = AviaryColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(
                    onClick = {
                        if (historyIndex > 0) {
                            historyIndex--
                            if (activeLayerIndex in layers.indices) {
                                layers[activeLayerIndex] = layers[activeLayerIndex].copy(bitmap = history[historyIndex])
                            }
                        }
                    },
                    enabled = historyIndex > 0
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Отменить",
                        tint = if (historyIndex > 0) AviaryColors.TextPrimary else AviaryColors.Divider
                    )
                }
                IconButton(
                    onClick = {
                        if (historyIndex < history.lastIndex) {
                            historyIndex++
                            if (activeLayerIndex in layers.indices) {
                                layers[activeLayerIndex] = layers[activeLayerIndex].copy(bitmap = history[historyIndex])
                            }
                        }
                    },
                    enabled = historyIndex < history.lastIndex
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Redo,
                        contentDescription = "Повторить",
                        tint = if (historyIndex < history.lastIndex) AviaryColors.TextPrimary else AviaryColors.Divider
                    )
                }
                FilledTonalButton(enabled = layers.any { it.visible } && activeTool == null, onClick = {
                    val visible = layers.filter { it.visible }
                    if (visible.size == 1 && visible.first().id == activeLayer.id && activeLayer.opacity == 1f && !currentBitmap.hasAlpha()) {
                        onSave(currentBitmap)
                    } else {
                        val output = Bitmap.createBitmap(documentWidth, documentHeight, Bitmap.Config.ARGB_8888)
                        val canvas = android.graphics.Canvas(output)
                        canvas.drawColor(android.graphics.Color.WHITE)
                        val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
                        for (layer in visible) {
                            val image = layer.bitmap
                            paint.alpha = (layer.opacity * 255).roundToInt()
                            val scale = minOf(output.width.toFloat() / image.width, output.height.toFloat() / image.height)
                            val dx = (output.width - image.width * scale) / 2f
                            val dy = (output.height - image.height * scale) / 2f
                            canvas.drawBitmap(image, null, android.graphics.RectF(dx, dy, output.width - dx, output.height - dy), paint)
                        }
                        onSave(output)
                    }
                }) {
                    Text(
                        text = "Готово",
                        color = AviaryColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                }
            } else {
                IconButton(onClick = {
                    if (activeTool == AviaryTool.ADJUST && activeAdjustSub >= 0) {
                        activeAdjustSub = -1
                    } else if (activeTool == AviaryTool.TRANSFORM && transformTab >= 0) {
                        transformTab = -1
                    } else {
                        val tool = activeTool!!
                        val result: Bitmap = when (tool) {
                            AviaryTool.ENHANCE -> AviaryFilters.applyEnhance(currentBitmap, enhanceMode)
                            AviaryTool.EFFECTS -> {
                                val filter = AviaryFilters.allFilters.firstOrNull { it.id == selectedFilterId }
                                filter?.apply?.invoke(currentBitmap) ?: currentBitmap
                            }
                            AviaryTool.FRAMES -> ImageProcessor.applyFrame(currentBitmap, selectedFrame)
                            AviaryTool.OVERLAYS -> ImageProcessor.applyOverlay(currentBitmap, selectedOverlay)
                            AviaryTool.ADJUST -> ImageProcessor.applyColorAdjustments(
                                currentBitmap, brightness, contrast, saturation, warmth, exposure, fade
                            )
                            AviaryTool.SHARPNESS -> ImageProcessor.applySharpness(currentBitmap, sharpness)
                            AviaryTool.ORIENTATION -> ImageProcessor.applyOrientation(currentBitmap, rotationDeg, flipH, flipV)
                            AviaryTool.TRANSFORM -> ImageProcessor.applyTransform(currentBitmap, roll, yaw, pitch)
                            AviaryTool.FOCUS -> ImageProcessor.applyTiltFocus(currentBitmap, focusRadial, focusCx, focusCy, focusRadius)
                            AviaryTool.VIGNETTE -> ImageProcessor.applyVignette(currentBitmap, vignetteIntensity)
                            AviaryTool.CROP -> ImageProcessor.applyCrop(currentBitmap, cropLeft, cropTop, cropRight, cropBottom)
                            AviaryTool.DRAW -> ImageProcessor.applyDrawStrokes(currentBitmap, drawStrokes)
                            AviaryTool.STICKERS -> pendingSticker?.let { ImageProcessor.applyStickers(currentBitmap, listOf(it)) } ?: currentBitmap
                            AviaryTool.TEXT -> if (pendingText.isNotBlank()) {
                                ImageProcessor.applyTextOverlays(
                                    currentBitmap,
                                    listOf(
                                        TextOverlayItem(
                                            id = 1L,
                                            text = pendingText,
                                            color = pendingTextColor.toArgb(),
                                            xRatio = textXRatio,
                                            yRatio = textYRatio,
                                            scale = textScale,
                                            rotationDeg = textRotation,
                                            hasBackground = textHasBg,
                                            fontIndex = textFontIdx,
                                            customFontPath = selectedCustomFontPath
                                        )
                                    )
                                )
                            } else currentBitmap
                        }
                        pushBitmap(result)
                        resetToolState()
                        activeTool = null
                    }
                }) {
                    Icon(Icons.Default.Check, contentDescription = "Применить", tint = AviaryColors.TextPrimary)
                }
            }
        }

        // Center Image Canvas (supports ibisPaint X style 2-finger zoom, pan, and rotate in screen space!)
        var outerSize by remember { mutableStateOf(IntSize(1, 1)) }
        var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }

        fun screenToCanvasNorm(pos: Offset): PointF {
            val dx = pos.x - outerSize.width / 2f - canvasPan.x
            val dy = pos.y - outerSize.height / 2f - canvasPan.y
            val sx = dx / canvasScale.coerceAtLeast(0.1f)
            val sy = dy / canvasScale.coerceAtLeast(0.1f)
            val rad = Math.toRadians(-canvasRotation.toDouble())
            val rx = (sx * cos(rad) - sy * sin(rad)).toFloat()
            val ry = (sx * sin(rad) + sy * cos(rad)).toFloat()
            val nx = ((rx + canvasSize.width / 2f) / canvasSize.width.coerceAtLeast(1)).coerceIn(0f, 1f)
            val ny = ((ry + canvasSize.height / 2f) / canvasSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
            return PointF(nx, ny)
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(AviaryColors.Background)
                .clip(RoundedCornerShape(0.dp))
                .onSizeChanged { outerSize = it }
                .then(
                    when (activeTool) {
                        null -> Modifier.pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, rotation ->
                                canvasScale = (canvasScale * zoom).coerceIn(0.5f, 8f)
                                canvasRotation = (canvasRotation + rotation) % 360f
                                canvasPan += pan
                            }
                        }
                        AviaryTool.TRANSFORM -> Modifier.pointerInput(Unit) {
                            detectDragGestures { change, delta ->
                                change.consume()
                                yaw = (yaw + 140f * delta.x / size.width.coerceAtLeast(1)).coerceIn(-70f, 70f)
                                pitch = (pitch - 140f * delta.y / size.height.coerceAtLeast(1)).coerceIn(-70f, 70f)
                            }
                        }
                        AviaryTool.DRAW -> Modifier.pointerInput(brushColor, brushWidthPx, drawEraser) {
                            awaitEachGesture {
                                val firstDown = awaitFirstDown(requireUnconsumed = false)
                                var isMultiTouch = false
                                var moved = false
                                currentStrokePoints.clear()
                                currentStrokePoints.add(screenToCanvasNorm(firstDown.position))
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break
                                    if (pressed.size >= 2) {
                                        if (!isMultiTouch) {
                                            isMultiTouch = true
                                            currentStrokePoints.clear()
                                        }
                                        val zoom = event.calculateZoom()
                                        val pan = event.calculatePan()
                                        val rot = event.calculateRotation()
                                        canvasScale = (canvasScale * zoom).coerceIn(0.5f, 8f)
                                        canvasRotation = (canvasRotation + rot) % 360f
                                        canvasPan += pan
                                        event.changes.forEach { it.consume() }
                                    } else if (!isMultiTouch) {
                                        val change = pressed.first()
                                        moved = true
                                        change.consume()
                                        currentStrokePoints.add(screenToCanvasNorm(change.position))
                                    }
                                }
                                if (!isMultiTouch && (moved || currentStrokePoints.isNotEmpty()) && currentStrokePoints.isNotEmpty()) {
                                    drawStrokes.add(
                                        DrawStroke(
                                            points = currentStrokePoints.toList(),
                                            color = brushColor.toArgb(),
                                            strokeWidthPx = brushWidthPx,
                                            isEraser = drawEraser
                                        )
                                    )
                                    currentStrokePoints.clear()
                                }
                            }
                        }
                        else -> Modifier
                    }
                )
                .padding(14.dp),
            contentAlignment = Alignment.Center
        ) {
            val aspect = if (layers.size == 1) previewBitmap.width.toFloat() / previewBitmap.height else documentWidth.toFloat() / documentHeight

            Box(
                modifier = Modifier
                    .aspectRatio(aspect, matchHeightConstraintsFirst = aspect < 1f)
                    .graphicsLayer {
                        scaleX = canvasScale
                        scaleY = canvasScale
                        rotationZ = canvasRotation
                        translationX = canvasPan.x
                        translationY = canvasPan.y
                    }
                    .onSizeChanged { canvasSize = it }
                    .background(Color.White)
            ) {
                for (layer in layers.filter { it.visible }) {
                    val selected = layer.id == activeLayer.id
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        alpha = layer.opacity
                        compositingStrategy = CompositingStrategy.Offscreen
                    }) {
                    Image(
                    bitmap = (if (selected) previewBitmap else layer.bitmap).asImageBitmap(),
                    contentDescription = "Фото",
                    contentScale = ContentScale.Fit,
                    colorFilter = if (selected) gpuColorFilter else null,
                    modifier = Modifier.fillMaxSize()
                    )
                if (selected && activeTool == AviaryTool.DRAW) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                    ) {
                        val imgToScreenScale = size.width / currentBitmap.width.coerceAtLeast(1).toFloat()
                        fun drawPathList(points: List<PointF>, c: Color, widthPx: Float, eraser: Boolean) {
                            if (points.isEmpty()) return
                            val strokeWidth = (widthPx * imgToScreenScale).coerceAtLeast(2f)
                            val blend = if (eraser) BlendMode.Clear else BlendMode.SrcOver
                            val drawCol = if (eraser) Color.Black else c
                            if (points.size == 1) {
                                drawCircle(
                                    color = drawCol,
                                    radius = strokeWidth / 2f,
                                    center = Offset(points[0].x * size.width, points[0].y * size.height),
                                    blendMode = blend
                                )
                                return
                            }
                            val path = Path().apply {
                                moveTo(points[0].x * size.width, points[0].y * size.height)
                                for (i in 1 until points.size) lineTo(points[i].x * size.width, points[i].y * size.height)
                            }
                            drawPath(
                                path = path,
                                color = drawCol,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
                                blendMode = blend
                            )
                        }
                        drawStrokes.forEach { drawPathList(it.points, Color(it.color), it.strokeWidthPx, it.isEraser) }
                        drawPathList(currentStrokePoints, brushColor, brushWidthPx, drawEraser)
                    }
                }
                    }
                }

                // Interactive Focus / Vignette Ring (GPU radial gradient for Vignette!)
                if (activeTool == AviaryTool.FOCUS || activeTool == AviaryTool.VIGNETTE) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(activeTool) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    if (activeTool == AviaryTool.FOCUS) {
                                        focusCx = (focusCx + dragAmount.x / canvasSize.width.coerceAtLeast(1)).coerceIn(0.1f, 0.9f)
                                        focusCy = (focusCy + dragAmount.y / canvasSize.height.coerceAtLeast(1)).coerceIn(0.1f, 0.9f)
                                    } else {
                                        vignetteIntensity = (vignetteIntensity + dragAmount.x / 400f).coerceIn(0f, 1f)
                                    }
                                }
                            }
                    ) {
                        if (activeTool == AviaryTool.VIGNETTE && vignetteIntensity > 0.01f) {
                            drawRect(
                                brush = androidx.compose.ui.graphics.Brush.radialGradient(
                                    0.0f to Color.Transparent,
                                    0.5f to Color.Transparent,
                                    1.0f to Color.Black.copy(alpha = (vignetteIntensity * 0.85f).coerceIn(0f, 0.85f)),
                                    center = Offset(size.width / 2f, size.height / 2f),
                                    radius = size.maxDimension * 0.65f
                                )
                            )
                        }
                        if (activeTool == AviaryTool.FOCUS && !focusRadial) {
                            val y1 = (focusCy - focusRadius * 0.7f) * size.height
                            val y2 = (focusCy + focusRadius * 0.7f) * size.height
                            drawLine(Color.White, Offset(0f, y1), Offset(size.width, y1), strokeWidth = 3f)
                            drawLine(Color.White, Offset(0f, y2), Offset(size.width, y2), strokeWidth = 3f)
                        } else {
                            val r = if (activeTool == AviaryTool.FOCUS) focusRadius * size.minDimension else (1f - vignetteIntensity * 0.45f) * size.minDimension * 0.48f
                            val cx = if (activeTool == AviaryTool.FOCUS) focusCx * size.width else size.width / 2f
                            val cy = if (activeTool == AviaryTool.FOCUS) focusCy * size.height else size.height / 2f
                            drawCircle(Color.White, radius = r, center = Offset(cx, cy), style = Stroke(width = 3f))
                        }
                    }
                }

                // Interactive Sticker Overlay (pixel-accurate IntOffset!)
                if (activeTool == AviaryTool.STICKERS && pendingSticker != null) {
                    val s = pendingSticker!!
                    var stickerSize by remember { mutableStateOf(IntSize.Zero) }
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
                        Text(
                            text = s.emoji,
                            fontSize = (44 * s.scale).sp,
                            modifier = Modifier
                                .onSizeChanged { stickerSize = it }
                                .offset {
                                    IntOffset(
                                        (s.xRatio * canvasSize.width - stickerSize.width / 2f).roundToInt(),
                                        (s.yRatio * canvasSize.height - stickerSize.height / 2f).roundToInt()
                                    )
                                }
                        )
                    }
                }

                // Interactive Text Overlay (with top-left X, bottom-right resize/rotate handle, bg & custom font!)
                if (activeTool == AviaryTool.TEXT && pendingText.isNotBlank()) {
                    var textBoxSize by remember { mutableStateOf(IntSize.Zero) }
                    val fontFamily = remember(selectedCustomFontPath, textFontIdx) {
                        val custom = selectedCustomFontPath?.let { p ->
                            try {
                                val f = File(p)
                                if (f.exists()) FontFamily(Typeface.createFromFile(f)) else null
                            } catch (_: Exception) {
                                null
                            }
                        }
                        custom ?: when (textFontIdx % 3) {
                            1 -> FontFamily.Serif
                            2 -> FontFamily.Monospace
                            else -> FontFamily.SansSerif
                        }
                    }
                    val bgPill = if (!textHasBg) Color.Transparent
                    else if (pendingTextColor == Color.Black) Color.White.copy(alpha = 0.8f)
                    else Color.Black.copy(alpha = 0.78f)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    textXRatio = (change.position.x / canvasSize.width.coerceAtLeast(1)).coerceIn(0.08f, 0.92f)
                                    textYRatio = (change.position.y / canvasSize.height.coerceAtLeast(1)).coerceIn(0.08f, 0.92f)
                                }
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .onSizeChanged { textBoxSize = it }
                                .offset {
                                    IntOffset(
                                        (textXRatio * canvasSize.width - textBoxSize.width / 2f).roundToInt(),
                                        (textYRatio * canvasSize.height - textBoxSize.height / 2f).roundToInt()
                                    )
                                }
                                .rotate(textRotation)
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(10.dp)
                                    .background(bgPill, RoundedCornerShape(6.dp))
                                    .border(1.5.dp, Color.White)
                                    .clickable { showTextDialog = true }
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = pendingText,
                                    color = pendingTextColor,
                                    fontSize = (24 * textScale).sp,
                                    fontFamily = fontFamily,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            // Top-left X button
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .clickable { pendingText = "" },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Удалить", tint = Color.Black, modifier = Modifier.size(14.dp))
                            }
                            // Bottom-right resize + rotate handle
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .pointerInput(Unit) {
                                        detectDragGestures { change, drag ->
                                            change.consume()
                                            textScale = (textScale + drag.x / 200f).coerceIn(0.5f, 2.5f)
                                            textRotation = (textRotation + drag.y * 0.4f) % 360f
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.OpenInFull, contentDescription = "Размер", tint = Color.Black, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                }

                // Interactive Crop Box with 4 corner handles + rule-of-thirds grid
                if (activeTool == AviaryTool.CROP) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val w = canvasSize.width.coerceAtLeast(1).toFloat()
                                    val h = canvasSize.height.coerceAtLeast(1).toFloat()
                                    val px = change.position.x / w
                                    val py = change.position.y / h
                                    val dx = dragAmount.x / w
                                    val dy = dragAmount.y / h
                                    val midX = (cropLeft + cropRight) / 2f
                                    val midY = (cropTop + cropBottom) / 2f
                                    if (abs(px - cropLeft) < 0.12f && abs(py - cropTop) < 0.12f) {
                                        cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - 0.15f)
                                        cropTop = (cropTop + dy).coerceIn(0f, cropBottom - 0.15f)
                                    } else if (abs(px - cropRight) < 0.12f && abs(py - cropBottom) < 0.12f) {
                                        cropRight = (cropRight + dx).coerceIn(cropLeft + 0.15f, 1f)
                                        cropBottom = (cropBottom + dy).coerceIn(cropTop + 0.15f, 1f)
                                    } else if (px in cropLeft..cropRight && py in cropTop..cropBottom) {
                                        val bw = cropRight - cropLeft
                                        val bh = cropBottom - cropTop
                                        val nl = (cropLeft + dx).coerceIn(0f, 1f - bw)
                                        val nt = (cropTop + dy).coerceIn(0f, 1f - bh)
                                        cropLeft = nl; cropRight = nl + bw
                                        cropTop = nt; cropBottom = nt + bh
                                    } else {
                                        if (px < midX) cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - 0.15f)
                                        else cropRight = (cropRight + dx).coerceIn(cropLeft + 0.15f, 1f)
                                        if (py < midY) cropTop = (cropTop + dy).coerceIn(0f, cropBottom - 0.15f)
                                        else cropBottom = (cropBottom + dy).coerceIn(cropTop + 0.15f, 1f)
                                    }
                                    cropPreset = "Польз."
                                }
                            }
                    ) {
                        val l = cropLeft * size.width
                        val t = cropTop * size.height
                        val r = cropRight * size.width
                        val b = cropBottom * size.height
                        drawRect(Color(0x88000000), Offset.Zero, Size(size.width, t))
                        drawRect(Color(0x88000000), Offset(0f, b), Size(size.width, size.height - b))
                        drawRect(Color(0x88000000), Offset(0f, t), Size(l, b - t))
                        drawRect(Color(0x88000000), Offset(r, t), Size(size.width - r, b - t))

                        drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(3f))
                        val w3 = (r - l) / 3f
                        val h3 = (b - t) / 3f
                        drawLine(Color(0x88FFFFFF), Offset(l + w3, t), Offset(l + w3, b), 1.5f)
                        drawLine(Color(0x88FFFFFF), Offset(l + 2 * w3, t), Offset(l + 2 * w3, b), 1.5f)
                        drawLine(Color(0x88FFFFFF), Offset(l, t + h3), Offset(r, t + h3), 1.5f)
                        drawLine(Color(0x88FFFFFF), Offset(l, t + 2 * h3), Offset(r, t + 2 * h3), 1.5f)
                        listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b)).forEach { pt ->
                            drawCircle(Color.White, radius = 14f, center = pt)
                        }
                    }
                }

                // Rule-of-thirds grid in Transform
                if (activeTool == AviaryTool.TRANSFORM) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        for (i in 1..4) {
                            val x = size.width * i / 5f
                            val y = size.height * i / 5f
                            drawLine(Color(0x55FFFFFF), Offset(x, 0f), Offset(x, size.height), 1.5f)
                            drawLine(Color(0x55FFFFFF), Offset(0f, y), Offset(size.width, y), 1.5f)
                        }
                    }
                }
            }

            // Reset zoom/rotation chip (ibisPaint X convenience)
            if (abs(canvasScale - 1f) > 0.05f || abs(canvasRotation) > 1f || canvasPan != Offset.Zero) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clickable {
                            canvasScale = 1f
                            canvasRotation = 0f
                            canvasPan = Offset.Zero
                        }
                ) {
                    Text(
                        text = "${(canvasScale * 100).roundToInt()}% • Сброс",
                        color = AviaryColors.TextPrimary,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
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
                LazyRow(
                    state = toolTrayState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                        .navigationBarsPadding()
                        .padding(vertical = 10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(AviaryTool.entries) { tool ->
                        Column(
                            modifier = Modifier
                                .width(84.dp)
                                .clip(MaterialTheme.shapes.large)
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .clickable {
                                    resetToolState()
                                    if (tool == AviaryTool.STICKERS) {
                                        pendingSticker = StickerItem(1L, "⚡", 0.5f, 0.5f, 1f)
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
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    when (currentTool) {
                        AviaryTool.ENHANCE -> EnhancePanel(enhanceMode) { enhanceMode = it }
                        AviaryTool.EFFECTS -> EffectsPanel(currentBitmap, selectedFilterId) { selectedFilterId = it }
                        AviaryTool.FRAMES -> FramesPanel(selectedFrame) { selectedFrame = it }
                        AviaryTool.STICKERS -> StickersPanel(pendingSticker) { pendingSticker = it }
                        AviaryTool.OVERLAYS -> OverlaysPanel(selectedOverlay) { selectedOverlay = it }
                        AviaryTool.CROP -> CropPanel(cropPreset) { preset ->
                            cropPreset = preset
                            val (cw, ch) = cropDimensions(preset, currentBitmap.width, currentBitmap.height)
                            cropLeft = (1f - cw) / 2f; cropTop = (1f - ch) / 2f
                            cropRight = cropLeft + cw; cropBottom = cropTop + ch
                        }
                        AviaryTool.ADJUST -> AdjustPanel(
                            activeSub = activeAdjustSub,
                            onSubSelect = { activeAdjustSub = it },
                            brightness = brightness, onBrightness = { brightness = it },
                            contrast = contrast, onContrast = { contrast = it },
                            exposure = exposure, onExposure = { exposure = it },
                            warmth = warmth, onWarmth = { warmth = it },
                            saturation = saturation, onSaturation = { saturation = it },
                            fade = fade, onFade = { fade = it },
                            onCloseSub = { activeAdjustSub = -1 }
                        )
                        AviaryTool.SHARPNESS -> CoralSliderPanel(
                            value = sharpness,
                            range = -1f..1f,
                            displayValue = (sharpness * 100).toInt(),
                            onValueChange = { sharpness = it }
                        )
                        AviaryTool.FOCUS -> FocusPanel(focusRadial) { focusRadial = it }
                        AviaryTool.VIGNETTE -> CoralSliderPanel(
                            value = vignetteIntensity,
                            range = 0f..1f,
                            displayValue = (vignetteIntensity * 100).toInt(),
                            onValueChange = { vignetteIntensity = it }
                        )
                        AviaryTool.ORIENTATION -> OrientationPanel(
                            onRotateLeft = { rotationDeg = (rotationDeg - 90) % 360 },
                            onRotateRight = { rotationDeg = (rotationDeg + 90) % 360 },
                            onFlipH = { flipH = !flipH },
                            onFlipV = { flipV = !flipV }
                        )
                        AviaryTool.TRANSFORM -> TransformPanel(
                            activeTab = transformTab,
                            onTabSelect = { transformTab = it },
                            yaw = yaw, onYaw = { yaw = it },
                            straighten = roll, onStraighten = { roll = it },
                            pitch = pitch, onPitch = { pitch = it }
                        )
                        AviaryTool.DRAW -> DrawPanel(
                            selectedColor = brushColor,
                            onColorChange = { brushColor = it; drawEraser = false },
                            brushWidthPx = brushWidthPx,
                            onBrushWidth = { brushWidthPx = it },
                            isEraser = drawEraser,
                            onToggleEraser = { drawEraser = it },
                            onClear = { drawStrokes.clear() }
                        )
                        AviaryTool.TEXT -> TextPanel(
                            color = pendingTextColor,
                            hasBg = textHasBg,
                            showColors = showTextColorRow,
                            showFonts = showFontRow,
                            selectedFontIdx = textFontIdx,
                            selectedCustomFontPath = selectedCustomFontPath,
                            customFonts = customFonts,
                            onColorChange = { pendingTextColor = it },
                            onToggleBg = { textHasBg = !textHasBg },
                            onToggleFonts = { showFontRow = !showFontRow; if (showFontRow) showTextColorRow = false },
                            onSelectBuiltInFont = { idx ->
                                selectedCustomFontPath = null
                                textFontIdx = idx
                            },
                            onSelectCustomFont = { path -> selectedCustomFontPath = path },
                            onImportFont = {
                                fontPickerLauncher.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/x-font-otf", "*/*"))
                            },
                            onToggleColors = { showTextColorRow = !showTextColorRow; if (showTextColorRow) showFontRow = false },
                            onEditText = { showTextDialog = true }
                        )
                    }
                }
            }
        }
    }
}

private fun cropDimensions(preset: String, w: Int, h: Int): Pair<Float, Float> {
    val imgAspect = w.toFloat() / h.coerceAtLeast(1).toFloat()
    val targetAspect = when (preset) {
        "Оригинал" -> return 1f to 1f
        "Квадрат" -> 1f
        "2:3" -> 2f / 3f
        "3:4" -> 3f / 4f
        "4:3" -> 4f / 3f
        "16:9" -> 16f / 9f
        else -> return 0.8f to 0.8f
    }
    return if (targetAspect > imgAspect) {
        0.92f to (0.92f * imgAspect / targetAspect).coerceIn(0.2f, 0.92f)
    } else {
        (0.92f * targetAspect / imgAspect).coerceIn(0.2f, 0.92f) to 0.92f
    }
}

@Composable
private fun CoralSliderPanel(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    displayValue: Int,
    onValueChange: (Float) -> Unit,
    onCancel: (() -> Unit)? = null,
    onConfirm: (() -> Unit)? = null
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = displayValue.toString(),
            color = AviaryColors.CoralRed,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            if (onCancel != null) {
                IconButton(onClick = onCancel) {
                    Icon(Icons.Default.Close, contentDescription = "Отмена", tint = AviaryColors.TextPrimary)
                }
            }
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = range,
                colors = SliderDefaults.colors(
                    thumbColor = AviaryColors.CoralRed,
                    activeTrackColor = AviaryColors.CoralRed,
                    inactiveTrackColor = MaterialTheme.colorScheme.secondaryContainer
                ),
                modifier = Modifier.weight(1f)
            )
            if (onConfirm != null) {
                IconButton(onClick = onConfirm) {
                    Icon(Icons.Default.Check, contentDescription = "ОК", tint = AviaryColors.TextPrimary)
                }
            }
        }
    }
}

@Composable
private fun EnhancePanel(selected: EnhanceMode, onSelect: (EnhanceMode) -> Unit) {
    val icons = mapOf(
        EnhanceMode.HI_DEF to Icons.Default.Camera,
        EnhanceMode.SCENERY to Icons.Default.Landscape,
        EnhanceMode.FOOD to Icons.Default.Fastfood,
        EnhanceMode.PORTRAIT to Icons.Default.Person,
        EnhanceMode.NIGHT to Icons.Default.NightsStay
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        EnhanceMode.entries.filter { it != EnhanceMode.NONE }.forEach { mode ->
            val isSel = mode == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable { onSelect(if (isSel) EnhanceMode.NONE else mode) }
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(if (isSel) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icons[mode] ?: Icons.Default.AutoFixHigh, contentDescription = mode.label, tint = AviaryColors.TextPrimary)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(mode.label, color = if (isSel) AviaryColors.TextPrimary else AviaryColors.TextSecondary, fontSize = 11.sp)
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
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(AviaryFilters.allFilters, key = { it.id }) { filter ->
            val thumb = thumbs[filter.id] ?: thumbSource
            val isSel = filter.id == selectedId
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable { onSelect(filter.id) }
            ) {
                Image(
                    bitmap = thumb.asImageBitmap(),
                    contentDescription = filter.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .border(if (isSel) 2.5.dp else 1.dp, if (isSel) AviaryColors.CoralRed else AviaryColors.Divider)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(filter.name, color = if (isSel) AviaryColors.TextPrimary else AviaryColors.TextSecondary, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun FramesPanel(selected: FrameStyle, onSelect: (FrameStyle) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(FrameStyle.entries) { frame ->
            val isSel = frame == selected
            FilterChip(selected = isSel, onClick = { onSelect(frame) }, label = { Text(frame.label) })
        }
    }
}

@Composable
private fun OverlaysPanel(selected: OverlayStyle, onSelect: (OverlayStyle) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(OverlayStyle.entries) { style ->
            val isSel = style == selected
            FilterChip(selected = isSel, onClick = { onSelect(style) }, label = { Text(style.label) })
        }
    }
}

@Composable
private fun StickersPanel(current: StickerItem?, onChange: (StickerItem) -> Unit) {
    val emojis = listOf("⚡", "💲", "🥸", "❤️", "⭐", "👑", "🔥", "😎", "🕶️", "💀", "✨", "🎉")
    Column {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(emojis) { emoji ->
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (current?.emoji == emoji) AviaryColors.CoralRed.copy(alpha = 0.35f) else AviaryColors.SurfaceElevated)
                        .clickable { onChange((current ?: StickerItem(1L, emoji, 0.5f, 0.5f, 1f)).copy(emoji = emoji)) },
                    contentAlignment = Alignment.Center
                ) { Text(emoji, fontSize = 24.sp) }
            }
        }
        if (current != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Slider(
                value = current.scale,
                onValueChange = { onChange(current.copy(scale = it)) },
                valueRange = 0.5f..2.2f,
                colors = SliderDefaults.colors(thumbColor = AviaryColors.CoralRed, activeTrackColor = AviaryColors.CoralRed)
            )
        }
    }
}

@Composable
private fun CropPanel(selected: String, onSelect: (String) -> Unit) {
    val presets = listOf("Оригинал", "Квадрат", "Польз.", "2:3", "3:4", "4:3", "16:9")
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(presets) { preset ->
            val isSel = preset == selected
            FilterChip(selected = isSel, onClick = { onSelect(preset) }, label = { Text(preset) })
        }
    }
}

@Composable
private fun AdjustPanel(
    activeSub: Int,
    onSubSelect: (Int) -> Unit,
    brightness: Float, onBrightness: (Float) -> Unit,
    contrast: Float, onContrast: (Float) -> Unit,
    exposure: Float, onExposure: (Float) -> Unit,
    warmth: Float, onWarmth: (Float) -> Unit,
    saturation: Float, onSaturation: (Float) -> Unit,
    fade: Float, onFade: (Float) -> Unit,
    onCloseSub: () -> Unit
) {
    if (activeSub >= 0) {
        when (activeSub) {
            0 -> CoralSliderPanel(brightness, -80f..80f, brightness.toInt(), onBrightness, onCloseSub, onCloseSub)
            1 -> CoralSliderPanel(contrast, 0.5f..1.8f, ((contrast - 1f) * 100).toInt(), onContrast, onCloseSub, onCloseSub)
            2 -> CoralSliderPanel(exposure, -50f..50f, exposure.toInt(), onExposure, onCloseSub, onCloseSub)
            3 -> CoralSliderPanel(warmth, -45f..45f, warmth.toInt(), onWarmth, onCloseSub, onCloseSub)
            4 -> CoralSliderPanel(saturation, 0f..2f, ((saturation - 1f) * 100).toInt(), onSaturation, onCloseSub, onCloseSub)
            else -> CoralSliderPanel(fade, 0f..60f, fade.toInt(), onFade, onCloseSub, onCloseSub)
        }
    } else {
        val items = listOf(
            "Яркость" to Icons.Default.WbSunny,
            "Контраст" to Icons.Default.Contrast,
            "Экспозиция" to Icons.Default.Exposure,
            "Тепло" to Icons.Default.Thermostat,
            "Насыщение" to Icons.Default.Colorize,
            "Затемнение" to Icons.Default.Gradient
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(items.size) { idx ->
                val (label, icon) = items[idx]
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onSubSelect(idx) }.padding(horizontal = 4.dp)
                ) {
                    Icon(icon, contentDescription = label, tint = AviaryColors.TextPrimary, modifier = Modifier.size(26.dp))
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(label, color = AviaryColors.TextSecondary, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun FocusPanel(isRadial: Boolean, onModeChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        FocusBtn("Радиальный", Icons.Default.RadioButtonUnchecked, isRadial) { onModeChange(true) }
        FocusBtn("Линейный", Icons.Default.Crop169, !isRadial) { onModeChange(false) }
    }
}

@Composable
private fun FocusBtn(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick)) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) { Icon(icon, contentDescription = label, tint = AviaryColors.TextPrimary) }
        Spacer(modifier = Modifier.height(4.dp))
        Text(label, color = if (selected) AviaryColors.TextPrimary else AviaryColors.TextSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun OrientationPanel(
    onRotateLeft: () -> Unit,
    onRotateRight: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        OrientCircleBtn("Влево", Icons.Default.RotateLeft, onRotateLeft)
        OrientCircleBtn("Вправо", Icons.Default.RotateRight, onRotateRight)
        OrientCircleBtn("Отраз. Г", Icons.Default.Flip, onFlipH)
        OrientCircleBtn("Отраз. В", Icons.Default.SwapVert, onFlipV)
    }
}

@Composable
private fun OrientCircleBtn(label: String, icon: ImageVector, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick)) {
        Box(
            modifier = Modifier.size(46.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) { Icon(icon, contentDescription = label, tint = AviaryColors.TextPrimary) }
        Spacer(modifier = Modifier.height(4.dp))
        Text(label, color = AviaryColors.TextSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun TransformPanel(
    activeTab: Int,
    onTabSelect: (Int) -> Unit,
    yaw: Float, onYaw: (Float) -> Unit,
    straighten: Float, onStraighten: (Float) -> Unit,
    pitch: Float, onPitch: (Float) -> Unit
) {
    if (activeTab >= 0) {
        when (activeTab) {
            0 -> CoralSliderPanel(yaw, -70f..70f, yaw.toInt(), onYaw)
            1 -> CoralSliderPanel(straighten, -180f..180f, straighten.toInt(), onStraighten)
            else -> CoralSliderPanel(pitch, -70f..70f, pitch.toInt(), onPitch)
        }
    } else {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            OrientCircleBtn("Поворот Y", Icons.Default.ViewModule) { onTabSelect(0) }
            OrientCircleBtn("Поворот Z", Icons.Default.RotateRight) { onTabSelect(1) }
            OrientCircleBtn("Наклон X", Icons.Default.ViewStream) { onTabSelect(2) }
            OrientCircleBtn("Сброс", Icons.Default.Refresh) { onYaw(0f); onPitch(0f); onStraighten(0f) }
        }
    }
}

@Composable
private fun DrawPanel(
    selectedColor: Color,
    onColorChange: (Color) -> Unit,
    brushWidthPx: Float,
    onBrushWidth: (Float) -> Unit,
    isEraser: Boolean,
    onToggleEraser: (Boolean) -> Unit,
    onClear: () -> Unit
) {
    val colors = listOf(
        Color(0xFF9CCC65), Color(0xFF64B5F6), Color(0xFF455A64), Color.Black,
        Color.White, Color(0xFFEF5350), Color(0xFFFFCA28), Color(0xFFAB47BC)
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (!isEraser) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { onToggleEraser(false) }
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text("Кисть", color = AviaryColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isEraser) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { onToggleEraser(true) }
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text("Стёрка", color = AviaryColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
            TextButton(onClick = onClear) {
                Text("Очистить", color = AviaryColors.CoralRed, fontSize = 12.sp)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Slider(
                value = brushWidthPx,
                onValueChange = onBrushWidth,
                valueRange = 1f..1000f,
                colors = SliderDefaults.colors(
                    thumbColor = AviaryColors.CoralRed,
                    activeTrackColor = AviaryColors.CoralRed,
                    inactiveTrackColor = MaterialTheme.colorScheme.secondaryContainer
                ),
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${brushWidthPx.roundToInt()} px",
                color = AviaryColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(56.dp)
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(colors) { c ->
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(c)
                        .border(
                            width = if (!isEraser && c == selectedColor) 2.5.dp else 1.dp,
                            color = if (!isEraser && c == selectedColor) AviaryColors.CoralRed else AviaryColors.Divider,
                            shape = CircleShape
                        )
                        .clickable { onColorChange(c) }
                )
            }
        }
    }
}

@Composable
private fun TextPanel(
    color: Color,
    hasBg: Boolean,
    showColors: Boolean,
    showFonts: Boolean,
    selectedFontIdx: Int,
    selectedCustomFontPath: String?,
    customFonts: List<Pair<String, File>>,
    onColorChange: (Color) -> Unit,
    onToggleBg: () -> Unit,
    onToggleFonts: () -> Unit,
    onSelectBuiltInFont: (Int) -> Unit,
    onSelectCustomFont: (String) -> Unit,
    onImportFont: () -> Unit,
    onToggleColors: () -> Unit,
    onEditText: () -> Unit
) {
    val colors = listOf(Color.Black, Color.White, AviaryColors.CoralRed, AviaryColors.HoloBlue, Color(0xFFFFCA28), Color(0xFF66BB6A))
    val builtIn = listOf("Sans", "Serif", "Mono")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (showColors) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                colors.forEach { c ->
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(c)
                            .border(if (c == color) 2.5.dp else 1.dp, if (c == color) AviaryColors.CoralRed else AviaryColors.Divider, CircleShape)
                            .clickable { onColorChange(c) }
                    )
                }
            }
        }
        if (showFonts) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(builtIn.size) { idx ->
                    val isSel = selectedCustomFontPath == null && selectedFontIdx == idx
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isSel) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { onSelectBuiltInFont(idx) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(builtIn[idx], color = AviaryColors.TextPrimary, fontSize = 12.sp)
                    }
                }
                items(customFonts, key = { it.second.absolutePath }) { (name, file) ->
                    val isSel = selectedCustomFontPath == file.absolutePath
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isSel) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { onSelectCustomFont(file.absolutePath) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(name, color = AviaryColors.TextPrimary, fontSize = 12.sp)
                    }
                }
                item {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, AviaryColors.HoloBlue, RoundedCornerShape(16.dp))
                            .clickable { onImportFont() }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("+ Свой шрифт", color = AviaryColors.HoloBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OrientCircleBtn("Изменить", Icons.Default.TextFields, onEditText)
            FocusBtn("Фон", Icons.Default.FormatColorText, hasBg, onToggleBg)
            FocusBtn("Шрифт", Icons.Default.Title, showFonts, onToggleFonts)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable(onClick = onToggleColors)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(2.dp, Color.White, CircleShape)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text("Цвет", color = AviaryColors.TextSecondary, fontSize = 11.sp)
            }
        }
    }
}
