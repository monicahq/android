/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.vault

import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class VaultMenuPositionTest {
    private val window = IntSize(1080, 2400)

    @Test
    fun `the menu starts at the left edge of the window`() {
        val anchors = listOf(IntRect(0, 200, 0, 200), IntRect(540, 200, 540, 200), IntRect(900, 200, 900, 200))
        anchors.forEach { anchor ->
            val offset = VaultMenuPosition().calculatePosition(anchor, window, LayoutDirection.Ltr, IntSize(1080, 600))
            assertEquals(0, offset.x)
        }
    }

    @Test
    fun `the menu opens at the bottom edge of the top bar`() {
        val anchor = IntRect(0, 212, 0, 212)
        listOf(LayoutDirection.Ltr, LayoutDirection.Rtl).forEach { direction ->
            listOf(IntSize(1080, 300), IntSize(1080, 1500)).forEach { size ->
                assertEquals(212, VaultMenuPosition().calculatePosition(anchor, window, direction, size).y)
            }
        }
    }
}
