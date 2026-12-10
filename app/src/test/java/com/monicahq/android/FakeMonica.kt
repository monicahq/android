/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android

import com.monicahq.android.contact.ContactJson
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okio.Buffer
import java.io.Closeable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * A Monica instance on MockWebServer, served under [basePath], answering like the real one:
 * status, OAuth description, token endpoint with rotating refresh tokens, revocation, and
 * `/api/v1/me` and the vault endpoints, which accept only the latest access token. Every request is recorded.
 */
class FakeMonica(
    private val basePath: String = "",
    private val tokenPrefix: String = "",
) : Closeable {
    private val server = MockWebServer()
    val requests = CopyOnWriteArrayList<RecordedRequest>()
    private val issued = AtomicInteger(0)

    /** The access token `/me` accepts; null refuses every token, as after a revocation. */
    @Volatile
    var validAccessToken: String? = null

    /** The refresh token the token endpoint accepts. */
    @Volatile
    var validRefreshToken: String? = null

    /** Replaces the answer to a path (relative to [basePath]), e.g. "/api/v1/status". */
    val overrides = mutableMapOf<String, (RecordedRequest) -> MockResponse>()

    /** Delay before the token endpoint answers, to let concurrent requests pile up. */
    @Volatile
    var tokenDelayMillis = 0L

    @Volatile
    var registrationEnabled = true

    @Volatile
    var minimumAndroidVersion: String? = null

    init {
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    requests += request
                    val path = request.url.encodedPath.removePrefix(basePath)
                    overrides[path]?.let { return it(request) }
                    return when (path) {
                        "/api/v1/status" -> json(status())
                        "/.well-known/oauth-authorization-server" -> json(metadata())
                        "/oauth/token" -> token(request)
                        "/oauth/revoke" -> revoke(request)
                        "/api/v1/me" -> me(request)
                        "/api/v1/me/email" -> changeEmail(request)
                        "/api/v1/me/photo" -> mePhoto(request, size = null)
                        "/api/v1/me/preferences" -> mePreferences(request)
                        "/api/v1/me/timezone" -> meTimezone(request)
                        "/api/v1/me/vault-list" -> meVaultList(request)
                        "/api/v1/languages" -> list(request, languages)
                        "/api/v1/timezones" -> list(request, timezones)
                        "/api/v1/vaults" -> if (request.method == "POST") createVault(request) else vaults(request)
                        else -> route(request, path)
                    }
                }
            }
        server.start()
    }

    /** The instance address, as a person would type it. */
    val url: String get() = server.url(basePath).toString().trimEnd('/')

    fun requestsTo(path: String): List<RecordedRequest> = requests.filter { it.url.encodedPath == basePath + path }

    fun form(request: RecordedRequest): Map<String, String> =
        request.body
            ?.utf8()
            .orEmpty()
            .split('&')
            .filter { it.isNotEmpty() }
            .associate {
                java.net.URLDecoder.decode(it.substringBefore('='), "UTF-8") to java.net.URLDecoder.decode(it.substringAfter('='), "UTF-8")
            }

    fun status(): String =
        """
        {"status":"ok","version":"5.3.0","instance":"monica.test","mobile":{"api_version":1,"client_id":"$CLIENT_ID",
        "scope":"api","registration_enabled":$registrationEnabled,
        "minimum_android_version":${minimumAndroidVersion?.let { "\"$it\"" } ?: "null"}}}
        """.trimIndent()

    fun metadata(issuer: String = url): String =
        """
        {"issuer":"$issuer","authorization_endpoint":"$url/oauth/authorize","token_endpoint":"$url/oauth/token",
        "revocation_endpoint":"$url/oauth/revoke","code_challenge_methods_supported":["S256"],
        "scopes_supported":["mcp:use"],"prompt_values_supported":["none","login","consent","create"]}
        """.trimIndent()

    private fun token(request: RecordedRequest): MockResponse {
        if (tokenDelayMillis > 0) Thread.sleep(tokenDelayMillis)
        val form = form(request)
        val accepted =
            when (form["grant_type"]) {
                "authorization_code" -> form["code"] == CODE
                "refresh_token" -> form["refresh_token"] != null && form["refresh_token"] == validRefreshToken
                else -> false
            }
        if (!accepted) return json("""{"error":"invalid_grant"}""", code = 400)
        val n = issued.incrementAndGet()
        val access = "${tokenPrefix}access-$n"
        val refresh = "${tokenPrefix}refresh-$n"
        validAccessToken = access
        validRefreshToken = refresh
        return json("""{"token_type":"Bearer","expires_in":3600,"access_token":"$access","refresh_token":"$refresh"}""")
    }

    private fun revoke(request: RecordedRequest): MockResponse {
        if (form(request)["token"] == validRefreshToken) {
            validAccessToken = null
            validRefreshToken = null
        }
        return MockResponse.Builder().code(200).build()
    }

    private fun authorized(request: RecordedRequest): Boolean {
        val token = validAccessToken
        return token != null && request.headers["Authorization"] == "Bearer $token"
    }

    private fun unauthenticated() = json("""{"message":"Unauthenticated."}""", code = 401)

    private fun notFound() = json("""{"message":"Not found."}""", code = 404)

    /** The signed-in person, as `/me` describes them (specs/017-settings-menu-profile). */
    data class Person(
        val firstName: String = "Jane",
        val lastName: String = "Doe",
        val email: String = "jane@example.com",
        val emailVerified: Boolean = true,
        /** Null for an account made through SSO or a passkey. */
        val password: String? = PASSWORD,
        val photo: ByteArray? = null,
        val uploadsAvailable: Boolean = true,
        val hasSubscription: Boolean = false,
        val timezone: String = "Europe/Paris",
        val locale: String? = "en",
        val timeFormat: String = "24",
        val dateFormat: String? = null,
        val numberFormat: String? = null,
        val readableAddresses: Boolean = true,
        val showsVaultList: Boolean = true,
    )

    /**
     * Whether the instance has Monica's preferences endpoints (Story 0 of specs/018): the user answer
     * then carries every preference, and `/me/preferences`, `/languages` and `/timezones` answer.
     * `/me/timezone` and `/me/vault-list` answer either way: they came before.
     */
    @Volatile
    var preferencesEndpoints = false

    /** The instance's languages, as `GET /languages` lists them. */
    var languages =
        listOf(
            """{"code":"en","label":"English","region":"United States","date_format":"m/d/Y","number_format":"comma_dot","is_default":true}""",
            """{"code":"fr_FR","label":"Français","region":"France","date_format":"d/m/Y","number_format":"space_comma","is_default":false}""",
        )

    /** The instance's zones, as `GET /timezones` lists them. */
    var timezones =
        listOf(
            """{"timezone":"Europe/Lisbon","city":"Lisbon","country":"Portugal"}""",
            """{"timezone":"Atlantic/Madeira","city":"Madeira","country":"Portugal"}""",
            """{"timezone":"Europe/Paris","city":"Paris","country":"France"}""",
            """{"timezone":"America/New_York","city":"New York","country":"United States"}""",
        )

    @Volatile
    var person = Person()

    /**
     * Whether the instance has Monica's profile endpoints (Story 0 of specs/017): the user answer then
     * carries `has_photo` and its siblings, and `/me/photo`, `/me/email` and `DELETE /me` answer.
     * False answers as an older instance, the default so earlier tests see the `/me` they always saw.
     */
    @Volatile
    var profileEndpoints = false

    /** Whether `DELETE /me` deleted the account. */
    @Volatile
    var accountDeleted = false

    private fun personJson(): String {
        val p = person
        val base =
            """"first_name":${quoted(
                p.firstName,
            )},"last_name":${quoted(p.lastName)},"email":${quoted(p.email)},"timezone":${quoted(p.timezone)},""" +
                """"time_format":${quoted(p.timeFormat)},"shows_vault_list":${p.showsVaultList}""" +
                (if (preferencesEndpoints) preferencesJson(p) else "")
        if (!profileEndpoints) return """{"data":{"type":"user","id":"7","attributes":{$base}}}"""
        val extra =
            """"email_verified":${p.emailVerified},"has_photo":${p.photo != null},"has_password":${p.password != null},""" +
                """"uploads_available":${p.uploadsAvailable},"has_subscription":${p.hasSubscription}"""
        val photo = if (p.photo != null) ""","photo":"$url/api/v1/me/photo/96"""" else ""","photo":null"""
        return """{"data":{"type":"user","id":"7","attributes":{$base,$extra},"links":{"self":"$url/api/v1/me"$photo}}}"""
    }

    private fun preferencesJson(p: Person): String =
        ""","locale":${p.locale?.let(::quoted) ?: "null"},"date_format":${p.dateFormat?.let(::quoted) ?: "null"},""" +
            """"number_format":${p.numberFormat?.let(::quoted) ?: "null"},"uses_readable_addresses":${p.readableAddresses}"""

    private fun quoted(text: String) = JsonPrimitive(text).toString()

    /** `PUT /me/preferences`: each field optional, null formats follow the language. */
    private fun mePreferences(request: RecordedRequest): MockResponse {
        if (!authorized(request)) return unauthenticated()
        if (!preferencesEndpoints || request.method != "PUT") return notFound()
        val body = bodyOf(request)
        var next = person
        body["locale"]?.let { value ->
            val code = value.jsonPrimitive.contentOrNull
            if (languages.none { it.contains(""""code":"$code"""") }) return refused("locale", "The selected locale is invalid.")
            next = next.copy(locale = code)
        }
        body["time_format"]?.let { value ->
            val format = value.jsonPrimitive.contentOrNull
            if (format != "24" && format != "12") return refused("time_format", "The selected time format is invalid.")
            next = next.copy(timeFormat = format)
        }
        if ("date_format" in body) {
            val format = body["date_format"]?.jsonPrimitive?.contentOrNull
            if (format != null && format !in listOf("d/m/Y", "m/d/Y", "Y-m-d", "j F Y")) {
                return refused("date_format", "The selected date format is invalid.")
            }
            next = next.copy(dateFormat = format)
        }
        if ("number_format" in body) {
            val format = body["number_format"]?.jsonPrimitive?.contentOrNull
            if (format != null && format !in listOf("comma_dot", "dot_comma", "space_comma", "no_separator")) {
                return refused("number_format", "The selected number format is invalid.")
            }
            next = next.copy(numberFormat = format)
        }
        body["uses_readable_addresses"]?.let { next = next.copy(readableAddresses = it.jsonPrimitive.boolean) }
        person = next
        return json(personJson())
    }

    /** `PUT /me/timezone`: the bare offsets under Etc are refused, as Monica does. */
    private fun meTimezone(request: RecordedRequest): MockResponse {
        if (!authorized(request)) return unauthenticated()
        if (request.method != "PUT") return notFound()
        val zone = bodyOf(request)["timezone"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (zone.isBlank() || zone.startsWith("Etc/")) return refused("timezone", UNKNOWN_ZONE)
        person = person.copy(timezone = zone)
        return json(personJson())
    }

    /** `PUT /me/vault-list`. */
    private fun meVaultList(request: RecordedRequest): MockResponse {
        if (!authorized(request)) return unauthenticated()
        if (request.method != "PUT") return notFound()
        val shown =
            bodyOf(request)["shows_vault_list"]?.jsonPrimitive?.booleanOrNull
                ?: return refused("shows_vault_list", "The shows vault list field must be true or false.")
        person = person.copy(showsVaultList = shown)
        return json(personJson())
    }

    /** `GET /languages` and `GET /timezones`. */
    private fun list(
        request: RecordedRequest,
        entries: List<String>,
    ): MockResponse {
        if (!authorized(request)) return unauthenticated()
        if (!preferencesEndpoints) return notFound()
        return json("""{"data":[${entries.joinToString(",")}]}""")
    }

    private fun bodyOf(request: RecordedRequest): JsonObject =
        request.body
            ?.utf8()
            ?.takeIf { it.isNotBlank() }
            ?.let { Json.parseToJsonElement(it).jsonObject } ?: JsonObject(emptyMap())

    private fun refused(
        field: String,
        message: String,
    ) = json("""{"message":${quoted(message)},"errors":{"$field":[${quoted(message)}]}}""", code = 422)

    /** The password check of `PUT /me/email` and `DELETE /me`; null when it passes. */
    private fun passwordRefusal(request: RecordedRequest): MockResponse? {
        val password = person.password ?: return refused("password", NO_PASSWORD)
        return if (bodyOf(request)["password"]?.jsonPrimitive?.contentOrNull == password) null else refused("password", WRONG_PASSWORD)
    }

    private fun me(request: RecordedRequest): MockResponse {
        if (!authorized(request)) return unauthenticated()
        return when (request.method) {
            "PUT" -> {
                val body = bodyOf(request)
                val first = body["first_name"]?.jsonPrimitive?.contentOrNull ?: person.firstName
                val last = body["last_name"]?.jsonPrimitive?.contentOrNull ?: person.lastName
                when {
                    first.isBlank() -> {
                        refused("first_name", "The first name field is required.")
                    }

                    first.length > 255 -> {
                        refused("first_name", "The first name may not be greater than 255 characters.")
                    }

                    last.length > 255 -> {
                        refused("last_name", "The last name may not be greater than 255 characters.")
                    }

                    else -> {
                        person = person.copy(firstName = first, lastName = last)
                        json(personJson())
                    }
                }
            }

            "DELETE" -> {
                if (!profileEndpoints) return notFound()
                passwordRefusal(request)?.let { return it }
                accountDeleted = true
                validAccessToken = null
                validRefreshToken = null
                MockResponse.Builder().code(204).build()
            }

            else -> {
                json(personJson())
            }
        }
    }

    /** `PUT /me/email`: the password first, then the address. */
    private fun changeEmail(request: RecordedRequest): MockResponse {
        if (!authorized(request)) return unauthenticated()
        if (!profileEndpoints || request.method != "PUT") return notFound()
        passwordRefusal(request)?.let { return it }
        val email = bodyOf(request)["email"]?.jsonPrimitive?.contentOrNull.orEmpty()
        return when {
            !email.contains('@') -> {
                refused("email", "The email field must be a valid email address.")
            }

            email == TAKEN_EMAIL -> {
                refused("email", "The email has already been taken.")
            }

            else -> {
                person = person.copy(email = email, emailVerified = false)
                json(personJson())
            }
        }
    }

    /** `POST` and `DELETE /me/photo`, and `GET /me/photo/{size}`. */
    private fun mePhoto(
        request: RecordedRequest,
        size: String?,
    ): MockResponse {
        if (!authorized(request)) return unauthenticated()
        if (!profileEndpoints) return notFound()
        if (size != null) {
            val bytes = person.photo?.takeIf { size == "96" || size == "192" } ?: return notFound()
            return MockResponse
                .Builder()
                .code(200)
                .addHeader("Content-Type", "image/webp")
                .body(Buffer().write(bytes))
                .build()
        }
        return when (request.method) {
            "POST" -> {
                if (!person.uploadsAvailable) return notFound()
                person = person.copy(photo = request.body?.toByteArray() ?: ByteArray(0))
                json(personJson())
            }

            "DELETE" -> {
                person = person.copy(photo = null)
                json(personJson())
            }

            else -> {
                notFound()
            }
        }
    }

    /** The account's vaults, in their arranged order. Empty, as every account starts. */
    val vaults = CopyOnWriteArrayList<Vault>()

    data class Vault(
        val id: String,
        val name: String,
        val description: String? = null,
        val colour: String = "#3f5fd0",
        val isDefault: Boolean = false,
        val contactCount: Int = 0,
        /** Seconds since 1970; null when never opened. */
        val lastVisitedAt: Long? = null,
        /** Null answers as an instance older than Monica PR #8062: none of the three card attributes. */
        val faces: List<Face>? = null,
        val upcomingReminderCount: Int = 0,
    )

    data class Face(
        val id: String,
        val name: String,
        val avatarUrl: String? = null,
    )

    /** Photos served at [avatarUrl], by contact id. */
    val avatars = ConcurrentHashMap<String, ByteArray>()

    /** The address the instance gives for the photo of [contactId] in [vaultId]. */
    fun avatarUrl(
        vaultId: String,
        contactId: String,
    ): String = "$url/api/v1/vaults/$vaultId/contacts/$contactId/avatar"

    /** A past life event of a vault, as the life events endpoint answers it. */
    data class LifeEvent(
        val id: String,
        val name: String,
        val participants: List<String> = emptyList(),
        val happenedOn: String = "2026-11-01",
        val precision: String = "day",
    )

    /** A reminder date of a vault: overdue, today or upcoming. */
    data class Occurrence(
        val id: String?,
        val name: String,
        val date: String,
        val category: String,
        /** type, id, name; null once the record is gone. */
        val subject: Triple<String, String, String>? = null,
    )

    /** A contact of a vault. */
    data class Contact(
        val id: String,
        val name: String,
        val isFavourite: Boolean = false,
        val hasAvatar: Boolean = false,
        /** Seconds since 1970; null when never viewed. */
        val lastConsultedAt: Long? = null,
        val isPartial: Boolean = false,
        val isMe: Boolean = false,
        val avatarColour: String = "#0ea5e9",
        /** Seconds since 1970; null when they never spoke. */
        val lastInteractionAt: Long? = null,
        val emails: List<String> = emptyList(),
        val phones: List<String> = emptyList(),
        val nickname: String? = null,
    )

    /** By vault id. */
    val lifeEvents = ConcurrentHashMap<String, List<LifeEvent>>()
    val occurrences = ConcurrentHashMap<String, List<Occurrence>>()
    val contacts = ConcurrentHashMap<String, List<Contact>>()

    /** False for an instance older than the `sort=last-viewed` change: it answers 422. */
    @Volatile
    var supportsLastViewed = true

    /** What the vault search finds, by vault id (`GET /vaults/{vault}/search`). */
    val searchable = ConcurrentHashMap<String, List<Searchable>>()

    /** True while the instance's search engine is down: the search answers 503. */
    @Volatile
    var searchUnavailable = false

    /** A contact the search can find, and through what. */
    data class Searchable(
        val id: String,
        val name: String,
        /** Where the words are found besides the name: label to text (null for a link or sensitive value). */
        val values: List<Pair<String, String?>> = emptyList(),
        val archived: Boolean = false,
        /** A record that is not a contact, which the app must skip. */
        val type: String = "contact",
    )

    /**
     * What one contact's page holds, by `"{vaultId}/{contactId}"` (specs/009-contact-page). Each list
     * holds the `data` objects as the instance writes them, JSON text built by `contact/ContactFixtures.kt`.
     */
    data class ContactFixture(
        /** The whole contact object (`{"type":"contact","id":…,"attributes":{…}}`). */
        val contact: String,
        /** The `attributes.pages` array of `/pages`. */
        val pages: String = "[]",
        val occurrences: List<String> = emptyList(),
        val reminders: List<String> = emptyList(),
        val relationships: List<String> = emptyList(),
        /** Null when groups are switched off on the instance: the endpoint answers 404. */
        val groups: List<String>? = emptyList(),
        /** Past life events, newest first. */
        val lifeEvents: List<String> = emptyList(),
    )

    val contactPages = ConcurrentHashMap<String, ContactFixture>()

    /** Uploads switched off for the account: the avatar route answers 404 to a POST (specs/014). */
    var uploadsOff = false

    /** The account's templates (`GET /templates`), as `data` objects. */
    val templates = CopyOnWriteArrayList<String>()

    /** The versions of each template (`GET /templates/{t}/versions`), as `data` objects, by template id. */
    val templateVersions = ConcurrentHashMap<String, List<String>>()

    /** What `GET …/template-preview` answers, as the `attributes` object. */
    var templatePreview: String =
        """{"is_change":true,"set_aside":[],"brought_back":[],"reminders_stopped":[],"reminders_restarted":[],"hidden_count":0}"""

    /** The key owner's today, separating upcoming life events from past ones (specs/015). */
    @Volatile
    var today: String = "2026-12-07"

    /** The account's life event categories and types, as `data` objects (`ContactJson`). */
    val lifeEventCategories = CopyOnWriteArrayList<String>()
    val lifeEventTypes = CopyOnWriteArrayList<String>()

    /** The account's relationship types (`GET /relationship-types`), as `data` objects. */
    val relationshipTypes = CopyOnWriteArrayList<String>()

    /** The account log (`GET /logs`), newest first, as `data` objects (specs/019). */
    val logs = CopyOnWriteArrayList<String>()

    /** The emails sent (`GET /emails-sent`), most recently sent first, as `data` objects. */
    val emailsSent = CopyOnWriteArrayList<String>()

    /** The answers of `GET /emails-sent/{id}`, with their copy, by id. */
    val emailCopies = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Each vault's Knowledge folders (`GET /vaults/{v}/knowledge/folders`), as `data` objects, by vault id (specs/020). */
    val knowledgeFolders = java.util.concurrent.ConcurrentHashMap<String, List<String>>()

    /** Each vault's notes without their text (`GET /vaults/{v}/knowledge/notes`), as `data` objects, by vault id. */
    val knowledgeNotes = java.util.concurrent.ConcurrentHashMap<String, List<String>>()

    /** The answers of `GET /vaults/{v}/knowledge/notes/{note}`, by `"{vault}/{note}"`. */
    val knowledgeNoteAnswers = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun knowledge(
        request: RecordedRequest,
        vaultId: String,
        resource: String,
        noteId: String?,
    ): MockResponse {
        if (!authorized(request)) return unauthenticated()
        if (vaults.none { it.id == vaultId }) return notFound()
        return when {
            noteId != null -> knowledgeNoteAnswers["$vaultId/$noteId"]?.let { json(it) } ?: notFound()
            resource == "folders" -> json("""{"data":[${knowledgeFolders[vaultId].orEmpty().joinToString(",")}]}""")
            else -> json("""{"data":[${knowledgeNotes[vaultId].orEmpty().joinToString(",")}]}""")
        }
    }

    private fun route(
        request: RecordedRequest,
        path: String,
    ): MockResponse {
        val knowledge = KNOWLEDGE_PATH.matchEntire(path)
        if (knowledge != null) {
            val (vaultId, resource, noteId) = knowledge.destructured
            return knowledge(request, vaultId, resource, noteId.takeIf { resource == "notes" && it.isNotEmpty() })
        }
        val avatar = AVATAR_PATH.matchEntire(path)
        val contact = CONTACT_PATH.matchEntire(path)
        val list = VAULT_LIST_PATH.matchEntire(path)
        val search = SEARCH_PATH.matchEntire(path)
        val versions = TEMPLATE_VERSIONS_PATH.matchEntire(path)
        return when {
            path.startsWith("/api/v1/me/photo/") -> {
                mePhoto(request, path.substringAfterLast('/'))
            }

            avatar != null && request.method != "GET" -> {
                changeAvatar(request, avatar.groupValues[1], avatar.groupValues[2])
            }

            avatar != null -> {
                avatar(request, avatar.groupValues[1], avatar.groupValues[2])
            }

            path == "/api/v1/templates" -> {
                if (authorized(request)) paged(request, templates) else unauthenticated()
            }

            versions != null -> {
                if (!authorized(request)) {
                    unauthenticated()
                } else {
                    templateVersions[versions.groupValues[1]]?.let { paged(request, it) }
                        ?: notFound()
                }
            }

            contact != null -> {
                contactPage(request, contact.groupValues[1], contact.groupValues[2], contact.groupValues[3])
            }

            path == "/api/v1/life-event-categories" -> {
                if (authorized(request)) paged(request, lifeEventCategories) else unauthenticated()
            }

            path == "/api/v1/life-event-types" -> {
                if (authorized(request)) paged(request, lifeEventTypes) else unauthenticated()
            }

            path == "/api/v1/logs" -> {
                if (authorized(request)) paged(request, logs) else unauthenticated()
            }

            path == "/api/v1/emails-sent" -> {
                if (authorized(request)) paged(request, emailsSent) else unauthenticated()
            }

            path.startsWith("/api/v1/emails-sent/") -> {
                if (authorized(request)) emailCopies[path.substringAfterLast('/')]?.let { json(it) } ?: notFound() else unauthenticated()
            }

            path == "/api/v1/relationship-types" -> {
                if (authorized(request)) paged(request, relationshipTypes) else unauthenticated()
            }

            search != null -> {
                search(request, search.groupValues[1])
            }

            list != null -> {
                vaultList(request, list.groupValues[1], list.groupValues[2])
            }

            path.startsWith("/api/v1/vaults/") -> {
                vault(request, path.substringAfterLast('/'))
            }

            else -> {
                notFound()
            }
        }
    }

    private fun avatar(
        request: RecordedRequest,
        vaultId: String,
        contactId: String,
    ): MockResponse {
        if (!authorized(request)) return unauthenticated()
        val bytes = avatars[contactId]?.takeIf { vaults.any { it.id == vaultId } } ?: return notFound()
        return MockResponse
            .Builder()
            .code(200)
            .addHeader("Content-Type", "image/webp")
            .addHeader("Cache-Control", "private, max-age=3600")
            .body(Buffer().write(bytes))
            .build()
    }

    /**
     * The vault search, people group only, as `SearchRecords` answers: every word in the name or a
     * value, `page` honoured only with a `group`, `data` empty when nothing is found.
     */
    private fun search(
        request: RecordedRequest,
        vaultId: String,
    ): MockResponse {
        if (!authorized(request)) return unauthenticated()
        if (vaults.none { it.id == vaultId }) return notFound()
        val query = request.url.queryParameter("query").orEmpty()
        if (query.count { it.isLetterOrDigit() } < 2) {
            return json(
                """{"message":"Type at least two letters or digits to search.","errors":{"query":["Too short."]}}""",
                code = 422,
            )
        }
        if (searchUnavailable) return json("""{"message":"Search is unavailable right now"}""", code = 503)
        val words = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val inScope = if (request.url.queryParameter("scope") == "account") vaults.map { it.id } else listOf(vaultId)
        val found =
            inScope.flatMap { id ->
                searchable[id].orEmpty().mapNotNull { record ->
                    val inName = words.all { it in record.name.lowercase() }
                    val value = record.values.firstOrNull { (label, text) -> words.all { it in (text ?: label).lowercase() } }
                    when {
                        inName -> Triple(id, record, null)
                        value != null -> Triple(id, record, value)
                        else -> null
                    }
                }
            }
        if (found.isEmpty()) return json("""{"data":[],"meta":{"query":"$query","scope":"vault"}}""")
        val group = request.url.queryParameter("group")
        val page = if (group == null) 1 else request.url.queryParameter("page")?.toIntOrNull() ?: 1
        val perPage = request.url.queryParameter("per_page")?.toIntOrNull() ?: 25
        val results =
            found.drop((page - 1) * perPage).take(perPage).map { (id, record, value) ->
                buildJsonObject {
                    put("type", record.type)
                    put("id", record.id)
                    put("name", record.name)
                    put(
                        "vault",
                        buildJsonObject {
                            put("id", id)
                            put("name", vaults.first { it.id == id }.name)
                        },
                    )
                    put("archived", record.archived)
                    put("date", JsonNull)
                    if (value == null) {
                        put("matched", JsonNull)
                    } else {
                        put(
                            "matched",
                            buildJsonObject {
                                put("label", value.first)
                                put("excerpt", value.second?.let { JsonPrimitive(it) } ?: JsonNull)
                            },
                        )
                    }
                }
            }
        val nextPage = if (page * perPage < found.size) (page + 1).toString() else "null"
        val data = results.joinToString(",")
        return json(
            """{"data":[{"group":"people","label":"People","total":${found.size},"next_page":$nextPage,"results":[$data]}],""" +
                """"meta":{"query":"$query","scope":"vault"}}""",
        )
    }

    private fun vaultList(
        request: RecordedRequest,
        vaultId: String,
        resource: String,
    ): MockResponse {
        if (!authorized(request)) return unauthenticated()
        if (vaults.none { it.id == vaultId }) return notFound()
        val perPage = request.url.queryParameter("per_page")?.toIntOrNull() ?: 25
        val items: List<JsonObject> =
            when (resource) {
                "life-events" -> {
                    val contactId = request.url.queryParameter("contact")
                    if (contactId != null) {
                        val fixture = contactPages["$vaultId/$contactId"] ?: return notFound()
                        val slice = request.url.queryParameter("slice")
                        if (slice != null && slice != "upcoming" && slice != "past" && !Regex("\\d{4}").matches(slice)) {
                            return json("""{"message":"The slice is invalid.","errors":{"slice":["The slice is invalid."]}}""", code = 422)
                        }
                        val chosen =
                            fixture.lifeEvents
                                .filter { request.url.queryParameter("life_event_type")?.let { type -> typeOf(it) == type } ?: true }
                                .filter { slice == null || sliceHolds(slice, dateOf(it)) }
                        return paged(request, if (slice == "upcoming") chosen.sortedBy { dateOf(it) } else chosen)
                    }
                    lifeEvents[vaultId].orEmpty().map { lifeEventJson(it) }
                }

                "life-event-slices" -> {
                    val contactId = request.url.queryParameter("contact")
                    val fixture = contactPages["$vaultId/$contactId"] ?: return notFound()
                    return json(slices(fixture.lifeEvents, request.url.queryParameter("life_event_type")))
                }

                "reminder-occurrences" -> {
                    occurrences[vaultId].orEmpty().map { occurrenceJson(it) }
                }

                else -> {
                    val all = contacts[vaultId].orEmpty()
                    val chosen =
                        when {
                            request.url.queryParameter("sort") == "last-viewed" -> {
                                if (!supportsLastViewed) {
                                    return json(
                                        """{"message":"The selected sort is invalid.","errors":{"sort":["Invalid."]}}""",
                                        code = 422,
                                    )
                                }
                                all.sortedWith(compareBy<Contact> { it.lastConsultedAt == null }.thenByDescending { it.lastConsultedAt })
                            }

                            request.url.queryParameter("filter") == "favourites" -> {
                                all.filter { it.isFavourite && !it.isPartial }.sortedBy { it.name }
                            }

                            request.url.queryParameter("filter") == "names-only" -> {
                                all.filter { it.isPartial }.sortedBy { it.name }
                            }

                            // As the instance does: partial contacts are only in names-only, favourites first.
                            else -> {
                                all.filter { !it.isPartial }.sortedWith(compareBy<Contact>({ !it.isFavourite }, { it.name }, { it.id }))
                            }
                        }
                    val query = request.url.queryParameter("query")?.lowercase()
                    chosen
                        .filter { query == null || query in it.name.lowercase() || query == it.nickname?.lowercase() }
                        .map { contactJson(vaultId, it) }
                }
            }
        val page = request.url.queryParameter("page")?.toIntOrNull() ?: 1
        val data = items.drop((page - 1) * perPage).take(perPage).joinToString(",")
        return json("""{"data":[$data],"meta":{"page":$page,"per_page":$perPage,"total":${items.size}}}""")
    }

    /** One contact, or one of its lists (specs/009-contact-page/contracts/contact-page.md). */
    private fun contactPage(
        request: RecordedRequest,
        vaultId: String,
        contactId: String,
        resource: String,
    ): MockResponse {
        if (!authorized(request)) return unauthenticated()
        if (vaults.none { it.id == vaultId }) return notFound()
        val fixture = contactPages["$vaultId/$contactId"] ?: return notFound()
        return when (resource) {
            "" if request.method == "DELETE" -> {
                deleteContact(vaultId, contactId)
            }

            "" -> {
                json("""{"data":${fixture.contact}}""")
            }

            "name" if request.method == "PUT" -> {
                changeContact(
                    vaultId,
                    contactId,
                    Json.parseToJsonElement(request.body?.utf8().orEmpty()).jsonObject,
                )
            }

            "partial" if request.method == "PUT" -> {
                makePartial(vaultId, contactId)
            }

            "template" if request.method == "PUT" -> {
                changeTemplate(request, vaultId, contactId)
            }

            "template-preview" -> {
                json("""{"data":{"type":"template_change_preview","attributes":$templatePreview}}""")
            }

            "pages" -> {
                json("""{"data":{"type":"contact_pages","id":"$contactId","attributes":{"pages":${fixture.pages}}}}""")
            }

            "reminder-occurrences" -> {
                paged(request, fixture.occurrences)
            }

            "reminders" -> {
                if (request.method == "POST") createReminder(request, vaultId, contactId) else paged(request, fixture.reminders)
            }

            "relationships" -> {
                paged(request, fixture.relationships)
            }

            "groups" -> {
                fixture.groups?.let { json("""{"data":[${it.joinToString(",")}]}""") } ?: notFound()
            }

            "favourite" -> {
                if (request.method == "PUT") setFavourite(request, vaultId, contactId) else notFound()
            }

            else -> {
                notFound()
            }
        }
    }

    /**
     * `POST …/contacts/{c}/reminders` (specs/010-add-contact-reminder): accepted with 201, and its
     * first date is added to the contact's reminder dates as upcoming, so a reload shows it. Refusals
     * and failures are set with [overrides] on the path.
     */
    private fun createReminder(
        request: RecordedRequest,
        vaultId: String,
        contactId: String,
    ): MockResponse {
        val fixture = contactPages.getValue("$vaultId/$contactId")
        val body = Json.parseToJsonElement(request.body?.utf8().orEmpty()).jsonObject
        val id = "reminder-new-${fixture.reminders.size + 1}"
        val name = body.getValue("name").jsonPrimitive.content
        val cadence = body.getValue("cadence").jsonPrimitive.content
        contactPages["$vaultId/$contactId"] =
            fixture.copy(
                reminders = fixture.reminders + ContactJson.reminder(id, cadence),
                occurrences =
                    fixture.occurrences +
                        ContactJson.occurrence("$id-1", id, name, body.getValue("starts_on").jsonPrimitive.content, "upcoming"),
            )
        return json("""{"data":${ContactJson.reminder(id, cadence)}}""", code = 201)
    }

    /**
     * `PUT …/contacts/{c}/favourite` (specs/012-contact-favourite): the contact's `is_favourite` takes
     * the value sent, and the contact is answered as it now reads. Refusals and failures are set with
     * [overrides] on the path.
     */
    private fun setFavourite(
        request: RecordedRequest,
        vaultId: String,
        contactId: String,
    ): MockResponse {
        val fixture = contactPages.getValue("$vaultId/$contactId")
        val favourite =
            Json
                .parseToJsonElement(request.body?.utf8().orEmpty())
                .jsonObject
                .getValue("favourite")
                .jsonPrimitive
                .boolean
        val contact = Json.parseToJsonElement(fixture.contact).jsonObject
        val attributes = JsonObject(contact.getValue("attributes").jsonObject + ("is_favourite" to JsonPrimitive(favourite)))
        val changed = JsonObject(contact + ("attributes" to attributes)).toString()
        contactPages["$vaultId/$contactId"] = fixture.copy(contact = changed)
        return json("""{"data":$changed}""")
    }

    /** The attributes of a contact as kept. */
    private fun attributesOf(
        vaultId: String,
        contactId: String,
    ): JsonObject =
        Json
            .parseToJsonElement(contactPages.getValue("$vaultId/$contactId").contact)
            .jsonObject
            .getValue("attributes")
            .jsonObject

    /** Writes [changes] into the contact's attributes and answers the contact as it now reads. */
    private fun changeContact(
        vaultId: String,
        contactId: String,
        changes: Map<String, JsonElement>,
    ): MockResponse {
        val fixture = contactPages.getValue("$vaultId/$contactId")
        val contact = Json.parseToJsonElement(fixture.contact).jsonObject
        var attributes = JsonObject(contact.getValue("attributes").jsonObject + changes)
        if ("first_name" in changes || "last_name" in changes) {
            val name = listOf("first_name", "last_name").mapNotNull { (attributes[it] as? JsonPrimitive)?.contentOrNull }.joinToString(" ")
            attributes = JsonObject(attributes + ("name" to JsonPrimitive(name)))
        }
        val changed = JsonObject(contact + ("attributes" to attributes)).toString()
        contactPages["$vaultId/$contactId"] = fixture.copy(contact = changed)
        return json("""{"data":$changed}""")
    }

    /** `DELETE …/contacts/{c}`: gone with 204; the Me contact is refused. */
    private fun deleteContact(
        vaultId: String,
        contactId: String,
    ): MockResponse {
        if (attributesOf(vaultId, contactId)["is_me"]?.jsonPrimitive?.boolean == true) {
            return json(
                """{"message":"The contact that represents you stays.","errors":{"contact":["The contact that represents you stays."]}}""",
                422,
            )
        }
        contactPages.remove("$vaultId/$contactId")
        return MockResponse.Builder().code(204).build()
    }

    private fun makePartial(
        vaultId: String,
        contactId: String,
    ): MockResponse {
        val attributes = attributesOf(vaultId, contactId)
        if (attributes["is_me"]?.jsonPrimitive?.boolean == true || attributes["is_archived"]?.jsonPrimitive?.boolean == true) {
            return json("""{"message":"No.","errors":{"partial":["This contact stays full."]}}""", 422)
        }
        return changeContact(vaultId, contactId, mapOf("is_partial" to JsonPrimitive(true)))
    }

    /** `PUT …/template`: the contact follows the version sent, or the template's newest one. */
    private fun changeTemplate(
        request: RecordedRequest,
        vaultId: String,
        contactId: String,
    ): MockResponse {
        val body = Json.parseToJsonElement(request.body?.utf8().orEmpty()).jsonObject
        val templateId = body.getValue("template").jsonPrimitive.content
        val template =
            templates
                .map {
                    Json
                        .parseToJsonElement(
                            it,
                        ).jsonObject
                }.firstOrNull { it["id"]?.jsonPrimitive?.content == templateId }
        val name = template?.get("attributes")?.jsonObject?.get("name") ?: return notFound()
        val version =
            body["structure_version_id"]
                ?: Json.parseToJsonElement(templateVersions[templateId].orEmpty().first()).jsonObject.getValue("id")
        return changeContact(
            vaultId,
            contactId,
            mapOf(
                "template_name" to name,
                "structure_version_id" to JsonPrimitive(version.jsonPrimitive.content.toInt()),
            ),
        )
    }

    /** `POST` and `DELETE …/avatar`: the contact gets a photo, or loses it. */
    private fun changeAvatar(
        request: RecordedRequest,
        vaultId: String,
        contactId: String,
    ): MockResponse {
        if (!authorized(request)) return unauthenticated()
        if (contactPages["$vaultId/$contactId"] == null) return notFound()
        return if (request.method == "POST") {
            if (uploadsOff) return notFound()
            avatars[contactId] = request.body?.toByteArray() ?: ByteArray(0)
            changeContact(vaultId, contactId, mapOf("avatar" to buildJsonObject { put("id", "file-$contactId") }))
        } else {
            avatars.remove(contactId)
            changeContact(vaultId, contactId, mapOf("avatar" to JsonNull))
        }
    }

    /** One page of [items], honouring `page` and `per_page` as the instance does. */
    private fun paged(
        request: RecordedRequest,
        items: List<String>,
    ): MockResponse {
        val page = request.url.queryParameter("page")?.toIntOrNull() ?: 1
        val perPage = request.url.queryParameter("per_page")?.toIntOrNull() ?: 25
        val data = items.drop((page - 1) * perPage).take(perPage).joinToString(",")
        return json("""{"data":[$data],"meta":{"page":$page,"per_page":$perPage,"total":${items.size}}}""")
    }

    private fun attributesOf(event: String): JsonObject? = Json.parseToJsonElement(event).jsonObject["attributes"]?.jsonObject

    private fun dateOf(event: String): String =
        attributesOf(event)
            ?.get("happened_on")
            ?.jsonPrimitive
            ?.contentOrNull
            .orEmpty()

    private fun typeOf(event: String): String? =
        (attributesOf(event)?.get("life_event_type") as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull

    /** Whether a life event dated [date] is in [slice], as the instance cuts them on [today]. */
    private fun sliceHolds(
        slice: String,
        date: String,
    ): Boolean =
        when (slice) {
            "upcoming" -> date >= today
            "past" -> date < today
            else -> date < today && date.startsWith("$slice-")
        }

    /** `GET /life-event-slices`: upcoming, past, then each year before today, newest first. */
    private fun slices(
        events: List<String>,
        type: String?,
    ): String {
        val dates = events.map { dateOf(it) }
        val chosen = events.filter { type == null || typeOf(it) == type }.map { dateOf(it) }
        val years =
            dates
                .filter { it < today }
                .map { it.take(4) }
                .distinct()
                .sortedDescending()
        val rows =
            (listOf("upcoming") + (if (dates.any { it < today }) listOf("past") else emptyList()) + years).map { slice ->
                """{"slice":"$slice","count":${chosen.count { sliceHolds(slice, it) }},"total":${dates.count { sliceHolds(slice, it) }}}"""
            }
        return """{"data":[${rows.joinToString(",")}],"meta":{"total":${events.size},"today":"$today"}}"""
    }

    private fun lifeEventJson(event: LifeEvent): JsonObject =
        buildJsonObject {
            put("type", "life_event")
            put("id", event.id)
            put(
                "attributes",
                buildJsonObject {
                    put("name", event.name)
                    put("happened_on", event.happenedOn)
                    put("date_precision", event.precision)
                    put(
                        "participants",
                        buildJsonArray {
                            event.participants.forEachIndexed { i, name ->
                                add(
                                    buildJsonObject {
                                        put("id", "p-$i")
                                        put("name", name)
                                        put("position", i)
                                    },
                                )
                            }
                        },
                    )
                },
            )
        }

    private fun occurrenceJson(occurrence: Occurrence): JsonObject =
        buildJsonObject {
            put("type", "reminder_occurrence")
            put("id", occurrence.id)
            put(
                "attributes",
                buildJsonObject {
                    put("name", occurrence.name)
                    put("date", occurrence.date)
                    put("category", occurrence.category)
                    val subject = occurrence.subject
                    if (subject == null) {
                        put("subject", JsonNull)
                    } else {
                        put(
                            "subject",
                            buildJsonObject {
                                put("type", subject.first)
                                put("id", subject.second)
                                put("name", subject.third)
                            },
                        )
                    }
                },
            )
        }

    private fun contactJson(
        vaultId: String,
        contact: Contact,
    ): JsonObject =
        buildJsonObject {
            put("type", "contact")
            put("id", contact.id)
            put(
                "attributes",
                buildJsonObject {
                    put("name", contact.name)
                    put("is_favourite", contact.isFavourite)
                    put("is_partial", contact.isPartial)
                    put("is_me", contact.isMe)
                    put("avatar_colour", contact.avatarColour)
                    put("last_consulted_at", contact.lastConsultedAt)
                    put("last_interaction_at", contact.lastInteractionAt)
                    if (contact.hasAvatar) {
                        put(
                            "avatar",
                            buildJsonObject {
                                put("id", "file-${contact.id}")
                                put("url", "$url/vaults/$vaultId/files/file-${contact.id}")
                            },
                        )
                    } else {
                        put("avatar", JsonNull)
                    }
                },
            )
            // The vault's default columns, as the instance writes them.
            put(
                "columns",
                buildJsonArray {
                    listOf("email" to contact.emails, "phone" to contact.phones, "last-spoke" to emptyList()).forEach { (source, values) ->
                        add(
                            buildJsonObject {
                                put("source", source)
                                put("section", JsonNull)
                                put("field_key", JsonNull)
                                put("values", buildJsonArray { values.forEach { add(JsonPrimitive(it)) } })
                            },
                        )
                    }
                },
            )
        }

    /** Adds vaults named [names], the first one default. */
    fun addVaults(vararg names: String) {
        names.forEach { name ->
            vaults += Vault(id = "vault-${vaults.size + 1}", name = name, isDefault = vaults.isEmpty())
        }
    }

    private fun vaults(request: RecordedRequest): MockResponse {
        if (!authorized(request)) return unauthenticated()
        val page = request.url.queryParameter("page")?.toIntOrNull() ?: 1
        val perPage = request.url.queryParameter("per_page")?.toIntOrNull() ?: 25
        val items = vaults.drop((page - 1) * perPage).take(perPage)
        return json(
            """{"data":[${items.joinToString(",") { vaultJson(it) }}],"meta":{"page":$page,"per_page":$perPage,"total":${vaults.size}}}""",
        )
    }

    private fun vault(
        request: RecordedRequest,
        id: String,
    ): MockResponse {
        if (!authorized(request)) return unauthenticated()
        val vault = vaults.firstOrNull { it.id == id } ?: return notFound()
        return json("""{"data":${vaultJson(vault)}}""")
    }

    private fun createVault(request: RecordedRequest): MockResponse {
        if (!authorized(request)) return unauthenticated()
        val body = Json.parseToJsonElement(request.body?.utf8().orEmpty()).jsonObject
        val makeDefault = vaults.isEmpty() || body["is_default"]?.jsonPrimitive?.booleanOrNull == true
        if (makeDefault) vaults.replaceAll { it.copy(isDefault = false) }
        val vault =
            Vault(
                id = "vault-${vaults.size + 1}",
                name = body.getValue("name").jsonPrimitive.content,
                description = body["description"]?.jsonPrimitive?.contentOrNull,
                colour = body["colour"]?.jsonPrimitive?.content ?: "#3f5fd0",
                isDefault = makeDefault,
            )
        vaults += vault
        return json("""{"data":${vaultJson(vault)}}""", code = 201)
    }

    private fun vaultJson(vault: Vault): String =
        buildJsonObject {
            put("type", "vault")
            put("id", vault.id)
            put(
                "attributes",
                buildJsonObject {
                    put("slug", vault.name.lowercase())
                    put("name", vault.name)
                    put("description", vault.description)
                    put("colour", vault.colour)
                    put("position", vaults.indexOf(vault) + 1)
                    put("is_default", vault.isDefault)
                    put("contact_count", vault.contactCount)
                    vault.faces?.let { faces ->
                        put("last_visited_at", vault.lastVisitedAt)
                        put("upcoming_reminder_count", vault.upcomingReminderCount)
                        put(
                            "faces",
                            buildJsonArray {
                                faces.forEach { face ->
                                    add(
                                        buildJsonObject {
                                            put("id", face.id)
                                            put("name", face.name)
                                            put("avatar_url", face.avatarUrl)
                                        },
                                    )
                                }
                            },
                        )
                    }
                },
            )
        }.toString()

    override fun close() = server.close()

    companion object {
        /** The password of [Person] (specs/017). */
        const val PASSWORD = "correct horse"
        const val WRONG_PASSWORD = "That is not the right password."
        const val NO_PASSWORD =
            "Your account has no password. Do this from Monica on the web, where you can confirm it is you with a passkey."

        /** An address another person of the instance already signs in with. */
        const val TAKEN_EMAIL = "taken@example.com"
        const val UNKNOWN_ZONE = "That is not a time zone the application knows. Search for the nearest city instead."

        const val CLIENT_ID = "0198f6a4-7c2e-7d3b-9a61-5e0b4c8d2f17"
        const val CODE = "the-code"
        private val AVATAR_PATH = Regex("/api/v1/vaults/([^/]+)/contacts/([^/]+)/avatar")
        private val CONTACT_PATH =
            Regex(
                "/api/v1/vaults/([^/]+)/contacts/([^/]+?)(?:/(pages|reminder-occurrences|reminders|relationships|groups|favourite|name|partial|template|template-preview))?",
            )
        private val TEMPLATE_VERSIONS_PATH = Regex("/api/v1/templates/([^/]+)/versions")
        private val KNOWLEDGE_PATH = Regex("/api/v1/vaults/([^/]+)/knowledge/(folders|notes)(?:/([^/]+))?")
        private val SEARCH_PATH = Regex("/api/v1/vaults/([^/]+)/search")
        private val VAULT_LIST_PATH = Regex("/api/v1/vaults/([^/]+)/(life-events|life-event-slices|reminder-occurrences|contacts)")

        fun json(
            body: String,
            code: Int = 200,
        ): MockResponse =
            MockResponse
                .Builder()
                .code(code)
                .addHeader("Content-Type", "application/json")
                .body(body)
                .build()

        fun delayed(
            response: MockResponse,
            millis: Long,
        ): MockResponse =
            response
                .newBuilder()
                .headersDelay(millis, TimeUnit.MILLISECONDS)
                .build()
    }
}
