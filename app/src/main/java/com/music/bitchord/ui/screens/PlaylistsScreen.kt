package com.music.bitchord.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.OfflinePlaylist
import com.music.bitchord.data.model.CARD_ART_PX
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.settings.LibraryViewType
import com.music.bitchord.ui.components.CoverPlaceholder
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.PullToRefresh
import com.music.bitchord.ui.theme.AccentBrushSpec
import com.music.bitchord.ui.theme.LocalAccentBrushSpec
import com.music.bitchord.ui.theme.luminousGlassCardBorder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val PlaylistOuterCardShape = RoundedCornerShape(26.dp)
private val PlaylistCoverShape = RoundedCornerShape(22.dp)
private val PlaylistRowShape = RoundedCornerShape(22.dp)
private val PlaylistRowArtShape = RoundedCornerShape(16.dp)

/**
 * Modernized Liquid Glass Playlists screen:
 * - Soft generous corner radii across cards, covers, and action pills.
 * - Top & bottom luminous viewport edge masks softly tinted by the active Accent
 *   (including Pastel Rainbow).
 * - Cover editing moved cleanly to a long-press gesture directly on the cover art
 *   with tactile scale pulse, haptic feedback, and brief accent glow highlight
 *   (no legacy corner badge). Normal tap strictly opens the playlist.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistsScreen(
    playlists: List<OfflinePlaylist>,
    viewType: LibraryViewType,
    onViewTypeChange: (LibraryViewType) -> Unit,
    onCreatePlaylist: () -> Unit,
    onOpenPlaylist: (OfflinePlaylist) -> Unit,
    onPlaylistMenu: (OfflinePlaylist) -> Unit,
    onPlayPlaylist: (OfflinePlaylist) -> Unit,
    onEditCover: (OfflinePlaylist) -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    pullState: PullToRefreshState,
    listState: LazyListState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accent = LocalAccentBrushSpec.current

    PullToRefresh(
        refreshing = refreshing,
        onRefresh = onRefresh,
        state = pullState,
        modifier = modifier,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val columns = if (maxWidth >= 600.dp) 4 else 2
            val rows = remember(playlists, columns) { playlists.chunked(columns) }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = contentPadding,
            ) {
                item(key = "playlists-header") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = PAGE_GUTTER, end = 12.dp, top = 8.dp, bottom = 14.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.playlists),
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f),
                        )
                        val pillInk = if (accent.isRainbow) {
                            if (darkTheme) Color(0xFF14121A) else Color.White
                        } else {
                            MaterialTheme.colorScheme.onPrimary
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(percent = 50))
                                .background(accent.linearBrush())
                                .border(
                                    width = 0.75.dp,
                                    color = Color.White.copy(alpha = if (darkTheme) 0.30f else 0.50f),
                                    shape = RoundedCornerShape(percent = 50),
                                )
                                .clickable(onClick = onCreatePlaylist)
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = pillInk,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.new_playlist_short),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = pillInk,
                                maxLines = 1,
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        IconButton(
                            onClick = {
                                onViewTypeChange(
                                    if (viewType == LibraryViewType.LIST) LibraryViewType.GRID else LibraryViewType.LIST,
                                )
                            },
                        ) {
                            Icon(
                                imageVector = if (viewType == LibraryViewType.LIST) Icons.Rounded.GridView else Icons.AutoMirrored.Rounded.ViewList,
                                contentDescription = "Toggle layout",
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                }

                if (viewType == LibraryViewType.GRID) {
                    items(rows, key = { chunk -> "pl-grid:" + chunk.joinToString(",") { it.id } }) { chunk ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PAGE_GUTTER, vertical = 7.dp),
                        ) {
                            chunk.forEach { playlist ->
                                PlaylistGridCard(
                                    playlist = playlist,
                                    darkTheme = darkTheme,
                                    accent = accent,
                                    onClick = { onOpenPlaylist(playlist) },
                                    onMenuClick = { onPlaylistMenu(playlist) },
                                    onPlayClick = if (playlist.songs.isNotEmpty()) {
                                        { onPlayPlaylist(playlist) }
                                    } else {
                                        null
                                    },
                                    onEditCover = { onEditCover(playlist) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(columns - chunk.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    items(playlists, key = { "pl-row:${it.id}" }) { playlist ->
                        PlaylistListRow(
                            playlist = playlist,
                            darkTheme = darkTheme,
                            accent = accent,
                            onClick = { onOpenPlaylist(playlist) },
                            onMenuClick = { onPlaylistMenu(playlist) },
                            onEditCover = { onEditCover(playlist) },
                        )
                    }
                }

                if (playlists.size <= 1) {
                    item(key = "playlists-empty-hint") {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PAGE_GUTTER + 16.dp, vertical = 28.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.playlists_empty_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Subtle top and bottom glowing edge masks tinted softly by the active Accent
            // (including Pastel Rainbow) along the scroll viewport edges.
            PlaylistViewportGlowMasks(
                accent = accent,
                darkTheme = darkTheme,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Non-interactive luminous edge fades pinned to the top and bottom of the Playlists
 * scroll viewport. Uses offscreen horizontal-by-vertical gradient masking so Pastel Rainbow
 * glows softly along the full width while fading smoothly into the viewport.
 */
