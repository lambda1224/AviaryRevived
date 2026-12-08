package com.aviary.revived.ui.screens

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aviary.revived.engine.ImageProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

private val thumbnailSlots = Semaphore(2)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    galleryUris: List<Uri>, hasGalleryPermission: Boolean, onRequestPermission: () -> Unit,
    onSelectPhotoUri: (Uri) -> Unit, onPickFromGallery: () -> Unit, onTakePhoto: () -> Unit
) {
    var showSources by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = { MediumTopAppBar(title = { Text("Галерея") }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showSources = true },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Открыть фото") }
            )
        }
    ) { insets ->
        if (hasGalleryPermission && galleryUris.isNotEmpty()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4), modifier = Modifier.fillMaxSize().padding(insets),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(start = 4.dp, end = 4.dp, bottom = 88.dp)
            ) {
                items(galleryUris, key = { it.toString() }) { uri ->
                    GalleryThumbnailCell(uri) { onSelectPhotoUri(uri) }
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(insets).padding(24.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.PhotoLibrary, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(16.dp))
                Text(if (hasGalleryPermission) "В галерее пока нет фото" else "Разрешите доступ к фотографиям",
                    style = MaterialTheme.typography.titleMedium)
                if (!hasGalleryPermission) {
                    Spacer(Modifier.height(12.dp))
                    FilledTonalButton(onClick = onRequestPermission) { Text("Разрешить доступ") }
                }
            }
        }
    }
    if (showSources) {
        ModalBottomSheet(onDismissRequest = { showSources = false }) {
            Text("Открыть фото", Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(12.dp))
            ListItem(headlineContent = { Text("Выбрать из галереи") }, leadingContent = { Icon(Icons.Default.PhotoLibrary, null) },
                modifier = Modifier.clickable { showSources = false; onPickFromGallery() })
            ListItem(headlineContent = { Text("Снять на камеру") }, leadingContent = { Icon(Icons.Default.CameraAlt, null) },
                modifier = Modifier.clickable { showSources = false; onTakePhoto() })
        }
    }
}

@Composable
private fun GalleryThumbnailCell(uri: Uri, onClick: () -> Unit) {
    val context = LocalContext.current
    var thumb by remember(uri) { mutableStateOf(ImageProcessor.getCachedThumbnail(uri)) }
    LaunchedEffect(uri) {
        if (thumb == null) thumb = thumbnailSlots.withPermit {
            withContext(Dispatchers.IO) { ImageProcessor.loadThumbnail(context, uri, 192)?.also { it.prepareToDraw() } }
        }
    }
    Box(Modifier.aspectRatio(1f).clip(MaterialTheme.shapes.small)
        .background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClickLabel = "Открыть фото", onClick = onClick)) {
        thumb?.let { bmp -> Image(remember(bmp) { bmp.asImageBitmap() }, "Фото", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}
