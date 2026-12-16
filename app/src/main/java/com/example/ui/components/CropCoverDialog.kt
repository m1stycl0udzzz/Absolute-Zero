package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.LocalStudioTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun CropCoverDialog(
    imageUri: Uri,
    aspectRatio: Float = 1f,
    isCircular: Boolean = false,
    title: String = stringResource(R.string.crop_cover_title),
    outputWidthPx: Int? = null,
    outputHeightPx: Int? = null,
    onCropped: (Bitmap) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val studioTheme = LocalStudioTheme.current
    val safeAspect = aspectRatio.coerceIn(0.25f, 4f)
    val decodeMaxDim = remember(outputWidthPx, outputHeightPx) {
        maxOf(1600, outputWidthPx ?: 0, outputHeightPx ?: 0).coerceAtMost(2400)
    }
    var loadedBitmap by remember(imageUri, decodeMaxDim) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(imageUri, decodeMaxDim) {
        loadedBitmap = withContext(Dispatchers.IO) {
            decodeSampledOrientedBitmap(context, imageUri, decodeMaxDim)
        }
    }

    var quarterTurns by remember(imageUri, safeAspect) { mutableIntStateOf(0) }
    var straightenDeg by remember(imageUri, safeAspect) { mutableFloatStateOf(0f) }
    var flipH by remember(imageUri, safeAspect) { mutableStateOf(false) }
    var flipV by remember(imageUri, safeAspect) { mutableStateOf(false) }
    var zoom by remember(imageUri, safeAspect) { mutableFloatStateOf(1f) }
    // Pan stored in preview pixel space, normalized by viewport size via viewportPx
    var panOffset by remember(imageUri, safeAspect) { mutableStateOf(Offset.Zero) }
    var viewportPx by remember { mutableStateOf(IntSize.Zero) }

    val totalAngleDeg = (quarterTurns * 90f) + straightenDeg
    val bitmapFilterPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    }

    val minZoom = remember(loadedBitmap, viewportPx, totalAngleDeg, aspectRatio) {
        val bmp = loadedBitmap ?: return@remember 1f
        val dstW = viewportPx.width.takeIf { it > 0 }?.toFloat() ?: 1000f
        val dstH = viewportPx.height.takeIf { it > 0 }?.toFloat()
            ?: (dstW / aspectRatio.coerceAtLeast(0.25f))
        computeMinCropZoom(
            srcW = bmp.width.toFloat(),
            srcH = bmp.height.toFloat(),
            dstW = dstW,
            dstH = dstH,
            angleDeg = totalAngleDeg
        )
    }

    fun clampCurrentPan(
        candidatePan: Offset,
        targetZoom: Float = zoom,
        targetAngleDeg: Float = totalAngleDeg
    ): Offset {
        val bmp = loadedBitmap ?: return Offset.Zero
        if (viewportPx.width <= 0 || viewportPx.height <= 0) return Offset.Zero
        val safeMin = computeMinCropZoom(
            srcW = bmp.width.toFloat(),
            srcH = bmp.height.toFloat(),
            dstW = viewportPx.width.toFloat(),
            dstH = viewportPx.height.toFloat(),
            angleDeg = targetAngleDeg
        )
        return clampPanOffset(
            pan = candidatePan,
            srcW = bmp.width.toFloat(),
            srcH = bmp.height.toFloat(),
            dstW = viewportPx.width.toFloat(),
            dstH = viewportPx.height.toFloat(),
            angleDeg = targetAngleDeg,
            zoom = targetZoom,
            minZoom = safeMin
        )
    }

    val imeGuard = rememberWindowImeGuard()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !imeGuard.shouldBlockBackDismiss
        )
    ) {
        WindowImeGuardEffect(imeGuard)
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = studioTheme.cardColor,
            border = BorderStroke(1.dp, studioTheme.softCardBorder),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            quarterTurns = 0
                            straightenDeg = 0f
                            flipH = false
                            flipV = false
                            zoom = 1f
                            panOffset = Offset.Zero
                        },
                        enabled = loadedBitmap != null,
                        modifier = Modifier.testTag("crop_reset_button")
                    ) {
                        AccentGradientIcon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            useAccent = loadedBitmap != null,
                            fallbackTint = studioTheme.mutedColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        AccentGradientText(
                            text = "Reset",
                            style = LocalTextStyle.current.copy(color = studioTheme.mutedColor),
                            useAccent = loadedBitmap != null
                        )
                    }
                }

                val bmp = loadedBitmap
                if (bmp == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = studioTheme.primaryColor)
                    }
                } else {
                    val cropShape = if (isCircular) CircleShape else RoundedCornerShape(4.dp)
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        val maxPreviewHeight = if (safeAspect < 0.85f) 360.dp else 380.dp
                        val previewWidth = minOf(maxWidth, maxPreviewHeight * safeAspect)
                        val previewHeight = previewWidth / safeAspect
                        Box(
                            modifier = Modifier
                                .size(width = previewWidth, height = previewHeight)
                                .clip(cropShape)
                                .background(Color.Black)
                                .border(2.dp, studioTheme.primaryColor, cropShape)
                            .onSizeChanged { newSize ->
                                viewportPx = newSize
                                if (newSize.width > 0 && newSize.height > 0) {
                                    val dynamicMin = computeMinCropZoom(
                                        srcW = bmp.width.toFloat(),
                                        srcH = bmp.height.toFloat(),
                                        dstW = newSize.width.toFloat(),
                                        dstH = newSize.height.toFloat(),
                                        angleDeg = totalAngleDeg
                                    )
                                    val clampedZ = zoom.coerceIn(dynamicMin, 4f)
                                    zoom = clampedZ
                                    panOffset = clampPanOffset(
                                        pan = panOffset,
                                        srcW = bmp.width.toFloat(),
                                        srcH = bmp.height.toFloat(),
                                        dstW = newSize.width.toFloat(),
                                        dstH = newSize.height.toFloat(),
                                        angleDeg = totalAngleDeg,
                                        zoom = clampedZ,
                                        minZoom = dynamicMin
                                    )
                                }
                            }
                            .pointerInput(bmp, quarterTurns, straightenDeg, flipH, flipV, minZoom) {
                                detectTransformGestures { _, pan, gestureZoom, _ ->
                                    val dynamicMin = computeMinCropZoom(
                                        srcW = bmp.width.toFloat(),
                                        srcH = bmp.height.toFloat(),
                                        dstW = size.width.toFloat(),
                                        dstH = size.height.toFloat(),
                                        angleDeg = totalAngleDeg
                                    )
                                    val nextZoom = (zoom * gestureZoom).coerceIn(dynamicMin, 4f)
                                    zoom = nextZoom
                                    val nextPan = clampPanOffset(
                                        pan = panOffset + pan,
                                        srcW = bmp.width.toFloat(),
                                        srcH = bmp.height.toFloat(),
                                        dstW = size.width.toFloat(),
                                        dstH = size.height.toFloat(),
                                        angleDeg = totalAngleDeg,
                                        zoom = nextZoom,
                                        minZoom = dynamicMin
                                    )
                                    panOffset = nextPan
                                }
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val clampedPan = clampPanOffset(
                                pan = panOffset,
                                srcW = bmp.width.toFloat(),
                                srcH = bmp.height.toFloat(),
                                dstW = size.width,
                                dstH = size.height,
                                angleDeg = totalAngleDeg,
                                zoom = zoom,
                                minZoom = minZoom
                            )
                            val matrix = buildCropTransformMatrix(
                                srcW = bmp.width.toFloat(),
                                srcH = bmp.height.toFloat(),
                                dstW = size.width,
                                dstH = size.height,
                                angleDeg = totalAngleDeg,
                                flipH = flipH,
                                flipV = flipV,
                                zoom = zoom,
                                minZoom = minZoom,
                                panX = clampedPan.x,
                                panY = clampedPan.y
                            )
                            drawIntoCanvas { canvas ->
                                canvas.nativeCanvas.drawBitmap(bmp, matrix, bitmapFilterPaint)
                            }

                            // Subtle rule-of-thirds guides
                            val guideColor = Color.White.copy(alpha = 0.28f)
                            val strokeW = 1.dp.toPx()
                            drawLine(guideColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), strokeW)
                            drawLine(guideColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), strokeW)
                            drawLine(guideColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), strokeW)
                            drawLine(guideColor, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), strokeW)

                            if (isCircular) {
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.55f),
                                    radius = size.minDimension / 2f,
                                    center = Offset(size.width / 2f, size.height / 2f),
                                    style = Stroke(width = 1.5.dp.toPx())
                                )
                            }
                        }
                    }
                    }

                    // Transform toolbar: Rotate -90, Rotate +90, Flip H, Flip V
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CropToolIconButton(
                            onClick = {
                                val nextTurns = (quarterTurns + 3) % 4
                                quarterTurns = nextTurns
                                panOffset = clampCurrentPan(panOffset, zoom, nextTurns * 90f + straightenDeg)
                            },
                            contentDescription = "Rotate left 90 degrees",
                            testTagName = "crop_rotate_left_button"
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.RotateLeft, contentDescription = null)
                        }
                        CropToolIconButton(
                            onClick = {
                                val nextTurns = (quarterTurns + 1) % 4
                                quarterTurns = nextTurns
                                panOffset = clampCurrentPan(panOffset, zoom, nextTurns * 90f + straightenDeg)
                            },
                            contentDescription = "Rotate right 90 degrees",
                            testTagName = "crop_rotate_right_button"
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = null)
                        }
                        CropToolIconButton(
                            selected = flipH,
                            onClick = { flipH = !flipH },
                            contentDescription = "Flip horizontally",
                            testTagName = "crop_flip_h_button"
                        ) {
                            Icon(Icons.Rounded.Flip, contentDescription = null)
                        }
                        CropToolIconButton(
                            selected = flipV,
                            onClick = { flipV = !flipV },
                            contentDescription = "Flip vertically",
                            testTagName = "crop_flip_v_button"
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Flip,
                                contentDescription = null,
                                modifier = Modifier.rotate(90f)
                            )
                        }
                    }

                    // Straighten slider (-45° .. +45°)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Straighten",
                                style = MaterialTheme.typography.labelMedium,
                                color = studioTheme.mutedColor
                            )
                            TextButton(
                                onClick = {
                                    straightenDeg = 0f
                                    panOffset = clampCurrentPan(panOffset, zoom, quarterTurns * 90f)
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                AccentGradientText(
                                    text = "${straightenDeg.roundToInt()}°",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                        Slider(
                            value = straightenDeg,
                            onValueChange = { deg ->
                                straightenDeg = deg
                                panOffset = clampCurrentPan(panOffset, zoom, quarterTurns * 90f + deg)
                            },
                            valueRange = -45f..45f,
                            colors = SliderDefaults.colors(
                                thumbColor = studioTheme.primaryColor,
                                activeTrackColor = studioTheme.primaryColor
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("crop_straighten_slider")
                        )
                    }

                    // Zoom slider (minZoom .. 4x)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Zoom · Drag or pinch image",
                                style = MaterialTheme.typography.labelMedium,
                                color = studioTheme.mutedColor
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (minZoom < 0.98f) {
                                    TextButton(
                                        onClick = {
                                            zoom = minZoom
                                            panOffset = Offset.Zero
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .height(28.dp)
                                            .testTag("crop_fit_button")
                                    ) {
                                        AccentGradientText(
                                            text = "Fit",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                                AccentGradientText(
                                    text = String.format("%.2fx", zoom),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                        Slider(
                            value = zoom.coerceIn(minZoom, 4f),
                            onValueChange = { nextZoom ->
                                val coerced = nextZoom.coerceIn(minZoom, 4f)
                                zoom = coerced
                                panOffset = clampCurrentPan(panOffset, coerced, totalAngleDeg)
                            },
                            valueRange = minZoom..4f,
                            colors = SliderDefaults.colors(
                                thumbColor = studioTheme.primaryColor,
                                activeTrackColor = studioTheme.primaryColor
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("crop_zoom_slider")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                    AccentFilledButton(
                        enabled = loadedBitmap != null,
                        onClick = {
                            val bmp = loadedBitmap ?: return@AccentFilledButton
                            val outWidth = outputWidthPx?.coerceIn(160, 2160)
                                ?: if (safeAspect > 1.2f) 1250 else 512
                            val outHeight = outputHeightPx?.coerceIn(160, 2160)
                                ?: (outWidth / safeAspect).roundToInt().coerceAtLeast(160)
                            val vpW = viewportPx.width.takeIf { it > 0 }?.toFloat() ?: outWidth.toFloat()
                            val vpH = viewportPx.height.takeIf { it > 0 }?.toFloat() ?: outHeight.toFloat()
                            val normPanX = panOffset.x / vpW
                            val normPanY = panOffset.y / vpH
                            val cropped = renderCroppedBitmap(
                                src = bmp,
                                angleDeg = totalAngleDeg,
                                flipH = flipH,
                                flipV = flipV,
                                zoom = zoom,
                                normPanX = normPanX,
                                normPanY = normPanY,
                                outWidth = outWidth,
                                outHeight = outHeight
                            )
                            onCropped(cropped)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("crop_apply_button")
                    ) {
                        Text(stringResource(R.string.use_image), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun CropToolIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    testTagName: String,
    selected: Boolean = false,
    content: @Composable () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val contentTint = if (selected) studioTheme.onAccent else MaterialTheme.colorScheme.onSurface
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.Transparent,
        contentColor = contentTint,
        modifier = Modifier
            .size(40.dp)
            .minimumInteractiveComponentSize()
            .testTag(testTagName)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = if (selected) studioTheme.accentBrush else SolidColor(studioTheme.bgColor),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            CompositionLocalProvider(LocalContentColor provides contentTint) {
                content()
            }
        }
    }
}

private fun computeCoverScale(
    srcW: Float,
    srcH: Float,
    dstW: Float,
    dstH: Float,
    angleDeg: Float
): Float {
    val rad = angleDeg * PI / 180.0
    val cosA = abs(cos(rad)).toFloat()
    val sinA = abs(sin(rad)).toFloat()
    val neededW = dstW * cosA + dstH * sinA
    val neededH = dstW * sinA + dstH * cosA
    return max(neededW / srcW.coerceAtLeast(1f), neededH / srcH.coerceAtLeast(1f))
}

private fun computeContainScale(
    srcW: Float,
    srcH: Float,
    dstW: Float,
    dstH: Float,
    angleDeg: Float
): Float {
    val rad = angleDeg * PI / 180.0
    val cosA = abs(cos(rad)).toFloat()
    val sinA = abs(sin(rad)).toFloat()
    val rotW = srcW * cosA + srcH * sinA
    val rotH = srcW * sinA + srcH * cosA
    return min(dstW / rotW.coerceAtLeast(1f), dstH / rotH.coerceAtLeast(1f))
}

private fun computeMinCropZoom(
    srcW: Float,
    srcH: Float,
    dstW: Float,
    dstH: Float,
    angleDeg: Float
): Float {
    if (srcW <= 0f || srcH <= 0f || dstW <= 0f || dstH <= 0f) return 1f
    val cover = computeCoverScale(srcW, srcH, dstW, dstH, angleDeg).coerceAtLeast(0.0001f)
    val contain = computeContainScale(srcW, srcH, dstW, dstH, angleDeg)
    return (contain / cover).coerceIn(0.2f, 1f)
}

private fun clampPanOffset(
    pan: Offset,
    srcW: Float,
    srcH: Float,
    dstW: Float,
    dstH: Float,
    angleDeg: Float,
    zoom: Float,
    minZoom: Float
): Offset {
    if (dstW <= 0f || dstH <= 0f || srcW <= 0f || srcH <= 0f) return Offset.Zero
    val clampedZoom = zoom.coerceIn(minZoom, 4f)
    val scale = computeCoverScale(srcW, srcH, dstW, dstH, angleDeg) * clampedZoom
    val rad = angleDeg * PI / 180.0
    val cosR = cos(rad).toFloat()
    val sinR = sin(rad).toFloat()
    val cosA = abs(cosR)
    val sinA = abs(sinR)

    val halfExtU = (dstW * cosA + dstH * sinA) / 2f
    val halfExtV = (dstW * sinA + dstH * cosA) / 2f
    val maxU = ((scale * srcW) / 2f - halfExtU).coerceAtLeast(0f)
    val maxV = ((scale * srcH) / 2f - halfExtV).coerceAtLeast(0f)

    // Rotate viewport pan into image-aligned (u, v) space, clamp, and rotate back
    val panU = (pan.x * cosR + pan.y * sinR).coerceIn(-maxU, maxU)
    val panV = (-pan.x * sinR + pan.y * cosR).coerceIn(-maxV, maxV)
    val clampedX = panU * cosR - panV * sinR
    val clampedY = panU * sinR + panV * cosR
    return Offset(clampedX, clampedY)
}

private fun buildCropTransformMatrix(
    srcW: Float,
    srcH: Float,
    dstW: Float,
    dstH: Float,
    angleDeg: Float,
    flipH: Boolean,
    flipV: Boolean,
    zoom: Float,
    minZoom: Float,
    panX: Float,
    panY: Float
): Matrix {
    val scale = computeCoverScale(srcW, srcH, dstW, dstH, angleDeg) * zoom.coerceIn(minZoom, 4f)
    val sx = if (flipH) -scale else scale
    val sy = if (flipV) -scale else scale
    return Matrix().apply {
        postTranslate(-srcW / 2f, -srcH / 2f)
        postScale(sx, sy)
        postRotate(angleDeg)
        postTranslate(dstW / 2f + panX, dstH / 2f + panY)
    }
}

private fun renderCroppedBitmap(
    src: Bitmap,
    angleDeg: Float,
    flipH: Boolean,
    flipV: Boolean,
    zoom: Float,
    normPanX: Float,
    normPanY: Float,
    outWidth: Int,
    outHeight: Int
): Bitmap {
    val minOutZoom = computeMinCropZoom(
        srcW = src.width.toFloat(),
        srcH = src.height.toFloat(),
        dstW = outWidth.toFloat(),
        dstH = outHeight.toFloat(),
        angleDeg = angleDeg
    )
    val rawPan = Offset(normPanX * outWidth.toFloat(), normPanY * outHeight.toFloat())
    val clampedPan = clampPanOffset(
        pan = rawPan,
        srcW = src.width.toFloat(),
        srcH = src.height.toFloat(),
        dstW = outWidth.toFloat(),
        dstH = outHeight.toFloat(),
        angleDeg = angleDeg,
        zoom = zoom,
        minZoom = minOutZoom
    )
    val matrix = buildCropTransformMatrix(
        srcW = src.width.toFloat(),
        srcH = src.height.toFloat(),
        dstW = outWidth.toFloat(),
        dstH = outHeight.toFloat(),
        angleDeg = angleDeg,
        flipH = flipH,
        flipV = flipV,
        zoom = zoom,
        minZoom = minOutZoom,
        panX = clampedPan.x,
        panY = clampedPan.y
    )
    val output = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(output)
    canvas.drawColor(android.graphics.Color.BLACK)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    canvas.drawBitmap(src, matrix, paint)
    return output
}

private fun decodeSampledOrientedBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
    val exifOrientation = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } ?: ExifInterface.ORIENTATION_NORMAL
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    val largest = maxOf(opts.outWidth, opts.outHeight)
    if (largest <= 0) return null
    var sampleSize = 1
    while (largest / sampleSize > maxDim * 2) {
        sampleSize *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val raw = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, decodeOpts)
    } ?: return null

    val exifMatrix = Matrix().apply {
        when (exifOrientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                postRotate(90f)
                postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                postRotate(270f)
                postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
            else -> return raw
        }
    }

    val oriented = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, exifMatrix, true)
    if (oriented !== raw) raw.recycle()
    return oriented
}
