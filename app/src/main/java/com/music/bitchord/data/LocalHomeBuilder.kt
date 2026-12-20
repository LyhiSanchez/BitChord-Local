package com.music.bitchord.data

import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.HomeChip
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.MoodGenre
import com.music.bitchord.data.model.MoodGenreSection
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.ShelfLayout
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.TopPick
import com.music.bitchord.data.model.TopPickKind
import com.music.bitchord.data.settings.LocalMusicSort
import java.util.Locale

/**
 * Pure offline builder that feeds BitChord's existing Home, Top Picks,
 * Explore, and Search layouts from locally scanned device audio files.
 */
object LocalHomeBuilder {

    const val CHIP_ALL = "local:chip:all"
    const val CHIP_RECENTLY_ADDED = "local:chip:recently_added"
    const val CHIP_MOST_PLAYED = "local:chip:most_played"
    const val CHIP_GENRE_PREFIX = "local:chip:genre:"
    const val CHIP_FOLDER_PREFIX = "local:chip:folder:"

    const val MIX_SHUFFLE_ALL = "local:mix:shuffle_all"
    const val MIX_MOST_PLAYED = "local:mix:most_played"
    const val MIX_RECENTLY_ADDED = "local:mix:recently_added"

    const val FOLDER_ID = "local:all"

    /**
     * Local filter chips across the top of Home:
     * "All", "Recently Added", "Most Played", followed by top metadata genres
     * and (if few genres exist) top device folders.
     */
    fun chips(songs: List<Song>): List<HomeChip> {
        if (songs.isEmpty()) return emptyList()
        val out = mutableListOf(
            HomeChip(title = "All", params = CHIP_ALL),
            HomeChip(title = "Recently Added", params = CHIP_RECENTLY_ADDED),
            HomeChip(title = "Most Played", params = CHIP_MOST_PLAYED),
        )
        val genres = LocalGroups.genresOf(FOLDER_ID, songs).take(8)
        genres.forEach { genre ->
            out += HomeChip(title = genre.title, params = "$CHIP_GENRE_PREFIX${genre.title}")
        }
        if (genres.size < 4) {
            val existingNames = out.mapTo(HashSet()) { it.title.lowercase(Locale.ROOT) }
            LocalGroups.foldersOf(FOLDER_ID, songs)
                .sortedByDescending { it.songs.size }
                .filter { it.title.lowercase(Locale.ROOT) !in existingNames }
                .take(4)
                .forEach { folder ->
                    out += HomeChip(
                        title = folder.title,
                        params = "$CHIP_FOLDER_PREFIX${folder.browseId}",
                    )
                }
        }
        return out
    }

