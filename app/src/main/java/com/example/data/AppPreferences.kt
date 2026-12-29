package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ocr.BubbleSize
import com.example.ocr.OcrScript
import com.example.ocr.SelectionMode
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "lente_texto_prefs")

data class UserSettings(
  val defaultMode: SelectionMode = SelectionMode.LINES,
  val ocrScript: OcrScript = OcrScript.LATIN,
  val joinWithNewline: Boolean = true,
  val autoCloseOnCopy: Boolean = true,
  val saveToHistory: Boolean = true,
  val bubbleSize: BubbleSize = BubbleSize.MEDIUM,
  val bubbleOpacity: Float = 0.88f,
  val hapticsEnabled: Boolean = true,
  val themeMode: ThemeMode = ThemeMode.DARK,
)

class AppPreferences(private val context: Context) {
  private object Keys {
    val DEFAULT_MODE = stringPreferencesKey("default_mode")
    val OCR_SCRIPT = stringPreferencesKey("ocr_script")
    val JOIN_NEWLINE = booleanPreferencesKey("join_newline")
    val AUTO_CLOSE = booleanPreferencesKey("auto_close")
    val SAVE_HISTORY = booleanPreferencesKey("save_history")
    val BUBBLE_SIZE = stringPreferencesKey("bubble_size")
    val BUBBLE_OPACITY = floatPreferencesKey("bubble_opacity")
    val HAPTICS = booleanPreferencesKey("haptics")
    val THEME_MODE = stringPreferencesKey("theme_mode")
  }

  val settingsFlow: Flow<UserSettings> =
    context.dataStore.data.map { prefs ->
      UserSettings(
        defaultMode =
          runCatching { SelectionMode.valueOf(prefs[Keys.DEFAULT_MODE] ?: SelectionMode.LINES.name) }
            .getOrDefault(SelectionMode.LINES),
        ocrScript =
          runCatching { OcrScript.valueOf(prefs[Keys.OCR_SCRIPT] ?: OcrScript.LATIN.name) }
            .getOrDefault(OcrScript.LATIN),
        joinWithNewline = prefs[Keys.JOIN_NEWLINE] ?: true,
        autoCloseOnCopy = prefs[Keys.AUTO_CLOSE] ?: true,
        saveToHistory = prefs[Keys.SAVE_HISTORY] ?: true,
        bubbleSize =
          runCatching { BubbleSize.valueOf(prefs[Keys.BUBBLE_SIZE] ?: BubbleSize.MEDIUM.name) }
            .getOrDefault(BubbleSize.MEDIUM),
        bubbleOpacity = (prefs[Keys.BUBBLE_OPACITY] ?: 0.88f).coerceIn(0.45f, 1.0f),
        hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
        themeMode =
          runCatching { ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name) }
            .getOrDefault(ThemeMode.DARK),
      )
    }

  suspend fun setDefaultMode(mode: SelectionMode) {
    context.dataStore.edit { it[Keys.DEFAULT_MODE] = mode.name }
  }

  suspend fun setOcrScript(script: OcrScript) {
    context.dataStore.edit { it[Keys.OCR_SCRIPT] = script.name }
  }

  suspend fun setJoinWithNewline(value: Boolean) {
    context.dataStore.edit { it[Keys.JOIN_NEWLINE] = value }
  }

  suspend fun setAutoCloseOnCopy(value: Boolean) {
    context.dataStore.edit { it[Keys.AUTO_CLOSE] = value }
  }

  suspend fun setSaveToHistory(value: Boolean) {
    context.dataStore.edit { it[Keys.SAVE_HISTORY] = value }
  }

  suspend fun setBubbleSize(size: BubbleSize) {
    context.dataStore.edit { it[Keys.BUBBLE_SIZE] = size.name }
  }

  suspend fun setBubbleOpacity(opacity: Float) {
    context.dataStore.edit { it[Keys.BUBBLE_OPACITY] = opacity.coerceIn(0.45f, 1.0f) }
  }

  suspend fun setHapticsEnabled(value: Boolean) {
    context.dataStore.edit { it[Keys.HAPTICS] = value }
  }

  suspend fun setThemeMode(mode: ThemeMode) {
    context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
  }
}
