/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.network

import com.monicahq.android.account.parseUserAnswer
import com.monicahq.android.auth.Access
import com.monicahq.android.auth.AuthError
import com.monicahq.android.auth.SessionManager
import com.monicahq.android.auth.SignedInUser
import com.monicahq.android.instance.sameOrigin
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Dispatcher
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody

/** The outcome of a request to the instance. */
sealed interface ApiResult<out T> {
    data class Success<T>(
        val value: T,
    ) : ApiResult<T>

    /** Offline, unreachable, not allowed, moved or failing: the session goes on. */
    data class Failed(
        val error: AuthError,
    ) : ApiResult<Nothing>

    /** The session was ended by the instance; the app is back on the welcome screen. */
    data object SessionEnded : ApiResult<Nothing>

    /** The person logged out or switched instance while the request was running. */
    data object Discarded : ApiResult<Nothing>

    /** 404: what was asked for does not exist, or no longer does, or belongs to somebody else. */
    data object NotFound : ApiResult<Nothing>

    /**
     * 422: the instance refused what was sent. [message] and [fields] (the first message of each
     * field at fault) are the instance's own words, in the language of the account.
     */
    data class Invalid(
        val message: String,
        val fields: Map<String, String> = emptyMap(),
    ) : ApiResult<Nothing>
}

/**
 * Talks to the Monica API of one instance, for one session. Credentials are only ever added to
 * requests for [instanceUrl]'s origin, redirects are never followed, and once the session changes
 * its calls are cancelled and their results discarded. Get it from [SessionManager.apiClient].
 */
