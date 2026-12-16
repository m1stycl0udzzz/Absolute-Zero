package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.R
import com.example.data.model.AvailabilityStatus
import com.example.data.model.SortMode
import com.example.data.model.TrackStatus
import com.example.ui.theme.HslColor
import com.example.ui.theme.LocalStudioTheme
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.StatusRecordingColor
import com.example.ui.theme.angledLinearGradientBrush
import com.example.ui.theme.ensureReadableColorOnBackground
import com.example.ui.theme.parseHexToHsl
import com.example.ui.theme.resolveDisplayNameFontFamily
import com.google.firebase.Timestamp
import kotlinx.coroutines.delay
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

object AppImeGuardTracker {
    var globalImeVisible by mutableStateOf(false)
        private set
    var lastImeVisibleElapsedMs by mutableStateOf(0L)
        private set

    fun reportImeVisible(visible: Boolean) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (visible) {
            globalImeVisible = true
            lastImeVisibleElapsedMs = now
        } else {
            if (globalImeVisible) {
                lastImeVisibleElapsedMs = now
            }
            globalImeVisible = false
        }
    }

    fun isWithinCooldown(cooldownMs: Long = 900L): Boolean {
        if (globalImeVisible) return true
        val last = lastImeVisibleElapsedMs
        return last > 0L && (android.os.SystemClock.elapsedRealtime() - last) < cooldownMs
    }
}

@Stable
class WindowImeGuardState {
    internal var isLiveImeVisible by mutableStateOf(false)
    internal var isCooldownActive by mutableStateOf(false)

    val shouldBlockBackDismiss: Boolean
        get() = isLiveImeVisible || isCooldownActive || AppImeGuardTracker.isWithinCooldown()
}

@Composable
fun rememberWindowImeGuard(): WindowImeGuardState = remember { WindowImeGuardState() }

@Composable
fun rememberIsImeVisible(): Boolean {
    val density = LocalDensity.current
    val view = LocalView.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val composeImeVisible = WindowInsets.ime.getBottom(density) > 0
    val compatImeVisible = ViewCompat.getRootWindowInsets(view)
        ?.isVisible(WindowInsetsCompat.Type.ime()) == true
    val activityDecorVisible = (context as? android.app.Activity)?.window?.decorView?.let { decor ->
        ViewCompat.getRootWindowInsets(decor)?.isVisible(WindowInsetsCompat.Type.ime()) == true
    } == true
    val visible = composeImeVisible || compatImeVisible || activityDecorVisible
    androidx.compose.runtime.SideEffect {
        AppImeGuardTracker.reportImeVisible(visible)
    }
    return visible || AppImeGuardTracker.globalImeVisible
}

private fun findDialogWindowForView(startView: android.view.View): android.view.Window? {
    var parent: android.view.ViewParent? = startView.parent
    while (parent != null) {
        if (parent is DialogWindowProvider) {
            return parent.window
        }
        parent = parent.parent
    }
    return null
}

private class GuardedWindowCallback(
    private val delegate: android.view.Window.Callback,
    private val window: android.view.Window,
    private val guard: WindowImeGuardState?
) : android.view.Window.Callback by delegate {
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        val imeOpen = ViewCompat.getRootWindowInsets(window.decorView)
            ?.isVisible(WindowInsetsCompat.Type.ime()) == true
        if (imeOpen) {
            AppImeGuardTracker.reportImeVisible(true)
        }
        val keyCode = event.keyCode
        if (keyCode == android.view.KeyEvent.KEYCODE_BACK &&
            (AppImeGuardTracker.isWithinCooldown() || guard?.shouldBlockBackDismiss == true)
        ) {
            if (event.action == android.view.KeyEvent.ACTION_UP) {
                val imm = window.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                imm?.hideSoftInputFromWindow(window.decorView.windowToken, 0)
            }
            return true
        }
        if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP ||
            keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN ||
            keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT ||
            keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT ||
            keyCode == android.view.KeyEvent.KEYCODE_NAVIGATE_PREVIOUS ||
            keyCode == android.view.KeyEvent.KEYCODE_SYSTEM_NAVIGATION_DOWN
        ) {
            val imm = window.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
            if (imm?.isAcceptingText == true || AppImeGuardTracker.globalImeVisible) {
                delegate.dispatchKeyEvent(event)
            }
            return true
        }
        return delegate.dispatchKeyEvent(event)
    }
}

