package com.example.syncmusicapp

data class Song(
    val title: String,
    val artist: String,
    val coverResId: Int,
    val audioResId: Int   // NEW FIELD
)
