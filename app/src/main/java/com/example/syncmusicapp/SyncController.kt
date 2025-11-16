package com.example.syncmusicapp

import com.google.firebase.database.FirebaseDatabase

object SyncController {

    private val db = FirebaseDatabase.getInstance().reference.child("sync")

    fun sendSyncUpdate(songId: Int, position: Int, isPlaying: Boolean) {
        val data = mapOf(
            "songId" to songId,
            "timestamp" to position,
            "isPlaying" to isPlaying,
            "eventTime" to System.currentTimeMillis()
        )

        db.setValue(data)
    }

    fun listenForUpdates(onUpdate: (Int, Int, Boolean, Long) -> Unit) {
        db.addValueEventListener(object : com.google.firebase.database.ValueEventListener {
            override fun onDataChange(snapshot: com.google.firebase.database.DataSnapshot) {
                if (!snapshot.exists()) return

                val songId = snapshot.child("songId").getValue(Int::class.java) ?: return
                val timestamp = snapshot.child("timestamp").getValue(Int::class.java) ?: 0
                val isPlaying = snapshot.child("isPlaying").getValue(Boolean::class.java) ?: false
                val eventTime = snapshot.child("eventTime").getValue(Long::class.java) ?: 0L

                onUpdate(songId, timestamp, isPlaying, eventTime)
            }

            override fun onCancelled(error: com.google.firebase.database.DatabaseError) {}
        })
    }
}