@Composable
fun WindowImeGuardEffect(guard: WindowImeGuardState? = null) {
    val view = LocalView.current
    val isImeVisibleNow = rememberIsImeVisible()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var imeOrCoolingDown by remember {
        mutableStateOf(isImeVisibleNow || AppImeGuardTracker.isWithinCooldown())
    }

    androidx.compose.runtime.SideEffect {
        guard?.isLiveImeVisible = isImeVisibleNow
    }

    val dialogWindow = remember(view) { findDialogWindowForView(view) }
    androidx.compose.runtime.DisposableEffect(dialogWindow, guard) {
        val win = dialogWindow
        if (win == null) {
            onDispose { }
        } else {
            val prevCallback = win.callback
            if (prevCallback != null && prevCallback !is GuardedWindowCallback) {
                win.callback = GuardedWindowCallback(prevCallback, win, guard)
            }
            ViewCompat.setOnApplyWindowInsetsListener(win.decorView) { v, insets ->
                val open = insets.isVisible(WindowInsetsCompat.Type.ime())
                AppImeGuardTracker.reportImeVisible(open)
                guard?.isLiveImeVisible = open
                ViewCompat.onApplyWindowInsets(v, insets)
            }
            onDispose {
                if (win.callback is GuardedWindowCallback && prevCallback != null) {
                    win.callback = prevCallback
                }
                ViewCompat.setOnApplyWindowInsetsListener(win.decorView, null)
            }
        }
    }

    LaunchedEffect(isImeVisibleNow, AppImeGuardTracker.lastImeVisibleElapsedMs) {
        if (isImeVisibleNow || AppImeGuardTracker.isWithinCooldown()) {
            imeOrCoolingDown = true
            guard?.isCooldownActive = true
            if (!isImeVisibleNow) {
                val remaining = (900L - (android.os.SystemClock.elapsedRealtime() - AppImeGuardTracker.lastImeVisibleElapsedMs))
                    .coerceIn(150L, 900L)
                delay(remaining)
                if (!AppImeGuardTracker.globalImeVisible) {
                    imeOrCoolingDown = false
                    guard?.isCooldownActive = false
                }
            }
        } else {
            imeOrCoolingDown = false
            guard?.isCooldownActive = false
        }
    }

    BackHandler(enabled = imeOrCoolingDown || guard?.shouldBlockBackDismiss == true) {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
    }
}

@Composable
fun ImeClosingBackHandler() {
    WindowImeGuardEffect(guard = null)
}

fun formatVerticalTrackNumber(number: Int, includeDot: Boolean = true): String {
    if (number < 10) {
        return if (includeDot) "$number." else "$number"
    }
    return number.toString().toCharArray().joinToString("\n")
}

@Composable
fun AccentGradientText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    fontWeight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    textAlign: TextAlign? = null,
    useAccent: Boolean = true
) {
    val studioTheme = LocalStudioTheme.current
    val resolvedStyle = when {
        !useAccent -> style
        studioTheme.isGradient -> style.copy(brush = studioTheme.accentBrush)
        else -> style.copy(color = studioTheme.primaryColor)
    }
    Text(
        text = text,
        modifier = modifier,
        style = resolvedStyle,
        fontWeight = fontWeight,
        maxLines = maxLines,
        overflow = overflow,
        textAlign = textAlign
    )
}

