package com.music.bitchord.ui.components

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.LocalGroups
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.CARD_ART_PX
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.player.PlayerBackHandler
import com.music.bitchord.ui.player.additiveChrome
import com.music.bitchord.ui.screens.PlaylistCoverArtwork
import com.music.bitchord.ui.utils.containSheetGestures
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials
import kotlin.math.roundToInt

/**
 * The menu a *held* item lifts into, in the shape Apple Music uses: the item
 * itself pops out of its list, the page behind it blurs, and the actions hang
 * off it.
 *
 * What lifts is the item exactly as it was drawn — see [HeldItem] — so a
 * grid tile comes up as that tile and a search row as that row. It sits on a
 * frosted plate so it reads as picked up rather than pasted over the blur.
 *
 * Only a hold opens this. The ⋮ opens the same actions hung off itself instead
 * (see [IosMenuPopover]) — the button is already where the finger is, while a
 * hold on the item itself is a gesture about *that item*, answered by lifting
 * it. The ⋮ is left out of the lifted picture: see [leftOutOfHeldPicture].
 *
 * [item] and [held] come and go together: non-null while the menu is wanted,
 * null once anything has closed it. The last pair is kept here so the menu can
 * play its way back into the list after the caller has already let go of it.
 *
 * Both of the app's accessibility switches are honoured: "Reduce animation"
 * (or the system's animator scale at zero) turns the lift into a short fade
 * with nothing moving, and "Reduce dynamic blur" swaps the blurred page for a
 * plain dimming scrim, which is also the cost that setting exists to remove.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun <T : Any> HeldContextMenu(
    item: T?,
    held: HeldItem?,
    hazeState: HazeState,
    onDismiss: () -> Unit,
    /** Tapping the lifted item — open what it stands for. Null leaves it inert. */
    onPreviewClick: ((T) -> Unit)?,
    inPlayerSheet: Boolean = false,
    /** Optional controls-free rendering; all other origins keep their captured picture. */
    preview: (@Composable (T) -> Unit)? = null,
    actions: @Composable (T) -> Unit,
) {
    val requested = if (item != null && held != null) item to held else null
    var last by remember { mutableStateOf<Pair<T, HeldItem>?>(null) }
    var lastPreview by remember { mutableStateOf<(@Composable (T) -> Unit)?>(null) }
    if (requested != null && requested != last) {
        SideEffect {
            last = requested
            lastPreview = preview
        }
    }
    val shown = requested ?: last ?: return
    val (menuItem, heldItem) = shown
    val open = requested != null

    val context = LocalContext.current
    val appReduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val systemAnimationsOff = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    val reduceMotion = appReduceAnimation || systemAnimationsOff
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()

    val progress = remember { Animatable(0f) }
    LaunchedEffect(open) {
        if (open) {
            progress.animateTo(
                1f,
                if (reduceMotion) {
                    tween(durationMillis = 140, easing = LinearEasing)
                } else {
                    // Under-damped on purpose: the small overshoot is the "pop"
                    // of the item coming off the page.
                    spring(dampingRatio = 0.72f, stiffness = 420f)
                },
            )
        } else {
            progress.animateTo(
                0f,
                tween(durationMillis = if (reduceMotion) 110 else 230, easing = FastOutSlowInEasing),
            )
            last = null
        }
    }

    if (inPlayerSheet) {
        PlayerBackHandler(enabled = open, onBack = onDismiss)
    } else {
        BackHandler(enabled = open, onBack = onDismiss)
    }

    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val plain by AppSettings.disableBlendEffects.collectAsStateWithLifecycle()
    // Single unified Liquid Glass surface matching the floating menu panel below it.
    // The drop shadow is drawn on a separate sibling plate behind this card so HWUI never
    // bleeds a dark/gray rectangle through the translucent Light Theme glass.
    val plate = (if (dark) Color(0xFF141418) else Color(0xFFF6F6FA)).copy(
        alpha = if (reduceDynamicBlur) 0.88f else if (dark) 0.36f else 0.48f,
    )
    val internalSheen = remember(dark) {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (dark) 0.14f else 0.38f),
            0.35f to Color.White.copy(alpha = if (dark) 0.03f else 0.08f),
            1f to Color.White.copy(alpha = if (dark) 0.06f else 0.16f),
        )
    }
    val hairline = remember(dark) {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (dark) 0.34f else 0.86f),
            0.45f to (if (dark) Color.White else Color.Black).copy(alpha = if (dark) 0.10f else 0.08f),
            1f to Color.White.copy(alpha = if (dark) 0.20f else 0.56f),
        )
    }
    val menuHairline = if (dark) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.72f)
    // The scrim does less work when the blur is there to push the page back,
    // and more when it is the only thing doing it.
    val scrimColor = when {
        reduceDynamicBlur && dark -> Color.Black.copy(alpha = 0.56f)
        reduceDynamicBlur -> Color.Black.copy(alpha = 0.30f)
        dark -> Color.Black.copy(alpha = 0.24f)
        else -> Color.Black.copy(alpha = 0.08f)
    }
    val cardShape = remember { RoundedCornerShape(CARD_RADIUS).continuous() }
    val cardShadowShape = remember { RoundedCornerShape(CARD_RADIUS) }
    val platePadding = 8.dp
    // The picture's corners run parallel to the plate's.
    val pictureShape = RoundedCornerShape(CARD_RADIUS - platePadding)

    val insets = WindowInsets.safeDrawing
    var overlayOffset by remember { mutableStateOf(Offset.Zero) }

    Layout(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { overlayOffset = it.positionInWindow() }
            .then(if (inPlayerSheet) Modifier.containSheetGestures() else Modifier)
            // Once it is on its way out nothing on it answers any more — a
            // second tap on a row mid-exit would run its action twice.
            .then(if (open) Modifier else Modifier.pointerInput(Unit) { swallowAll() }),
        content = {
            // The page, pushed back. One alpha fades the whole of it rather
            // than a blur radius being animated per frame.
            val backdropAlpha = { progress.value.coerceIn(0f, 1f) }
            Spacer(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (reduceDynamicBlur) {
                            Modifier
                        } else {
                            Modifier.optimizedHazeEffect(
                                state = hazeState,
                                style = HazeMaterials.ultraThin(MaterialTheme.colorScheme.background),
                            ) {
                                alpha = backdropAlpha()
                            }
                        },
                    )
                    .graphicsLayer { alpha = backdropAlpha() }
                    .background(scrimColor)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = open,
                        onClick = onDismiss,
                    ),
            )
            // Separate outer shadow plate so HWUI never renders a grey shadow fill
            // underneath the translucent Light Theme preview card.
            if (reduceMotion) {
                Spacer(Modifier)
            } else {
                Box(Modifier.iosMenuShadow(cardShadowShape))
            }
            // The held item on one seamless Liquid Glass plate (transparent metadata container).
            Box(
                Modifier
                    .pointerInput(Unit) {}
                    .clip(cardShape)
                    .background(plate)
                    .background(internalSheen)
                    .border(0.85.dp, hairline, cardShape)
                    .then(
                        if (onPreviewClick != null) {
                            Modifier.clickable(enabled = open) { onPreviewClick(menuItem) }
                        } else {
                            Modifier
                        },
                    )
                    .padding(platePadding),
            ) {
                val renderPreview = if (requested != null) preview else lastPreview
                if (renderPreview != null) {
                    Box(Modifier.fillMaxSize().background(Color.Transparent)) {
                        renderPreview(menuItem)
                    }
                } else heldItem.image?.let { image ->
                    Image(
                        bitmap = image,
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize().clip(pictureShape),
                    )
                }
            }
            Column(
                Modifier
                    // Taps between rows land on the menu, not the scrim under it.
                    .pointerInput(Unit) {}
                    // The same frosted plate the held item sits on, so the
                    // item and its menu read as one thing lifted off the page.
                    .iosMenuPanel(fillOverride = plate, rimOverride = menuHairline)
                    .padding(vertical = 8.dp),
            ) {
                // Added onto the plate, on a dark one only: see [IosMenuPopover].
                Column(Modifier.additiveChrome(dark && !plain)) {
                    actions(menuItem)
                }
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val margin = 12.dp.roundToPx()
        val gap = 10.dp.roundToPx()
        val pad = platePadding.roundToPx()
        val top = insets.getTop(this) + 8.dp.roundToPx()
        val bottom = height - insets.getBottom(this) - 8.dp.roundToPx()

        val backdrop = measurables[0].measure(Constraints.fixed(width, height))

        // The held item, in this layout's own coordinates.
        val itemBounds = heldItem.bounds.translate(-overlayOffset)
        val plateW = (itemBounds.width.roundToInt() + pad * 2).coerceAtLeast(1)
        val plateH = (itemBounds.height.roundToInt() + pad * 2).coerceAtLeast(1)
        val shadowPlate = measurables[1].measure(Constraints.fixed(plateW, plateH))
        val card = measurables[2].measure(Constraints.fixed(plateW, plateH))
        val liftScale = ((width - margin * 2f) / plateW).coerceAtMost(1f)
        val visualW = plateW * liftScale
        val visualH = plateH * liftScale

        val menuWidth = (width - margin * 2).coerceAtMost(IosMenuWidth.roundToPx()).coerceAtLeast(0)
        val menuMaxHeight = (bottom - top - visualH.roundToInt() - gap).coerceAtLeast(0)
        val menu = measurables[3].measure(
            Constraints(minWidth = menuWidth, maxWidth = menuWidth, maxHeight = menuMaxHeight),
        )

        val visualLeft = (itemBounds.center.x - visualW / 2f)
            .coerceIn(margin.toFloat(), (width - margin - visualW).coerceAtLeast(margin.toFloat()))
        var visualTop = (itemBounds.center.y - visualH / 2f)
            .coerceIn(top.toFloat(), (bottom - visualH).coerceAtLeast(top.toFloat()))
        val menuBelow: Boolean
        when {
            visualTop + visualH + gap + menu.height <= bottom -> menuBelow = true
            visualTop - gap - menu.height >= top -> menuBelow = false
            else -> {
                menuBelow = true
                visualTop = (bottom - menu.height - gap - visualH).coerceAtLeast(top.toFloat())
            }
        }
        val visualCenterX = visualLeft + visualW / 2f
        val visualCenterY = visualTop + visualH / 2f

        val alignEnd = visualCenterX > width / 2f
        val menuX = (if (alignEnd) visualLeft + visualW - menuWidth else visualLeft).roundToInt()
            .coerceIn(margin, (width - margin - menuWidth).coerceAtLeast(margin))
        val menuY = if (menuBelow) {
            (visualTop + visualH + gap).roundToInt()
        } else {
            (visualTop - gap - menu.height).roundToInt()
        }

        val cardX = (visualCenterX - plateW / 2f).roundToInt()
        val cardY = (visualCenterY - plateH / 2f).roundToInt()
        val fromDx = itemBounds.center.x - visualCenterX
        val fromDy = itemBounds.center.y - visualCenterY

        val cardLayer: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit = {
            val p = progress.value
            if (reduceMotion) {
                scaleX = liftScale
                scaleY = liftScale
                alpha = p.coerceIn(0f, 1f)
            } else {
                val scale = lerp(1f, liftScale, p)
                scaleX = scale
                scaleY = scale
                translationX = lerp(fromDx, 0f, p)
                translationY = lerp(fromDy, 0f, p)
                alpha = (p * 3f).coerceIn(0f, 1f)
            }
        }

        layout(width, height) {
            backdrop.place(0, 0)
            shadowPlate.placeWithLayer(cardX, cardY, layerBlock = cardLayer)
            card.placeWithLayer(cardX, cardY, layerBlock = cardLayer)
            menu.placeWithLayer(menuX, menuY) {
                val p = progress.value
                alpha = ((p - 0.1f) / 0.9f).coerceIn(0f, 1f)
                if (!reduceMotion) {
                    transformOrigin = TransformOrigin(
                        pivotFractionX = if (alignEnd) 1f else 0f,
                        pivotFractionY = if (menuBelow) 0f else 1f,
                    )
                    val scale = lerp(0.55f, 1f, p)
                    scaleX = scale
                    scaleY = scale
                    translationX = lerp(fromDx, 0f, p)
                    translationY = lerp(fromDy, 0f, p)
                }
            }
        }
    }
}

