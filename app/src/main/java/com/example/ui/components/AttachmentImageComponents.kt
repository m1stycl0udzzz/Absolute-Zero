package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.LocalMediaStore
import com.example.ui.theme.LocalStudioTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Self-contained JPEG data URI cap matching Firestore document validation headroom
 * (rules allow up to 250,000 chars so compressed attachments always save reliably and
 * persist across reinstalls and devices without relying on ephemeral content:// URIs).
 */
const val MAX_ATTACHMENT_IMAGE_DATA_CHARS = 240_000
private const val DATA_URI_JPEG_PREFIX = "data:image/jpeg;base64,"

private object AttachmentBitmapCache {
    private val maxKb: Int = ((Runtime.getRuntime().maxMemory() / 1024L) / 16L)
        .toInt()
        .coerceIn(4 * 1024, 24 * 1024)

    private val cache = object : LruCache<String, Bitmap>(maxKb) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }

    private fun keyFor(raw: String): String =
        "${raw.length}_${raw.hashCode()}_${raw.take(40)}_${raw.takeLast(40)}"

    fun get(raw: String): Bitmap? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val bmp = cache.get(keyFor(trimmed))
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    fun decodeAndCache(raw: String): Bitmap? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val key = keyFor(trimmed)
        cache.get(key)?.takeIf { !it.isRecycled }?.let { return it }
        val bytes = LocalMediaStore.decodeBase64Bytes(trimmed) ?: return null
        val decoded = runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull() ?: return null
        cache.put(key, decoded)
        return decoded
    }
}

/**
 * Decodes a user-selected gallery image, normalizes EXIF rotation, flattens alpha onto
 * white for clean JPEG output, and adaptively scales/compresses it into a persistent
 * base64 JPEG data URI strictly within [maxChars].
 */
suspend fun encodeImageAttachmentData(
    context: Context,
    uri: Uri,
    maxChars: Int = MAX_ATTACHMENT_IMAGE_DATA_CHARS
): String? = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    var baseBitmap: Bitmap? = null
    try {
        val orientation = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
        }

        val srcMax = max(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (srcMax > 0 && srcMax / (sampleSize * 2) >= 1400) {
            sampleSize *= 2
        }

        val decoded = runCatching {
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        }.getOrNull() ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val source = ImageDecoder.createSource(resolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    val longest = max(w, h)
                    if (longest > 1400) {
                        val ratio = 1400f / longest.toFloat()
                        decoder.setTargetSize(
                            (w * ratio).roundToInt().coerceAtLeast(1),
                            (h * ratio).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            }.getOrNull()
        } else {
            null
        } ?: return@withContext null

        baseBitmap = applyExifOrientation(decoded, orientation)

        val maxDims = intArrayOf(1024, 860, 700, 560, 440, 340, 260)
        val qualities = intArrayOf(84, 74, 62, 50, 38, 28, 18)
        val baos = ByteArrayOutputStream()

        for (maxDim in maxDims) {
            val candidate = prepareOpaqueScaledBitmap(baseBitmap, maxDim)
            try {
                for (quality in qualities) {
                    baos.reset()
                    if (!candidate.compress(Bitmap.CompressFormat.JPEG, quality, baos)) continue
                    val bytes = baos.toByteArray()
                    val estimatedLen = DATA_URI_JPEG_PREFIX.length + ((bytes.size + 2) / 3) * 4
                    if (estimatedLen <= maxChars) {
                        val encoded = DATA_URI_JPEG_PREFIX + Base64.encodeToString(bytes, Base64.NO_WRAP)
                        if (encoded.length <= maxChars) {
                            // Prime cache immediately so preview and sent message render instantaneously
                            AttachmentBitmapCache.decodeAndCache(encoded)
                            return@withContext encoded
                        }
                    }
                }
            } finally {
                if (candidate !== baseBitmap && !candidate.isRecycled) {
                    candidate.recycle()
                }
            }
        }
        null
    } catch (_: Throwable) {
        null
    } finally {
        baseBitmap?.let { if (!it.isRecycled) it.recycle() }
    }
}

