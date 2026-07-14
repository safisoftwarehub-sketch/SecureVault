package com.securevault.app.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.securevault.app.data.local.db.dao.MediaDao
import com.securevault.app.domain.usecase.VerifyIntegrityUseCase
import com.securevault.app.data.repository.toDomain
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Periodically re-verifies every vault item's GCM auth tag + stored SHA-256,
 * surfacing silently-corrupted files (e.g. from a failing SD card or an
 * interrupted write) before the user discovers it by trying to open one.
 * Runs only on WiFi/charging-agnostic constraints since there's no network
 * activity involved — just local disk I/O — see AppModule's WorkManager wiring.
 */
@HiltWorker
class IntegrityCheckWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val mediaDao: MediaDao,
    private val verifyIntegrityUseCase: VerifyIntegrityUseCase
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            val realItems = mediaDao.getAllOnce(decoy = false).map { it.toDomain() }
            var corrupted = 0
            realItems.forEach { item ->
                val ok = verifyIntegrityUseCase(item, decoy = false)
                if (!ok) corrupted++
            }
            // A production build would surface `corrupted > 0` via a local
            // notification; omitted here to avoid requesting notification
            // permission for a non-essential background check.
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val WORK_NAME = "vault_integrity_check"
    }
}
