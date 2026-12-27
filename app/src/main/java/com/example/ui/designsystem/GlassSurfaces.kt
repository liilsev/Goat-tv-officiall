package com.example.ui.designsystem

import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Size
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R

/**
 * Holds a blurred copy of the backdrop so glass surfaces above it can draw real frosted blur.
 * [layer] stays null when no backdrop is on screen (e.g. over a web page) or below API 31.
 */
@Stable
class GlassBackdropState {
    var layer by mutableStateOf<GraphicsLayer?>(null)
    var origin by mutableStateOf(Offset.Zero)
}

val LocalGlassBackdrop = compositionLocalOf<GlassBackdropState?> { null }

/** Records whatever this modifier wraps, so glass drawn above it can blur it. API 31+ only. */
@Composable
fun Modifier.glassSource(state: GlassBackdropState): Modifier {
    val sourceLayer = rememberGraphicsLayer()
    val blurLayer = rememberGraphicsLayer()
    val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val blurPx = with(LocalDensity.current) { LocalGlassPalette.current.blurRadius.toPx() }

    DisposableEffect(state, blurLayer) {
        if (canBlur) state.layer = blurLayer
        onDispose { if (state.layer === blurLayer) state.layer = null }
    }

    return this
        .onGloballyPositioned { state.origin = it.positionInRoot() }
        .drawWithContent {
            if (canBlur) {
                sourceLayer.record { this@drawWithContent.drawContent() }
                blurLayer.renderEffect = BlurEffect(blurPx, blurPx, TileMode.Clamp)
                blurLayer.record { drawLayer(sourceLayer) }
                drawLayer(sourceLayer)
            } else {
                drawContent()
            }
        }
}

private val LocalOverBlurredPage = compositionLocalOf { false }

/** For sheets shown over an already blurred page: a light tint is enough, no sampling needed. */
@Composable
fun OverBlurredPage(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalOverBlurredPage provides (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S),
        content = content
    )
}

/** Lets a control sitting on a glass panel use the light nested tint. */
@Composable
fun InsideGlass(inside: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalInsideGlass provides inside, content = content)
}

/**
 * Frosted panel with rounded top corners behind the bottom bar. The page ends where the panel
 * begins, so it shows the page's lower edge shifted down and blurred, over a light tint.
 */
@Composable
fun GlassDock(height: Dp, pageColor: Color, atTop: Boolean, modifier: Modifier = Modifier) {
    val backdrop = LocalGlassBackdrop.current
    val fade = 18.dp
    val corner = 10.dp
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            // The extra height is the soft fade that reaches over the edge of the page.
            .height(height + fade)
            .onGloballyPositioned { origin = it.positionInRoot() }
            .drawBehind {
                val edge = fade.toPx()
                val r = corner.toPx()
                val w = size.width
                val h = size.height
                // Everything is described for a bottom bar and mirrored for a top bar.
                fun y(value: Float) = if (atTop) h - value else value
                val panelTop = if (atTop) 0f else edge
                val panelBottom = if (atTop) h - edge else h

                drawRect(pageColor, Offset(0f, panelTop), Size(w, panelBottom - panelTop))
                backdrop?.layer?.let { layer ->
                    clipRect(top = panelTop, bottom = panelBottom) {
                        translate(
                            backdrop.origin.x - origin.x,
                            // Sample the page edge next to the panel.
                            backdrop.origin.y - origin.y + (h - edge) * if (atTop) -1 else 1
                        ) {
                            drawLayer(layer)
                        }
                    }
                }
                drawRect(pageColor.copy(alpha = 0.55f), Offset(0f, panelTop), Size(w, panelBottom - panelTop))

                // No outline: the page melts into the panel, and the panel into the system bar.
                fun fadeBand(from: Float, to: Float, start: Color, end: Color) = drawRect(
                    Brush.verticalGradient(listOf(start, end), startY = from, endY = to),
                    Offset(0f, minOf(from, to)),
                    Size(w, kotlin.math.abs(to - from))
                )
                val clear = pageColor.copy(alpha = 0f)
                fadeBand(y(0f), y(edge), clear, pageColor)
                fadeBand(y(edge), y(edge * 2f), pageColor, clear)
                fadeBand(y(h - edge), y(h), clear, pageColor)

                // Small inward corners.
                for (left in listOf(true, false)) {
                    fun x(value: Float) = if (left) value else w - value
                    val wedge = Path().apply {
                        moveTo(x(0f), y(edge - r))
                        cubicTo(x(0f), y(edge - r * 0.45f), x(r * 0.45f), y(edge), x(r), y(edge))
                        lineTo(x(0f), y(edge))
                        close()
                    }
                    drawPath(wedge, pageColor)
                }
            }
    )
}