    /**
     * Large 3:4 portrait cards for Home's "Top Picks for You" carousel,
     * powered by local albums, most-played albums, liked songs, and a local
     * library mix using embedded album artwork.
     */
    fun topPicks(
        songs: List<Song>,
        recents: List<Song>,
        mostPlayed: List<Song>,
        likedSongs: List<Song>,
        playCounts: Map<String, Int>,
        likedCoverUri: String? = null,
    ): List<TopPick> {
        if (songs.isEmpty()) return emptyList()
        val picks = mutableListOf<TopPick>()
        val usedBrowseIds = HashSet<String>()

        val albums = LocalGroups.albumsOf(FOLDER_ID, songs, emptyList())
        val albumPlayScores = albums.associateWith { album ->
            album.songs.sumOf { playCounts[it.localUri ?: it.videoId] ?: 0 }
        }

        // 1. Most played local album (if the user has listening history).
        val topPlayedAlbum = albums
            .filter { (albumPlayScores[it] ?: 0) > 0 }
            .maxByOrNull { albumPlayScores[it] ?: 0 }
        if (topPlayedAlbum != null && usedBrowseIds.add(topPlayedAlbum.browseId)) {
            picks += topPlayedAlbum.toTopPick(eyebrow = "MOST PLAYED ALBUM")
        }

        // 2. Liked local songs playlist pick (if the user has liked tracks).
        if (likedSongs.isNotEmpty()) {
            val likedBrowseId = OfflinePlaylists.PREFIX + OfflinePlaylists.LIKED_ID
            if (usedBrowseIds.add(likedBrowseId)) {
                picks += TopPick(
                    kind = TopPickKind.LATEST_RELEASE,
                    title = "Liked Songs",
                    subtitle = "${likedSongs.size} local tracks",
                    artistName = "Favorites",
                    images = listOfNotNull(likedCoverUri ?: likedSongs.firstNotNullOfOrNull { it.thumbnailUrl }),
                    browseId = likedBrowseId,
                    eyebrow = "YOUR FAVORITES",
                )
            }
        }

        // 3. Recently added local album.
        val newestAlbum = albums
            .filterNot { it.browseId in usedBrowseIds }
            .maxByOrNull { album -> album.songs.maxOfOrNull { it.localDateAddedSeconds ?: 0L } ?: 0L }
        if (newestAlbum != null && usedBrowseIds.add(newestAlbum.browseId)) {
            picks += newestAlbum.toTopPick(eyebrow = "RECENTLY ADDED")
        }

        // 4. Local library shuffle mix card (keeps the signature animated station card).
        picks += TopPick(
            kind = TopPickKind.PERSONAL_STATION,
            title = "Local Library Mix",
            subtitle = "${songs.size} tracks on device",
            browseId = MIX_SHUFFLE_ALL,
            eyebrow = "MADE FROM YOUR LIBRARY",
        )

        // 5. Additional local albums (prioritizing ones with artwork, rotated deterministically by hour).
        val remainingAlbums = albums.filterNot { it.browseId in usedBrowseIds }
        val withArt = remainingAlbums.filter { !it.thumbnailUrl.isNullOrBlank() }
        val pool = if (withArt.size >= 4) withArt else remainingAlbums
        val hourSeed = (System.currentTimeMillis() / 3_600_000L).toInt()
        val rotated = if (pool.isNotEmpty()) {
            val shift = (hourSeed and Int.MAX_VALUE) % pool.size
            pool.drop(shift) + pool.take(shift)
        } else {
            emptyList()
        }
        rotated.take(4).forEach { album ->
            if (usedBrowseIds.add(album.browseId)) {
                picks += album.toTopPick(eyebrow = "FROM YOUR LIBRARY")
            }
        }

        // Fallback when tracks have no album tags at all: promote most-played or recent folders/tracks.
        if (picks.size < 3) {
            val folders = LocalGroups.foldersOf(FOLDER_ID, songs)
            folders.take(4).forEach { folder ->
                if (usedBrowseIds.add(folder.browseId)) {
                    picks += TopPick(
                        kind = TopPickKind.LATEST_RELEASE,
                        title = folder.title,
                        subtitle = "${folder.songs.size} tracks",
                        artistName = folder.subtitle.ifBlank { "Folder" },
                        images = listOfNotNull(folder.thumbnailUrl),
                        browseId = folder.browseId,
                        eyebrow = "LOCAL FOLDER",
                    )
                }
            }
        }

        return picks.take(8)
    }

    /**
     * Full Home feed shelves for the "All" view:
     * - "Recents" (4-row track columns, matching BitChord's exact Home design)
     * - "Most Played" (when history exists)
     * - "Recently Added"
     * - "Albums in Your Library"
     * - "Folders"
     */
    fun homeShelves(
        songs: List<Song>,
        recents: List<Song>,
        mostPlayed: List<Song>,
    ): List<HomeShelf> {
        if (songs.isEmpty()) return emptyList()
        val byUri = songs.associateBy { it.localUri ?: it.videoId }
        val shelves = mutableListOf<HomeShelf>()

        // Keep only recents that still exist on device, enriched with fresh metadata.
        val validRecents = recents.mapNotNull { byUri[it.localUri ?: it.videoId] }
        val recentlyAdded = songs.sortedForLibrary(LocalMusicSort.DATE_ADDED)

        // 1. "Recents" section (recently played, falling back to recently added if no plays yet).
        val recentsItems = (if (validRecents.isNotEmpty()) validRecents else recentlyAdded)
            .take(16)
            .map { it.toShelfItem() }
        if (recentsItems.isNotEmpty()) {
            shelves += HomeShelf(
                title = "Recents",
                items = recentsItems,
                layout = ShelfLayout.LIST,
            )
        }

        // 2. "Most Played" section (when play history exists).
        val validMostPlayed = mostPlayed.mapNotNull { byUri[it.localUri ?: it.videoId] }.take(16)
        if (validMostPlayed.isNotEmpty()) {
            shelves += HomeShelf(
                title = "Most Played",
                items = validMostPlayed.map { it.toShelfItem() },
                layout = ShelfLayout.LIST,
            )
        }

        // 3. "Recently Added" section (always shown if recents came from play history, or as cards).
        val recentAddedShelfItems = recentlyAdded.take(16).map { it.toShelfItem() }
        if (validRecents.isNotEmpty() && recentAddedShelfItems.isNotEmpty()) {
            shelves += HomeShelf(
                title = "Recently Added",
                items = recentAddedShelfItems,
                layout = ShelfLayout.LIST,
            )
        }

        // 4. Local Albums carousel.
        val albums = LocalGroups.albumsOf(FOLDER_ID, songs, emptyList())
        if (albums.isNotEmpty()) {
            shelves += HomeShelf(
                title = "Albums",
                items = albums.take(20).map { it.toShelfItem() },
                layout = ShelfLayout.CARDS,
            )
        }

        // 5. Local Folders carousel.
        val folders = LocalGroups.foldersOf(FOLDER_ID, songs)
        if (folders.isNotEmpty()) {
            shelves += HomeShelf(
                title = "Folders",
                items = folders.take(20).map { it.toShelfItem() },
                layout = ShelfLayout.CARDS,
            )
        }

        return shelves
    }