@Composable
private fun PlaylistViewportGlowMasks(
    accent: AccentBrushSpec,
    darkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    val peakAlpha = when {
        accent.isRainbow && darkTheme -> 0.22f
        accent.isRainbow -> 0.16f
        darkTheme -> 0.16f
        else -> 0.11f
    }
    Box(modifier) {
        // Top glowing edge mask
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(64.dp)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithCache {
                    val horizontal = accent.glowHorizontalBrush(peakAlpha)
                    val verticalFade = Brush.verticalGradient(
                        0f to Color.White,
                        0.45f to Color.White.copy(alpha = 0.35f),
                        1f to Color.Transparent,
                    )
                    onDrawBehind {
                        drawRect(brush = horizontal)
                        drawRect(brush = verticalFade, blendMode = BlendMode.DstIn)
                    }
                },
        )
        // Bottom glowing edge mask
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(78.dp)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithCache {
                    val horizontal = accent.glowHorizontalBrush(peakAlpha)
                    val verticalFade = Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.55f to Color.White.copy(alpha = 0.35f),
                        1f to Color.White,
                    )
                    onDrawBehind {
                        drawRect(brush = horizontal)
                        drawRect(brush = verticalFade, blendMode = BlendMode.DstIn)
                    }
                },
        )
    }
}