/** True for surfaces nested in a sheet or card, which only need a faint clear tint. */
private val LocalInsideGlass = compositionLocalOf { false }

/**
 * Full-bleed atmospheric Liquid Glass backdrop using pre-bundled obsidian/porcelain glass artwork
 * overlaid with subtle animated electric purple or private-mode ambient caustics.
 * Degrades cleanly on pre-API 31 devices without runtime blur overhead.
 */
@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    isPrivate: Boolean = false,
    useWallpaper: Boolean = true,
    blurStrength: Dp = 0.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalGlassPalette.current
    // Still on purpose: moving glows forced the blur to be redrawn on every frame.
    val drift = 0.5f
    val orbAccent = if (isPrivate) palette.privateGlow else palette.accentGlow
    val wallpaperRes = if (palette.isDark) R.drawable.img_glass_bg_dark else R.drawable.img_glass_bg_light

    val state = remember { GlassBackdropState() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.backgroundBase)
    ) {
      Box(modifier = Modifier.fillMaxSize().glassSource(state)) {
        val plainColor = useWallpaper && LocalWallpaper.current == Wallpaper.COLOR
        if (plainColor) {
            Box(modifier = Modifier.fillMaxSize().background(LocalWallpaperColor.current))
        }
        if (useWallpaper && !plainColor && palette.allowWallpaper) {
            val imgModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurStrength > 0.dp) {
                Modifier
                    .fillMaxSize()
                    .blur(blurStrength, edgeTreatment = BlurredEdgeTreatment.Rectangle)
            } else {
                Modifier.fillMaxSize()
            }
            val chosen = LocalWallpaper.current
            val picture = if (chosen == Wallpaper.CLASSIC) null else rememberWallpaper(chosen, palette.isDark)
            Image(
                painter = if (picture != null) {
                    remember(picture) { androidx.compose.ui.graphics.painter.BitmapPainter(picture) }
                } else {
                    painterResource(id = wallpaperRes)
                },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = when {
                    isPrivate && palette.isDark -> 0.42f
                    isPrivate -> 0.35f
                    palette.isDark -> 1f
                    else -> 1f
                },
                // Only the classic art takes the theme's hue; the others have their own colors.
                colorFilter = if (picture == null && palette.wallpaperHue != 0f) hueRotation(palette.wallpaperHue) else null,
                modifier = imgModifier
            )
            // Photos have no dark or light version: a veil keeps text readable on them.
            if (chosen.isPhoto || chosen == Wallpaper.CUSTOM) {
                Box(
                    modifier = Modifier.fillMaxSize().background(
                        if (palette.isDark) Color.Black.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.30f)
                    )
                )
            }
        }

        // Dynamic ambient refraction glow layer
        if (!plainColor) Canvas(modifier = Modifier.fillMaxSize()) {
            val topCenter = Offset(
                x = size.width * (0.22f + 0.16f * drift),
                y = size.height * (0.14f + 0.05f * drift)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(orbAccent, Color.Transparent),
                    center = topCenter,
                    radius = size.maxDimension * 0.48f
                ),
                radius = size.maxDimension * 0.48f,
                center = topCenter
            )
            val lowerCenter = Offset(
                x = size.width * (0.82f - 0.14f * drift),
                y = size.height * (0.78f - 0.06f * drift)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        (if (isPrivate) palette.privateAccent else palette.accentBright).copy(
                            alpha = if (palette.isDark) 0.18f else 0.14f
                        ),
                        Color.Transparent
                    ),
                    center = lowerCenter,
                    radius = size.maxDimension * 0.44f
                ),
                radius = size.maxDimension * 0.44f,
                center = lowerCenter
            )
        }

        // Subtle dark/light readability veil
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            palette.backgroundBase.copy(alpha = if (palette.isDark) 0.04f else 0f),
                            palette.backgroundBase.copy(alpha = if (palette.isDark) 0.14f else 0.06f),
                            palette.backgroundBase.copy(alpha = if (palette.isDark) 0.30f else 0.14f),
                        )
                    )
                )
        )
      }

        CompositionLocalProvider(LocalGlassBackdrop provides state) {
            content()
        }
    }
}

