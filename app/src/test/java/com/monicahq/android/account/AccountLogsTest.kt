/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

import com.monicahq.android.auth.AuthError
import com.monicahq.android.network.ApiResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountLogsTest {
    private fun logPage(
        rows: List<String>,
        total: Int = rows.size,
    ) = """{"data":[${rows.joinToString(",")}],"meta":{"page":1,"per_page":25,"total":$total}}"""

    // Parsing: log entries

    @Test
    fun `a log row gives its author, action, sentence, address and moment in milliseconds`() {
        val answer = parseLogAnswer(logPage(listOf(LogsJson.log("12", ip = "192.168.1.24", createdAt = 1_756_339_200))))

        assertEquals(
            listOf(LogEntry("12", "Michael Scott", "api_key_created", "Created the API key", "192.168.1.24", 1_756_339_200_000)),
            answer.items,
        )
        assertEquals(1, answer.total)
        assertEquals(1, answer.received)
    }

    @Test
    fun `an entry of the system has no address, and an action never seen is kept as it comes`() {
        val entry =
            parseLogAnswer(logPage(listOf(LogsJson.log("1", author = "The system", action = "brand_new_thing", ip = null))))
                .items
                .single()

        assertNull(entry.ipAddress)
        assertEquals("brand_new_thing", entry.action)
        assertEquals("The system", entry.author)
    }

    @Test
    fun `a log row missing what the screen needs is dropped, but counted as received`() {
        val rows =
            listOf(
                """{"id":"1","attributes":{"author":"A","action":"a","created_at":1}}""",
                """{"attributes":{"author":"A","action":"a","description":"d","created_at":1}}""",
                """{"id":"3"}""",
                LogsJson.log("4"),
            )

        val answer = parseLogAnswer(logPage(rows, total = 4))

        assertEquals(listOf("4"), answer.items.map { it.id })
        assertEquals(4, answer.received)
    }

    // Parsing: emails

    @Test
    fun `an email row gives its subject, address, status and sent moment`() {
        val email = parseEmailAnswer(logPage(listOf(LogsJson.email("42", status = "delivered", sentAt = 10)))).items.single()

        assertEquals(EmailSent("42", "A sign-in from a new place", "michael@example.com", DeliveryStatus.Delivered, 10_000), email)
    }

    @Test
    fun `every delivery status reads, and an unknown one gives none`() {
        val statuses =
            listOf("delivered", "sent", "bounced", "complained", "lost_in_space").map { status ->
                parseEmailAnswer(logPage(listOf(LogsJson.email("1", status = status))))
                    .items
                    .single()
                    .status
            }

        assertEquals(
            listOf(DeliveryStatus.Delivered, DeliveryStatus.Sent, DeliveryStatus.Bounced, DeliveryStatus.Complained, null),
            statuses,
        )
    }

    @Test
    fun `an email kept before subjects and sending times has neither`() {
        val blank = parseEmailAnswer(logPage(listOf(LogsJson.email("1", subject = " ", sentAt = null)))).items.single()
        val missing = parseEmailAnswer(logPage(listOf(LogsJson.email("2", subject = null)))).items.single()

        assertNull(blank.subject)
        assertNull(blank.sentAt)
        assertNull(missing.subject)
    }

    @Test
    fun `an email without an address is dropped`() {
        val answer = parseEmailAnswer(logPage(listOf("""{"id":"1","attributes":{"subject":"Hi"}}""", LogsJson.email("2"))))

        assertEquals(listOf("2"), answer.items.map { it.id })
    }

    @Test
    fun `one email gives its copy, or none when it was not kept`() {
        assertEquals(EmailCopy("42", "<p>Hello</p>"), parseEmailCopy(LogsJson.emailWithBody("42", "<p>Hello</p>")))
        assertEquals(EmailCopy("42", null), parseEmailCopy(LogsJson.emailWithBody("42", null)))
        assertEquals(EmailCopy("42", null), parseEmailCopy(LogsJson.emailWithBody("42", "  ")))
    }

    // Paging

    @Test
    fun `a next page exists while fewer rows than the total are loaded`() {
        val first = Answer(listOf("a", "b"), total = 5, received = 2).firstPage { it }
        val last = Answer(listOf("a", "b"), total = 2, received = 2).firstPage { it }

        assertEquals(2, first.nextPage)
        assertNull(last.nextPage)
    }

    @Test
    fun `an empty page ends the list even when the total says more`() {
        val first = Answer(listOf("a"), total = 3, received = 1).firstPage { it }

        val next = first.append(Answer(emptyList(), total = 3, received = 0), page = 2) { it }

        assertNull(next.nextPage)
        assertEquals(listOf("a"), next.items)
    }

    @Test
    fun `appending drops what is already loaded and keeps the order`() {
        val first = Answer(listOf("e", "d", "c"), total = 6, received = 3).firstPage { it }

        // A new row arrived on top meanwhile: the second page starts with the last row of the first.
        val next = first.append(Answer(listOf("c", "b", "a"), total = 7, received = 3), page = 2) { it }

        assertEquals(listOf("e", "d", "c", "b", "a"), next.items)
        assertEquals(7, next.total)
        assertEquals(3, next.nextPage)
    }

    @Test
    fun `a first page never holds the same row twice`() {
        val page = Answer(listOf("a", "a", "b"), total = 3, received = 3).firstPage { it }

        assertEquals(listOf("a", "b"), page.items)
    }

    @Test
    fun `the next page is asked near the end of a list from the instance, never from the copy or after a failure`() {
        val online = ListState.Loaded(Page(List(25) { "$it" }, total = 60, nextPage = 2))

        assertTrue(online.wantsMoreAt(24, loadingMore = false, loadMoreError = null))
        assertFalse(online.wantsMoreAt(0, loadingMore = false, loadMoreError = null))
        assertFalse(online.wantsMoreAt(24, loadingMore = true, loadMoreError = null))
        assertFalse(online.wantsMoreAt(24, loadingMore = false, loadMoreError = AuthError.Unreachable))
        assertFalse(online.copy(staleSince = 1).wantsMoreAt(24, loadingMore = false, loadMoreError = null))
        assertFalse(online.copy(page = online.page.copy(nextPage = null)).wantsMoreAt(24, loadingMore = false, loadMoreError = null))
        assertFalse(ListState.Loading.wantsMoreAt(24, loadingMore = false, loadMoreError = null))
    }

    @Test
    fun `the next page grows the list, or leaves it and says why it stopped`() {
        val shown = ListState.Loaded(Page(listOf("a"), total = 2, nextPage = 2))
        val grown = Page(listOf("a", "b"), total = 2, nextPage = null)

        assertEquals(ListState.Loaded(grown) to null, moreAfter(ApiResult.Success(grown), shown))
        assertEquals(null to AuthError.Unreachable, moreAfter(ApiResult.Failed(AuthError.Unreachable), shown))
        assertEquals(null to AuthError.ServerError, moreAfter(ApiResult.NotFound, shown))
        assertEquals(null to null, moreAfter(ApiResult.SessionEnded, shown))
        assertEquals(null to null, moreAfter(ApiResult.Discarded, shown))
    }

    // Opening an email (research R8)

    @Test
    fun `an email opens loading, shows its copy, and closes on a second tap`() {
        val opening = emptyMap<String, EmailCopyState>().toggled("1")
        val shown = opening.answered("1", EmailCopyState.Shown("<p>Hi</p>"))
        val closed = shown.toggled("1")

        assertEquals(EmailCopyState.Loading, opening["1"])
        assertEquals(EmailCopyState.Shown("<p>Hi</p>"), shown["1"])
        assertTrue(closed.isEmpty())
    }

    @Test
    fun `an answer for an email closed meanwhile is dropped`() {
        val closedWhileLoading = emptyMap<String, EmailCopyState>().toggled("1").toggled("1")

        assertTrue(closedWhileLoading.answered("1", EmailCopyState.Shown("late")).isEmpty())
    }

    @Test
    fun `an email failing offline needs a connection, otherwise it says why`() {
        assertEquals(EmailCopyState.NeedsConnection, emailFailure(AuthError.Unreachable))
        assertEquals(EmailCopyState.NeedsConnection, emailFailure(AuthError.Timeout))
        assertEquals(EmailCopyState.Failed(AuthError.ServerError), emailFailure(AuthError.ServerError))
    }

    @Test
    fun `browse all emails shows only when there are more than five`() {
        fun state(total: Int) =
            LogsUiState(emails = ListState.Loaded(Page(List(minOf(total, 5)) { email("$it") }, total = total, nextPage = null)))

        assertFalse(state(5).showBrowseAll)
        assertTrue(state(6).showBrowseAll)
        assertFalse(LogsUiState().showBrowseAll)
    }

    @Test
    fun `the logs are as old as the older of their two copies`() {
        val state =
            LogsUiState(
                activity = ListState.Loaded(Page(emptyList(), 0, null), staleSince = 2_000),
                emails = ListState.Loaded(Page(emptyList(), 0, null), staleSince = 1_000),
            )
        val fresh = LogsUiState(activity = ListState.Loaded(Page(emptyList(), 0, null)))

        assertEquals(1_000L, state.staleSince)
        assertNull(fresh.staleSince)
    }

    @Test
    fun `offline, more entries need a connection only when there are more`() {
        val more = LogsUiState(activity = ListState.Loaded(Page(listOf(entry("1")), 30, nextPage = 2), staleSince = 1))
        val all = LogsUiState(activity = ListState.Loaded(Page(listOf(entry("1")), 1, nextPage = null), staleSince = 1))
        val online = LogsUiState(activity = ListState.Loaded(Page(listOf(entry("1")), 30, nextPage = 2)))

        assertTrue(more.moreNeedsConnection)
        assertFalse(all.moreNeedsConnection)
        assertFalse(online.moreNeedsConnection)
    }

    private fun entry(id: String) = LogEntry(id, "A", "a", "d", null, 0)

    private fun email(id: String) = EmailSent(id, "S", "a@example.com", DeliveryStatus.Sent, null)
}
