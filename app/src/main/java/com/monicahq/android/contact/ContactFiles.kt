/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.auth.AuthError
import com.monicahq.android.auth.SessionManager
import com.monicahq.android.network.ApiResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/** What downloading a field's file gave. */
sealed interface FileResult {
    /** Written to [path], ready to hand to another app. */
    data class Saved(
        val path: File,
        val mimeType: String?,
    ) : FileResult

    /** The instance could not be reached. */
    data object Offline : FileResult

    /** Refused, gone, or nobody signed in. */
    data object Failed : FileResult
}

/**
 * The files a contact's fields hold, downloaded only when the person opens one, so another app of
 * the phone can show it (specs/011-contact-template-pages, research R8). They are written under
 * [folder], in the app's cache (never backed up), one folder per file, and erased with the offline
 * copy at every session end; a file older than a day is removed at the next download.
 */
class ContactFiles(
    private val sessions: SessionManager,
    private val folder: File,
    private val dispatcher: CoroutineDispatcher,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    suspend fun download(file: FieldFile): FileResult {
        val url = file.contentUrl ?: return FileResult.Failed
        val client = sessions.apiClient() ?: return FileResult.Failed
        val bytes =
            when (val result = client.getBytes(url)) {
                is ApiResult.Success -> result.value
                is ApiResult.Failed -> return if (result.error in UNREACHABLE) FileResult.Offline else FileResult.Failed
                else -> return FileResult.Failed
            }
        return withContext(dispatcher) {
            removeOld()
            val target = File(File(folder, safeName(file.id)), safeName(file.name))
            target.parentFile?.mkdirs()
            target.writeBytes(bytes)
            FileResult.Saved(target, file.mimeType)
        }
    }

    /** Deletes every file opened, as the offline copy's erasure does. */
    fun erase() {
        folder.deleteRecursively()
    }

    private fun removeOld() {
        val limit = clock() - MAX_AGE
        folder.listFiles()?.filter { it.lastModified() < limit }?.forEach { it.deleteRecursively() }
    }

    companion object {
        /** The folder under the cache, the only one the FileProvider shares (`res/xml/file_paths.xml`). */
        const val FOLDER = "opened-files"

        val MAX_AGE = TimeUnit.DAYS.toMillis(1)

        /** The errors that mean the instance could not be reached. */
        private val UNREACHABLE = setOf(AuthError.Unreachable, AuthError.Timeout)

        /** A name that stays inside its folder: no separator, no `..`, never empty. */
        internal fun safeName(name: String): String {
            val cleaned = name.replace(Regex("[/\\\\\u0000]"), "_").trim().trimStart('.')
            return cleaned.ifEmpty { "file" }
        }
    }
}