/**
 * Custom modifier applying Liquid Glass depth: translucent fill, top-left specular sheen,
 * electric purple / refractive hairline border, and soft ambient shadow.
 */
@Composable
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(GlassShapes.CardMedium),
    elevated: Boolean = false,
    accented: Boolean = false,
    isPrivate: Boolean = false,
    shadowElevation: Dp = 10.dp,
    borderWidth: Dp = 1.dp,
): Modifier {
    val palette = LocalGlassPalette.current
    @Suppress("NAME_SHADOWING")
    val shape = shape.withCorners(palette.cornerStyle.scale)
    val backdrop = LocalGlassBackdrop.current
    val nested = LocalInsideGlass.current
    val overBlur = LocalOverBlurredPage.current
    val blurred = overBlur || backdrop?.layer != null
    var origin by remember { mutableStateOf(Offset.Zero) }
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // Slide animations move the surface without a new layout pass, so follow it while it enters.
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        do {
            val now = withFrameNanos { it }
            coordinates?.let { if (it.isAttached) origin = it.positionInRoot() }
        } while (now - start < 800_000_000L)
    }
    val style = palette.glassStyle
    val baseFill = when {
        // Inside another glass surface: a faint clear sheet is enough.
        nested -> Color.White.copy(alpha = if (palette.isDark) 0.07f else 0.40f)
        style == GlassStyle.SOLID -> if (elevated) palette.glassFillElevated else palette.glassFillPrimary
        // Over the backdrop: real blur, so the tint can stay very light.
        blurred && palette.isDark -> Color.Black.copy(alpha = if (elevated) 0.32f else 0.16f)
        blurred -> Color.White.copy(alpha = if (elevated) 0.55f else 0.34f)
        // Over web content (no blur possible): denser so text stays readable.
        elevated -> palette.glassFillElevated
        else -> palette.glassFillPrimary
    }
    var fill = baseFill
    // A surface inside another one stays faint; only the outer one takes the style's tint.
    if (!nested) {
        val white = if (palette.isDark) style.whiteDark else style.whiteLight
        val black = if (palette.isDark) style.blackDark else style.blackLight
        if (white > 0f) fill = lerp(fill, Color.White, white).copy(alpha = fill.alpha)
        if (black > 0f) fill = lerp(fill, Color.Black, black).copy(alpha = fill.alpha)
    }
    if (style.accentMix > 0f) fill = lerp(fill, palette.accent, style.accentMix).copy(alpha = fill.alpha)
    fill = fill.copy(alpha = (fill.alpha * style.fillScale + if (nested) 0f else style.fillAdd).coerceIn(0f, 1f))
    val sheen = Color.White.copy(alpha = if (palette.isDark) style.sheenDark else style.sheenLight)
    val topBorder = when {
        isPrivate && accented -> palette.privateAccent.copy(alpha = 0.72f)
        accented -> palette.accentBright.copy(alpha = 0.75f)
        else -> palette.specularTopLeft
    }
    val bottomBorder = when {
        isPrivate && accented -> palette.privateGlow
        accented -> palette.accentBorder
        else -> palette.specularBottomRight
    }
    val glowSpot = when {
        isPrivate && accented -> palette.privateGlow
        accented -> palette.accentGlow
        else -> palette.shadowColor
    }

    return this
        // A shadow shows through clear glass as a grey smudge, so only dense surfaces get one.
        .then(
            if (!nested && !blurred) {
                Modifier.shadow(shadowElevation, shape, clip = false, ambientColor = glowSpot, spotColor = glowSpot)
            } else {
                Modifier
            }
        )
        .clip(shape)
        .onGloballyPositioned {
            coordinates = it
            origin = it.positionInRoot()
        }
        .drawBehind {
            val layer = backdrop?.layer
            if (layer != null && !nested && !overBlur) {
                translate(backdrop!!.origin.x - origin.x, backdrop.origin.y - origin.y) {
                    drawLayer(layer)
                }
            }
            drawRect(fill)
            drawRect(Brush.verticalGradient(listOf(sheen, Color.Transparent), endY = size.height * 0.55f))
        }
        .border(
            width = borderWidth * style.borderScale,
            brush = Brush.linearGradient(
                colors = listOf(
                    topBorder,
                    palette.hairlineBorder,
                    bottomBorder
                )
            ),
            shape = shape
        )
}

