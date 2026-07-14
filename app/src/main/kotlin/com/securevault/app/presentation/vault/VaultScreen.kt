package com.securevault.app.presentation.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.securevault.app.R
import com.securevault.app.domain.model.MediaItem
import com.securevault.app.domain.model.MediaType
import com.securevault.app.domain.repository.HideProgress

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    state: VaultUiState,
    onSearchChange: (String) -> Unit,
    onItemTap: (MediaItem) -> Unit,
    onItemLongPress: (MediaItem) -> Unit,
    onAddMedia: () -> Unit,
    onNewFolder: () -> Unit,
    onOpenFolder: (Long?) -> Unit,
    onUnhideSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onShareSelected: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val selectionMode = state.selection.isNotEmpty()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (selectionMode) {
                        Text(stringResource(R.string.select_items, state.selection.size))
                    } else {
                        Text(stringResource(R.string.vault_title))
                    }
                },
                actions = {
                    if (selectionMode) {
                        IconButton(onClick = onShareSelected) { Icon(Icons.Default.Share, null) }
                        IconButton(onClick = onUnhideSelected) { Icon(Icons.Default.LockOpen, null) }
                        IconButton(onClick = onDeleteSelected) { Icon(Icons.Default.Delete, null) }
                    } else {
                        IconButton(onClick = onNewFolder) { Icon(Icons.Default.CreateNewFolder, null) }
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Default.Settings, null)
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (!selectionMode) {
                FloatingActionButton(onClick = onAddMedia) { Icon(Icons.Default.Add, contentDescription = stringResource(R.string.hide_media)) }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                singleLine = true
            )

            if (state.folders.isNotEmpty() && state.currentFolderId == null) {
                androidx.compose.foundation.lazy.LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.folders) { folder ->
                        androidx.compose.material3.AssistChip(
                            onClick = { onOpenFolder(folder.id) },
                            label = { Text("${folder.name} (${folder.itemCount})") }
                        )
                    }
                }
            }

            state.hideProgress?.let { progress ->
                when (progress) {
                    is HideProgress.InProgress -> {
                        Column(Modifier.padding(12.dp)) {
                            Text(stringResource(R.string.encrypting_progress, progress.current, progress.total))
                            LinearProgressIndicator(
                                progress = { progress.current.toFloat() / progress.total },
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                            )
                        }
                    }
                    else -> {}
                }
            }

            if (state.items.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.empty_vault), textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(32.dp))
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(state.items, key = { it.id }) { item ->
                        VaultGridItem(
                            item = item,
                            selected = item.id in state.selection,
                            onTap = { onItemTap(item) },
                            onLongPress = { onItemLongPress(item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultGridItem(
    item: MediaItem,
    selected: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit
) {
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(onClick = onTap, onLongClick = onLongPress)
    ) {
        if (item.thumbnailPath != null) {
            // Thumbnails are stored encrypted; a real implementation decrypts them
            // via a custom Coil Fetcher (see docs/ENCRYPTED_THUMBNAILS.md) rather
            // than pointing AsyncImage at the raw path directly.
            EncryptedThumbnail(item)
        } else {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (item.mediaType == MediaType.VIDEO) Icons.Default.PlayCircle else Icons.Default.Image,
                    contentDescription = null
                )
            }
        }

        if (item.mediaType == MediaType.VIDEO) {
            Icon(
                Icons.Default.PlayCircle,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        if (selected) {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            )
        }
    }
}

@Composable
private fun EncryptedThumbnail(item: MediaItem) {
    // Placeholder visual: wire this to the decrypting Coil Fetcher for production use.
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant))
}
