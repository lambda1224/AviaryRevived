package com.aviary.revived

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.aviary.revived.engine.ImageProcessor
import com.aviary.revived.ui.screens.EditorScreen
import com.aviary.revived.ui.screens.HomeScreen
import com.aviary.revived.ui.theme.AviaryTheme
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#111111")),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#111111"))
        )

        setContent {
            AviaryTheme {
                var activeBitmap by remember { mutableStateOf<Bitmap?>(null) }
                var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

                val galleryLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    if (uri != null) {
                        val bmp = ImageProcessor.loadBitmapFromUri(this, uri)
                        if (bmp != null) {
                            activeBitmap = bmp
                        } else {
                            Toast.makeText(this, "Не удалось открыть фото", Toast.LENGTH_SHORT).show()
                        }
                    }
                }

                val cameraLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.TakePicture()
                ) { success ->
                    val uri = pendingCameraUri
                    if (success && uri != null) {
                        val bmp = ImageProcessor.loadBitmapFromUri(this, uri)
                        if (bmp != null) {
                            activeBitmap = bmp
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
                    cameraLauncher.launch(uri)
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

                if (activeBitmap == null) {
                    HomeScreen(
                        onPickFromGallery = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onTakePhoto = {
                            val hasPerm = ContextCompat.checkSelfPermission(
                                this, Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasPerm) {
                                launchCamera()
                            } else {
                                cameraPermLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        onSelectSample = { sample ->
                            activeBitmap = sample.copy(Bitmap.Config.ARGB_8888, true)
                        }
                    )
                } else {
                    EditorScreen(
                        initialBitmap = activeBitmap!!,
                        onBack = { activeBitmap = null },
                        onSave = { finalBmp ->
                            val savedUri = ImageProcessor.saveBitmapToGallery(this, finalBmp)
                            if (savedUri != null) {
                                Toast.makeText(this, "Сохранено в Pictures/Photify!", Toast.LENGTH_LONG).show()
                                activeBitmap = null
                            } else {
                                Toast.makeText(this, "Ошибка сохранения", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }
    }
}
