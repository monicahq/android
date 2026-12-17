/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

import com.monicahq.android.auth.AuthError
import com.monicahq.android.contact.SearchFailure
import com.monicahq.android.contact.searchFailure
import com.monicahq.android.contact.shouldLoadMore
import com.monicahq.android.network.ApiResult
import com.monicahq.android.offline.Cached
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit

// The account's logs and the emails sent on its behalf (specs/019-account-logs/data-model.md).

/** One thing that happened on the account. The instance writes [description] in the account's language. */
@Serializable
data class LogEntry(
    val id: String,
    val author: String,
    /** A key such as `vault_created`; any key is shown as it comes, the set grows with the product. */
    val action: String,
    val description: String,
    /** Null for what the application did on its own. */
    val ipAddress: String?,
    /** Milliseconds. */
    val createdAt: Long,
)

/** Where an email got to, as the instance reads its delivery moments. */
enum class DeliveryStatus(
    val stored: String,
) {
    Delivered("delivered"),
    Sent("sent"),
    Bounced("bounced"),
    Complained("complained"),
    ;

    companion object {
        /** Null for a status this app does not know yet: the row shows without one. */
        fun from(stored: String?): DeliveryStatus? = entries.firstOrNull { it.stored == stored }
    }
}

/** One email sent on behalf of the account, as a list row: never its copy. */
@Serializable
data class EmailSent(
    val id: String,
    /** Null for an email recorded before subjects were kept. */
    val subject: String?,
    val emailAddress: String,
    val status: DeliveryStatus?,
    /** Milliseconds; null for an email recorded before sending times were kept. */
    val sentAt: Long?,
)

/** The copy of one email as it was sent: HTML the instance cleaned, links removed. */
@Serializable
data class EmailCopy(
    val id: String,
    val body: String?,
)

/** The rows loaded so far of a list the instance gives page by page, newest first. */
@Serializable
data class Page<T>(
    val items: List<T>,
    val total: Int,
    /** The page to ask for next; null once every row is loaded. */
    val nextPage: Int?,
)

/** One page as the instance answered it: the rows kept, its total, and how many rows came before any was dropped. */
data class Answer<T>(
    val items: List<T>,
    val total: Int,
    val received: Int,
)

/** The first page of a list; a row the instance repeats is shown once. */
fun <T> Answer<T>.firstPage(id: (T) -> String): Page<T> = Page(items.distinctBy(id), total, nextPage = null).withNext(1, received)

/**
 * [answer], page [page], appended to the rows loaded. A new row on top pushes older ones down, so a
 * page can repeat a row already loaded, never skip one: repeats are dropped (research R3).
 */
fun <T> Page<T>.append(
    answer: Answer<T>,
    page: Int,
    id: (T) -> String,
): Page<T> {
    val known = items.mapTo(mutableSetOf(), id)
    return copy(items = items + answer.items.filter { known.add(id(it)) }, total = answer.total).withNext(page, answer.received)
}

/** Where the next page starts: none once every row is loaded, or when a page came empty. */
private fun <T> Page<T>.withNext(
    page: Int,
    received: Int,
): Page<T> {
    val total = maxOf(total, items.size)
    return copy(total = total, nextPage = if (items.size < total && received > 0) page + 1 else null)
}

/** What the offline copy keeps for the logs, one part per list, and one per email opened (research R4). */
sealed interface AccountPart {
    val stored: String

    data object Activity : AccountPart {
        override val stored = "activity"
    }

    /** The address of the person's photo, or empty when they have none (specs/030-offline-photos). */
    data object Photo : AccountPart {
        override val stored = "photo"
    }

    data object LatestEmails : AccountPart {
        override val stored = "latest_emails"
    }

    data object Emails : AccountPart {
        override val stored = "emails"
    }

    data class Email(
        val id: String,
    ) : AccountPart {
        override val stored = "email:$id"
    }
}

// The instance's answers. A row missing what the screen needs is left out.

// A key the instance leaves out reads as null, without a default on every field: the row is then
// dropped by toEntry or toEmail, as the contract asks.
private val json =
    Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

fun parseLogAnswer(body: String): Answer<LogEntry> {
    val list = json.decodeFromString(LogList.serializer(), body)
    return Answer(list.data.mapNotNull { it.toEntry() }, list.meta.total, list.data.size)
}

