package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "lipi_studio_prefs")

data class StudioPrefs(
    val fontName: String = "MyMalayalamFont",
    val globalScale: Int = 100,
    val globalSpacing: Int = 14,
    val signTight: Int = 26,
    val brushSize: Int = 24,
    val smoothLevel: Int = 64,
    val nibAngle: Int = 40,
    val autoUpdateEnabled: Boolean = true,
    val updateRepoSlug: String = "",
    val lastUpdateCheckMs: Long = 0L,
    val skippedUpdateTag: String = "",
)

class StudioPreferences(private val context: Context) {
    private object Keys {
        val FONT_NAME = stringPreferencesKey("font_name")
        val GLOBAL_SCALE = intPreferencesKey("global_scale")
        val GLOBAL_SPACING = intPreferencesKey("global_spacing")
        val SIGN_TIGHT = intPreferencesKey("sign_tight")
        val BRUSH_SIZE = intPreferencesKey("brush_size")
        val SMOOTH_LEVEL = intPreferencesKey("smooth_level")
        val NIB_ANGLE = intPreferencesKey("nib_angle")
        val AUTO_UPDATE_ENABLED = booleanPreferencesKey("auto_update_enabled")
        val UPDATE_REPO_SLUG = stringPreferencesKey("update_repo_slug")
        val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
        val SKIPPED_UPDATE_TAG = stringPreferencesKey("skipped_update_tag")
    }

    val prefsFlow: Flow<StudioPrefs> = context.studioDataStore.data.map { prefs ->
        StudioPrefs(
            fontName = prefs[Keys.FONT_NAME] ?: "MyMalayalamFont",
            globalScale = prefs[Keys.GLOBAL_SCALE] ?: 100,
            globalSpacing = prefs[Keys.GLOBAL_SPACING] ?: 14,
            signTight = prefs[Keys.SIGN_TIGHT] ?: 26,
            brushSize = prefs[Keys.BRUSH_SIZE] ?: 24,
            smoothLevel = prefs[Keys.SMOOTH_LEVEL] ?: 64,
            nibAngle = prefs[Keys.NIB_ANGLE] ?: 40,
            autoUpdateEnabled = prefs[Keys.AUTO_UPDATE_ENABLED] ?: true,
            updateRepoSlug = prefs[Keys.UPDATE_REPO_SLUG] ?: "",
            lastUpdateCheckMs = prefs[Keys.LAST_UPDATE_CHECK_MS] ?: 0L,
            skippedUpdateTag = prefs[Keys.SKIPPED_UPDATE_TAG] ?: "",
        )
    }

    suspend fun updateFontSettings(
        fontName: String? = null,
        globalScale: Int? = null,
        globalSpacing: Int? = null,
        signTight: Int? = null,
    ) {
        context.studioDataStore.edit { prefs ->
            fontName?.let { prefs[Keys.FONT_NAME] = it }
            globalScale?.let { prefs[Keys.GLOBAL_SCALE] = it }
            globalSpacing?.let { prefs[Keys.GLOBAL_SPACING] = it }
            signTight?.let { prefs[Keys.SIGN_TIGHT] = it }
        }
    }

    suspend fun updateBrushSettings(
        brushSize: Int? = null,
        smoothLevel: Int? = null,
        nibAngle: Int? = null,
    ) {
        context.studioDataStore.edit { prefs ->
            brushSize?.let { prefs[Keys.BRUSH_SIZE] = it }
            smoothLevel?.let { prefs[Keys.SMOOTH_LEVEL] = it }
            nibAngle?.let { prefs[Keys.NIB_ANGLE] = it }
        }
    }

    suspend fun updateAppUpdateSettings(
        autoUpdateEnabled: Boolean? = null,
        updateRepoSlug: String? = null,
        lastUpdateCheckMs: Long? = null,
        skippedUpdateTag: String? = null,
    ) {
        context.studioDataStore.edit { prefs ->
            autoUpdateEnabled?.let { prefs[Keys.AUTO_UPDATE_ENABLED] = it }
            updateRepoSlug?.let { prefs[Keys.UPDATE_REPO_SLUG] = it }
            lastUpdateCheckMs?.let { prefs[Keys.LAST_UPDATE_CHECK_MS] = it }
            skippedUpdateTag?.let { prefs[Keys.SKIPPED_UPDATE_TAG] = it }
        }
    }
}
