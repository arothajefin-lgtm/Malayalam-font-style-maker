package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "glyphs")
data class GlyphEntity(
    @PrimaryKey val character: String,
    val pngFileName: String,
    val hasInk: Boolean = true,
    val lsb: Int = 0,
    val rsb: Int = 0,
    val isCustom: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
)
