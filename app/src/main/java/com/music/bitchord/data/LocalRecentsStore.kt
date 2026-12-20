package com.music.bitchord.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * On-device SQLite store for recently played local tracks and play counts.
 *
 * Updates immediately when a local track begins playing so Home's Recents
 * section, History, and Most Played smart filters stay accurate completely
 * offline without waiting for a scrobble threshold or network sync.
 */
object LocalRecentsStore {

    private const val DB_NAME = "bitchord_local_recents.db"
    private const val DB_VERSION = 1
    private const val TABLE = "recent_tracks"
    private const val MAX_RECENTS = 200

    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var dbHelper: Helper? = null

    private val _recents = MutableStateFlow<List<Song>>(emptyList())
    val recents: StateFlow<List<Song>> = _recents.asStateFlow()

    private val _mostPlayed = MutableStateFlow<List<Song>>(emptyList())
    val mostPlayed: StateFlow<List<Song>> = _mostPlayed.asStateFlow()

    private val _playCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val playCounts: StateFlow<Map<String, Int>> = _playCounts.asStateFlow()

    fun init(context: Context) {
        if (dbHelper != null) return
        dbHelper = Helper(context.applicationContext)
        io.launch { reloadLocked() }
    }

    fun recordPlay(song: Song) {
        val key = song.localUri ?: song.videoId
        if (key.isBlank()) return
        val helper = dbHelper ?: return
        val now = System.currentTimeMillis()
        io.launch {
            runCatching {
                val db = helper.writableDatabase
                var existingCount = 0
                db.query(
                    TABLE,
                    arrayOf("play_count"),
                    "uri = ?",
                    arrayOf(key),
                    null,
                    null,
                    null,
                ).use { c ->
                    if (c.moveToFirst()) existingCount = c.getInt(0)
                }
                val values = ContentValues().apply {
                    put("uri", key)
                    put("video_id", song.videoId)
                    put("title", song.title)
                    put("artist", song.artist)
                    put("album_name", song.albumName)
                    put("album_id", song.albumId)
                    put("artist_id", song.artistId)
                    put("thumbnail_url", song.thumbnailUrl)
                    put("duration_text", song.durationText)
                    put("local_path", song.localPath)
                    put("genre", song.genre)
                    put("track_number", song.trackNumber)
                    put("date_added", song.localDateAddedSeconds)
                    put("date_modified", song.localDateModifiedSeconds)
                    put("play_count", existingCount + 1)
                    put("last_played_at", now)
                }
                db.insertWithOnConflict(TABLE, null, values, SQLiteDatabase.CONFLICT_REPLACE)
                reloadLocked()
            }.onFailure { DebugLog.w("BitChord", "LocalRecentsStore recordPlay failed: ${it.message}") }
        }
    }

    fun remove(videoIdOrUri: String) {
        val helper = dbHelper ?: return
        io.launch {
            runCatching {
                helper.writableDatabase.delete(
                    TABLE,
                    "uri = ? OR video_id = ?",
                    arrayOf(videoIdOrUri, videoIdOrUri),
                )
                reloadLocked()
            }
        }
    }

    fun clear() {
        val helper = dbHelper ?: return
        io.launch {
            runCatching {
                helper.writableDatabase.delete(TABLE, null, null)
                reloadLocked()
            }
        }
    }

    @Synchronized
    private fun reloadLocked() {
        val helper = dbHelper ?: return
        runCatching {
            val db = helper.readableDatabase
            val recentList = mutableListOf<Song>()
            val counts = mutableMapOf<String, Int>()
            db.query(
                TABLE,
                null,
                null,
                null,
                null,
                null,
                "last_played_at DESC",
                MAX_RECENTS.toString(),
            ).use { c ->
                while (c.moveToNext()) {
                    val song = c.toSong()
                    recentList += song
                    val count = c.getInt(c.getColumnIndexOrThrow("play_count"))
                    counts[song.localUri ?: song.videoId] = count
                    counts[song.videoId] = count
                }
            }
            val topList = mutableListOf<Song>()
            db.query(
                TABLE,
                null,
                "play_count > 0",
                null,
                null,
                null,
                "play_count DESC, last_played_at DESC",
                MAX_RECENTS.toString(),
            ).use { c ->
                while (c.moveToNext()) {
                    topList += c.toSong()
                }
            }
            _recents.value = recentList
            _mostPlayed.value = topList
            _playCounts.value = counts
        }.onFailure { DebugLog.w("BitChord", "LocalRecentsStore reload failed: ${it.message}") }
    }

    private fun android.database.Cursor.toSong(): Song {
        fun str(col: String): String? {
            val i = getColumnIndex(col)
            return if (i >= 0 && !isNull(i)) getString(i) else null
        }
        fun lng(col: String): Long? {
            val i = getColumnIndex(col)
            return if (i >= 0 && !isNull(i)) getLong(i) else null
        }
        fun num(col: String): Int? {
            val i = getColumnIndex(col)
            return if (i >= 0 && !isNull(i)) getInt(i) else null
        }
        val uri = str("uri").orEmpty()
        return Song(
            videoId = str("video_id") ?: uri,
            title = str("title").orEmpty(),
            artist = str("artist").orEmpty(),
            thumbnailUrl = str("thumbnail_url"),
            durationText = str("duration_text"),
            artistId = str("artist_id"),
            albumId = str("album_id"),
            albumName = str("album_name"),
            localUri = uri,
            localPath = str("local_path"),
            localDateAddedSeconds = lng("date_added"),
            localDateModifiedSeconds = lng("date_modified"),
            trackNumber = num("track_number"),
            genre = str("genre"),
        )
    }

    private class Helper(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE $TABLE (
                    uri TEXT PRIMARY KEY NOT NULL,
                    video_id TEXT NOT NULL,
                    title TEXT NOT NULL,
                    artist TEXT NOT NULL,
                    album_name TEXT,
                    album_id TEXT,
                    artist_id TEXT,
                    thumbnail_url TEXT,
                    duration_text TEXT,
                    local_path TEXT,
                    genre TEXT,
                    track_number INTEGER,
                    date_added INTEGER,
                    date_modified INTEGER,
                    play_count INTEGER NOT NULL DEFAULT 1,
                    last_played_at INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX idx_recent_last_played ON $TABLE(last_played_at DESC)")
            db.execSQL("CREATE INDEX idx_recent_play_count ON $TABLE(play_count DESC, last_played_at DESC)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }
}
