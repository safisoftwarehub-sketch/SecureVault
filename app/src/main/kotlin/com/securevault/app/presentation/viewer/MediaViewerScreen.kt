package com.securevault.app.presentation.viewer

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.securevault.app.domain.model.MediaType

/**
 * Displays a *decrypted, in-memory/temp-file* image or video. The temp file
 * lives under cache/decrypted and is securely wiped as soon as the viewer is
 * closed (see the navigation graph's DisposableEffect for the wipe call) —
 * plaintext never lingers on disk longer than the viewing session.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaViewerScreen(
    decryptedUri: Uri?,
    mediaType: MediaType,
    isVerifying: Boolean,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onVerifyIntegrity: () -> Unit
) {
    Scaffold(
        containerColor = Color.Black,
        topBar = {
            TopAppBar(
                title = { },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null, tint = Color.White) }
                },
                actions = {
                    IconButton(onClick = onVerifyIntegrity) { Icon(Icons.Default.VerifiedUser, null, tint = Color.White) }
                    IconButton(onClick = onShare) { Icon(Icons.Default.Share, null, tint = Color.White) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Black)
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            when {
                decryptedUri == null -> CircularProgressIndicator(color = Color.White)
                mediaType == MediaType.IMAGE -> AsyncImage(
                    model = decryptedUri,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                else -> VideoPlayerView(decryptedUri)
            }
            if (isVerifying) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun VideoPlayerView(uri: Uri) {
    // Kept dependency-light (no ExoPlayer/media3) by using the platform VideoView
    // via AndroidView — sufficient for local file playback with no streaming needs.
    androidx.compose.ui.viewinterop.AndroidView(
        factory = { context ->
            android.widget.VideoView(context).apply {
                setVideoURI(uri)
                setOnPreparedListener { it.isLooping = false; start() }
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}
