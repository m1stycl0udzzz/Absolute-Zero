package com.example.ui.components

import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.request.ImageRequest
import com.example.data.local.LocalMediaStore
import com.example.data.model.BannerModes
import com.example.data.model.UserSettings
import com.example.ui.theme.LocalStudioTheme
import java.io.File
import java.nio.ByteBuffer

@Composable
fun rememberGifImageLoader(): ImageLoader {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        ImageLoader.Builder(context)
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .build()
    }
}

@Composable
fun AnimatedMediaImage(
    file: File,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val context = LocalContext.current
    val imageLoader = rememberGifImageLoader()
    val request = remember(file.absolutePath, file.lastModified()) {
        ImageRequest.Builder(context)
            .data(file)
            .crossfade(true)
            .build()
    }
    AsyncImage(
        model = request,
        imageLoader = imageLoader,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier
    )
}

@Composable
fun Base64MediaImage(
    base64Data: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val context = LocalContext.current
    val imageLoader = rememberGifImageLoader()
    val bytes = remember(base64Data) {
        LocalMediaStore.decodeBase64Bytes(base64Data)
    }
    if (bytes != null && bytes.isNotEmpty()) {
        var coilFailed by remember(base64Data) { mutableStateOf(false) }
        if (!coilFailed) {
            val request = remember(base64Data, bytes) {
                ImageRequest.Builder(context)
                    .data(ByteBuffer.wrap(bytes))
                    .crossfade(true)
                    .build()
            }
            AsyncImage(
                model = request,
                imageLoader = imageLoader,
                contentDescription = contentDescription,
                contentScale = contentScale,
                onError = { coilFailed = true },
                modifier = modifier
            )
        } else {
            val fallbackBitmap = remember(base64Data) {
                runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
            }
            if (fallbackBitmap != null) {
                Image(
                    bitmap = fallbackBitmap,
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = modifier
                )
            }
        }
    }
}

@Composable
fun ArtistAvatar(
    avatarFile: File?,
    displayName: String,
    size: Dp,
    avatarData: String = "",
    statusDotColor: Color? = null,
    statusIcon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    val initials = remember(displayName) {
        val parts = displayName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        when {
            parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "AZ"
        }
    }

    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(studioTheme.accentBrush)
                .border(2.dp, studioTheme.cardColor, CircleShape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            when {
                avatarFile != null && avatarFile.exists() -> {
                    AnimatedMediaImage(
                        file = avatarFile,
                        contentDescription = "Profile picture",
                        modifier = Modifier.fillMaxSize()
                    )
                }
                avatarData.isNotBlank() -> {
                    Base64MediaImage(
                        base64Data = avatarData,
                        contentDescription = "Profile picture",
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = (size.value * 0.36f).sp
                        ),
                        color = studioTheme.onAccent
                    )
                }
            }
        }

        if (statusDotColor != null && size >= 24.dp) {
            if (statusIcon != null && size >= 40.dp) {
                val badgeSize = (size * 0.34f).coerceIn(18.dp, 26.dp)
                val iconTint = if (statusDotColor.luminance() > 0.46f) Color(0xFF101012) else Color.White
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 2.dp, y = 2.dp)
                        .size(badgeSize)
                        .clip(CircleShape)
                        .background(studioTheme.cardColor)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(statusDotColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size((badgeSize - 4.dp) * 0.68f)
                    )
                }
            } else {
                val dotSize = (size * 0.30f).coerceIn(9.dp, 12.dp)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(dotSize)
                        .clip(CircleShape)
                        .background(statusDotColor)
                        .border(2.dp, studioTheme.cardColor, CircleShape)
                )
            }
        }
    }
}

@Composable
fun ProfileBannerBox(
    settings: UserSettings,
    bannerFile: File?,
    modifier: Modifier = Modifier
) {
    val colorA = settings.bannerAColor().toComposeColor()
    val colorB = settings.bannerBColor().toComposeColor()

    Box(modifier = modifier) {
        when {
            settings.bannerMode == BannerModes.MEDIA && bannerFile != null && bannerFile.exists() -> {
                AnimatedMediaImage(
                    file = bannerFile,
                    contentDescription = "Profile banner",
                    modifier = Modifier.fillMaxSize()
                )
            }
            settings.bannerMode == BannerModes.MEDIA && settings.bannerData.isNotBlank() -> {
                Base64MediaImage(
                    base64Data = settings.bannerData,
                    contentDescription = "Profile banner",
                    modifier = Modifier.fillMaxSize()
                )
            }
            settings.bannerMode == BannerModes.SOLID -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colorA)
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(colorA, colorB)))
                )
            }
        }
    }
}

