package com.music.bitchord

import com.music.bitchord.data.LocalGroups
import com.music.bitchord.data.LocalHomeBuilder
import com.music.bitchord.data.toGroup
import com.music.bitchord.data.lyrics.EmbeddedLyrics
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class LocalHomeBuilderTest {

    private fun song(
        id: String,
        title: String,
        artist: String = "Artist",
        album: String = "Album",
        genre: String? = null,
        folder: String = "Music",
        addedSec: Long = 1000L,
    ) = Song(
        videoId = id,
        title = title,
        artist = artist,
        thumbnailUrl = "content://media/external/audio/albumart/$id",
        albumName = album,
        genre = genre,
        localUri = "content://media/external/audio/media/$id",
        localPath = "/storage/emulated/0/$folder/$title.flac",
        localDateAddedSeconds = addedSec,
    )

    @Test
    fun chipsIncludeSmartFiltersAndGenres() {
        val songs = listOf(
            song("1", "Track One", genre = "Jazz"),
            song("2", "Track Two", genre = "Jazz"),
            song("3", "Track Three", genre = "Electronic"),
        )
        val chips = LocalHomeBuilder.chips(songs)
        val titles = chips.map { it.title }
        assertEquals("All", titles[0])
        assertTrue("Recently Added" in titles)
        assertTrue("Most Played" in titles)
        assertTrue("Jazz" in titles)
        assertTrue("Electronic" in titles)
    }

    @Test
    fun homeShelvesPopulateRecentsAndMostPlayed() {
        val s1 = song("1", "Alpha", album = "First", addedSec = 100)
        val s2 = song("2", "Beta", album = "Second", addedSec = 200)
        val shelves = LocalHomeBuilder.homeShelves(
            songs = listOf(s1, s2),
            recents = listOf(s2),
            mostPlayed = listOf(s1),
        )
        assertEquals("Recents", shelves.first().title)
        assertEquals(listOf("Beta"), shelves.first().items.map { it.title })
        assertTrue(shelves.any { it.title == "Most Played" })
        assertTrue(shelves.any { it.title == "Albums" })
        assertTrue(shelves.any { it.title == "Folders" })
    }

    @Test
    fun searchLocalFiltersBySongsAlbumsArtistsAndFolders() {
        val songs = listOf(
            song("1", "Midnight City", artist = "M83", album = "Hurry Up", genre = "Synthpop", folder = "Synth"),
            song("2", "Solaris", artist = "Boards", album = "Campfire", genre = "Ambient", folder = "Ambient"),
        )
        val allResult = LocalHomeBuilder.searchLocal("Synth", SearchFilter.ALL, songs)
        assertTrue(allResult.filterIsInstance<SearchResult.TopTrack>().any { it.song.videoId == "1" })
        assertTrue(
            allResult.filterIsInstance<SearchResult.Browse>()
                .any { it.item.browseId.startsWith("local:group:folder:") && it.item.title == "Synth" },
        )

        val songsOnly = LocalHomeBuilder.searchLocal("Synth", SearchFilter.SONGS, songs)
        assertEquals(listOf("1"), songsOnly.filterIsInstance<SearchResult.Track>().map { it.song.videoId })

        val folderOnly = LocalHomeBuilder.searchLocal("Synth", SearchFilter.FOLDERS, songs)
        assertTrue(folderOnly.filterIsInstance<SearchResult.Track>().isEmpty())
        val folderHits = folderOnly.filterIsInstance<SearchResult.Browse>()
        assertEquals(1, folderHits.size)
        assertEquals("Synth", folderHits.first().item.title)
    }

    @Test
    fun exploreSectionsContainGenresFoldersAndAlbums() {
        val songs = listOf(
            song("1", "Track One", album = "LP1", genre = "Rock", folder = "RockFolder"),
            song("2", "Track Two", album = "LP2", genre = "Jazz", folder = "JazzFolder"),
        )
        val sections = LocalHomeBuilder.exploreSections(songs)
        assertEquals(listOf("Genres", "Folders", "Albums"), sections.map { it.title })
        assertEquals(2, LocalGroups.genresOf("local:all", songs).size)
    }

    @Test
    fun sidecarLrcLoadedNextToLocalAudioFile() {
        val dir = Files.createTempDirectory("bitchord-lrc-test").toFile()
        try {
            val audio = File(dir, "01 - Sunrise.flac").apply { writeText("fake") }
            File(dir, "01 - Sunrise.lrc").writeText(
                "[00:01.00]Hello offline world\n[00:05.50]Second line\n",
            )
            val raw = EmbeddedLyrics.sidecar(audio.absolutePath)
            assertNotNull(raw)
            val lines = EmbeddedLyrics.linesOf(raw!!)
            assertNotNull(lines)
            assertTrue(EmbeddedLyrics.isSynced(lines!!))
            assertEquals("Hello offline world", lines.first().text)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun listenTogetherNicknameSafeWithoutInit() {
        assertEquals("", com.music.bitchord.data.listentogether.ListenTogether.nickname())
        com.music.bitchord.data.listentogether.ListenTogether.setNickname("Listener")
    }

    @Test
    fun crashRecorderClassifiesUnexpectedExits() {
        assertTrue(CrashRecorder.isUnexpectedCrashReason(android.app.ApplicationExitInfo.REASON_CRASH))
        assertTrue(CrashRecorder.isUnexpectedCrashReason(android.app.ApplicationExitInfo.REASON_CRASH_NATIVE))
        assertTrue(CrashRecorder.isUnexpectedCrashReason(android.app.ApplicationExitInfo.REASON_ANR))
        org.junit.Assert.assertFalse(
            CrashRecorder.isUnexpectedCrashReason(android.app.ApplicationExitInfo.REASON_USER_REQUESTED),
        )
    }

    @Test
    fun automixModelsInstallSafeOnUnattachedContext() {
        // Mirrors Service.<init>() before attachBaseContext(), where getApplicationContext() throws NPE.
        val unattached = android.content.ContextWrapper(null)
        com.music.bitchord.playback.smart.AutomixModels.install(unattached)
    }

    @Test
    fun httpOfflineOnlyBlocksNetworkWithIOException() {
        val prev = com.music.bitchord.data.Http.offlineOnly
        try {
            com.music.bitchord.data.Http.offlineOnly = true
            val request = okhttp3.Request.Builder().url("https://music.youtube.com/").build()
            var threwIo = false
            try {
                com.music.bitchord.data.Http.client.newCall(request).execute().close()
            } catch (e: java.io.IOException) {
                threwIo = true
                assertTrue(e.message.orEmpty().contains("Offline"))
            }
            assertTrue("Expected Http.offlineOnly to fail with IOException before DNS", threwIo)
        } finally {
            com.music.bitchord.data.Http.offlineOnly = prev
        }
    }

    @Test
    fun offlinePlaylistCustomCoverOverridesFallback() {
        val track = song("1", "Midnight")
        val custom = com.music.bitchord.data.OfflinePlaylist(
            id = "p1",
            title = "Night Drive",
            songs = listOf(track),
            coverUri = "file:///data/user/0/com.music.bitchord.local/files/playlist_covers/p1.jpg",
        )
        assertEquals(custom.coverUri, custom.toGroup().thumbnailUrl)

        val fallback = custom.copy(coverUri = null)
        assertEquals(track.thumbnailUrl, fallback.toGroup().thumbnailUrl)

        val likedNoCover = com.music.bitchord.data.OfflinePlaylist(
            id = com.music.bitchord.data.OfflinePlaylists.LIKED_ID,
            title = "Liked songs",
            songs = listOf(track),
            coverUri = null,
        )
        assertEquals(null, likedNoCover.toGroup().thumbnailUrl)

        val likedWithCover = likedNoCover.copy(coverUri = "file:///covers/liked.jpg")
        assertEquals("file:///covers/liked.jpg", likedWithCover.toGroup().thumbnailUrl)

        val picks = LocalHomeBuilder.topPicks(
            songs = listOf(track),
            recents = emptyList(),
            mostPlayed = emptyList(),
            likedSongs = listOf(track),
            playCounts = emptyMap(),
            likedCoverUri = "file:///covers/liked.jpg",
        )
        val likedPick = picks.firstOrNull { it.browseId == com.music.bitchord.data.OfflinePlaylists.PREFIX + com.music.bitchord.data.OfflinePlaylists.LIKED_ID }
        assertNotNull(likedPick)
        assertEquals(listOf("file:///covers/liked.jpg"), likedPick!!.images)
    }

    @Test
    fun accentColorParsingResolutionAndContrast() {
        assertEquals(0xFFFA2D48L, com.music.bitchord.data.settings.parseAccentHex("#fa2d48"))
        assertEquals(0xFF38BDF8L, com.music.bitchord.data.settings.parseAccentHex("38bdf8"))
        assertEquals(null, com.music.bitchord.data.settings.parseAccentHex("#12345"))
        assertEquals(null, com.music.bitchord.data.settings.parseAccentHex("nothex"))
        assertEquals("#FA2D48", com.music.bitchord.data.settings.formatAccentHex(0xFFFA2D48L))

        assertEquals(
            0xFFFFFFFFL,
            com.music.bitchord.data.settings.resolveAccentArgb(
                com.music.bitchord.data.settings.AccentColorPreset.MONOCHROME,
                darkTheme = true,
            ),
        )
        assertEquals(
            0xFF000000L,
            com.music.bitchord.data.settings.resolveAccentArgb(
                com.music.bitchord.data.settings.AccentColorPreset.MONOCHROME,
                darkTheme = false,
            ),
        )
        assertEquals(
            0xFF10B981L,
            com.music.bitchord.data.settings.resolveAccentArgb(
                com.music.bitchord.data.settings.AccentColorPreset.CUSTOM,
                customHex = "#10b981",
                darkTheme = true,
            ),
        )

        assertTrue(com.music.bitchord.data.settings.isLightAccentColor(0xFFFFFFFFL))
        assertTrue(com.music.bitchord.data.settings.isLightAccentColor(0xFFFBBF24L))
        org.junit.Assert.assertFalse(com.music.bitchord.data.settings.isLightAccentColor(0xFF000000L))
        org.junit.Assert.assertFalse(com.music.bitchord.data.settings.isLightAccentColor(0xFFFA2D48L))
    }

    @Test
    fun crashRecorderIgnoresSwipeUpCleanAndReasonOther() {
        org.junit.Assert.assertFalse(
            CrashRecorder.isUnexpectedCrashReason(
                reason = android.app.ApplicationExitInfo.REASON_OTHER,
                status = 0,
                description = "SwipeUpClean",
            ),
        )
        org.junit.Assert.assertFalse(
            CrashRecorder.isUnexpectedCrashReason(
                reason = android.app.ApplicationExitInfo.REASON_OTHER,
                status = 0,
                description = null,
            ),
        )
        org.junit.Assert.assertFalse(
            CrashRecorder.isUnexpectedCrashReason(
                reason = android.app.ApplicationExitInfo.REASON_SIGNALED,
                status = 0,
                description = "OneKeyClean",
            ),
        )
        assertTrue(
            CrashRecorder.isUnexpectedCrashReason(
                reason = android.app.ApplicationExitInfo.REASON_CRASH,
                status = 0,
                description = "java.lang.RuntimeException",
            ),
        )
        assertTrue(
            CrashRecorder.isUnexpectedCrashReason(
                reason = android.app.ApplicationExitInfo.REASON_ANR,
                status = 0,
                description = "Input dispatching timed out",
            ),
        )
    }

    @Test
    fun profileHelpersAndReplayBrandLabelFallback() {
        assertEquals("BitChord", com.music.bitchord.data.settings.effectiveReplayBrandLabel(""))
        assertEquals("BitChord", com.music.bitchord.data.settings.effectiveReplayBrandLabel("   "))
        assertEquals("BitChord", com.music.bitchord.data.settings.effectiveReplayBrandLabel(null))
        assertEquals("MyMusic", com.music.bitchord.data.settings.effectiveReplayBrandLabel("  MyMusic  "))

        assertEquals("audiophile", com.music.bitchord.data.settings.normalizeProfileUsername("  @audio phile  "))
        val localId = com.music.bitchord.data.settings.generateLocalProfileId()
        assertTrue(localId.startsWith("BCL-") && localId.length == 10)
    }
}
