package com.aviary.revived.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aviary.revived.engine.ImageProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val ClassicBarBg = Color(0xFF263238)
private val ClassicFabBlue = Color(0xFF03A9F4)
private val ClassicMutedIcon = Color(0xFF808A8F)

@Composable
fun HomeScreen(
    galleryUris: List<Uri>,
    hasGalleryPermission: Boolean,
    onRequestPermission: () -> Unit,
    onSelectPhotoUri: (Uri) -> Unit,
    onPickFromGallery: () -> Unit,
    onTakePhoto: () -> Unit
) {
    var fabExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1A1A1A))
    ) {
        // Classic Material Dark Blue-Grey Top Bar ("Галерея" + 3 dots)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ClassicBarBg)
                .statusBarsPadding()
                .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Галерея",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { /* overflow menu placeholder */ }) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Меню",
                    tint = Color.White
                )
            }
        }

        // Main Area: 4-column Gallery Grid + FAB Speed-Dial
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (!hasGalleryPermission) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = null,
                        tint = ClassicFabBlue,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Нужен доступ к галерее, чтобы показать ваши фото",
                        color = Color(0xFFCCCCCC),
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onRequestPermission,
                        colors = ButtonDefaults.buttonColors(containerColor = ClassicFabBlue)
                    ) {
                        Text("Разрешить доступ", color = Color.White)
                    }
                }
            } else if (galleryUris.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "В галерее пока нет фото",
                        color = Color(0xFF9E9E9E),
                        fontSize = 14.sp
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(galleryUris, key = { it.toString() }) { uri ->
                        GalleryThumbnailCell(
                            uri = uri,
                            onClick = { onSelectPhotoUri(uri) }
                        )
                    }
                }
            }

            // Light scrim when FAB speed-dial is open (smooth fade)
            val scrimAlpha by animateFloatAsState(
                targetValue = if (fabExpanded) 0.73f else 0f,
                animationSpec = tween(durationMillis = 220),
                label = "scrimAlpha"
            )
            if (scrimAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = scrimAlpha))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { fabExpanded = false }
                )
            }

            // Floating Action Button + Speed-Dial Menu
            val fabRotation by animateFloatAsState(
                targetValue = if (fabExpanded) 45f else 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "fabRotation"
            )
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 18.dp)
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = fabExpanded,
                    enter = fadeIn(tween(180)) +
                        slideInVertically(tween(220)) { it / 2 } +
                        scaleIn(tween(200), initialScale = 0.85f),
                    exit = fadeOut(tween(150)) +
                        slideOutVertically(tween(180)) { it / 2 } +
                        scaleOut(tween(160), targetScale = 0.85f)
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        SpeedDialItem(
                            label = "Камера",
                            icon = Icons.Default.CameraAlt,
                            onClick = {
                                fabExpanded = false
                                onTakePhoto()
                            }
                        )
                        SpeedDialItem(
                            label = "Галерея",
                            icon = Icons.Default.FilterNone,
                            onClick = {
                                fabExpanded = false
                                onPickFromGallery()
                            }
                        )
                    }
                }

                FloatingActionButton(
                    onClick = { fabExpanded = !fabExpanded },
                    shape = CircleShape,
                    containerColor = ClassicFabBlue,
                    contentColor = Color.White,
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = if (fabExpanded) "Закрыть" else "Добавить",
                        modifier = Modifier
                            .size(26.dp)
                            .rotate(fabRotation)
                    )
                }
            }
        }

        // Non-clickable Bottom Bar (exact classic 4-tab visual)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ClassicBarBg)
                .navigationBarsPadding()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Default.GridView,
                    contentDescription = "Галерея",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Галерея",
                    color = Color.White,
                    fontSize = 11.sp
                )
            }
            Icon(
                imageVector = Icons.Default.Explore,
                contentDescription = null,
                tint = ClassicMutedIcon,
                modifier = Modifier.size(24.dp)
            )
            Icon(
                imageVector = Icons.Default.Dashboard,
                contentDescription = null,
                tint = ClassicMutedIcon,
                modifier = Modifier.size(24.dp)
            )
            Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                tint = ClassicMutedIcon,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun GalleryThumbnailCell(uri: Uri, onClick: () -> Unit) {
    val context = LocalContext.current
    var thumb by remember(uri) { mutableStateOf(ImageProcessor.getCachedThumbnail(uri)) }

    LaunchedEffect(uri) {
        if (thumb == null) {
            thumb = withContext(Dispatchers.IO) {
                ImageProcessor.loadThumbnail(context, uri, 192)
            }
        }
    }

    val thumbAlpha by animateFloatAsState(
        targetValue = if (thumb != null) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "thumbAlpha"
    )

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .background(Color(0xFF2A2A2A))
            .clickable(onClick = onClick)
    ) {
        thumb?.let { bmp ->
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(thumbAlpha)
            )
        }
    }
}

@Composable
private fun SpeedDialItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.padding(end = 6.dp)
    ) {
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(3.dp),
            shadowElevation = 4.dp,
            modifier = Modifier.clickable(onClick = onClick)
        ) {
            Text(
                text = label,
                color = Color(0xFF212121),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
        Surface(
            color = Color.White,
            shape = CircleShape,
            shadowElevation = 5.dp,
            modifier = Modifier
                .size(44.dp)
                .shadow(4.dp, CircleShape)
                .clickable(onClick = onClick)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = ClassicFabBlue,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