    /**
     * Shelves shown when one of the top local filter chips is selected.
     */
    fun chipShelves(
        chip: HomeChip,
        songs: List<Song>,
        recents: List<Song>,
        mostPlayed: List<Song>,
    ): List<HomeShelf> {
        if (songs.isEmpty()) return emptyList()
        val byUri = songs.associateBy { it.localUri ?: it.videoId }
        return when {
            chip.params == CHIP_ALL -> homeShelves(songs, recents, mostPlayed)
            chip.params == CHIP_RECENTLY_ADDED -> {
                val sorted = songs.sortedForLibrary(LocalMusicSort.DATE_ADDED)
                val albums = LocalGroups.albumsOf(FOLDER_ID, sorted, emptyList())
                    .sortedByDescending { a -> a.songs.maxOfOrNull { it.localDateAddedSeconds ?: 0L } ?: 0L }
                buildList {
                    if (sorted.isNotEmpty()) {
                        add(HomeShelf("Recently Added Tracks", sorted.take(40).map { it.toShelfItem() }, layout = ShelfLayout.LIST))
                    }
                    if (albums.isNotEmpty()) {
                        add(HomeShelf("Recent Albums", albums.take(20).map { it.toShelfItem() }, layout = ShelfLayout.CARDS))
                    }
                }
            }
            chip.params == CHIP_MOST_PLAYED -> {
                val ranked = mostPlayed.mapNotNull { byUri[it.localUri ?: it.videoId] }
                val fallback = if (ranked.isNotEmpty()) ranked else recents.mapNotNull { byUri[it.localUri ?: it.videoId] }
                val tracks = if (fallback.isNotEmpty()) fallback else songs.take(20)
                val albums = LocalGroups.albumsOf(FOLDER_ID, tracks, emptyList())
                buildList {
                    if (tracks.isNotEmpty()) {
                        add(HomeShelf("Most Played", tracks.take(40).map { it.toShelfItem() }, layout = ShelfLayout.LIST))
                    }
                    if (albums.isNotEmpty()) {
                        add(HomeShelf("Top Albums", albums.take(20).map { it.toShelfItem() }, layout = ShelfLayout.CARDS))
                    }
                }
            }
            chip.params.startsWith(CHIP_GENRE_PREFIX) -> {
                val genreName = chip.params.removePrefix(CHIP_GENRE_PREFIX)
                val filtered = songs.filter { it.genre.equals(genreName, ignoreCase = true) }
                val albums = LocalGroups.albumsOf(FOLDER_ID, filtered, emptyList())
                buildList {
                    if (filtered.isNotEmpty()) {
                        add(HomeShelf(genreName, filtered.map { it.toShelfItem() }, layout = ShelfLayout.LIST))
                    }
                    if (albums.isNotEmpty()) {
                        add(HomeShelf("$genreName Albums", albums.map { it.toShelfItem() }, layout = ShelfLayout.CARDS))
                    }
                }
            }
            chip.params.startsWith(CHIP_FOLDER_PREFIX) -> {
                val folderBrowseId = chip.params.removePrefix(CHIP_FOLDER_PREFIX)
                val filtered = LocalGroups.songsOf(folderBrowseId, songs)
                val albums = LocalGroups.albumsOf(FOLDER_ID, filtered, emptyList())
                buildList {
                    if (filtered.isNotEmpty()) {
                        add(HomeShelf(chip.title, filtered.map { it.toShelfItem() }, layout = ShelfLayout.LIST))
                    }
                    if (albums.isNotEmpty()) {
                        add(HomeShelf("Albums in ${chip.title}", albums.map { it.toShelfItem() }, layout = ShelfLayout.CARDS))
                    }
                }
            }
            else -> homeShelves(songs, recents, mostPlayed)
        }
    }