fun parseEmailAnswer(body: String): Answer<EmailSent> {
    val list = json.decodeFromString(EmailList.serializer(), body)
    return Answer(list.data.mapNotNull { it.toEmail() }, list.meta.total, list.data.size)
}

fun parseEmailCopy(body: String): EmailCopy? {
    val email = json.decodeFromString(OneEmail.serializer(), body).data ?: return null
    return EmailCopy(email.id ?: return null, email.attributes?.body?.takeIf { it.isNotBlank() })
}

@Serializable
private data class PageMeta(
    val total: Int,
)

@Serializable
private data class LogList(
    val data: List<LogObject>,
    val meta: PageMeta,
)

@Serializable
private data class LogObject(
    val id: String?,
    val attributes: LogAttributes?,
)

@Serializable
private data class LogAttributes(
    val author: String?,
    val action: String?,
    val description: String?,
    @SerialName("ip_address") val ipAddress: String?,
    @SerialName("created_at") val createdAt: Long?,
)

private fun LogObject.toEntry(): LogEntry? {
    val a = attributes ?: return null
    return LogEntry(
        id = id ?: return null,
        author = a.author ?: return null,
        action = a.action ?: return null,
        description = a.description ?: return null,
        ipAddress = a.ipAddress?.takeIf { it.isNotBlank() },
        createdAt = TimeUnit.SECONDS.toMillis(a.createdAt ?: return null),
    )
}

@Serializable
private data class EmailList(
    val data: List<EmailObject>,
    val meta: PageMeta,
)

@Serializable
private data class OneEmail(
    val data: EmailObject?,
)

@Serializable
private data class EmailObject(
    val id: String?,
    val attributes: EmailAttributes?,
)

@Serializable
private data class EmailAttributes(
    val subject: String?,
    @SerialName("email_address") val emailAddress: String?,
    val body: String?,
    @SerialName("delivery_status") val deliveryStatus: String?,
    @SerialName("sent_at") val sentAt: Long?,
)

private fun EmailObject.toEmail(): EmailSent? {
    val a = attributes ?: return null
    return EmailSent(
        id = id ?: return null,
        subject = a.subject?.takeIf { it.isNotBlank() },
        emailAddress = a.emailAddress ?: return null,
        status = DeliveryStatus.from(a.deliveryStatus),
        sentAt = a.sentAt?.let(TimeUnit.SECONDS::toMillis),
    )
}

// What the screens show (data-model.md, "UI state").

/** How many emails the Logs screen shows, as the web does. */
const val LATEST_EMAILS = 5

/** A list of the logs screens. */
sealed interface ListState<out T> {
    data object Loading : ListState<Nothing>

    data class Loaded<T>(
        val page: Page<T>,
        /** Shown from the copy because the instance could not be reached: since when. */
        val staleSince: Long? = null,
    ) : ListState<T>

    /** No copy to show: the error, with Try again. */
    data class Failed(
        val error: AuthError,
    ) : ListState<Nothing>
}

/**
 * What a list shows once the instance answered [result], and the error to tell when it could not:
 * its answer; else the [copy] marked as not up to date; else what is [shown] already; else the error.
 * Leaving the signed-in screens changes nothing.
 */
fun <T> listAfter(
    result: ApiResult<Page<T>>,
    shown: ListState<T>,
    copy: Cached<Page<T>>?,
): Pair<ListState<T>, AuthError?> {
    val error =
        when (result) {
            is ApiResult.Success -> return ListState.Loaded(result.value) to null
            ApiResult.SessionEnded, ApiResult.Discarded -> return shown to null
            is ApiResult.Failed -> result.error
            is ApiResult.Invalid, ApiResult.NotFound -> AuthError.ServerError
        }
    val next = copy?.let { ListState.Loaded(it.value, staleSince = it.syncedAt) } ?: (shown as? ListState.Loaded) ?: ListState.Failed(error)
    return next to error
}

/** Row [index] of this list is on screen, with [loadingMore] and [loadMoreError]: is the next page asked? */
fun ListState<*>.wantsMoreAt(
    index: Int,
    loadingMore: Boolean,
    loadMoreError: AuthError?,
): Boolean {
    val shown = this as? ListState.Loaded ?: return false
    // From the copy, the rest needs the instance: nothing is asked. A failure waits for "Try again".
    if (shown.staleSince != null || loadMoreError != null) return false
    return shouldLoadMore(index, shown.page.items.size, shown.page.nextPage != null, loadingMore)
}

