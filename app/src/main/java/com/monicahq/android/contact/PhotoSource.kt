/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import android.content.ContentResolver
import android.content.Context
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** A photo chosen or taken on the phone, before it is checked (specs/014-contact-edit/data-model.md). */
class PickedPhoto(
    /** As the phone names its type, such as `image/jpeg`; null when unknown. */
    val mediaType: String?,
    /** Its content, or null when it is over [MAX_PHOTO_BYTES]. */
    val bytes: ByteArray?,
)

/** The most the instance takes for a contact's photo: 5 MB. */
const val MAX_PHOTO_BYTES = 5 * 1024 * 1024

/** The types the instance takes for a contact's photo. */
private val PHOTO_TYPES = setOf("image/jpeg", "image/png", "image/webp")

sealed interface PhotoCheck {
    class Ok(
        val bytes: ByteArray,
        val mediaType: String,
    ) : PhotoCheck

    data object WrongType : PhotoCheck

    data object TooBig : PhotoCheck
}

/** Whether the instance would take [picked], checked before sending it (research R4). */
fun checkPhoto(picked: PickedPhoto): PhotoCheck {
    val type = picked.mediaType?.lowercase()
    if (type !in PHOTO_TYPES || type == null) return PhotoCheck.WrongType
    val bytes = picked.bytes ?: return PhotoCheck.TooBig
    return PhotoCheck.Ok(bytes, type)
}

/** A file picked for a field (specs/016): its name and type as the phone gives them, and its bytes. */
class ReadFile(
    val name: String,
    val mediaType: String,
    /** Its size in bytes, counted up to one past the limit asked for. */
    val size: Long,
    /** Its content, or null when it is over the limit asked for. */
    val bytes: ByteArray?,
)

/** Reads photos and files the person picked or took. A fake stands for it in tests. */
interface PhotoSource {
    /** The photo at [uri], or null when it cannot be read. */
    suspend fun read(uri: String): PickedPhoto?

    /** The file at [uri], its bytes when it holds at most [limit] of them; null when it cannot be read. */
    suspend fun readFile(
        uri: String,
        limit: Long,
    ): ReadFile?

    /** Where the camera app writes the photo it takes. */
    fun cameraUri(): String

    /** Deletes the photo the camera app wrote, if any. */
    fun deleteCamera()
}

/**
 * The phone's photos, through its content resolver. The camera writes into the folder of opened
 * files, erased with the offline copy (specs/011).
 */
class ContentPhotoSource(
    private val context: Context,
    private val folder: File,
    private val dispatcher: CoroutineDispatcher,
) : PhotoSource {
    private val resolver: ContentResolver get() = context.contentResolver

    private val cameraFile: File get() = File(folder, CAMERA_FILE)

    override suspend fun read(uri: String): PickedPhoto? =
        withContext(dispatcher) {
            val parsed = uri.toUri()
            try {
                val type = resolver.getType(parsed) ?: if (parsed == cameraUri().toUri()) "image/jpeg" else null
                val input = resolver.openInputStream(parsed) ?: return@withContext null
                // One byte past the limit is enough to know it is too big.
                val read = input.use { readAtMost(it, MAX_PHOTO_BYTES + 1) }
                val bytes = read.takeIf { it.size <= MAX_PHOTO_BYTES }
                PickedPhoto(type, bytes)
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            }
        }

    override suspend fun readFile(
        uri: String,
        limit: Long,
    ): ReadFile? =
        withContext(dispatcher) {
            val parsed = uri.toUri()
            try {
                val type = resolver.getType(parsed) ?: "application/octet-stream"
                val name =
                    resolver.query(parsed, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    } ?: parsed.lastPathSegment ?: "file"
                val input = resolver.openInputStream(parsed) ?: return@withContext null
                val capped = minOf(limit, Int.MAX_VALUE.toLong() - 1).toInt()
                val read = input.use { readAtMost(it, capped + 1) }
                ReadFile(name, type, read.size.toLong(), read.takeIf { it.size <= capped })
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            }
        }

    override fun cameraUri(): String {
        folder.mkdirs()
        return FileProvider.getUriForFile(context, "${context.packageName}.files", cameraFile).toString()
    }

    override fun deleteCamera() {
        cameraFile.delete()
    }

    /** Up to [limit] bytes of [input]: `readNBytes` needs Android 13. */
    private fun readAtMost(
        input: java.io.InputStream,
        limit: Int,
    ): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER)
        while (out.size() < limit) {
            val count = input.read(buffer, 0, minOf(buffer.size, limit - out.size()))
            if (count < 0) break
            out.write(buffer, 0, count)
        }
        return out.toByteArray()
    }

    private companion object {
        const val BUFFER = 64 * 1024
        const val CAMERA_FILE = "camera.jpg"
    }
}
