/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

import com.monicahq.android.auth.SessionManager
import com.monicahq.android.auth.SessionState
import com.monicahq.android.network.ApiResult
import com.monicahq.android.offline.Cached
import com.monicahq.android.offline.OfflineCopy
import com.monicahq.android.offline.Owner
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/**
 * The account's logs and the emails sent on its behalf, read page by page from `GET /logs` and
 * `GET /emails-sent`, and one email's copy from `GET /emails-sent/{id}`
 * (specs/019-account-logs/contracts/api.md). Everything is read only. Each list, and each email
 * opened, is kept in the offline copy as one part, so both screens read offline (research R4).
 *
 * The client is taken from [sessions] at each call and never kept, as in the other repositories.
 */
class AccountLogsRepository(
    private val sessions: SessionManager,
    private val offlineCopy: OfflineCopy,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    suspend fun cachedActivity(): Cached<Page<LogEntry>>? = cached(AccountPart.Activity, logPage)

    /** The newest entries. */
    suspend fun activity(): ApiResult<Page<LogEntry>> = first(AccountPart.Activity, LOGS, PAGE_SIZE, ::parseLogAnswer, logPage) { it.id }

    /** The next entries after [loaded], appended to them. */
    suspend fun moreActivity(loaded: Page<LogEntry>): ApiResult<Page<LogEntry>> =
        more(AccountPart.Activity, LOGS, loaded, ::parseLogAnswer, logPage) { it.id }

    suspend fun cachedLatestEmails(): Cached<Page<EmailSent>>? = cached(AccountPart.LatestEmails, emailPage)

    /** The [LATEST_EMAILS] most recently sent, and how many there are in all. */
    suspend fun latestEmails(): ApiResult<Page<EmailSent>> =
        first(AccountPart.LatestEmails, EMAILS, LATEST_EMAILS, ::parseEmailAnswer, emailPage) { it.id }

    suspend fun cachedEmails(): Cached<Page<EmailSent>>? = cached(AccountPart.Emails, emailPage)

    suspend fun emails(): ApiResult<Page<EmailSent>> = first(AccountPart.Emails, EMAILS, PAGE_SIZE, ::parseEmailAnswer, emailPage) { it.id }

    suspend fun moreEmails(loaded: Page<EmailSent>): ApiResult<Page<EmailSent>> =
        more(AccountPart.Emails, EMAILS, loaded, ::parseEmailAnswer, emailPage) { it.id }

    /**
     * Email [id] with its copy. When the instance cannot give it, the copy kept when it was last read
     * is given instead, with the time it was read; with none, the failure.
     */
    suspend fun email(id: String): ApiResult<Cached<EmailCopy>> {
        val owner = owner() ?: return ApiResult.Discarded
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val part = AccountPart.Email(id)
        return when (val result = client.get("$EMAILS/$id") { parseEmailCopy(it) ?: error("no email") }) {
            is ApiResult.Success -> {
                val now = clock()
                offlineCopy.account.replace(owner, part, json.encodeToString(EmailCopy.serializer(), result.value), now)
                ApiResult.Success(Cached(result.value, now))
            }

            is ApiResult.Failed -> {
                cached(part, EmailCopy.serializer())?.let { ApiResult.Success(it) } ?: result
            }

            else -> {
                @Suppress("UNCHECKED_CAST")
                result as ApiResult<Cached<EmailCopy>>
            }
        }
    }

    private suspend fun <T> first(
        part: AccountPart,
        path: String,
        perPage: Int,
        parse: (String) -> Answer<T>,
        serializer: KSerializer<Page<T>>,
        id: (T) -> String,
    ): ApiResult<Page<T>> {
        val owner = owner() ?: return ApiResult.Discarded
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val result = client.get("$path?page=1&per_page=$perPage", parse)
        if (result !is ApiResult.Success) {
            @Suppress("UNCHECKED_CAST")
            return result as ApiResult<Page<T>>
        }
        return ApiResult.Success(result.value.firstPage(id).also { keep(owner, part, it, serializer) })
    }

    private suspend fun <T> more(
        part: AccountPart,
        path: String,
        loaded: Page<T>,
        parse: (String) -> Answer<T>,
        serializer: KSerializer<Page<T>>,
        id: (T) -> String,
    ): ApiResult<Page<T>> {
        val number = loaded.nextPage ?: return ApiResult.Success(loaded)
        val owner = owner() ?: return ApiResult.Discarded
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val result = client.get("$path?page=$number&per_page=$PAGE_SIZE", parse)
        if (result !is ApiResult.Success) {
            @Suppress("UNCHECKED_CAST")
            return result as ApiResult<Page<T>>
        }
        return ApiResult.Success(loaded.append(result.value, number, id).also { keep(owner, part, it, serializer) })
    }

    private suspend fun <T> keep(
        owner: Owner,
        part: AccountPart,
        value: T,
        serializer: KSerializer<T>,
    ) = offlineCopy.account.replace(owner, part, json.encodeToString(serializer, value), clock())

    /** The part kept on the phone; content that cannot be read back (an older format) is no copy. */
    private suspend fun <T> cached(
        part: AccountPart,
        serializer: KSerializer<T>,
    ): Cached<T>? {
        val kept = offlineCopy.account.one(part) ?: return null
        return runCatching { json.decodeFromString(serializer, kept.value) }.getOrNull()?.let { Cached(it, kept.syncedAt) }
    }

    /** Whom an answer will be kept for; taken before the call, so a later sign-out drops the write. */
    private fun owner(): Owner? = (sessions.state.value as? SessionState.SignedIn)?.let { Owner(it.instanceUrl, it.user.id) }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        val logPage = Page.serializer(LogEntry.serializer())
        val emailPage = Page.serializer(EmailSent.serializer())

        const val LOGS = "/api/v1/logs"
        const val EMAILS = "/api/v1/emails-sent"

        /** Rows in one page: the API's default (research R2). */
        const val PAGE_SIZE = 25
    }
}
