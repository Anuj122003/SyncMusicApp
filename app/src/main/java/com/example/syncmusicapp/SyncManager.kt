package com.example.syncmusicapp

import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener

/**
 * Small helper to manage Realtime DB session writes and server-time queries.
 */
object SyncManager {
    private val root = FirebaseDatabase.getInstance().reference
    private val sessionsRoot = root.child("sessions")

    /**
     * Create a session node with a given code and songId (optional initial state).
     * Overwrites any existing session with same code.
     */
    fun createSession(code: String, songId: Int, onComplete: (Boolean, String?) -> Unit) {
        val sessionRef = sessionsRoot.child(code)
        val data = mapOf<String, Any>(
            "songId" to songId,
            "playAt" to 0L,
            "isPlaying" to false,
            "lastUpdate" to ServerValue.TIMESTAMP
        )
        sessionRef.setValue(data)
            .addOnSuccessListener { onComplete(true, null) }
            .addOnFailureListener { ex -> onComplete(false, ex.message) }
    }

    /**
     * Schedule playback at server time `serverNow + delayMs`. Implementation:
     * 1) write a temp node with ServerValue.TIMESTAMP
     * 2) read it back -> serverNow
     * 3) compute playAt = serverNow + delayMs and write to session
     */
    fun schedulePlaybackAtServerTime(code: String, delayMs: Long, onComplete: (Boolean, String?) -> Unit) {
        val tempRef = root.child("serverTimeTemp").push()
        tempRef.setValue(ServerValue.TIMESTAMP).addOnSuccessListener {
            // read the value back
            tempRef.get().addOnSuccessListener { snap ->
                val serverNow = (snap.getValue(Long::class.java) ?: System.currentTimeMillis())
                val playAt = serverNow + delayMs
                val sessionRef = sessionsRoot.child(code)
                val updates = mapOf<String, Any>(
                    "playAt" to playAt,
                    "isPlaying" to true,
                    "lastUpdate" to ServerValue.TIMESTAMP
                )
                sessionRef.updateChildren(updates).addOnSuccessListener {
                    // cleanup temp
                    tempRef.removeValue()
                    onComplete(true, null)
                }.addOnFailureListener { ex ->
                    tempRef.removeValue()
                    onComplete(false, ex.message)
                }
            }.addOnFailureListener { ex ->
                tempRef.removeValue()
                onComplete(false, ex.message)
            }
        }.addOnFailureListener { ex ->
            onComplete(false, ex.message)
        }
    }

    /**
     * Listen to session updates. Returns a ValueEventListener so caller can remove it when needed.
     * onChange: (songId, playAt, isPlaying)
     */
    fun listenToSession(code: String, onChange: (Int, Long, Boolean) -> Unit): ValueEventListener {
        val ref = sessionsRoot.child(code)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) return
                val songId = snapshot.child("songId").getValue(Int::class.java) ?: 0
                val playAt = snapshot.child("playAt").getValue(Long::class.java) ?: 0L
                val isPlaying = snapshot.child("isPlaying").getValue(Boolean::class.java) ?: false
                onChange(songId, playAt, isPlaying)
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        return listener
    }

    /**
     * Remove a previously added listener.
     */
    fun removeListener(code: String, listener: ValueEventListener) {
        sessionsRoot.child(code).removeEventListener(listener)
    }

    /**
     * Utility: get the current server timestamp via a temp write-read.
     * onResult(serverTs or null)
     */
    fun fetchServerTime(onResult: (Long?) -> Unit) {
        val tempRef = root.child("serverTimeTemp").push()
        tempRef.setValue(ServerValue.TIMESTAMP).addOnSuccessListener {
            tempRef.get().addOnSuccessListener { snap ->
                val serverNow = snap.getValue(Long::class.java)
                tempRef.removeValue()
                onResult(serverNow)
            }.addOnFailureListener {
                tempRef.removeValue()
                onResult(null)
            }
        }.addOnFailureListener {
            onResult(null)
        }
    }
}