private fun applyExifOrientation(source: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
            matrix.setRotate(180f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.setRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.setRotate(-90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
        else -> return source
    }
    return runCatching {
        val transformed = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (transformed !== source && !source.isRecycled) {
            source.recycle()
        }
        transformed
    }.getOrDefault(source)
}

private fun prepareOpaqueScaledBitmap(source: Bitmap, maxDim: Int): Bitmap {
    val w = source.width.coerceAtLeast(1)
    val h = source.height.coerceAtLeast(1)
    val longest = max(w, h)
    val scale = if (longest > maxDim) maxDim.toFloat() / longest.toFloat() else 1f
    val targetW = (w * scale).roundToInt().coerceAtLeast(1)
    val targetH = (h * scale).roundToInt().coerceAtLeast(1)

    if (targetW == w && targetH == h && !source.hasAlpha() && source.config == Bitmap.Config.ARGB_8888) {
        return source
    }

    val scaled = if (targetW != w || targetH != h) {
        Bitmap.createScaledBitmap(source, targetW, targetH, true)
    } else {
        source
    }

    if (!scaled.hasAlpha()) {
        return scaled
    }

    val opaque = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(opaque)
    canvas.drawColor(Color.WHITE)
    canvas.drawBitmap(scaled, 0f, 0f, null)
    if (scaled !== source && !scaled.isRecycled) {
        scaled.recycle()
    }
    return opaque
}

@Composable
fun rememberAttachmentBitmapState(imageData: String): Pair<Bitmap?, Boolean> {
    val cached = remember(imageData) { AttachmentBitmapCache.get(imageData) }
    var bitmap by remember(imageData) { mutableStateOf(cached) }
    var loading by remember(imageData) { mutableStateOf(cached == null && imageData.isNotBlank()) }

    LaunchedEffect(imageData) {
        if (imageData.isBlank()) {
            bitmap = null
            loading = false
            return@LaunchedEffect
        }
        val existing = AttachmentBitmapCache.get(imageData)
        if (existing != null) {
            bitmap = existing
            loading = false
            return@LaunchedEffect
        }
        loading = true
        bitmap = withContext(Dispatchers.IO) {
            AttachmentBitmapCache.decodeAndCache(imageData)
        }
        loading = false
    }

    return bitmap to loading
}

@Composable
fun AttachImageIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    hasImage: Boolean = false,
    contentDescription: String = "Attach image",
    testTag: String = "attach_image_button"
) {
    val studioTheme = LocalStudioTheme.current
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (hasImage) studioTheme.softTintColor else studioTheme.bgColor,
        border = BorderStroke(
            1.dp,
            if (hasImage) studioTheme.primaryColor.copy(alpha = 0.6f) else studioTheme.softCardBorder
        ),
        modifier = modifier
            .size(48.dp)
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.AddPhotoAlternate,
                contentDescription = contentDescription,
                tint = when {
                    !enabled -> studioTheme.mutedColor.copy(alpha = 0.5f)
                    hasImage -> studioTheme.primaryColor
                    else -> studioTheme.mutedColor
                },
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
fun AttachmentImagePreviewRow(
    imageData: String,
    encoding: Boolean,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Photo attached",
    testTagPrefix: String = "attachment_preview"
) {
    if (!encoding && imageData.isBlank()) return
    val studioTheme = LocalStudioTheme.current
    val (bitmap, _) = rememberAttachmentBitmapState(imageData)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = studioTheme.bgColor,
        border = BorderStroke(1.dp, studioTheme.softCardBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(studioTheme.softTintColor.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center
            ) {
                when {
                    encoding -> CircularProgressIndicator(
                        color = studioTheme.primaryColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    bitmap != null -> Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Selected photo preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Text(
                text = if (encoding) "Preparing photo…" else label,
                style = MaterialTheme.typography.labelMedium,
                color = studioTheme.mutedColor,
                modifier = Modifier.weight(1f)
            )
            if (!encoding) {
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("${testTagPrefix}_remove")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Remove attached photo",
                        tint = studioTheme.mutedColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun AttachmentImageCard(
    imageData: String,
    contentDescription: String = "Attached image",
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    maxWidth: Dp = 236.dp,
    maxHeight: Dp = 240.dp,
    cornerRadius: Dp = 14.dp,
    borderColor: ComposeColor? = null
) {
    if (imageData.isBlank()) return
    val studioTheme = LocalStudioTheme.current
    val (bitmap, loading) = rememberAttachmentBitmapState(imageData)
    val shape = RoundedCornerShape(cornerRadius)
    val resolvedBorder = borderColor ?: studioTheme.softCardBorder

    when {
        bitmap != null -> {
            val ratio = (bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat())
                .coerceIn(0.65f, 1.85f)
            Surface(
                shape = shape,
                color = studioTheme.bgColor,
                border = BorderStroke(1.dp, resolvedBorder),
                modifier = modifier
                    .widthIn(min = 128.dp, max = maxWidth)
                    .heightIn(min = 84.dp, max = maxHeight)
                    .aspectRatio(ratio, matchHeightConstraintsFirst = false)
                    .clip(shape)
                    .clickable(onClick = onClick)
            ) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        loading -> {
            Surface(
                shape = shape,
                color = studioTheme.softTintColor.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, resolvedBorder),
                modifier = modifier
                    .width(180.dp)
                    .height(126.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        color = studioTheme.primaryColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
        else -> {
            Surface(
                shape = shape,
                color = studioTheme.bgColor.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, resolvedBorder),
                modifier = modifier
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BrokenImage,
                        contentDescription = null,
                        tint = studioTheme.mutedColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Image unavailable",
                        style = MaterialTheme.typography.labelSmall,
                        color = studioTheme.mutedColor
                    )
                }
            }
        }
    }
}

@Composable
fun FullScreenImageDialog(
    imageData: String,
    onDismiss: () -> Unit
) {
    if (imageData.isBlank()) return
    val (bitmap, loading) = rememberAttachmentBitmapState(imageData)
    var scale by remember(imageData) { mutableFloatStateOf(1f) }
    var offset by remember(imageData) { mutableStateOf(Offset.Zero) }

    val imgImeGuard = rememberWindowImeGuard()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !imgImeGuard.shouldBlockBackDismiss,
            dismissOnClickOutside = true
        )
    ) {
        WindowImeGuardEffect(imgImeGuard)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ComposeColor.Black.copy(alpha = 0.94f))
                .pointerInput(imageData) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 4f)
                        scale = nextScale
                        offset = if (nextScale > 1.02f) {
                            Offset(offset.x + pan.x, offset.y + pan.y)
                        } else {
                            Offset.Zero
                        }
                    }
                }
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            when {
                bitmap != null -> Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Full-screen attached photo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                )
                loading -> CircularProgressIndicator(color = ComposeColor.White)
                else -> Text(
                    text = "Image unavailable",
                    color = ComposeColor.White.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Surface(
                onClick = onDismiss,
                shape = CircleShape,
                color = ComposeColor.Black.copy(alpha = 0.6f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .safeDrawingPadding()
                    .padding(14.dp)
                    .size(48.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("close_fullscreen_image_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close full-screen photo",
                        tint = ComposeColor.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}