/**
 * Cover wrapper with long-press-to-edit gesture:
 * - Normal tap opens/plays the playlist with zero accidental cover edits.
 * - Long-press plays a subtle tactile spring scale pulse, haptic feedback, and a brief
 *   luminous accent glow highlight before launching the local image picker.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TactileCoverContainer(
    shape: Shape,
    accent: AccentBrushSpec,
    darkTheme: Boolean,
    onTap: () -> Unit,
    onLongPressEditCover: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    val glowAlpha = remember { Animatable(0f) }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(shape)
            .combinedClickable(
                onClick = onTap,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    scope.launch {
                        // Tactile scale pulse + brief accent glow highlight before opening picker.
                        launch {
                            scale.animateTo(0.94f, tween(90))
                            scale.animateTo(1.03f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium))
                            scale.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow))
                        }
                        launch {
                            glowAlpha.animateTo(0.55f, tween(110))
                            glowAlpha.animateTo(0f, tween(220))
                        }
                        delay(130)
                        onLongPressEditCover()
                    }
                },
            )
            .luminousGlassCardBorder(shape = shape, darkTheme = darkTheme, accent = accent),
    ) {
        content()
        if (glowAlpha.value > 0.01f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(accent.glowHorizontalBrush(glowAlpha.value))
                    .border(2.dp, accent.linearBrush(glowAlpha.value), shape),
            )
        }
    }
}

@Composable
private fun PlaylistGridCard(
    playlist: OfflinePlaylist,
    darkTheme: Boolean,
    accent: AccentBrushSpec,
    onClick: () -> Unit,
    onMenuClick: () -> Unit,
    onPlayClick: (() -> Unit)?,
    onEditCover: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val countLabel = pluralStringResource(R.plurals.song_count_plural, playlist.songs.size, playlist.songs.size)
    val cardFill = if (darkTheme) {
        Color.White.copy(alpha = 0.06f)
    } else {
        Color.White.copy(alpha = 0.72f)
    }

    Column(
        modifier = modifier
            .clip(PlaylistOuterCardShape)
            .background(cardFill)
            .luminousGlassCardBorder(shape = PlaylistOuterCardShape, darkTheme = darkTheme, accent = accent)
            .clickable(onClick = onClick)
            .padding(10.dp),
    ) {
        TactileCoverContainer(
            shape = PlaylistCoverShape,
            accent = accent,
            darkTheme = darkTheme,
            onTap = onClick,
            onLongPressEditCover = onEditCover,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        ) {
            PlaylistCoverArtwork(
                playlist = playlist,
                artPx = CARD_ART_PX,
                modifier = Modifier.fillMaxSize(),
            )
            // Quick play button when the playlist has tracks (no legacy corner edit badge).
            if (onPlayClick != null) {
                val playInk = if (accent.isRainbow) {
                    if (darkTheme) Color(0xFF14121A) else Color.White
                } else {
                    MaterialTheme.colorScheme.onPrimary
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(accent.linearBrush())
                        .border(0.75.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                        .clickable(onClick = onPlayClick),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.play),
                        tint = playInk,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = countLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onMenuClick,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun PlaylistListRow(
    playlist: OfflinePlaylist,
    darkTheme: Boolean,
    accent: AccentBrushSpec,
    onClick: () -> Unit,
    onMenuClick: () -> Unit,
    onEditCover: () -> Unit,
) {
    val countLabel = pluralStringResource(R.plurals.song_count_plural, playlist.songs.size, playlist.songs.size)
    val rowFill = if (darkTheme) {
        Color.White.copy(alpha = 0.055f)
    } else {
        Color.White.copy(alpha = 0.72f)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER, vertical = 5.dp)
            .clip(PlaylistRowShape)
            .background(rowFill)
            .luminousGlassCardBorder(shape = PlaylistRowShape, darkTheme = darkTheme, accent = accent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        TactileCoverContainer(
            shape = PlaylistRowArtShape,
            accent = accent,
            darkTheme = darkTheme,
            onTap = onClick,
            onLongPressEditCover = onEditCover,
            modifier = Modifier.size(60.dp),
        ) {
            PlaylistCoverArtwork(
                playlist = playlist,
                artPx = ROW_ART_PX,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = countLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onMenuClick) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "More options",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * Renders a playlist's cover art with clean priority:
 * 1. User-picked custom cover ([OfflinePlaylist.coverUri])
 * 2. Liked Songs signature gradient heart tile
 * 3. 2×2 artwork collage when at least 4 distinct track artworks exist
 * 4. First track's embedded artwork
 * 5. Clean music-list placeholder
 */
@Composable
fun PlaylistCoverArtwork(
    playlist: OfflinePlaylist,
    artPx: Int,
    modifier: Modifier = Modifier,
) {
    val customCover = playlist.coverUri
    if (!customCover.isNullOrBlank()) {
        Box(modifier) {
            CoverPlaceholder(
                icon = if (playlist.isLiked) Icons.Rounded.Favorite else Icons.AutoMirrored.Rounded.QueueMusic,
                modifier = Modifier.fillMaxSize(),
            )
            AsyncImage(
                model = customCover.artworkAt(artPx),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }

    if (playlist.isLiked) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier.background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFFA2D48),
                        Color(0xFF8B5CF6),
                    ),
                ),
            ),
        ) {
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.fillMaxSize(0.42f),
            )
        }
        return
    }

    val distinctArts = remember(playlist.songs) {
        playlist.songs.mapNotNull { it.thumbnailUrl?.takeIf(String::isNotBlank) }.distinct().take(4)
    }

    when {
        distinctArts.size >= 4 -> {
            Column(modifier) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    CollageTile(distinctArts[0], artPx / 2, Modifier.weight(1f).fillMaxHeight())
                    CollageTile(distinctArts[1], artPx / 2, Modifier.weight(1f).fillMaxHeight())
                }
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    CollageTile(distinctArts[2], artPx / 2, Modifier.weight(1f).fillMaxHeight())
                    CollageTile(distinctArts[3], artPx / 2, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
        distinctArts.isNotEmpty() -> {
            Box(modifier) {
                CoverPlaceholder(Icons.AutoMirrored.Rounded.QueueMusic, Modifier.fillMaxSize())
                AsyncImage(
                    model = distinctArts.first().artworkAt(artPx),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        else -> {
            CoverPlaceholder(Icons.AutoMirrored.Rounded.QueueMusic, modifier)
        }
    }
}

@Composable
private fun CollageTile(url: String, px: Int, modifier: Modifier) {
    AsyncImage(
        model = url.artworkAt(px.coerceAtLeast(128)),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}
