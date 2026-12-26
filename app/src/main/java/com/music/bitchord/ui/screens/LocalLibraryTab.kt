package com.music.bitchord.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.data.LocalGroup
import com.music.bitchord.data.matchesSearch
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.settings.LibraryViewType
import com.music.bitchord.data.settings.LocalMusicSort
import com.music.bitchord.data.sortedForLibrary
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.PullToRefresh
import com.music.bitchord.ui.components.SearchField
import com.music.bitchord.ui.components.songListSkeleton
import com.music.bitchord.ui.theme.rememberArtworkPalette

/**
 * Full offline local library management directly on the Library tab:
 * Songs, Albums, Artists, Folders, local Playlists (with New Playlist),
 * Play / Shuffle, sorting options, List/Grid toggle, instant filter,
 * swipe-to-queue, and full Play Next / Add to Queue / Add to Playlist actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalLibraryTabScreen(
    songsState: UiState<List<Song>>,
    folderState: LocalFolderState,
    sort: LocalMusicSort,
    onSortChange: (LocalMusicSort) -> Unit,
    viewType: LibraryViewType,
    onViewTypeChange: (LibraryViewType) -> Unit,
    playlists: List<LocalGroup>,
    onCreatePlaylist: () -> Unit,
    onOpenGroup: (LocalGroup) -> Unit,
    onGroupLongPress: (LocalGroup) -> Unit,
    currentSong: Song?,
    isPlaying: Boolean,
    onSongClick: (List<Song>, Int) -> Unit,
    onSongLongPress: (Song) -> Unit,
    onSongSwipe: (Song) -> Unit,
    onPlayAll: (List<Song>) -> Unit,
    onShuffleAll: (List<Song>) -> Unit,
    replay: @Composable () -> Unit,
    onRetry: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    pullState: PullToRefreshState,
    listState: LazyListState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    var filterQuery by rememberSaveable { mutableStateOf("") }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val palette = rememberArtworkPalette(imageUrl = null)
    val rawSongs = (songsState as? UiState.Success)?.data.orEmpty()
    val sortedSongs = remember(rawSongs, sort) { rawSongs.sortedForLibrary(sort) }
    val filteredSongs = remember(sortedSongs, filterQuery) {
        val term = filterQuery.trim()
        if (term.isEmpty()) sortedSongs else sortedSongs.filter { it.matchesSearch(term) }
    }

    if (folderState.tab == LocalFolderTab.PLAYLISTS) {
        folderState.tab = LocalFolderTab.SONGS
    }

    val folder = remember(folderState, sort, viewType, playlists, onOpenGroup, onGroupLongPress, onCreatePlaylist) {
        LocalFolder(
            state = folderState,
            sort = sort,
            viewType = viewType,
            onOpenGroup = onOpenGroup,
            onGroupLongPress = onGroupLongPress,
            tabs = listOf(
                LocalFolderTab.SONGS,
                LocalFolderTab.ALBUMS,
                LocalFolderTab.ARTISTS,
                LocalFolderTab.FOLDERS,
            ),
            playlists = playlists,
            onCreatePlaylist = onCreatePlaylist,
        )
    }

    val groups = rememberLocalFolderGroups(
        browseId = "local:all",
        folder = folder,
        tab = folderState.tab,
        songs = rawSongs,
        query = filterQuery.trim(),
    )

    PullToRefresh(
        refreshing = refreshing,
        onRefresh = onRefresh,
        state = pullState,
        modifier = modifier,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val columns = if (maxWidth >= 600.dp) 4 else 2
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = contentPadding,
            ) {
                item(key = "library-header") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = PAGE_GUTTER, end = 12.dp, top = 8.dp, bottom = 6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.library),
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f),
                        )
                        Box {
                            IconButton(onClick = { sortMenuExpanded = true }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Sort,
                                    contentDescription = "Sort library",
                                    tint = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                            DropdownMenu(
                                expanded = sortMenuExpanded,
                                onDismissRequest = { sortMenuExpanded = false },
                            ) {
                                LocalMusicSort.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = option.localizedLabel(),
                                                fontWeight = if (option == sort) FontWeight.Bold else FontWeight.Normal,
                                                color = if (option == sort) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                            )
                                        },
                                        onClick = {
                                            onSortChange(option)
                                            sortMenuExpanded = false
                                        },
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = {
                                onViewTypeChange(
                                    if (viewType == LibraryViewType.LIST) LibraryViewType.GRID else LibraryViewType.LIST,
                                )
                            },
                        ) {
                            Icon(
                                imageVector = if (viewType == LibraryViewType.LIST) Icons.Rounded.GridView else Icons.Rounded.ViewList,
                                contentDescription = "Toggle layout",
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                }

                item(key = "library-replay") { replay() }

                when (songsState) {
                    UiState.Loading -> songListSkeleton(keyPrefix = "skeleton:local-library")
                    is UiState.Error -> item(key = "library-error") {
                        MessageState(
                            message = songsState.message,
                            actionLabel = stringResource(R.string.retry),
                            onAction = onRetry,
                        )
                    }
                    is UiState.Success -> {
                        if (rawSongs.isNotEmpty()) {
                            item(key = "library-actions") {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
                                ) {
                                    LibraryActionPill(
                                        icon = Icons.Rounded.PlayArrow,
                                        label = stringResource(R.string.play),
                                        primary = true,
                                        onClick = { onPlayAll(filteredSongs.ifEmpty { sortedSongs }) },
                                        modifier = Modifier.weight(1f),
                                    )
                                    LibraryActionPill(
                                        icon = Icons.Rounded.Shuffle,
                                        label = stringResource(R.string.shuffle),
                                        primary = false,
                                        onClick = { onShuffleAll(filteredSongs.ifEmpty { sortedSongs }) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            item(key = "library-filter") {
                                SearchField(
                                    query = filterQuery,
                                    onQueryChange = { filterQuery = it },
                                    onSubmit = {},
                                    placeholder = "Filter library (${rawSongs.size} songs)",
                                    modifier = Modifier.padding(
                                        start = PAGE_GUTTER,
                                        end = PAGE_GUTTER,
                                        top = 4.dp,
                                        bottom = 10.dp,
                                    ),
                                )
                            }
                        }

                        localFolderItems(
                            folder = folder,
                            state = folderState,
                            songs = filteredSongs,
                            groups = groups,
                            query = filterQuery.trim(),
                            columns = columns,
                            palette = palette,
                            currentSong = currentSong,
                            isPlaying = isPlaying,
                            onSongClick = onSongClick,
                            onSongLongPress = onSongLongPress,
                            onSongSwipe = onSongSwipe,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (primary) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = if (primary) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
