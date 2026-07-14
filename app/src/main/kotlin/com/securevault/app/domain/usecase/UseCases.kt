package com.securevault.app.domain.usecase

import android.net.Uri
import com.securevault.app.domain.model.AuthResult
import com.securevault.app.domain.model.Folder
import com.securevault.app.domain.model.MediaItem
import com.securevault.app.domain.repository.AuthRepository
import com.securevault.app.domain.repository.HideProgress
import com.securevault.app.domain.repository.VaultRepository
import kotlinx.coroutines.flow.Flow
import java.io.File
import javax.inject.Inject

/** Authenticates a PIN attempt against real/decoy credentials with lockout handling. */
class AuthenticateUseCase @Inject constructor(
    private val authRepository: AuthRepository
) {
    suspend operator fun invoke(pin: String): AuthResult = authRepository.verifyPin(pin)
}

/** First-run PIN setup. */
class SetupPinUseCase @Inject constructor(
    private val authRepository: AuthRepository
) {
    suspend operator fun invoke(pin: String) = authRepository.setupRealPin(pin)
}

class SetupDecoyPinUseCase @Inject constructor(
    private val authRepository: AuthRepository
) {
    suspend operator fun invoke(pin: String): Boolean = authRepository.setupDecoyPin(pin)
}

class ChangePinUseCase @Inject constructor(
    private val authRepository: AuthRepository
) {
    suspend operator fun invoke(currentPin: String, newPin: String): Boolean =
        authRepository.changePin(currentPin, newPin)
}

/** Observes the current vault (real or decoy) contents, optionally scoped to a folder. */
class GetVaultItemsUseCase @Inject constructor(
    private val vaultRepository: VaultRepository
) {
    operator fun invoke(folderId: Long?, decoy: Boolean): Flow<List<MediaItem>> =
        vaultRepository.observeVault(folderId, decoy)
}

class SearchVaultUseCase @Inject constructor(
    private val vaultRepository: VaultRepository
) {
    operator fun invoke(query: String, mediaType: String?, decoy: Boolean): Flow<List<MediaItem>> =
        vaultRepository.search(query, mediaType, decoy)
}

/** Encrypts one or more picked media URIs into the vault. */
class HideMediaUseCase @Inject constructor(
    private val vaultRepository: VaultRepository
) {
    operator fun invoke(uris: List<Uri>, folderId: Long?, deleteOriginal: Boolean, decoy: Boolean): Flow<HideProgress> =
        vaultRepository.hideMedia(uris, folderId, deleteOriginal, decoy)
}

/** Decrypts an item back out to the public gallery and removes it from the vault. */
class UnhideMediaUseCase @Inject constructor(
    private val vaultRepository: VaultRepository
) {
    suspend operator fun invoke(item: MediaItem, decoy: Boolean): Boolean =
        vaultRepository.unhideToGallery(item, decoy)
}

class DeleteMediaUseCase @Inject constructor(
    private val vaultRepository: VaultRepository
) {
    suspend operator fun invoke(item: MediaItem, decoy: Boolean): Boolean =
        vaultRepository.deletePermanently(item, decoy)
}

/** Decrypts to a scratch temp file for in-app viewing or sharing (never touches the gallery). */
class DecryptForViewingUseCase @Inject constructor(
    private val vaultRepository: VaultRepository
) {
    suspend operator fun invoke(item: MediaItem, decoy: Boolean): File =
        vaultRepository.decryptToTempFile(item, decoy)
}

class VerifyIntegrityUseCase @Inject constructor(
    private val vaultRepository: VaultRepository
) {
    suspend operator fun invoke(item: MediaItem, decoy: Boolean): Boolean =
        vaultRepository.verifyIntegrity(item, decoy)
}

class ManageFoldersUseCase @Inject constructor(
    private val vaultRepository: VaultRepository
) {
    fun observe(decoy: Boolean): Flow<List<Folder>> = vaultRepository.observeFolders(decoy)
    suspend fun create(name: String, decoy: Boolean): Folder = vaultRepository.createFolder(name, decoy)
    suspend fun delete(folderId: Long) = vaultRepository.deleteFolder(folderId)
}