    /**
     * Explore tab sections built purely from local music:
     * Genres, Folders, and Albums rendered in ExploreScreen's duotone card grid.
     */
    fun exploreSections(songs: List<Song>): List<MoodGenreSection> {
        if (songs.isEmpty()) return emptyList()
        val sections = mutableListOf<MoodGenreSection>()

        val genres = LocalGroups.genresOf(FOLDER_ID, songs)
        if (genres.isNotEmpty()) {
            sections += MoodGenreSection(
                title = "Genres",
                items = genres.map { group ->
                    MoodGenre(
                        title = group.title,
                        browseId = group.browseId,
                        params = "local:explore:genre",
                        thumbnailUrl = group.thumbnailUrl,
                    )
                },
            )
        }

        val folders = LocalGroups.foldersOf(FOLDER_ID, songs)
        if (folders.isNotEmpty()) {
            sections += MoodGenreSection(
                title = "Folders",
                items = folders.map { group ->
                    MoodGenre(
                        title = group.title,
                        browseId = group.browseId,
                        params = "local:explore:folder",
                        thumbnailUrl = group.thumbnailUrl,
                    )
                },
            )
        }

        val albums = LocalGroups.albumsOf(FOLDER_ID, songs, emptyList())
        if (albums.isNotEmpty()) {
            sections += MoodGenreSection(
                title = "Albums",
                items = albums.map { group ->
                    MoodGenre(
                        title = group.title,
                        browseId = group.browseId,
                        params = "local:explore:album",
                        thumbnailUrl = group.thumbnailUrl,
                    )
                },
            )
        }

        return sections
    }

    /**
     * Instant offline search across local tracks, albums, artists, and folders.
     */
    fun searchLocal(
        query: String,
        filter: SearchFilter,
        songs: List<Song>,
    ): List<SearchResult> {
        val term = query.trim()
        if (term.isEmpty() || songs.isEmpty()) return emptyList()

        val matchedSongs = songs.filter { it.matchesSearch(term) }
        val matchedAlbums = LocalGroups.albumsOf(FOLDER_ID, songs, emptyList()).filter {
            it.title.contains(term, ignoreCase = true) || it.subtitle.contains(term, ignoreCase = true)
        }
        val matchedArtists = LocalGroups.artistsOf(FOLDER_ID, songs).filter {
            it.title.contains(term, ignoreCase = true)
        }
        val matchedFolders = LocalGroups.foldersOf(FOLDER_ID, songs).filter {
            it.title.contains(term, ignoreCase = true) || it.subtitle.contains(term, ignoreCase = true)
        }

        return when (filter) {
            SearchFilter.SONGS -> matchedSongs.map { SearchResult.Track(it) }
            SearchFilter.ALBUMS -> matchedAlbums.map { SearchResult.Browse(it.toBrowseItem(BrowseType.ALBUM)) }
            SearchFilter.ARTISTS -> matchedArtists.map { SearchResult.Browse(it.toBrowseItem(BrowseType.ARTIST)) }
            SearchFilter.FOLDERS -> matchedFolders.map { SearchResult.Browse(it.toBrowseItem(BrowseType.PLAYLIST)) }
            else -> buildList {
                if (matchedSongs.isNotEmpty()) {
                    add(SearchResult.TopTrack(matchedSongs.first()))
                    matchedSongs.drop(1).take(25).forEach { add(SearchResult.Track(it)) }
                }
                matchedAlbums.take(12).forEach { add(SearchResult.Browse(it.toBrowseItem(BrowseType.ALBUM))) }
                matchedArtists.take(12).forEach { add(SearchResult.Browse(it.toBrowseItem(BrowseType.ARTIST))) }
                matchedFolders.take(12).forEach { add(SearchResult.Browse(it.toBrowseItem(BrowseType.PLAYLIST))) }
            }
        }
    }

    private fun LocalGroup.toTopPick(eyebrow: String): TopPick = TopPick(
        kind = TopPickKind.LATEST_RELEASE,
        title = title,
        subtitle = if (songs.size == 1) "1 track" else "${songs.size} tracks",
        artistName = subtitle.ifBlank { title },
        images = listOfNotNull(thumbnailUrl),
        browseId = browseId,
        eyebrow = eyebrow,
    )

    private fun Song.toShelfItem(): ShelfItem = ShelfItem(
        title = title,
        subtitle = artist,
        thumbnailUrl = thumbnailUrl,
        videoId = localUri ?: videoId,
        browseId = null,
    )

    private fun LocalGroup.toShelfItem(): ShelfItem = ShelfItem(
        title = title,
        subtitle = subtitle.ifBlank { "${songs.size} tracks" },
        thumbnailUrl = thumbnailUrl,
        videoId = null,
        browseId = browseId,
    )

    private fun LocalGroup.toBrowseItem(browseType: BrowseType): BrowseItem = BrowseItem(
        browseId = browseId,
        title = title,
        subtitle = when (browseType) {
            BrowseType.ARTIST -> if (songs.size == 1) "1 song" else "${songs.size} songs"
            BrowseType.PLAYLIST -> subtitle.ifBlank { "${songs.size} songs" }
            else -> subtitle.ifBlank { "${songs.size} songs" }
        },
        thumbnailUrl = thumbnailUrl,
        type = browseType,
    )
}
