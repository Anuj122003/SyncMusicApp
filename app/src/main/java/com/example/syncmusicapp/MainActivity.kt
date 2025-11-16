package com.example.syncmusicapp

import androidx.appcompat.app.AppCompatActivity
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.database.ValueEventListener

class MainActivity : AppCompatActivity() {

    private var mediaPlayer: MediaPlayer? = null
    private var isPlaying = false
    private val handler = Handler(Looper.getMainLooper())
    private var currentAudio: Int? = null

    // For sync playback
    private var activeListener: ValueEventListener? = null
    private var activeSessionCode: String? = null

    // SONG LIST WITH AUDIO RESOURCES
    private val songs = listOf(
        Song("Believer", "Imagine Dragons", R.drawable.sample_album, R.raw.song1),
        Song("Perfect", "Ed Sheeran", R.drawable.sample_album, R.raw.song2),
        Song("Shape of You", "Ed Sheeran", R.drawable.sample_album, R.raw.song3),
        Song("Heat Waves", "Glass Animals", R.drawable.sample_album, R.raw.song1),
        Song("Starboy", "The Weekend", R.drawable.sample_album, R.raw.song2)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val nowTitle = findViewById<TextView>(R.id.now_playing_title)
        val nowArtist = findViewById<TextView>(R.id.now_playing_artist)
        val nowCover = findViewById<ImageView>(R.id.now_playing_cover)
        val playPauseBtn = findViewById<ImageButton>(R.id.btnPlayPause)

        val recyclerView = findViewById<RecyclerView>(R.id.recycler_recommended)
        recyclerView.layoutManager = LinearLayoutManager(this)

        recyclerView.adapter = SongAdapter(songs) { selectedSong ->
            nowTitle.text = selectedSong.title
            nowArtist.text = selectedSong.artist
            nowCover.setImageResource(selectedSong.coverResId)

            currentAudio = selectedSong.audioResId
            playSong(selectedSong.audioResId)
        }

        // Host / Join dialog when clicking app bar title
        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.topAppBar)
        toolbar.setOnClickListener { showHostJoinDialog() }

        playPauseBtn.setOnClickListener {
            togglePlayPause(playPauseBtn)
        }
    }

    // ---------------------- LOCAL PLAYBACK -------------------------

    private fun playSong(audioResId: Int) {
        releasePlayer()

        mediaPlayer = MediaPlayer.create(this, audioResId)
        currentAudio = audioResId
        mediaPlayer?.start()
        isPlaying = true

        findViewById<ImageButton>(R.id.btnPlayPause)
            .setImageResource(R.drawable.ic_pause)

        handler.postDelayed({ stopMusic() }, 10000)
    }

    private fun togglePlayPause(button: ImageButton) {
        if (mediaPlayer == null) {
            currentAudio?.let { playSong(it) }
            return
        }

        if (isPlaying) {
            mediaPlayer?.pause()
            button.setImageResource(R.drawable.ic_play)
        } else {
            mediaPlayer?.start()
            button.setImageResource(R.drawable.ic_pause)
        }
        isPlaying = !isPlaying
    }

    private fun stopMusic() {
        mediaPlayer?.pause()
        mediaPlayer?.seekTo(0)
        isPlaying = false

        findViewById<ImageButton>(R.id.btnPlayPause)
            .setImageResource(R.drawable.ic_play)
    }

    private fun releasePlayer() {
        mediaPlayer?.release()
        mediaPlayer = null
        isPlaying = false
    }

    // ---------------------- HOST / JOIN SESSION -------------------------

    private fun showHostJoinDialog() {
        val options = arrayOf("Host Session", "Join Session")
        AlertDialog.Builder(this)
            .setTitle("Sync Music")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showHostSongPicker()
                    1 -> showJoinDialog()
                }
            }
            .show()
    }

    private fun showHostSongPicker() {
        val titles = songs.map { it.title }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("Choose song to host")
            .setItems(titles) { _, index ->
                val selected = songs[index]
                val sessionCode = generateSessionCode()

                SyncManager.createSession(sessionCode, selected.audioResId) { success, error ->
                    if (success) {
                        Toast.makeText(this, "Session Created: $sessionCode", Toast.LENGTH_LONG).show()

                        // Schedule playback after 5 seconds
                        SyncManager.schedulePlaybackAtServerTime(sessionCode, 5000) { ok, err ->
                            if (ok) {
                                Toast.makeText(this, "Playback starts in 5s", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(this, "Error scheduling: $err", Toast.LENGTH_SHORT).show()
                            }
                        }
                    } else {
                        Toast.makeText(this, "Error: $error", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .show()
    }

    private fun showJoinDialog() {
        val input = EditText(this)
        input.hint = "Enter Session Code"
        input.inputType = InputType.TYPE_CLASS_TEXT

        AlertDialog.Builder(this)
            .setTitle("Join Session")
            .setView(input)
            .setPositiveButton("Join") { _, _ ->
                val code = input.text.toString().trim()
                if (code.isNotEmpty()) joinSession(code)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun joinSession(code: String) {
        activeSessionCode?.let { prev ->
            activeListener?.let { SyncManager.removeListener(prev, it) }
        }

        activeSessionCode = code

        activeListener = SyncManager.listenToSession(code) { songResId, playAt, isPlaying ->
            if (playAt <= 0) return@listenToSession

            SyncManager.fetchServerTime { serverNow ->
                val delay = playAt - (serverNow ?: System.currentTimeMillis())
                handler.postDelayed({
                    playSong(songResId)
                }, delay.coerceAtLeast(0))
            }
        }

        Toast.makeText(this, "Joined: $code", Toast.LENGTH_SHORT).show()
    }

    private fun generateSessionCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { chars.random() }.joinToString("")
    }

    override fun onDestroy() {
        activeSessionCode?.let { code ->
            activeListener?.let { SyncManager.removeListener(code, it) }
        }
        releasePlayer()
        super.onDestroy()
    }
}
