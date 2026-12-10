/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.offline

import com.monicahq.android.auth.FakeTokenCipher
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PassphraseTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val cipher = FakeTokenCipher()
    private val file by lazy { File(folder.root, "offline/passphrase") }
    private val passphrase by lazy { Passphrase(file, cipher) }

    @Test
    fun `a new passphrase is 32 bytes, stored encrypted and read back`() {
        assertFalse(passphrase.exists())

        val created = passphrase.create()

        assertEquals(32, created.size)
        assertTrue(passphrase.exists())
        assertFalse(file.readBytes().contentEquals(created))
        assertArrayEquals(created, passphrase.read())
    }

    @Test
    fun `each new passphrase is different`() {
        val first = passphrase.create()

        assertFalse(first.contentEquals(passphrase.create()))
    }

    @Test
    fun `a passphrase whose key was destroyed can no longer be read`() {
        passphrase.create()

        cipher.destroyKey()

        assertTrue(runCatching { passphrase.read() }.isFailure)
    }

    @Test
    fun `reading a missing passphrase fails`() {
        assertTrue(runCatching { passphrase.read() }.isFailure)
    }
}