/**
 * What the answer for the next page of [shown] changes: the list grown (null: unchanged), and the
 * error that ends it (null: nothing to say).
 */
fun <T> moreAfter(
    result: ApiResult<Page<T>>,
    shown: ListState.Loaded<T>,
): Pair<ListState.Loaded<T>?, AuthError?> =
    when (result) {
        is ApiResult.Success -> shown.copy(page = result.value) to null
        is ApiResult.Failed -> null to result.error
        is ApiResult.Invalid, ApiResult.NotFound -> null to AuthError.ServerError
        ApiResult.SessionEnded, ApiResult.Discarded -> null to null
    }

/** What an opened email shows once the instance (or the copy) answered; null when the app is leaving the signed-in screens. */
fun emailAfter(result: ApiResult<Cached<EmailCopy>>): EmailCopyState? =
    when (result) {
        is ApiResult.Success -> EmailCopyState.Shown(result.value.value.body)
        is ApiResult.Failed -> emailFailure(result.error)
        is ApiResult.Invalid, ApiResult.NotFound -> EmailCopyState.Failed(AuthError.ServerError)
        ApiResult.SessionEnded, ApiResult.Discarded -> null
    }

/** An opened email. */
sealed interface EmailCopyState {
    data object Loading : EmailCopyState

    /** [body] is null for an email recorded before copies were kept: the note shows alone. */
    data class Shown(
        val body: String?,
    ) : EmailCopyState

    /** Offline, and never read before. */
    data object NeedsConnection : EmailCopyState

    data class Failed(
        val error: AuthError,
    ) : EmailCopyState
}

/** A tap on email [id]: a closed one opens and loads, an open one closes, whatever it showed. */
fun Map<String, EmailCopyState>.toggled(id: String): Map<String, EmailCopyState> =
    if (id in
        this
    ) {
        this - id
    } else {
        this + (id to EmailCopyState.Loading)
    }

/** What email [id] shows once answered; dropped when the person closed it meanwhile. */
fun Map<String, EmailCopyState>.answered(
    id: String,
    state: EmailCopyState,
): Map<String, EmailCopyState> = if (id in this) this + (id to state) else this

/** What an email the instance could not give, and that was never kept, shows. */
fun emailFailure(error: AuthError): EmailCopyState =
    when (searchFailure(error)) {
        SearchFailure.NeedsConnection -> EmailCopyState.NeedsConnection
        is SearchFailure.Other -> EmailCopyState.Failed(error)
    }

/** The Logs screen: the activity, and the latest emails, loaded independently. */
data class LogsUiState(
    val activity: ListState<LogEntry> = ListState.Loading,
    val emails: ListState<EmailSent> = ListState.Loading,
    val loadingMore: Boolean = false,
    /** The next page of the activity failed: a "Try again" row ends it. */
    val loadMoreError: AuthError? = null,
    val refreshing: Boolean = false,
    /** A pull to refresh failed: said once, then cleared. */
    val refreshError: AuthError? = null,
    val openEmails: Map<String, EmailCopyState> = emptyMap(),
) {
    /** When what is shown comes from the copy: the older of the two lists' dates; else null. */
    val staleSince: Long?
        get() = listOfNotNull(activity.staleSince, emails.staleSince).minOrNull()

    /** The activity is shown from the copy and holds more than was kept: the rest needs the instance. */
    val moreNeedsConnection: Boolean get() = activity.needsConnectionForMore

    val showBrowseAll: Boolean get() = ((emails as? ListState.Loaded)?.page?.total ?: 0) > LATEST_EMAILS
}

/** The Emails sent screen: every email, page by page. */
data class EmailsSentUiState(
    val list: ListState<EmailSent> = ListState.Loading,
    val loadingMore: Boolean = false,
    val loadMoreError: AuthError? = null,
    val refreshing: Boolean = false,
    val refreshError: AuthError? = null,
    val openEmails: Map<String, EmailCopyState> = emptyMap(),
) {
    val staleSince: Long? get() = list.staleSince

    val moreNeedsConnection: Boolean get() = list.needsConnectionForMore
}

private val ListState<*>.staleSince: Long? get() = (this as? ListState.Loaded)?.staleSince

private val ListState<*>.needsConnectionForMore: Boolean
    get() = this is ListState.Loaded && staleSince != null && page.nextPage != null
