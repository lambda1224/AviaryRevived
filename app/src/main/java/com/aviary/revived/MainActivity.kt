package com.aviary.revived

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.aviary.revived.engine.ImageProcessor
import com.aviary.revived.ui.screens.EditorScreen
import com.aviary.revived.ui.screens.HomeScreen
import com.aviary.revived.ui.theme.AviaryTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#212B30")),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#212B30"))
        )

        val galleryPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

        setContent {
            AviaryTheme {
                var activeBitmap by remember { mutableStateOf<Bitmap?>(null) }
                var pendingCameraUri by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Uri?>(null) }
                var hasGalleryPermission by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(this, galleryPermission) == PackageManager.PERMISSION_GRANTED
                    )
                }
                var galleryUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
                var saving by remember { mutableStateOf(false) }
                var pendingExport by remember { mutableStateOf<Bitmap?>(null) }

                fun export(bitmap: Bitmap) {
                    if (saving) return
                    saving = true
                    val document = activeBitmap
                    lifecycleScope.launch {
                        try {
                            val uri = withContext(Dispatchers.IO) {
                                ImageProcessor.saveBitmapToGallery(this@MainActivity, bitmap)
                            }
                            if (uri != null) {
                                galleryUris = listOf(uri) + galleryUris.filterNot { it == uri }
                                if (activeBitmap === document) activeBitmap = null
                                Toast.makeText(this@MainActivity, "Фото сохранено в галерею", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(this@MainActivity, "Ошибка сохранения", Toast.LENGTH_SHORT).show()
                            }
                        } finally {
                            saving = false
                        }
                    }
                }

                val writePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                    if (granted) pendingExport?.let { export(it) }
                    else Toast.makeText(this, "Для сохранения нужен доступ к хранилищу", Toast.LENGTH_SHORT).show()
                    pendingExport = null
                }

                val galleryPermLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    hasGalleryPermission = granted
                }

                // Request gallery permission on first launch
                LaunchedEffect(Unit) {
                    if (!hasGalleryPermission) {
                        galleryPermLauncher.launch(galleryPermission)
                    }
                }

                // Load gallery URIs once permission is granted
                LaunchedEffect(hasGalleryPermission) {
                    if (hasGalleryPermission) {
                        galleryUris = withContext(Dispatchers.IO) {
                            ImageProcessor.queryGalleryUris(this@MainActivity)
                        }
                    }
                }

                val galleryLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    if (uri != null) {
                        lifecycleScope.launch {
                            val bmp = withContext(Dispatchers.IO) {
                                ImageProcessor.loadBitmapFromUri(this@MainActivity, uri)
                            }
                            if (bmp != null) {
                                activeBitmap = bmp
                            } else {
                                Toast.makeText(this@MainActivity, "Не удалось открыть фото", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }

                val cameraLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.TakePicture()
                ) { success ->
                    val uri = pendingCameraUri
                    pendingCameraUri = null
                    if (success && uri != null) {
                        lifecycleScope.launch {
                            val bmp = withContext(Dispatchers.IO) {
                                ImageProcessor.loadBitmapFromUri(this@MainActivity, uri)
                            }
                            if (bmp != null) {
                                activeBitmap = bmp
                            }
                        }
                    }
                }

                fun launchCamera() {
                    val photoFile = File(cacheDir, "photify_cam_${System.currentTimeMillis()}.jpg")
                    val uri = FileProvider.getUriForFile(
                        this,
                        "$packageName.fileprovider",
                        photoFile
                    )
                    pendingCameraUri = uri
                    try {
                        cameraLauncher.launch(uri)
                    } catch (_: android.content.ActivityNotFoundException) {
                        pendingCameraUri = null
                        Toast.makeText(this, "Приложение камеры не найдено", Toast.LENGTH_SHORT).show()
                    }
                }

                val cameraPermLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) {
                        launchCamera()
                    } else {
                        Toast.makeText(this, "Нужен доступ к камере", Toast.LENGTH_SHORT).show()
                    }
                }

                AnimatedContent(
                    targetState = activeBitmap,
                    transitionSpec = {
                        (fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.96f)) togetherWith
                            (fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.96f))
                    },
                    label = "screenTransition"
                ) { bmp ->
                    if (bmp == null) {
                        HomeScreen(
                            galleryUris = galleryUris,
                            hasGalleryPermission = hasGalleryPermission,
                            onRequestPermission = { galleryPermLauncher.launch(galleryPermission) },
                            onSelectPhotoUri = { uri ->
                                lifecycleScope.launch {
                                    val loaded = withContext(Dispatchers.IO) {
                                        ImageProcessor.loadBitmapFromUri(this@MainActivity, uri)
                                    }
                                    if (loaded != null) {
                                        activeBitmap = loaded
                                    } else {
                                        Toast.makeText(this@MainActivity, "Не удалось открыть фото", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onPickFromGallery = {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onTakePhoto = {
                                val hasPerm = ContextCompat.checkSelfPermission(
                                    this@MainActivity, Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasPerm) {
                                    launchCamera()
                                } else {
                                    cameraPermLauncher.launch(Manifest.permission.CAMERA)
                                }
                            }
                        )
                    } else {
                        AviaryTheme(dark = true) { EditorScreen(
                            initialBitmap = bmp,
                            onBack = { activeBitmap = null },
                            onSave = { finalBmp ->
                                if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
                                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                                    pendingExport = finalBmp
                                    writePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                                } else {
                                    export(finalBmp)
                                }
                            }
                        ) }
                    }
                }
            }
        }
    }
}
