package com.music.bitchord.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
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
import com.music.bitchord.ui.components.LIBRARY_GRID_SPACING
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.PullToRefresh
import com.music.bitchord.ui.components.longPressMenuClickable
import com.music.bitchord.ui.components.thumbnailBorder
import com.music.bitchord.ui.theme.AccentBrushSpec
import com.music.bitchord.ui.theme.LocalAccentBrushSpec

// Matched 1:1 with Library's AlbumGridCard / AlbumRow in LocalFolder.kt.
private val PlaylistCardShape = RoundedCornerShape(12.dp)
private val PlaylistRowArtShape = RoundedCornerShape(8.dp)

/**
 * Playlists screen matching the exact 2-column Library grid layout:
 * - Full-column-width square covers with Library's rounded-square proportions (12.dp).
 * - Clean title and song count directly beneath the cover art on a transparent container.
 * - No outer bordered card box, no extra inner padding, no 3-dots overflow button, and
 *   no corner "change cover" badge. All playlist actions (change cover, rename, delete,
 *   play, shuffle, queue) open cleanly via long-press on the playlist cover or row.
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
                            horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PAGE_GUTTER)
                                .padding(bottom = 16.dp),
                        ) {
                            chunk.forEach { playlist ->
                                PlaylistGridCard(
                                    playlist = playlist,
                                    onClick = { onOpenPlaylist(playlist) },
                                    onLongPress = { onPlaylistMenu(playlist) },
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
                            onClick = { onOpenPlaylist(playlist) },
                            onLongPress = { onPlaylistMenu(playlist) },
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistGridCard(
    playlist: OfflinePlaylist,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val countLabel = pluralStringResource(R.plurals.song_count_plural, playlist.songs.size, playlist.songs.size)

    Column(
        modifier = modifier
            .clip(PlaylistCardShape)
            .longPressMenuClickable(onClick = onClick, onLongClick = onLongPress)
            .padding(4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(PlaylistCardShape)
                .thumbnailBorder(PlaylistCardShape),
        ) {
            PlaylistCoverArtwork(
                playlist = playlist,
                artPx = CARD_ART_PX,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.height(8.dp))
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
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistListRow(
    playlist: OfflinePlaylist,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    val countLabel = pluralStringResource(R.plurals.song_count_plural, playlist.songs.size, playlist.songs.size)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .longPressMenuClickable(
                onClick = onClick,
                onLongClick = onLongPress,
                liftPadding = PaddingValues(horizontal = PAGE_GUTTER),
            )
            .padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(PlaylistRowArtShape)
                .thumbnailBorder(PlaylistRowArtShape),
        ) {
            PlaylistCoverArtwork(
                playlist = playlist,
                artPx = ROW_ART_PX,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = countLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
