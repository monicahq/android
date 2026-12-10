/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

import kotlinx.serialization.json.JsonPrimitive

/** The instance's log entries and emails, as `GET /logs` and `GET /emails-sent` give them (specs/019 contracts/api.md). */
object LogsJson {
    fun log(
        id: String,
        author: String = "Michael Scott",
        action: String = "api_key_created",
        description: String = "Created the API key",
        ip: String? = "192.168.1.24",
        createdAt: Long = 1_756_339_200,
    ): String =
        """{"type":"log","id":"$id","attributes":{"author":${quoted(author)},"action":${quoted(action)},""" +
            """"parameters":null,"description":${quoted(description)},"source":"web","integration_call":null,""" +
            """"ip_address":${ip?.let(::quoted) ?: "null"},"created_at":$createdAt}}"""

    fun email(
        id: String,
        subject: String? = "A sign-in from a new place",
        address: String = "michael@example.com",
        status: String = "delivered",
        sentAt: Long? = 1_756_339_200,
    ): String = """{"type":"email_sent","id":"$id","attributes":${emailAttributes(subject, address, status, sentAt)}}"""

    fun emailWithBody(
        id: String,
        body: String?,
        subject: String? = "A sign-in from a new place",
    ): String =
        """{"data":{"type":"email_sent","id":"$id","attributes":""" +
            emailAttributes(subject, "michael@example.com", "delivered", 1_756_339_200, body = body ?: NO_BODY) + "}}"

    private const val NO_BODY = "\u0000"

    private fun emailAttributes(
        subject: String?,
        address: String,
        status: String,
        sentAt: Long?,
        body: String? = null,
    ): String {
        val bodyField =
            when (body) {
                null -> ""
                NO_BODY -> """"body":null,"""
                else -> """"body":${quoted(body)},"""
            }
        return """{"email_type":"new_login","subject":${subject?.let(::quoted) ?: "null"},"email_address":${quoted(address)},""" +
            """$bodyField"delivery_status":"$status","sent_at":${sentAt ?: "null"},"delivered_at":null,"bounced_at":null,""" +
            """"complained_at":null,"created_at":1756339200}"""
    }

    private fun quoted(text: String) = JsonPrimitive(text).toString()
}