@Composable
fun StyledDisplayNameText(
    displayName: String,
    fontKey: String = "default",
    colorMode: String = "",
    colorA: HslColor = HslColor(222, 88, 60),
    colorB: HslColor = HslColor(198, 94, 70),
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.headlineMedium,
    fontWeight: FontWeight = FontWeight.Bold,
    maxLines: Int = 2,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    textAlign: TextAlign? = null
) {
    val studioTheme = LocalStudioTheme.current
    val family = resolveDisplayNameFontFamily(fontKey)
    val baseBg = studioTheme.cardColor
    val defaultInk = MaterialTheme.colorScheme.onBackground
    val resolvedStyle = when (colorMode) {
        "solid" -> {
            val safeColor = ensureReadableColorOnBackground(
                candidate = colorA.toComposeColor(),
                background = baseBg,
                fallback = defaultInk
            )
            style.copy(fontFamily = family, color = safeColor)
        }
        "grad" -> {
            val safeA = ensureReadableColorOnBackground(colorA.toComposeColor(), baseBg, defaultInk)
            val safeB = ensureReadableColorOnBackground(colorB.toComposeColor(), baseBg, defaultInk)
            style.copy(
                fontFamily = family,
                brush = angledLinearGradientBrush(listOf(safeA, safeB), 0)
            )
        }
        else -> {
            style.copy(fontFamily = family, color = defaultInk)
        }
    }
    Text(
        text = displayName,
        modifier = modifier,
        style = resolvedStyle,
        fontWeight = fontWeight,
        maxLines = maxLines,
        overflow = overflow,
        textAlign = textAlign
    )
}

@Composable
fun AccentGradientIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    useAccent: Boolean = true,
    fallbackTint: Color = LocalContentColor.current
) {
    val studioTheme = LocalStudioTheme.current
    if (useAccent && studioTheme.isGradient) {
        Icon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = modifier
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = studioTheme.accentBrush,
                        blendMode = BlendMode.SrcIn
                    )
                }
        )
    } else {
        Icon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            tint = if (useAccent) studioTheme.primaryColor else fallbackTint,
            modifier = modifier
        )
    }
}

@Composable
fun AccentFilledButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(999.dp),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val contentColor = if (enabled) studioTheme.onAccent else studioTheme.mutedColor
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        color = Color.Transparent,
        contentColor = contentColor,
        modifier = modifier.defaultMinSize(minWidth = 64.dp, minHeight = 40.dp)
    ) {
        Box(
            modifier = Modifier
                .background(
                    brush = if (enabled) studioTheme.accentBrush else SolidColor(studioTheme.mutedColor.copy(alpha = 0.22f)),
                    shape = shape
                )
                .padding(contentPadding),
            contentAlignment = Alignment.Center
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    content = content
                )
            }
        }
    }
}