/**
 * Clean, seamless Liquid Glass preview content for a held song.
 * Uses [Color.Transparent] behind the title & artist metadata so Light and Dark themes
 * render the entire floating card as one unified surface with no inner box artifact.
 */
@Composable
fun HeldSongPreview(song: Song, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val titleColor = if (dark) Color(0xFFF5F5F8) else Color(0xFF121216)
    val subtitleColor = titleColor.copy(alpha = if (dark) 0.68f else 0.62f)
    val artShape = RoundedCornerShape(10.dp)
    BoxWithConstraints(modifier.fillMaxSize().background(Color.Transparent)) {
        val isRow = maxWidth > maxHeight * 1.35f
        if (isRow) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxSize().background(Color.Transparent).padding(horizontal = 4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight(0.86f)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .thumbnailBorder(RoundedCornerShape(8.dp)),
                ) {
                    CoverPlaceholder(Icons.Rounded.MusicNote, Modifier.fillMaxSize())
                    song.thumbnailUrl?.takeIf(String::isNotBlank)?.let { url ->
                        AsyncImage(
                            model = url.artworkAt(ROW_ART_PX),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f).background(Color.Transparent)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = song.artist.ifBlank { stringResource(R.string.unknown_artist) },
                        style = MaterialTheme.typography.bodySmall,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().background(Color.Transparent),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(artShape)
                        .thumbnailBorder(artShape),
                ) {
                    CoverPlaceholder(Icons.Rounded.MusicNote, Modifier.fillMaxSize())
                    song.thumbnailUrl?.takeIf(String::isNotBlank)?.let { url ->
                        AsyncImage(
                            model = url.artworkAt(CARD_ART_PX),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Transparent)
                        .padding(horizontal = 2.dp),
                ) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = song.artist.ifBlank { stringResource(R.string.unknown_artist) },
                        style = MaterialTheme.typography.bodySmall,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Clean, seamless Liquid Glass preview content for a held album, artist, folder, or playlist.
 * Always keeps [Color.Transparent] behind the title & subtitle metadata block.
 */
@Composable
fun HeldBrowsePreview(target: BrowseTarget, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val titleColor = if (dark) Color(0xFFF5F5F8) else Color(0xFF121216)
    val subtitleColor = titleColor.copy(alpha = if (dark) 0.68f else 0.62f)
    val offlinePlaylist = remember(target.browseId) { OfflinePlaylists.get(target.browseId) }
    val countLabel = if (offlinePlaylist != null) {
        pluralStringResource(R.plurals.song_count_plural, offlinePlaylist.songs.size, offlinePlaylist.songs.size)
    } else if (target.subtitle.isNotBlank()) {
        target.subtitle
    } else if (target.songs.isNotEmpty()) {
        pluralStringResource(R.plurals.song_count_plural, target.songs.size, target.songs.size)
    } else {
        ""
    }
    val placeholderIcon = when {
        OfflinePlaylists.isLikedPage(target.browseId) -> Icons.Rounded.Favorite
        target.browseId != null && LocalGroups.isDirectory(target.browseId) -> Icons.Rounded.Folder
        target.type == BrowseType.PLAYLIST -> Icons.AutoMirrored.Rounded.QueueMusic
        target.type == BrowseType.ARTIST -> Icons.Rounded.Person
        else -> Icons.Rounded.Album
    }
    val artShape = RoundedCornerShape(10.dp)
    val artworkContent: @Composable (Int, Modifier) -> Unit = { px, artMod ->
        if (offlinePlaylist != null) {
            PlaylistCoverArtwork(playlist = offlinePlaylist, artPx = px, modifier = artMod)
        } else {
            val art = target.thumbnailUrl ?: target.songs.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl
            Box(artMod) {
                CoverPlaceholder(placeholderIcon, Modifier.fillMaxSize())
                if (!art.isNullOrBlank()) {
                    AsyncImage(
                        model = art.artworkAt(px),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    BoxWithConstraints(modifier.fillMaxSize().background(Color.Transparent)) {
        val isRow = maxWidth > maxHeight * 1.35f
        if (isRow) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxSize().background(Color.Transparent).padding(horizontal = 4.dp),
            ) {
                artworkContent(
                    ROW_ART_PX,
                    Modifier
                        .fillMaxHeight(0.86f)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .thumbnailBorder(RoundedCornerShape(8.dp)),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f).background(Color.Transparent)) {
                    Text(
                        text = target.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (countLabel.isNotBlank()) {
                        Text(
                            text = countLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = subtitleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().background(Color.Transparent),
            ) {
                artworkContent(
                    CARD_ART_PX,
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(artShape)
                        .thumbnailBorder(artShape),
                )
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Transparent)
                        .padding(horizontal = 2.dp),
                ) {
                    Text(
                        text = target.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (countLabel.isNotBlank()) {
                        Text(
                            text = countLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = subtitleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private val CARD_RADIUS = 20.dp

private suspend fun PointerInputScope.swallowAll() {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
}
