package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.AppPreferences
import com.example.data.ScanHistoryRepository
import com.example.data.ScanRecord
import com.example.data.UserSettings
import com.example.ocr.BubbleSize
import com.example.ocr.OcrScript
import com.example.ocr.SelectionMode
import com.example.overlay.FloatingOcrService
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
  private val preferences = AppPreferences(application)
  private val repository = ScanHistoryRepository(AppDatabase.get(application).scanRecordDao())

  val settings: StateFlow<UserSettings> =
    preferences.settingsFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = UserSettings(),
    )

  val isServiceRunning: StateFlow<Boolean> = FloatingOcrService.isRunning

  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery

  private val _pinnedOnly = MutableStateFlow(false)
  val pinnedOnly: StateFlow<Boolean> = _pinnedOnly

  private val _selectedTagFilter = MutableStateFlow("")
  val selectedTagFilter: StateFlow<String> = _selectedTagFilter

  val allRecords: StateFlow<List<ScanRecord>> =
    repository.records.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val filteredRecords: StateFlow<List<ScanRecord>> =
    combine(repository.records, _searchQuery, _pinnedOnly, _selectedTagFilter) {
        list,
        query,
        pinned,
        tag ->
        val q = query.trim().lowercase()
        list.filter { record ->
          val matchesQuery = q.isEmpty() || record.text.lowercase().contains(q)
          val matchesPin = !pinned || record.isPinned
          val matchesTag = tag.isEmpty() || record.tag == tag
          matchesQuery && matchesPin && matchesTag
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
      )

  fun updateSearchQuery(query: String) {
    _searchQuery.value = query
  }

  fun setPinnedOnly(value: Boolean) {
    _pinnedOnly.value = value
  }

  fun setTagFilter(tag: String) {
    _selectedTagFilter.value = if (_selectedTagFilter.value == tag) "" else tag
  }

  fun togglePin(record: ScanRecord) {
    viewModelScope.launch { repository.setPinned(record.id, !record.isPinned) }
  }

  fun updateTag(recordId: Long, tag: String) {
    viewModelScope.launch { repository.setTag(recordId, tag) }
  }

  fun deleteRecord(id: Long) {
    viewModelScope.launch { repository.deleteById(id) }
  }

  fun clearUnpinnedHistory() {
    viewModelScope.launch { repository.clearUnpinned() }
  }

  fun setDefaultMode(mode: SelectionMode) {
    viewModelScope.launch { preferences.setDefaultMode(mode) }
  }

  fun setOcrScript(script: OcrScript) {
    viewModelScope.launch { preferences.setOcrScript(script) }
  }

  fun setJoinWithNewline(value: Boolean) {
    viewModelScope.launch { preferences.setJoinWithNewline(value) }
  }

  fun setAutoCloseOnCopy(value: Boolean) {
    viewModelScope.launch { preferences.setAutoCloseOnCopy(value) }
  }

  fun setSaveToHistory(value: Boolean) {
    viewModelScope.launch { preferences.setSaveToHistory(value) }
  }

  fun setBubbleSize(size: BubbleSize) {
    viewModelScope.launch { preferences.setBubbleSize(size) }
  }

  fun setBubbleOpacity(opacity: Float) {
    viewModelScope.launch { preferences.setBubbleOpacity(opacity) }
  }

  fun setHapticsEnabled(value: Boolean) {
    viewModelScope.launch { preferences.setHapticsEnabled(value) }
  }

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch { preferences.setThemeMode(mode) }
  }
}
