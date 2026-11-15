package com.appwork.mandisamiti.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CashTransactionEditDialogTest {

    @Test
    fun parsesRupeesAsIntegerPaisaWithoutFloatingPointRounding() {
        assertEquals(123_450L, parseRupeesToPaisa("1,234.5"))
        assertEquals(7_005L, parseRupeesToPaisa("70.05"))
        assertEquals(10_000L, parseRupeesToPaisa("100"))
    }

    @Test
    fun rejectsMalformedOrNonPositiveRupeeAmounts() {
        assertNull(parseRupeesToPaisa(""))
        assertNull(parseRupeesToPaisa("1.234"))
        assertNull(parseRupeesToPaisa("1..2"))
        assertNull(parseRupeesToPaisa("0"))
        assertNull(parseRupeesToPaisa("-2"))
        assertNull(parseRupeesToPaisa("999999999999999999999999"))
    }

    @Test
    fun rejectsInvalidSlipDate() {
        assertNull(parseSlipDateEpochMillis("15/11/2026"))
    }
}
