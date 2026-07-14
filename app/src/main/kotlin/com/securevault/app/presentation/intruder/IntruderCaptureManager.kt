package com.securevault.app.presentation.intruder

import android.content.Context
import android.content.pm.PackageManager
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.ProcessLifecycleOwner
import com.securevault.app.core.crypto.CryptoManager
import com.securevault.app.core.util.VaultStorage
import com.securevault.app.data.local.db.dao.IntruderDao
import com.securevault.app.data.local.db.entity.IntruderEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Silently captures a front-camera photo when a wrong PIN is entered, and
 * stores it AES-256-GCM encrypted alongside the rest of the vault (never in
 * the public gallery). Entirely optional — off by default, toggled in
 * Settings — and fails silently if no front camera is present or permission
 * hasn't been granted, since this is a bonus deterrent feature, not core
 * security.
 */
@Singleton
class IntruderCaptureManager @Inject constructor(
    private val context: Context,
    private val cryptoManager: CryptoManager,
    private val vaultStorage: VaultStorage,
    private val intruderDao: IntruderDao
) {
    fun captureIfPermitted() {
        val lifecycleOwner = ProcessLifecycleOwner.get()
        val hasPermission = ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        val hasFrontCamera = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FRONT)
        if (!hasPermission || !hasFrontCamera) return

        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                val imageCapture = ImageCapture.Builder().build()
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_FRONT_CAMERA, imageCapture)

                val tempFile = File(vaultStorage.tempDecryptedDir(), "intruder_${System.currentTimeMillis()}.jpg")
                val outputOptions = ImageCapture.OutputFileOptions.Builder(tempFile).build()
                imageCapture.takePicture(
                    outputOptions,
                    ContextCompat.getMainExecutor(context),
                    object : ImageCapture.OnImageSavedCallback {
                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                            encryptAndStore(tempFile)
                            provider.unbindAll()
                        }

                        override fun onError(exception: ImageCaptureException) {
                            tempFile.delete()
                            provider.unbindAll()
                        }
                    }
                )
            } catch (e: Exception) {
                // Camera unavailable/busy — silently skip, this is a best-effort feature.
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun encryptAndStore(rawFile: File) {
        try {
            val destFile = vaultStorage.newEncryptedFile(decoy = false, extensionHint = "jpg")
            rawFile.inputStream().use { input ->
                FileOutputStream(destFile).use { output ->
                    cryptoManager.encryptStream(input, output)
                }
            }
            rawFile.delete()
            @OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
            GlobalScope.launch(Dispatchers.IO) {
                intruderDao.insert(IntruderEntity(encryptedFilePath = destFile.absolutePath, capturedAt = System.currentTimeMillis()))
            }
        } catch (e: Exception) {
            rawFile.delete()
        }
    }
}
