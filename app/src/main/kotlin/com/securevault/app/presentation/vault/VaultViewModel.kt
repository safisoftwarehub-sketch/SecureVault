package com.securevault.app.presentation.vault

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.securevault.app.domain.model.Folder
import com.securevault.app.domain.model.MediaItem
import com.securevault.app.domain.model.VaultMode
import com.securevault.app.domain.repository.HideProgress
import com.securevault.app.domain.usecase.DecryptForViewingUseCase
import com.securevault.app.domain.usecase.DeleteMediaUseCase
import com.securevault.app.domain.usecase.GetVaultItemsUseCase
import com.securevault.app.domain.usecase.HideMediaUseCase
import com.securevault.app.domain.usecase.ManageFoldersUseCase
import com.securevault.app.domain.usecase.SearchVaultUseCase
import com.securevault.app.domain.usecase.UnhideMediaUseCase
import com.securevault.app.domain.usecase.VerifyIntegrityUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class VaultUiState(
    val items: List<MediaItem> = emptyList(),
    val folders: List<Folder> = emptyList(),
    val currentFolderId: Long? = null,
    val searchQuery: String = "",
    val mediaTypeFilter: String? = null,
    val selection: Set<Long> = emptySet(),
    val hideProgress: HideProgress? = null,
    val vaultMode: VaultMode = VaultMode.REAL
)

@HiltViewModel
class VaultViewModel @Inject constructor(
    private val getVaultItemsUseCase: GetVaultItemsUseCase,
    private val searchVaultUseCase: SearchVaultUseCase,
    private val manageFoldersUseCase: ManageFoldersUseCase,
    private val hideMediaUseCase: HideMediaUseCase,
    private val unhideMediaUseCase: UnhideMediaUseCase,
    private val deleteMediaUseCase: DeleteMediaUseCase,
    private val decryptForViewingUseCase: DecryptForViewingUseCase,
    private val verifyIntegrityUseCase: VerifyIntegrityUseCase
) : ViewModel() {

    private val vaultMode = MutableStateFlow(VaultMode.REAL)
    private val currentFolderId = MutableStateFlow<Long?>(null)
    private val searchQuery = MutableStateFlow("")
    private val mediaTypeFilter = MutableStateFlow<String?>(null)
    private val selection = MutableStateFlow<Set<Long>>(emptySet())
    private val hideProgress = MutableStateFlow<HideProgress?>(null)

    fun setVaultMode(mode: VaultMode) {
        vaultMode.value = mode
    }

    private val decoy: Boolean get() = vaultMode.value == VaultMode.DECOY

    private val itemsFlow = combine(currentFolderId, searchQuery, mediaTypeFilter, vaultMode) { folderId, query, typeFilter, mode ->
        Triple(folderId, query, typeFilter) to mode
    }.flatMapLatest { (params, mode) ->
        val (folderId, query, typeFilter) = params
        if (query.isBlank()) {
            getVaultItemsUseCase(folderId, mode == VaultMode.DECOY)
        } else {
            searchVaultUseCase(query, typeFilter, mode == VaultMode.DECOY)
        }
    }

    private val foldersFlow = vaultMode.flatMapLatest { mode -> manageFoldersUseCase.observe(mode == VaultMode.DECOY) }

    private data class Part1(val items: List<MediaItem>, val folders: List<Folder>, val folderId: Long?, val query: String)
    private data class Part2(val selection: Set<Long>, val hideProgress: HideProgress?, val mode: VaultMode)

    private val part1 = combine(itemsFlow, foldersFlow, currentFolderId, searchQuery) { items, folders, folderId, query ->
        Part1(items, folders, folderId, query)
    }
    private val part2 = combine(selection, hideProgress, vaultMode) { sel, progress, mode ->
        Part2(sel, progress, mode)
    }

    val uiState: StateFlow<VaultUiState> = combine(part1, part2) { p1, p2 ->
        VaultUiState(
            items = p1.items,
            folders = p1.folders,
            currentFolderId = p1.folderId,
            searchQuery = p1.query,
            selection = p2.selection,
            hideProgress = p2.hideProgress,
            vaultMode = p2.mode
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), VaultUiState())

    fun openFolder(folderId: Long?) {
        currentFolderId.value = folderId
        selection.value = emptySet()
    }

    fun updateSearch(query: String) {
        searchQuery.value = query
    }

    fun setMediaTypeFilter(type: String?) {
        mediaTypeFilter.value = type
    }

    fun toggleSelection(id: Long) {
        selection.value = if (id in selection.value) selection.value - id else selection.value + id
    }

    fun clearSelection() {
        selection.value = emptySet()
    }

    fun createFolder(name: String) {
        viewModelScope.launch { manageFoldersUseCase.create(name, decoy) }
    }

    fun hideMedia(uris: List<Uri>, deleteOriginal: Boolean) {
        viewModelScope.launch {
            hideMediaUseCase(uris, currentFolderId.value, deleteOriginal, decoy).collect { progress ->
                hideProgress.value = progress
                if (progress is HideProgress.Done) {
                    kotlinx.coroutines.delay(600)
                    hideProgress.value = null
                }
            }
        }
    }

    fun unhideSelected(onDone: (Int) -> Unit) {
        viewModelScope.launch {
            val toUnhide = uiState.value.items.filter { it.id in selection.value }
            var success = 0
            toUnhide.forEach { if (unhideMediaUseCase(it, decoy)) success++ }
            clearSelection()
            onDone(success)
        }
    }

    fun deleteSelected(onDone: (Int) -> Unit) {
        viewModelScope.launch {
            val toDelete = uiState.value.items.filter { it.id in selection.value }
            var success = 0
            toDelete.forEach { if (deleteMediaUseCase(it, decoy)) success++ }
            clearSelection()
            onDone(success)
        }
    }

    fun decryptForViewing(item: MediaItem, onReady: (File) -> Unit) {
        viewModelScope.launch { onReady(decryptForViewingUseCase(item, decoy)) }
    }

    fun verifyIntegrity(item: MediaItem, onResult: (Boolean) -> Unit) {
        viewModelScope.launch { onResult(verifyIntegrityUseCase(item, decoy)) }
    }
}