/**
 * Frosted Liquid Glass card with optional click ripple, spring press physics, and internal sheen.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = GlassShapes.CardMedium,
    elevated: Boolean = false,
    accented: Boolean = false,
    isPrivate: Boolean = false,
    shadowElevation: Dp = 10.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.985f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "glass_card_scale"
    )

    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = ripple(
                color = if (isPrivate) palette.privateAccent else palette.accentBright
            ),
            role = Role.Button,
            onClick = onClick
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .scale(scale)
            .liquidGlass(
                shape = shape,
                elevated = elevated,
                accented = accented,
                isPrivate = isPrivate,
                shadowElevation = shadowElevation
            )
            .then(clickModifier)
            .drawBehind {
                // Subtle diagonal refraction highlight along the upper edge
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.42f),
                            Color.Transparent
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width * 0.65f, size.height * 0.45f)
                    ),
                    cornerRadius = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx())
                )
            }
            .padding(contentPadding)
    ) {
        CompositionLocalProvider(LocalInsideGlass provides true) { content() }
    }
}

/**
 * Floating translucent capsule bar used for the address bar, search bar, and bottom toolbar.
 */
@Composable
fun LiquidGlassPill(
    modifier: Modifier = Modifier,
    elevated: Boolean = true,
    accented: Boolean = false,
    isPrivate: Boolean = false,
    shadowElevation: Dp = 14.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(GlassShapes.Pill)
    val clickMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(
                color = if (isPrivate) palette.privateAccent else palette.accentBright
            ),
            role = Role.Button,
            onClick = onClick
        )
    } else Modifier

    Box(
        modifier = modifier
            .liquidGlass(
                shape = shape,
                elevated = elevated,
                accented = accented,
                isPrivate = isPrivate,
                shadowElevation = shadowElevation
            )
            .then(clickMod)
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/**
 * Accessible 48dp+ interactive Liquid Glass icon button.
 */
@Composable
fun LiquidGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    isPrivate: Boolean = false,
    showSurface: Boolean = false,
    iconSize: Dp = 22.dp,
    tintOverride: Color? = null,
) {
    val palette = LocalGlassPalette.current
    val accentColor = if (isPrivate) palette.privateAccent else palette.accentBright
    val targetTint = when {
        tintOverride != null -> tintOverride
        !enabled -> palette.iconInactive.copy(alpha = 0.35f)
        active -> accentColor
        else -> palette.iconActive
    }
    val tint by animateColorAsState(targetTint, label = "icon_tint")
    val bgMod = if (showSurface) {
        Modifier
            .background(
                color = if (active) {
                    (if (isPrivate) palette.privateContainer else palette.accentContainer)
                } else {
                    palette.glassFillSubtle
                },
                shape = CircleShape
            )
            .border(
                width = 1.dp,
                color = if (active) accentColor.copy(alpha = 0.65f) else palette.hairlineBorder,
                shape = CircleShape
            )
    } else if (active) {
        Modifier.background(
            color = if (isPrivate) palette.privateContainer else palette.accentContainer,
            shape = CircleShape
        )
    } else Modifier

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = accentColor),
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .then(bgMod),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**
 * Compact pill badge with luminous border (e.g. PRIVATE, GECKO, HLS, v1.0).
 */
@Composable
fun LiquidGlassBadge(
    text: String,
    modifier: Modifier = Modifier,
    isPrivate: Boolean = false,
    accented: Boolean = true,
    icon: ImageVector? = null,
) {
    val palette = LocalGlassPalette.current
    val fg = when {
        isPrivate -> palette.privateAccent
        accented -> palette.accentBright
        else -> palette.textSecondary
    }
    val bg = when {
        isPrivate -> palette.privateContainer
        accented -> palette.accentContainer
        else -> palette.glassFillSubtle
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(GlassShapes.Pill))
            .background(bg)
            .border(0.8.dp, fg.copy(alpha = 0.45f), RoundedCornerShape(GlassShapes.Pill))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(12.dp)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            maxLines = 1
        )
    }
}

/**
 * Interactive category/filter glass chip preserving a 48dp minimum touch target.
 */
