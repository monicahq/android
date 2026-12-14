/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.vault

import org.junit.Assert.assertEquals
import org.junit.Test

class VaultMenuWidthTest {
    @Test
    fun `the menu leaves a margin on each side of a phone screen`() {
        assertEquals(328, vaultMenuWidthDp(360))
        assertEquals(379, vaultMenuWidthDp(411))
    }

    @Test
    fun `the menu stops growing on wide windows`() {
        assertEquals(560, vaultMenuWidthDp(800))
        assertEquals(560, vaultMenuWidthDp(1280))
    }

    @Test
    fun `the menu is never negative`() {
        assertEquals(0, vaultMenuWidthDp(10))
    }
}
