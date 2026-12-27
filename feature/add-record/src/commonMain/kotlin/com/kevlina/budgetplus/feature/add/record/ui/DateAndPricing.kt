package com.kevlina.budgetplus.feature.add.record.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import budgetplus.core.common.generated.resources.Res
import budgetplus.core.common.generated.resources.ic_currency_exchange
import budgetplus.core.common.generated.resources.record_currency_exchange
import com.kevlina.budgetplus.core.common.UiTestFlags
import com.kevlina.budgetplus.core.lottie.PremiumCrown
import com.kevlina.budgetplus.core.theme.LocalAppColors
import com.kevlina.budgetplus.core.ui.AppTheme
import com.kevlina.budgetplus.core.ui.DatePickerDialog
import com.kevlina.budgetplus.core.ui.FontSize
import com.kevlina.budgetplus.core.ui.Icon
import com.kevlina.budgetplus.core.ui.SingleDatePicker
import com.kevlina.budgetplus.core.ui.Text
import com.kevlina.budgetplus.core.ui.TextField
import com.kevlina.budgetplus.core.ui.bubble.BubbleDest
import com.kevlina.budgetplus.core.ui.rippleClick
import com.kevlina.budgetplus.core.ui.thenIf
import com.kevlina.budgetplus.feature.add.record.CalculatorViewModel
import com.kevlina.budgetplus.feature.add.record.RecordDateState
import com.kevlina.budgetplus.feature.add.record.SelectedCurrency
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

@Composable
internal fun DateAndPricing(
    state: DateAndPricingState,
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
) {
    val recordDate by state.recordDate.collectAsStateWithLifecycle()
    val currencySymbol by state.currencySymbol.collectAsStateWithLifecycle()
    val preferredCurrencySymbol by state.preferredCurrencySymbol.collectAsStateWithLifecycle()
    val selectedCurrency by state.selectedCurrency.collectAsStateWithLifecycle()
    val priceText = state.priceText.text

    var showDatePicker by remember { mutableStateOf(false) }
    val keyboardController = LocalSoftwareKeyboardController.current

    if (state.scrollable) {
        LaunchedEffect(key1 = priceText) {
            if (priceText != CalculatorViewModel.EMPTY_PRICE) {
                keyboardController?.hide()

                if (scrollState.value != scrollState.maxValue) {
                    scrollState.animateScrollTo(scrollState.maxValue)
                }
            }
        }
    }

    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {

            SingleDatePicker(
                date = recordDate.date,
                modifier = Modifier
                    .rippleClick { showDatePicker = true }
                    .padding(vertical = 8.dp)
            )

            // A little hack to scroll price text automatically to the end while typing,
            // this is because price text is read-only and doesn't take the focus from the UI tree.
            val priceTextScrollState = rememberScrollState()
            LaunchedEffect(priceTextScrollState.maxValue) {
                if (priceTextScrollState.maxValue > 0) {
                    priceTextScrollState.animateScrollTo(priceTextScrollState.maxValue)
                }
            }

            TextField(
                state = state.priceText,
                fontSize = FontSize.Header,
                letterSpacing = 0.5.sp,
                readOnly = true,
                scrollState = priceTextScrollState,
                modifier = Modifier
                    .weight(1F)
                    .thenIf(UiTestFlags.enabled) {
                        // Distinguish the displayed amount from the calculator's zero key.
                        Modifier.semantics { contentDescription = "record_amount_$priceText" }
                    },
                leadingContent = {
                    // When the content scrolls, the currency toggle sits at the very bottom and is
                    // only visible once scrolled all the way down. Gate the bubble highlight on that
                    // so it never points to an off-screen element hidden below the list.
                    val isToggleVisible = !scrollState.canScrollForward
                    CurrencySelector(
                        bookCurrencySymbol = currencySymbol,
                        preferredCurrencySymbol = preferredCurrencySymbol,
                        selectedCurrency = selectedCurrency,
                        onBookCurrencyClick = state.onBookCurrencyClick,
                        onPreferredCurrencyClick = state.onPreferredCurrencyClick,
                        highlightCurrencyToggle = {
                            if (isToggleVisible) {
                                state.highlightCurrencyToggle(it)
                            }
                        }
                    )
                }
            )
        }

        val isPremium by state.isPremium.collectAsStateWithLifecycle()
        val convertedPrice = state.convertedPrice.collectAsStateWithLifecycle().value

        val members by state.authorState.members.collectAsStateWithLifecycle()
        val showAuthorSelector = members.size > 1

        if (showAuthorSelector || convertedPrice != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (showAuthorSelector) {
                    Box(modifier = Modifier.weight(1F)) {
                        RecordAuthorSelector(state = state.authorState)
                    }
                }

                if (convertedPrice != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .rippleClick(onClick = state.editPreferredCurrency)
                            .padding(all = 8.dp),
                    ) {
                        if (isPremium) {
                            Icon(
                                imageVector = vectorResource(Res.drawable.ic_currency_exchange),
                                tint = LocalAppColors.current.dark,
                                size = 20.dp
                            )
                            Text(text = convertedPrice)
                        } else {
                            PremiumCrown(modifier = Modifier.size(24.dp))
                            Text(text = stringResource(Res.string.record_currency_exchange))
                        }
                    }
                }
            }
        } else {
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (showDatePicker) {
            DatePickerDialog(
                date = recordDate.date,
                onDatePicked = state.setDate,
                onDismiss = { showDatePicker = false }
            )
        }
    }
}

@Stable
internal class DateAndPricingState(
    val authorState: RecordAuthorState,
    val recordDate: StateFlow<RecordDateState>,
    val currencySymbol: StateFlow<String>,
    val preferredCurrencySymbol: StateFlow<String?>,
    val selectedCurrency: StateFlow<SelectedCurrency>,
    val priceText: TextFieldState,
    val isPremium: StateFlow<Boolean>,
    val convertedPrice: StateFlow<String?>,
    val scrollable: Boolean,
    val setDate: (LocalDate) -> Unit,
    val onBookCurrencyClick: () -> Unit,
    val onPreferredCurrencyClick: () -> Unit,
    val editPreferredCurrency: () -> Unit,
    val highlightCurrencyToggle: (BubbleDest) -> Unit,
) {
    companion object {
        val preview = DateAndPricingState(
            authorState = RecordAuthorState.preview,
            recordDate = MutableStateFlow(RecordDateState.Now),
            currencySymbol = MutableStateFlow("$"),
            preferredCurrencySymbol = MutableStateFlow("¥"),
            selectedCurrency = MutableStateFlow(SelectedCurrency.Book),
            priceText = TextFieldState("2344"),
            isPremium = MutableStateFlow(true),
            convertedPrice = MutableStateFlow("USD100"),
            scrollable = false,
            setDate = {},
            onBookCurrencyClick = {},
            onPreferredCurrencyClick = {},
            editPreferredCurrency = {},
            highlightCurrencyToggle = {}
        )
    }
}

@Preview
@Composable
private fun DateAndPricing_Preview() = AppTheme {
    DateAndPricing(
        state = DateAndPricingState.preview,
        scrollState = rememberScrollState(),
        modifier = Modifier
            .background(LocalAppColors.current.light)
            .padding(horizontal = 16.dp)
    )
}