@Composable
fun LiquidGlassChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isPrivate: Boolean = false,
) {
    val palette = LocalGlassPalette.current
    val accent = if (isPrivate) palette.privateAccent else palette.accentBright
    val bg by animateColorAsState(
        if (selected) (if (isPrivate) palette.privateContainer else palette.accentContainer)
        else palette.glassFillSubtle,
        label = "chip_bg"
    )
    val border by animateColorAsState(
        if (selected) accent.copy(alpha = 0.8f) else palette.hairlineBorder,
        label = "chip_border"
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = accent),
                role = Role.Tab,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(GlassShapes.Pill))
                .background(bg)
                .border(1.dp, border, RoundedCornerShape(GlassShapes.Pill))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) accent else palette.textSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) palette.textPrimary else palette.textSecondary,
                maxLines = 1
            )
        }
    }
}

/**
 * Luminous progress indicator displayed along the floating glass address bar during page loads.
 */
@Composable
fun LiquidGlassProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    isPrivate: Boolean = false,
) {
    val palette = LocalGlassPalette.current
    val clamped = progress.coerceIn(0f, 1f)
    val colors = if (isPrivate) {
        listOf(palette.privateAccent.copy(alpha = 0.6f), palette.privateAccent, Color.White)
    } else {
        listOf(palette.accent.copy(alpha = 0.65f), palette.accentBright, Color(0xFFE9D5FF))
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(2.5.dp)
    ) {
        if (clamped > 0f) {
            val endX = size.width * clamped
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = colors,
                    startX = 0f,
                    endX = endX.coerceAtLeast(1f)
                ),
                start = Offset(0f, size.height / 2f),
                end = Offset(endX, size.height / 2f),
                strokeWidth = size.height
            )
        }
    }
}

/**
 * Rounded frosted sheet container with drag handle and optional header row.
 */
@Composable
fun LiquidGlassSheetContainer(
    modifier: Modifier = Modifier,
    isPrivate: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(
        topStart = GlassShapes.SheetTop,
        topEnd = GlassShapes.SheetTop
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlass(
                shape = shape,
                elevated = true,
                accented = isPrivate,
                isPrivate = isPrivate,
                shadowElevation = 24.dp
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = LocalGlassPalette.current.hairlineBorder.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .width(42.dp)
                        .height(4.dp)
                ) {}
            }
            Box(modifier = Modifier.fillMaxWidth()) {
                CompositionLocalProvider(LocalInsideGlass provides true) { content() }
            }
        }
    }
}

/**
 * Clean glass settings toggle row with icon, title, subtitle, and themed switch.
 */
@Composable
fun LiquidGlassToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    isPrivate: Boolean = false,
) {
    val palette = LocalGlassPalette.current
    val accent = if (isPrivate) palette.privateAccent else palette.accentBright

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(GlassShapes.CardSmall))
            .clickable(onClick = { onCheckedChange(!checked) })
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .background(
                    if (checked) palette.accentContainer else palette.glassFillSubtle,
                    CircleShape
                )
                .border(
                    0.8.dp,
                    if (checked) accent.copy(alpha = 0.5f) else palette.hairlineBorder,
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) accent else palette.textSecondary,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accent,
                uncheckedThumbColor = palette.textSecondary,
                uncheckedTrackColor = palette.glassFillSubtle,
                uncheckedBorderColor = palette.hairlineBorder
            )
        )
    }
}

private fun hueRotation(degrees: Float): ColorFilter {
    val radians = Math.toRadians(degrees.toDouble())
    val c = kotlin.math.cos(radians).toFloat()
    val s = kotlin.math.sin(radians).toFloat()
    val r = 0.213f
    val g = 0.715f
    val b = 0.072f
    return ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                r + c * (1 - r) - s * r, g - c * g - s * g, b - c * b + s * (1 - b), 0f, 0f,
                r - c * r + s * 0.143f, g + c * (1 - g) + s * 0.140f, b - c * b - s * 0.283f, 0f, 0f,
                r - c * r - s * (1 - r), g - c * g + s * g, b + c * (1 - b) + s * b, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
}

/** Scales a rounded shape's corners; pills and circles follow too. */
private fun Shape.withCorners(scale: Float): Shape {
    if (scale == 1f || this !is CornerBasedShape) return this
    fun scaled(size: CornerSize) = object : CornerSize {
        override fun toPx(shapeSize: Size, density: Density): Float =
            // A pill's radius is huge, so clamp it to half the height before scaling.
            minOf(size.toPx(shapeSize, density), shapeSize.minDimension / 2f) * scale
    }
    return copy(scaled(topStart), scaled(topEnd), scaled(bottomEnd), scaled(bottomStart))
}