class ApiClient internal constructor(
    val instanceUrl: String,
    private val generation: Int,
    private val sessions: SessionManager,
    httpClient: OkHttpClient,
) {
    /** A dispatcher of its own, so switching instance cancels exactly this session's calls. */
    private val client = httpClient.newBuilder().dispatcher(Dispatcher()).build()
    private val origin = instanceUrl.toHttpUrl()

    internal fun cancelAll() = client.dispatcher.cancelAll()

    /** Keeps [user] with this client's session, if it is still the current one (specs/017). */
    internal suspend fun keepUser(user: SignedInUser) = sessions.updateUser(generation, user)

    /** The instance deleted the account: ends this client's session without telling it (specs/017, R8). */
    internal suspend fun accountDeleted() = sessions.accountDeleted(generation)

    /** `GET /api/v1/me`: the person signed in. */
    suspend fun me(): ApiResult<SignedInUser> = get("/api/v1/me") { body -> parseUserAnswer(body).user }

    /** `GET` [path] (from `/api/v1`), giving the body of a 2xx answer to [parse]. */
    internal suspend fun <T> get(
        path: String,
        parse: (String) -> T,
    ): ApiResult<T> = request((instanceUrl + path).toHttpUrl(), "GET", body = null, JSON_ACCEPT) { parse(it.decodeToString()) }

    /**
     * `GET` an image at the absolute [url] the instance gave (a contact's photo), as bytes. Only an
     * address of this instance's origin is asked for: any other is [ApiResult.NotFound] without a
     * request, so the token never leaves the instance.
     */
    internal suspend fun getImage(url: String): ApiResult<ByteArray> {
        val address = url.toHttpUrlOrNull()?.takeIf { it.sameOrigin(origin) } ?: return ApiResult.NotFound
        return request(address, "GET", body = null, IMAGE_ACCEPT) { it }
    }

    /**
     * `GET` a file at the absolute [url] the instance gave (a file a contact's field holds), as bytes,
     * whatever its type. Same origin rule as [getImage].
     */
    internal suspend fun getBytes(url: String): ApiResult<ByteArray> {
        val address = url.toHttpUrlOrNull()?.takeIf { it.sameOrigin(origin) } ?: return ApiResult.NotFound
        return request(address, "GET", body = null, ANY_ACCEPT) { it }
    }

    /**
     * `POST` [jsonBody] to [path]. Retried once after a renewal like a `GET`: the refused attempt
     * never reached the instance's logic, so nothing was created twice.
     */
    internal suspend fun <T> post(
        path: String,
        jsonBody: String,
        parse: (String) -> T,
    ): ApiResult<T> =
        request((instanceUrl + path).toHttpUrl(), "POST", jsonBody.toRequestBody(JSON), JSON_ACCEPT) {
            parse(it.decodeToString())
        }

    /**
     * `PUT` [jsonBody] to [path]. Retried once after a renewal like a `POST`: the refused attempt
     * never reached the instance's logic.
     */
    internal suspend fun <T> put(
        path: String,
        jsonBody: String,
        parse: (String) -> T,
    ): ApiResult<T> =
        request((instanceUrl + path).toHttpUrl(), "PUT", jsonBody.toRequestBody(JSON), JSON_ACCEPT) { parse(it.decodeToString()) }

    /**
     * `DELETE` [path], for an answer without a body worth reading (204). Retried once after a renewal
     * like a `PUT`: the refused attempt never reached the instance's logic.
     */
    internal suspend fun delete(path: String): ApiResult<Unit> =
        request((instanceUrl + path).toHttpUrl(), "DELETE", body = null, JSON_ACCEPT) { }

    /**
     * `DELETE` [path] with [jsonBody] (the account, with the password that proves it is the person's,
     * specs/017), giving the body of a 2xx answer to [parse]. Retried once after a renewal like a `PUT`.
     */
    internal suspend fun <T> deleteWith(
        path: String,
        jsonBody: String,
        parse: (String) -> T,
    ): ApiResult<T> =
        request((instanceUrl + path).toHttpUrl(), "DELETE", jsonBody.toRequestBody(JSON), JSON_ACCEPT) { parse(it.decodeToString()) }

    /** `DELETE` [path], giving the body of a 2xx answer to [parse] (a contact's photo removed). */
    internal suspend fun <T> deleteFor(
        path: String,
        parse: (String) -> T,
    ): ApiResult<T> = request((instanceUrl + path).toHttpUrl(), "DELETE", body = null, JSON_ACCEPT) { parse(it.decodeToString()) }

    /**
     * `POST` one file to [path] as `multipart/form-data`, in the form field [field] (a contact's
     * photo). The bytes are held in memory, so the body can be sent again after a renewal.
     */
    internal suspend fun <T> postFile(
        path: String,
        field: String,
        file: SentFile,
        parse: (String) -> T,
    ): ApiResult<T> {
        val body =
            MultipartBody
                .Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(field, file.name, file.bytes.toRequestBody(file.mediaType.toMediaType()))
                .build()
        return request((instanceUrl + path).toHttpUrl(), "POST", body, JSON_ACCEPT) { parse(it.decodeToString()) }
    }

    /**
     * `POST` a `multipart/form-data` form to [path]: [fields] as text parts, in order, and [files] by
     * their form key (a section of a contact holding a file, specs/016). The bytes are held in memory,
     * so the body can be sent again after a renewal.
     */
    internal suspend fun <T> postForm(
        path: String,
        fields: List<Pair<String, String>>,
        files: Map<String, SentFile>,
        parse: (String) -> T,
    ): ApiResult<T> {
        val builder = MultipartBody.Builder().setType(MultipartBody.FORM)
        fields.forEach { (key, value) -> builder.addFormDataPart(key, value) }
        files.forEach { (key, file) -> builder.addFormDataPart(key, file.name, file.bytes.toRequestBody(file.mediaType.toMediaType())) }
        return request((instanceUrl + path).toHttpUrl(), "POST", builder.build(), JSON_ACCEPT) { parse(it.decodeToString()) }
    }

    private suspend fun <T> request(
        url: okhttp3.HttpUrl,
        method: String,
        body: RequestBody?,
        accept: String,
        parse: (ByteArray) -> T,
    ): ApiResult<T> {
        val token =
            when (val access = sessions.access(generation)) {
                is Access.Token -> access.value
                Access.Ended -> return ApiResult.SessionEnded
                Access.Discarded -> return ApiResult.Discarded
                is Access.Failed -> return ApiResult.Failed(access.error)
            }
        val first = send(url, method, token, body, accept)
        if (first !is Sent.Answer || first.code != 401) return finish(first, parse)

        // Only an explicit "not authenticated" from this instance renews access, and only once.
        val renewed =
            when (val access = sessions.refresh(generation, token)) {
                is Access.Token -> access.value
                Access.Ended -> return ApiResult.SessionEnded
                Access.Discarded -> return ApiResult.Discarded
                is Access.Failed -> return ApiResult.Failed(access.error)
            }
        val second = send(url, method, renewed, body, accept)
        if (second is Sent.Answer && second.code == 401) {
            sessions.rejected(generation)
            return ApiResult.SessionEnded
        }
        return finish(second, parse)
    }

    private sealed interface Sent {
        class Answer(
            val code: Int,
            val body: ByteArray,
        ) : Sent

        data class Failure(
            val error: AuthError,
        ) : Sent
    }

    private suspend fun send(
        url: okhttp3.HttpUrl,
        method: String,
        token: String,
        body: RequestBody?,
        accept: String,
    ): Sent {
        val request = Request.Builder().url(url).header("Accept", accept)
        request.method(method, body)
        if (url.sameOrigin(origin)) request.header("Authorization", "Bearer $token")
        return try {
            client.newCall(request.build()).fetch().let { Sent.Answer(it.code, it.bytes) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Sent.Failure(AuthError.from(e))
        }
    }

    private suspend fun <T> finish(
        sent: Sent,
        parse: (ByteArray) -> T,
    ): ApiResult<T> {
        if (!sessions.isCurrent(generation)) return ApiResult.Discarded
        // An answer the instance only gives to an accepted token proves the session still holds
        // (the offline copy's 30-day limit). A redirect or a server error proves nothing.
        if (sent is Sent.Answer && sent.code in PROOF_OF_SESSION) sessions.contacted()
        return when (sent) {
            is Sent.Failure -> {
                ApiResult.Failed(sent.error)
            }

            is Sent.Answer -> {
                when (sent.code) {
                    in 200..299 -> {
                        runCatching { ApiResult.Success(parse(sent.body)) }.getOrElse { ApiResult.Failed(AuthError.ServerError) }
                    }

                    in 300..399 -> {
                        ApiResult.Failed(AuthError.Moved)
                    }

                    403 -> {
                        ApiResult.Failed(AuthError.NotAllowed)
                    }

                    404 -> {
                        ApiResult.NotFound
                    }

                    422 -> {
                        runCatching { invalid(sent.body.decodeToString()) }.getOrElse { ApiResult.Failed(AuthError.ServerError) }
                    }

                    429 -> {
                        ApiResult.Failed(AuthError.TooManyRequests)
                    }

                    503 -> {
                        ApiResult.Failed(AuthError.Unavailable)
                    }

                    else -> {
                        ApiResult.Failed(AuthError.ServerError)
                    }
                }
            }
        }
    }

    private fun invalid(body: String): ApiResult.Invalid {
        val refusal = json.decodeFromString(RefusalDocument.serializer(), body)
        return ApiResult.Invalid(
            message = refusal.message,
            fields = refusal.errors.mapNotNull { (field, messages) -> messages.firstOrNull()?.let { field to it } }.toMap(),
        )
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        val PROOF_OF_SESSION = (200..299) + listOf(403, 404, 422)
        val JSON = "application/json".toMediaType()
        const val JSON_ACCEPT = "application/json"
        const val IMAGE_ACCEPT = "image/*"
        const val ANY_ACCEPT = "*/*"
    }
}

/** A file sent to the instance: its bytes, what they are, and the name the form gives it. */
class SentFile(
    val bytes: ByteArray,
    val mediaType: String,
    val name: String,
)

/** Monica's answer to a refused request: a message, and with 422 the fields at fault. */
@Serializable
private data class RefusalDocument(
    val message: String,
    val errors: Map<String, List<String>> = emptyMap(),
)
