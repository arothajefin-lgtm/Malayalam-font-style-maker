package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface GlyphDao {
    @Query("SELECT * FROM glyphs ORDER BY updatedAt ASC")
    fun observeAllGlyphs(): Flow<List<GlyphEntity>>

    @Query("SELECT * FROM glyphs")
    suspend fun getAllGlyphs(): List<GlyphEntity>

    @Query("SELECT * FROM glyphs WHERE character = :character LIMIT 1")
    suspend fun getGlyph(character: String): GlyphEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGlyph(glyph: GlyphEntity)

    @Query("DELETE FROM glyphs WHERE character = :character")
    suspend fun deleteGlyph(character: String)

    @Query("DELETE FROM glyphs")
    suspend fun deleteAllGlyphs()
}
