package com.kevlina.budgetplus.core.data

import com.kevlina.budgetplus.core.common.expressionPriceString
import com.kevlina.budgetplus.core.common.plainPriceString
import kotlin.test.Test
import kotlin.test.assertEquals

class PriceFormatterTest {

    @Test
    fun `expressionPriceString rounds the price without grouping separators`() {
        assertEquals("1234567", 1234567.0.expressionPriceString)
        assertEquals("1234.36", 1234.356.expressionPriceString)
        assertEquals("0.5", 0.5.expressionPriceString)
        assertEquals("-10", (-10.0).expressionPriceString)
    }

    @Test
    fun `plainPriceString extension is working correctly`() {
        assertEquals("12", 12.0.plainPriceString)
        assertEquals("12.36", 12.356.plainPriceString)
        assertEquals("12.35", 12.349.plainPriceString)
        assertEquals("12.99", 12.99.plainPriceString)
        assertEquals("13", 12.999.plainPriceString)
    }
}