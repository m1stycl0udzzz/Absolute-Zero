package com.example.export

data class ExportCustomizationOptions(
    val includeStatus: Boolean = true,
    val includeBpm: Boolean = true,
    val includeGenre: Boolean = true,
    val includeMood: Boolean = true,
    val includeNotes: Boolean = true,
    val includeTargetDate: Boolean = true,
    val includeTracklist: Boolean = true,
    val includeReferences: Boolean = true,
    val includeLyrics: Boolean = true,
    val includeRhymeAndSyllables: Boolean = false,
    val includeArtistHandle: Boolean = true,
    val includeFolderName: Boolean = true,
    val includeTrackTitle: Boolean = true
)
