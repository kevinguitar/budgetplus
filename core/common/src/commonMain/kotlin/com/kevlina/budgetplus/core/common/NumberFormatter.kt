package com.kevlina.budgetplus.core.common

expect val Double.roundUpRatioText: String

expect fun CharSequence.parseToPrice(): Double

expect val Double.plainPriceString: String

/**
 * Same rounding as [plainPriceString], but always uses '.' as the decimal point regardless of the
 * locale, so the result can be safely evaluated as part of an expression.
 */
expect val Double.expressionPriceString: String

/**
 * Formats the integer [value] with the locale-aware grouping separators, e.g. 1000 -> "1,000"
 * for en-US and "1.000" for de-DE.
 */
expect fun formatGroupedInteger(value: Long): String