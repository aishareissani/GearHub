package org.umn.gearhub.data.repository

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.umn.gearhub.data.remote.SupabaseRemoteDataSource
import org.umn.gearhub.util.isLocalFilePath
import java.io.File
import java.util.UUID

/**
 * Handles local photo staging (for offline-first uploads) and remote Supabase Storage uploads.
 */
class MediaRepository(
    context: Context,
    private val remote: SupabaseRemoteDataSource
) {
    private val appContext = context.applicationContext
    private val pendingDir: File
        get() = File(appContext.filesDir, "pending_uploads").apply { mkdirs() }

    /**
     * Copies content URIs into app-private storage so they remain readable across process restarts
     * and offline intervals until [org.umn.gearhub.data.sync.SyncWorker] uploads them.
     */
    suspend fun stageImagesLocally(uris: List<Uri>, prefix: String): List<String> = withContext(Dispatchers.IO) {
        val paths = mutableListOf<String>()
        uris.forEachIndexed { index, uri ->
            val bytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Gagal membaca foto ke-${index + 1}")
            val file = File(pendingDir, "${prefix}_${UUID.randomUUID()}_$index.jpg")
            file.writeBytes(bytes)
            paths.add(file.absolutePath)
        }
        paths
    }

    /**
     * Uploads any staged local files to Supabase Storage, leaving existing HTTP URLs or drawable names untouched.
     */
    suspend fun uploadLocalFilesOrKeepUrls(pathsOrUrls: List<String>, bucket: String): List<String> =
        withContext(Dispatchers.IO) {
            pathsOrUrls.mapIndexed { index, source ->
                if (!isLocalFilePath(source)) {
                    source
                } else {
                    val file = File(source)
                    if (!file.exists()) {
                        throw IllegalStateException("File foto lokal tidak ditemukan: ${file.name}")
                    }
                    val remoteName = "${bucket}_${System.currentTimeMillis()}_${index}_${UUID.randomUUID().toString().take(8)}.jpg"
                    val url = remote.uploadImage(bucket, remoteName, file.readBytes())
                    file.delete()
                    url
                }
            }
        }

    suspend fun uploadConditionPhotos(rentalId: Int, uris: List<Uri>): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                uris.mapIndexed { index, uri ->
                    val bytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("Gagal membaca foto kondisi ke-${index + 1}")
                    val fileName = "condition_${rentalId}_${index}_${System.currentTimeMillis()}.jpg"
                    remote.uploadImage("conditions", fileName, bytes)
                }
            }
        }

    suspend fun uploadKtmVerificationPhotos(ktmUri: Uri?, selfieUri: Uri?): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                ktmUri?.let { uri ->
                    val bytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("Gagal membaca foto KTM")
                    remote.uploadImage("verifications", "ktm_${System.currentTimeMillis()}.jpg", bytes)
                }
                selfieUri?.let { uri ->
                    val bytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("Gagal membaca foto selfie")
                    remote.uploadImage("verifications", "selfie_${System.currentTimeMillis()}.jpg", bytes)
                }
                Unit
            }
        }
}
