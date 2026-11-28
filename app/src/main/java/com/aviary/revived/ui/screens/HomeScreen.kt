package com.aviary.revived.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aviary.revived.engine.SamplePhotoGenerator
import com.aviary.revived.ui.theme.AviaryColors

@Composable
fun HomeScreen(
    onPickFromGallery: () -> Unit,
    onTakePhoto: () -> Unit,
    onSelectSample: (Bitmap) -> Unit
) {
    val samples = remember { SamplePhotoGenerator.createSamples() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AviaryColors.Background)
    ) {
        // Classic Holo Dark Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AviaryColors.SurfaceDark)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AviaryLogoMark(modifier = Modifier.size(30.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "Photify",
                    color = AviaryColors.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.5.sp
                )
                Text(
                    text = "PHOTO EDITOR • FREE EDITION",
                    color = AviaryColors.HoloBlue,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )
            }
        }
        HorizontalDivider(color = AviaryColors.HoloBlue, thickness = 2.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            // Primary Actions: Gallery & Camera (classic 2-tile hero)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HomeActionTile(
                    title = "Галерея",
                    subtitle = "Выбрать фото",
                    icon = Icons.Default.PhotoLibrary,
                    accent = AviaryColors.HoloBlue,
                    onClick = onPickFromGallery,
                    modifier = Modifier.weight(1f)
                )
                HomeActionTile(
                    title = "Камера",
                    subtitle = "Сделать снимок",
                    icon = Icons.Default.CameraAlt,
                    accent = AviaryColors.HoloBlueDark,
                    onClick = onTakePhoto,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "ПРИМЕРЫ ДЛЯ ТЕСТА",
                color = AviaryColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(10.dp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                itemsIndexed(samples) { index, sample ->
                    val label = when (index) {
                        0 -> "Закат на море"
                        1 -> "Неон Сити"
                        2 -> "Горы"
                        else -> "Ретро градиент"
                    }
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(4.dp))
                            .border(1.dp, AviaryColors.Divider, RoundedCornerShape(4.dp))
                            .clickable { onSelectSample(sample) }
                    ) {
                        Image(
                            bitmap = sample.asImageBitmap(),
                            contentDescription = label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color(0xCC000000))
                                    )
                                )
                                .padding(8.dp)
                        ) {
                            Text(
                                text = label,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeActionTile(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(110.dp)
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        color = AviaryColors.SurfacePanel,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .border(1.dp, AviaryColors.Divider, RoundedCornerShape(4.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(32.dp)
            )
            Column {
                Text(
                    text = title,
                    color = AviaryColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    color = AviaryColors.TextSecondary,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
fun AviaryLogoMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val birdPath = Path().apply {
            moveTo(w * 0.85f, h * 0.2f)
            cubicTo(w * 0.65f, h * 0.2f, w * 0.50f, h * 0.32f, w * 0.44f, h * 0.45f)
            cubicTo(w * 0.35f, h * 0.34f, w * 0.22f, h * 0.30f, w * 0.14f, h * 0.36f)
            cubicTo(w * 0.26f, h * 0.42f, w * 0.28f, h * 0.55f, w * 0.22f, h * 0.66f)
            cubicTo(w * 0.18f, h * 0.72f, w * 0.12f, h * 0.78f, w * 0.08f, h * 0.80f)
            cubicTo(w * 0.26f, h * 0.88f, w * 0.50f, h * 0.84f, w * 0.64f, h * 0.70f)
            cubicTo(w * 0.76f, h * 0.58f, w * 0.82f, h * 0.40f, w * 0.85f, h * 0.2f)
            close()
        }
        drawPath(birdPath, color = AviaryColors.HoloBlue)
        drawCircle(
            color = Color.White,
            radius = w * 0.045f,
            center = Offset(w * 0.66f, h * 0.33f)
        )
    }
}