@Composable
fun AbsoluteZeroWordmark(
    showKelvinBadge: Boolean = true,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        fontFamily = OutfitFontFamily,
                        fontWeight = FontWeight.Light,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                ) {
                    append("Absolute ")
                }
                withStyle(
                    SpanStyle(
                        fontFamily = OutfitFontFamily,
                        fontWeight = FontWeight.Bold,
                        brush = studioTheme.accentBrush
                    )
                ) {
                    append("Zero")
                }
            },
            fontSize = 31.sp,
            letterSpacing = (-0.5).sp
        )
        if (showKelvinBadge) {
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = studioTheme.softTintColor,
                border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.5f))
            ) {
                AccentGradientText(
                    text = stringResource(R.string.kelvin_badge),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
fun BubblyIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    badgeCount: Int = 0,
    highlighted: Boolean = false,
    testTagName: String? = null,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    Box(
        modifier = modifier.then(
            if (testTagName != null) Modifier.testTag(testTagName) else Modifier
        )
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = if (highlighted) studioTheme.softTintColor else studioTheme.cardColor,
            border = BorderStroke(
                1.dp,
                if (highlighted) studioTheme.primaryColor.copy(alpha = 0.45f) else studioTheme.softCardBorder
            ),
            modifier = Modifier
                .size(44.dp)
                .minimumInteractiveComponentSize()
        ) {
            Box(contentAlignment = Alignment.Center) {
                AccentGradientIcon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    useAccent = highlighted,
                    fallbackTint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 2.dp, y = (-2).dp)
                    .size(if (badgeCount > 9) 20.dp else 18.dp)
                    .clip(CircleShape)
                    .background(StatusRecordingColor)
                    .border(1.5.dp, studioTheme.cardColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun CoverArtBox(
    coverFile: File?,
    size: Dp,
    coverData: String = "",
    cornerRadius: Dp = 3.5.dp,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(studioTheme.accentBrush)
            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(cornerRadius))
            .then(
                if (onClick != null) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        when {
            coverFile != null && coverFile.exists() -> {
                AnimatedMediaImage(
                    file = coverFile,
                    contentDescription = "Cover art",
                    modifier = Modifier.fillMaxSize()
                )
            }
            coverData.isNotBlank() -> {
                Base64MediaImage(
                    base64Data = coverData,
                    contentDescription = "Cover art",
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = "Default cover art",
                    tint = studioTheme.onAccent,
                    modifier = Modifier.size(size * 0.45f)
                )
            }
        }
    }
}

@Composable
fun StatusIconWell(
    icon: ImageVector,
    color: Color,
    size: Dp = 18.dp,
    filled: Boolean = true
) {
    val iconTint = if (filled) {
        if (color.luminance() > 0.46f) Color(0xFF101012) else Color.White
    } else {
        color
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (filled) color else color.copy(alpha = 0.16f))
            .then(
                if (filled) Modifier else Modifier.border(1.dp, color.copy(alpha = 0.45f), CircleShape)
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(size * 0.62f)
        )
    }
}

@Composable
fun StatusPill(
    status: TrackStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = status.color.copy(alpha = 0.13f),
        border = BorderStroke(1.dp, status.color.copy(alpha = 0.48f)),
        modifier = modifier.heightIn(min = 28.dp)
    ) {
        Row(
            modifier = Modifier.padding(start = 5.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatusIconWell(
                icon = status.icon,
                color = status.color,
                size = 18.dp,
                filled = true
            )
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun AvailabilityStatusPill(
    status: AvailabilityStatus,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val studioTheme = LocalStudioTheme.current
    val badgeSize = if (compact) 16.dp else 18.dp
    val horizStart = if (compact) 4.dp else 5.dp
    val horizEnd = if (compact) 8.dp else 11.dp
    val vertPad = if (compact) 3.dp else 5.dp

    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(start = horizStart, end = horizEnd, top = vertPad, bottom = vertPad),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatusIconWell(
                icon = status.icon,
                color = status.color,
                size = badgeSize,
                filled = true
            )
            Text(
                text = status.label,
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(999.dp),
            color = studioTheme.cardColor,
            border = BorderStroke(1.dp, status.color.copy(alpha = 0.58f)),
            modifier = modifier.heightIn(min = if (compact) 24.dp else 28.dp),
            content = content
        )
    } else {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = studioTheme.cardColor,
            border = BorderStroke(1.dp, status.color.copy(alpha = 0.55f)),
            modifier = modifier.heightIn(min = if (compact) 24.dp else 28.dp),
            content = content
        )
    }
}

@Composable
fun StatusPickerDialog(
    currentStatus: TrackStatus,
    onSelect: (TrackStatus) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val imeGuard = rememberWindowImeGuard()
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = !imeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(26.dp),
        containerColor = studioTheme.cardColor,
        title = {
            WindowImeGuardEffect(imeGuard)
            Text(
                text = "Status",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TrackStatus.entries.forEach { st ->
                    val selected = st == currentStatus
                    Surface(
                        onClick = { onSelect(st) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) st.color.copy(alpha = 0.14f) else studioTheme.bgColor,
                        border = BorderStroke(
                            1.dp,
                            if (selected) st.color else studioTheme.borderColor
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatusIconWell(
                                icon = st.icon,
                                color = st.color,
                                size = 30.dp,
                                filled = selected
                            )
                            Text(
                                text = st.label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = st.color,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun SearchAndSortBar(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    currentSort: SortMode,
    onSortSelected: (SortMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    var sortExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = {
                Text(
                    text = stringResource(R.string.search_placeholder),
                    style = MaterialTheme.typography.bodyMedium,
                    color = studioTheme.mutedColor
                )
            },
            leadingIcon = {
                AccentGradientIcon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = studioTheme.mutedColor
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(999.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = studioTheme.cardColor,
                unfocusedContainerColor = studioTheme.cardColor,
                focusedBorderColor = studioTheme.primaryColor,
                unfocusedBorderColor = studioTheme.softCardBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("search_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.sort_by_label),
                style = MaterialTheme.typography.bodyMedium,
                color = studioTheme.mutedColor
            )
            Box(modifier = Modifier.weight(1f)) {
                Surface(
                    onClick = { sortExpanded = true },
                    shape = RoundedCornerShape(999.dp),
                    color = studioTheme.cardColor,
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("sort_selector")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = currentSort.label,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Rounded.ArrowDropDown,
                            contentDescription = "Choose sort order",
                            tint = studioTheme.mutedColor
                        )
                    }
                }
                DropdownMenu(
                    expanded = sortExpanded,
                    onDismissRequest = { sortExpanded = false }
                ) {
                    SortMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(mode.label) },
                            trailingIcon = {
                                if (mode == currentSort) {
                                    AccentGradientIcon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null
                                    )
                                }
                            },
                            onClick = {
                                sortExpanded = false
                                onSortSelected(mode)
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GenreTagEditor(
    genreCsv: String,
    suggestions: List<String>,
    onGenreChange: (String) -> Unit,
    readOnly: Boolean = false,
    placeholderEmpty: String = "Type any genre",
    placeholderMore: String = "Add another",
    addContentDescription: String = "Add tag",
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    val tags = remember(genreCsv) {
        genreCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }
    var draft by remember { mutableStateOf("") }
    var showSuggestions by remember { mutableStateOf(false) }

    fun addTags(raw: String) {
        if (readOnly) return
        val incoming = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (incoming.isEmpty()) return
        val updated = tags.toMutableList()
        incoming.forEach { g ->
            if (updated.none { it.equals(g, ignoreCase = true) }) {
                updated.add(g)
            }
        }
        onGenreChange(updated.joinToString(", "))
        draft = ""
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = studioTheme.cardColor,
            border = BorderStroke(1.dp, studioTheme.softCardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                if (tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(bottom = if (readOnly) 0.dp else 8.dp)
                    ) {
                        tags.forEach { tag ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.Transparent,
                                contentColor = studioTheme.onAccent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(studioTheme.accentBrush)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(
                                        start = 12.dp,
                                        end = if (readOnly) 12.dp else 6.dp,
                                        top = 5.dp,
                                        bottom = 5.dp
                                    )
                                ) {
                                    Text(
                                        text = tag,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = studioTheme.onAccent
                                    )
                                    if (!readOnly) {
                                        Spacer(modifier = Modifier.width(2.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove $tag",
                                            tint = studioTheme.onAccent,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .clickable {
                                                    val next = tags.filterNot { it == tag }
                                                    onGenreChange(next.joinToString(", "))
                                                }
                                                .padding(2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (readOnly) {
                    Text(
                        text = "No genre tags set",
                        style = MaterialTheme.typography.bodyMedium,
                        color = studioTheme.mutedColor,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }

                if (!readOnly) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { value ->
                                if (value.contains(",")) {
                                    addTags(value)
                                } else {
                                    draft = value
                                    showSuggestions = value.isNotBlank()
                                }
                            },
                            placeholder = {
                                Text(
                                    text = if (tags.isEmpty()) placeholderEmpty else placeholderMore,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = studioTheme.mutedColor
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(999.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { addTags(draft) }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = studioTheme.primaryColor,
                                unfocusedBorderColor = studioTheme.borderColor.copy(alpha = 0.6f)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            onClick = { addTags(draft) },
                            shape = CircleShape,
                            color = studioTheme.softTintColor,
                            modifier = Modifier
                                .size(44.dp)
                                .minimumInteractiveComponentSize()
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                AccentGradientIcon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = addContentDescription
                                )
                            }
                        }
                    }
                }
            }
        }

        val filteredSuggestions = remember(draft, tags, suggestions) {
            suggestions.filter { s ->
                tags.none { it.equals(s, ignoreCase = true) } &&
                    (draft.isBlank() || s.contains(draft, ignoreCase = true))
            }.take(8)
        }
        if (!readOnly && filteredSuggestions.isNotEmpty() && (showSuggestions || tags.isEmpty())) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                filteredSuggestions.forEach { suggestion ->
                    OutlinedButton(
                        onClick = {
                            addTags(suggestion)
                            showSuggestions = false
                        },
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(
                            text = "+ $suggestion",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SegmentedRow(
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = studioTheme.bgColor,
        border = BorderStroke(1.dp, studioTheme.softCardBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { (key, label) ->
                val selected = key == selectedKey
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(999.dp))
                        .then(
                            if (selected) Modifier.background(studioTheme.accentBrush)
                            else Modifier
                        )
                        .clickable { onSelect(key) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (selected) studioTheme.onAccent else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun HslColorWheel(
    hue: Int,
    saturation: Int,
    lightness: Int,
    onHueSatChange: (Int, Int) -> Unit,
    wheelSize: Dp = 190.dp,
    modifier: Modifier = Modifier
) {
    val wheelColors = remember {
        listOf(
            Color.Red,
            Color.Yellow,
            Color.Green,
            Color.Cyan,
            Color.Blue,
            Color.Magenta,
            Color.Red
        )
    }

    fun updateFromOffset(offset: Offset, width: Float, height: Float) {
        val cx = width / 2f
        val cy = height / 2f
        val dx = offset.x - cx
        val dy = offset.y - cy
        val r = width / 2f
        val angleDeg = ((atan2(dx.toDouble(), -dy.toDouble()) * 180.0 / PI + 360.0) % 360.0).roundToInt()
        val sat = ((hypot(dx.toDouble(), dy.toDouble()) / r).coerceIn(0.0, 1.0) * 100.0).roundToInt()
        onHueSatChange(angleDeg.coerceIn(0, 360), sat.coerceIn(0, 100))
    }

    val knobColor = remember(hue, saturation, lightness) {
        HslColor(hue, saturation, lightness).toComposeColor()
    }

    Box(
        modifier = modifier
            .size(wheelSize)
            .clip(CircleShape)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    updateFromOffset(offset, size.width.toFloat(), size.height.toFloat())
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    updateFromOffset(change.position, size.width.toFloat(), size.height.toFloat())
                }
            }
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val radius = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)

            rotate(degrees = -90f, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = wheelColors,
                        center = center
                    ),
                    radius = radius,
                    center = center
                )
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, Color.White.copy(alpha = 0f)),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )

            val rad = hue * PI / 180.0
            val dist = (saturation / 100f) * radius
            val kx = center.x + (dist * sin(rad)).toFloat()
            val ky = center.y - (dist * cos(rad)).toFloat()

            drawCircle(
                color = knobColor,
                radius = 11.dp.toPx(),
                center = Offset(kx, ky)
            )
            drawCircle(
                color = Color.White,
                radius = 11.dp.toPx(),
                center = Offset(kx, ky),
                style = Stroke(width = 3.dp.toPx())
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.35f),
                radius = 12.5.dp.toPx(),
                center = Offset(kx, ky),
                style = Stroke(width = 1.dp.toPx())
            )
        }
    }
}

@Composable
fun HexColorInputRow(
    hue: Int,
    saturation: Int,
    lightness: Int,
    minLightness: Int,
    maxLightness: Int,
    label: String = "Hex Code",
    testTagName: String = "hex_color_input",
    onColorParsed: (Int, Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    val currentHsl = remember(hue, saturation, lightness) {
        HslColor(hue, saturation, lightness)
    }
    val externalHex = remember(currentHsl) {
        currentHsl.toHexString().removePrefix("#")
    }

    var hexText by remember { mutableStateOf(externalHex) }
    var lastAppliedFromInput by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(externalHex) {
        if (lastAppliedFromInput != null && lastAppliedFromInput.equals(externalHex, ignoreCase = true)) {
            lastAppliedFromInput = null
        } else if (!hexText.equals(externalHex, ignoreCase = true)) {
            val parsedCurrent = parseHexToHsl(hexText)
            if (parsedCurrent == null || !lastAppliedFromInput.equals(hexText, ignoreCase = true)) {
                hexText = externalHex
            }
        }
    }

    val parsed = parseHexToHsl(hexText)
    val isInvalid = hexText.isNotEmpty() && hexText.length == 6 && parsed == null

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background((parsed ?: currentHsl).toComposeColor())
                .border(2.dp, studioTheme.borderColor, CircleShape)
        )
        OutlinedTextField(
            value = hexText,
            onValueChange = { raw ->
                val filtered = raw
                    .trim()
                    .removePrefix("#")
                    .uppercase()
                    .filter { it in '0'..'9' || it in 'A'..'F' }
                    .take(6)
                hexText = filtered
                if (filtered.length == 6) {
                    val hsl = parseHexToHsl(filtered)
                    if (hsl != null) {
                        val clampedL = hsl.l.coerceIn(minLightness, maxLightness)
                        lastAppliedFromInput = HslColor(hsl.h, hsl.s, clampedL).toHexString().removePrefix("#")
                        onColorParsed(hsl.h, hsl.s, clampedL)
                    }
                }
            },
            label = { Text(label) },
            prefix = { Text("#") },
            placeholder = { Text("RRGGBB") },
            isError = isInvalid,
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                imeAction = ImeAction.Done
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = studioTheme.bgColor,
                unfocusedContainerColor = studioTheme.bgColor,
                focusedBorderColor = studioTheme.primaryColor,
                unfocusedBorderColor = studioTheme.borderColor
            ),
            modifier = Modifier
                .weight(1f)
                .testTag(testTagName)
        )
    }
}

@Composable
fun ConfirmActionDialog(
    title: String,
    message: String,
    confirmLabel: String,
    isDestructive: Boolean = true,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val imeGuard = rememberWindowImeGuard()
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = !imeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(26.dp),
        containerColor = studioTheme.cardColor,
        title = {
            WindowImeGuardEffect(imeGuard)
            Text(title, style = MaterialTheme.typography.titleLarge)
        },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            if (isDestructive) {
                Button(
                    onClick = onConfirm,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(confirmLabel)
                }
            } else {
                AccentFilledButton(onClick = onConfirm) {
                    Text(confirmLabel)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun ConfirmDeleteDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    ConfirmActionDialog(
        title = title,
        message = message,
        confirmLabel = stringResource(R.string.delete),
        isDestructive = true,
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}

@Composable
fun GenreChip(
    text: String,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = studioTheme.bgColor,
        border = BorderStroke(1.dp, studioTheme.softCardBorder),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

fun formatTimestampDate(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: Date()
    return DateFormat.getDateInstance(DateFormat.MEDIUM).format(date)
}

const val MESSAGE_GROUP_GAP_MS = 10L * 60L * 1000L

fun formatMessageDateTime(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: return ""
    return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(date)
}

fun isAtLeastTenMinutesApart(
    earlierTimestamp: Timestamp?,
    laterTimestamp: Timestamp?
): Boolean {
    val t1 = earlierTimestamp?.toDate()?.time ?: return false
    val t2 = laterTimestamp?.toDate()?.time ?: return false
    return kotlin.math.abs(t2 - t1) >= MESSAGE_GROUP_GAP_MS
}

@Composable
fun MessageTimeSeparator(
    timestamp: Timestamp?,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    val label = remember(timestamp) { formatMessageDateTime(timestamp) }
    if (label.isBlank()) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(studioTheme.borderColor.copy(alpha = 0.55f))
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = studioTheme.mutedColor
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(studioTheme.borderColor.copy(alpha = 0.55f))
        )
    }
}

fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "$mins:${secs.toString().padStart(2, '0')}"
}
