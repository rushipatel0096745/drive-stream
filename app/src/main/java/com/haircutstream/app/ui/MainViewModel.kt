package com.haircutstream.app.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.haircutstream.app.HaircutStreamApp
import com.haircutstream.app.data.model.AccountConfig
import com.haircutstream.app.data.model.ChannelSlot
import com.haircutstream.app.data.model.DriveFolder
import com.haircutstream.app.data.model.VideoItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MainUiState(
    val videos: List<VideoItem> = emptyList(),
    val selectedFilter: ChannelSlot? = null,
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val errors: List<String> = emptyList(),
    val configs: Map<ChannelSlot, AccountConfig> = emptyMap(),
    val youtubeApiKey: String = "",
    val folderPickerFolders: List<DriveFolder> = emptyList(),
    val isLoadingFolders: Boolean = false,
    val folderPickerError: String? = null
) {
    val filteredVideos: List<VideoItem>
        get() = videos.filter { video ->
            val matchesChannel = selectedFilter == null || video.channelSlot == selectedFilter
            val matchesQuery = searchQuery.isBlank() ||
                video.title.contains(searchQuery, ignoreCase = true) ||
                video.channelSlot.displayName.contains(searchQuery, ignoreCase = true)
            matchesChannel && matchesQuery
        }

    val hasAnyConfiguredAccount: Boolean
        get() = configs.values.any { it.isConfigured }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as HaircutStreamApp
    private val repository = app.repository
    val authManager = app.authManager

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        loadSavedSettings()
        refreshVideos()
    }

    fun loadSavedSettings() {
        val configs = ChannelSlot.entries.associateWith { repository.getAccountConfig(it) }
        _uiState.update {
            it.copy(
                configs = configs,
                youtubeApiKey = repository.getYoutubeApiKey()
            )
        }
    }

    fun refreshVideos() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errors = emptyList()) }
            val result = repository.loadAllVideos()
            _uiState.update {
                it.copy(
                    videos = result.videos,
                    errors = result.errors,
                    isLoading = false
                )
            }
        }
    }

    fun setChannelFilter(slot: ChannelSlot?) {
        _uiState.update { it.copy(selectedFilter = slot) }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    suspend fun getAccountPickerIntent(): Intent {
        return authManager.getAccountPickerIntent()
    }

    fun updateAccountEmail(slot: ChannelSlot, email: String) {
        val current = repository.getAccountConfig(slot)
        val updated = current.copy(accountEmail = email)
        repository.saveAccountConfig(updated)
        loadSavedSettings()
    }

    fun saveChannelConfig(
        slot: ChannelSlot,
        folderIdOrUrl: String,
        folderName: String,
        youtubeChannelId: String
    ) {
        val current = repository.getAccountConfig(slot)
        val updated = current.copy(
            folderId = folderIdOrUrl,
            folderName = folderName,
            youtubeChannelId = youtubeChannelId
        )
        repository.saveAccountConfig(updated)
        loadSavedSettings()
        refreshVideos()
    }

    fun saveYoutubeApiKey(apiKey: String) {
        repository.saveYoutubeApiKey(apiKey)
        loadSavedSettings()
        refreshVideos()
    }

    fun clearThumbnailCache() {
        repository.clearThumbnailCache()
        refreshVideos()
    }

    fun loadFoldersForAccount(accountEmail: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingFolders = true,
                    folderPickerFolders = emptyList(),
                    folderPickerError = null
                )
            }
            val result = repository.listFolders(accountEmail)
            _uiState.update {
                it.copy(
                    isLoadingFolders = false,
                    folderPickerFolders = result.getOrDefault(emptyList()),
                    folderPickerError = result.exceptionOrNull()?.message
                )
            }
        }
    }

    fun findVideoById(videoId: String): VideoItem? {
        return _uiState.value.videos.firstOrNull { it.id == videoId }
    }
}
