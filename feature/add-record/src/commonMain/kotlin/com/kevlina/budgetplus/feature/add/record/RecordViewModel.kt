package com.kevlina.budgetplus.feature.add.record

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import budgetplus.core.common.generated.resources.Res
import budgetplus.core.common.generated.resources.cta_invite
import budgetplus.core.common.generated.resources.cta_open_settings
import budgetplus.core.common.generated.resources.menu_invite_to_book
import budgetplus.core.common.generated.resources.notification_permission_hint
import budgetplus.core.common.generated.resources.record_currency_rate_unavailable
import budgetplus.core.common.generated.resources.record_empty_category
import budgetplus.core.common.generated.resources.record_empty_price
import com.kevlina.budgetplus.core.ads.InterstitialAdsHandler
import com.kevlina.budgetplus.core.ads.InterstitialPlacement
import com.kevlina.budgetplus.core.common.EventFlow
import com.kevlina.budgetplus.core.common.EventTrigger
import com.kevlina.budgetplus.core.common.Logger
import com.kevlina.budgetplus.core.common.MutableEventFlow
import com.kevlina.budgetplus.core.common.OpenAppSettingsAction
import com.kevlina.budgetplus.core.common.RecordType
import com.kevlina.budgetplus.core.common.ShareHelper
import com.kevlina.budgetplus.core.common.SnackbarSender
import com.kevlina.budgetplus.core.common.Tracker
import com.kevlina.budgetplus.core.common.consumeEach
import com.kevlina.budgetplus.core.common.nav.BookDest
import com.kevlina.budgetplus.core.common.nav.BookDest.CurrencyPicker.Purpose
import com.kevlina.budgetplus.core.common.nav.NavController
import com.kevlina.budgetplus.core.common.now
import com.kevlina.budgetplus.core.common.parseToPrice
import com.kevlina.budgetplus.core.common.sendEvent
import com.kevlina.budgetplus.core.common.withCurrentTime
import com.kevlina.budgetplus.core.data.AuthManager
import com.kevlina.budgetplus.core.data.BookRepo
import com.kevlina.budgetplus.core.data.CurrencyDisplay
import com.kevlina.budgetplus.core.data.CurrencyExchangeRepo
import com.kevlina.budgetplus.core.data.RecordPrefill
import com.kevlina.budgetplus.core.data.RecordPrefillHolder
import com.kevlina.budgetplus.core.data.RecordRepo
import com.kevlina.budgetplus.core.data.local.Preference
import com.kevlina.budgetplus.core.data.remote.Book
import com.kevlina.budgetplus.core.data.remote.Record
import com.kevlina.budgetplus.core.data.remote.toAuthor
import com.kevlina.budgetplus.core.ui.bubble.BubbleDest
import com.kevlina.budgetplus.core.ui.bubble.BubbleRepo
import com.kevlina.budgetplus.feature.add.record.RecordViewModel.Companion.RECORD_COUNT_CYCLE
import com.kevlina.budgetplus.feature.category.pills.CategoriesViewModel
import com.kevlina.budgetplus.feature.freeze.FreezeBookViewModel
import com.kevlina.budgetplus.inapp.review.InAppReviewManager
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.getString

@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class RecordViewModel(
    val calculatorVm: CalculatorViewModel,
    val categoriesVm: CategoriesViewModel,
    val authorVm: RecordAuthorViewModel,
    val freezeBookVm: FreezeBookViewModel,
    val bookRepo: BookRepo,
    val navController: NavController<BookDest>,
    private val recordRepo: RecordRepo,
    private val bubbleRepo: BubbleRepo,
    private val authManager: AuthManager,
    private val interstitialAdsHandler: InterstitialAdsHandler,
    private val inAppReviewManager: InAppReviewManager,
    private val openAppSettingsAction: OpenAppSettingsAction,
    private val currencyExchangeRepo: CurrencyExchangeRepo,
    private val snackbarSender: SnackbarSender,
    private val shareHelper: ShareHelper,
    private val preference: Preference,
    private val tracker: Tracker,
    private val recordPrefillHolder: RecordPrefillHolder,
) : ViewModel() {

    val type: StateFlow<RecordType>
        field = MutableStateFlow(RecordType.Expense)

    val recordDate: StateFlow<RecordDateState>
        field = MutableStateFlow<RecordDateState>(RecordDateState.Now)

    val note = TextFieldState()

    val recordEvent = EventTrigger<Unit>()

    val requestReviewEvent: EventFlow<Unit>
        field = MutableEventFlow<Unit>()

    val requestPermissionEvent: EventFlow<Unit>
        field = MutableEventFlow<Unit>()

    val isPremium = authManager.isPremium

    /**
     * Which currency the typed price is currently expressed in. Defaults to the book's currency.
     * The selection is remembered per book so it stays consistent across app launches.
     */
    val selectedCurrency: StateFlow<SelectedCurrency> = bookRepo.bookState
        .mapNotNull { it?.id }
        .distinctUntilChanged()
        .flatMapLatest { bookId ->
            preference.of(buildSelectedCurrencyKey(bookId), SelectedCurrency.serializer())
        }
        .map { it ?: SelectedCurrency.Book }
        .stateIn(viewModelScope, SharingStarted.Lazily, SelectedCurrency.Book)

    private fun buildSelectedCurrencyKey(bookId: String) =
        stringPreferencesKey("selected_currency_for_$bookId")

    /**
     * The preferred currency symbol, only presented when it differs from the book's currency.
     */
    val preferredCurrencySymbol: StateFlow<String?> = combine(
        bookRepo.bookState.map { it?.currencyCode },
        currencyExchangeRepo.preferredCurrencySymbol,
    ) { bookCurrencyCode, preferredSymbol ->
        val preferredCode = currencyExchangeRepo.preferredCurrencyCode
        if (bookCurrencyCode != null && !bookCurrencyCode.equals(preferredCode, ignoreCase = true)) {
            preferredSymbol
        } else {
            // Fallback to the book's currency whenever the preferred currency symbol is hidden
            // (i.e. currencies match), so a stale preferred selection can't linger.
            setSelectedCurrency(SelectedCurrency.Book)
            null
        }
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    /**
     * The price converted into the currency that is NOT currently selected, so the user always
     * sees the counterpart amount. When the book's currency is selected it shows the preferred
     * currency amount, and vice versa.
     */
    val convertedPrice = combine(
        snapshotFlow { calculatorVm.priceText.text },
        bookRepo.bookState.map { it?.currencyCode },
        currencyExchangeRepo.exchangeRateChange.onStart { emit(Unit) },
        selectedCurrency,
    ) { priceText, _, _, selected ->
        val price = try {
            priceText.parseToPrice()
        } catch (_: Exception) {
            return@combine null
        }
        when (selected) {
            SelectedCurrency.Book -> {
                currencyExchangeRepo.formatCurrency(
                    bookPrice = price,
                    display = CurrencyDisplay.Preferred,
                    alwaysShowSymbol = true,
                )
            }

            SelectedCurrency.Preferred -> {
                val bookPrice = currencyExchangeRepo.convertToBookCurrency(price) ?: return@combine null
                currencyExchangeRepo.formatCurrency(
                    bookPrice = bookPrice,
                    display = CurrencyDisplay.Book,
                    alwaysShowSymbol = true,
                )
            }
        }
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    private val recordCountKey = intPreferencesKey("recordCount")
    private val recordCount = preference.of(recordCountKey)

    /**
     * Whether the screen is prefilled from the record widget, until the record is created.
     */
    private var isPrefilledFromWidget = false

    init {
        calculatorVm.recordFlow
            .consumeEach { record() }
            .launchIn(viewModelScope)

        type
            .onEach(calculatorVm.speakToRecordVm::setRecordType)
            .launchIn(viewModelScope)

        calculatorVm.speakToRecordVm.speakResultFlow
            .consumeEach {
                note.setTextAndPlaceCursorAtEnd(it.name)
                it.price?.let(calculatorVm::setPrice)
                it.category?.let(categoriesVm::setCategory)
            }
            .launchIn(viewModelScope)

        // Apply the prefill only after its book becomes the current book, since the deeplink
        // handler may switch the book right before handing off the prefill.
        recordPrefillHolder.prefill
            .filterNotNull()
            .flatMapLatest { prefill ->
                bookRepo.bookState
                    .filterNotNull()
                    .filter { it.id == prefill.bookId }
                    .map { book -> prefill to book }
            }
            .onEach { [prefill, book] ->
                // The holder could be consumed by another instance of this view model.
                if (recordPrefillHolder.consume() != null) {
                    applyPrefill(prefill, book)
                }
            }
            .launchIn(viewModelScope)
    }

    private fun applyPrefill(prefill: RecordPrefill, book: Book) {
        val categories = when (prefill.type) {
            RecordType.Expense -> book.expenseCategories
            RecordType.Income -> book.incomeCategories
        }

        setType(prefill.type)
        // The category might be renamed or removed after the widget was added.
        categoriesVm.setCategory(prefill.category.takeIf { it in categories })
        if (prefill.name != prefill.category) {
            note.setTextAndPlaceCursorAtEnd(prefill.name)
        } else {
            note.clearText()
        }
        calculatorVm.clearPrice()
        recordDate.value = RecordDateState.Now
        isPrefilledFromWidget = true
    }

    /**
     * Updates and persists the currency selection for the current book, so it is remembered the
     * next time the book is opened.
     */
    private fun setSelectedCurrency(currency: SelectedCurrency) {
        val bookId = bookRepo.currentBookId ?: return
        viewModelScope.launch {
            preference.update(
                key = buildSelectedCurrencyKey(bookId),
                serializer = SelectedCurrency.serializer(),
                value = currency,
            )
        }
    }

    fun setType(newType: RecordType) {
        type.value = newType
    }

    fun setDate(date: LocalDate) {
        recordDate.value = if (date == LocalDate.now()) {
            RecordDateState.Now
        } else {
            RecordDateState.Other(date)
        }
    }

    fun shareJoinLink() {
        viewModelScope.launch {
            try {
                val joinLink = bookRepo.generateJoinLink()
                shareHelper.share(
                    title = Res.string.cta_invite,
                    text = getString(Res.string.menu_invite_to_book, joinLink)
                )
                requestPermissionEvent.sendEvent()
            } catch (e: Exception) {
                snackbarSender.sendError(e)
            }
        }
    }

    fun highlightInviteButton(dest: BubbleDest) {
        viewModelScope.launch { bubbleRepo.addBubbleToQueue(dest) }
    }

    fun highlightCurrencyToggle(dest: BubbleDest) {
        viewModelScope.launch { bubbleRepo.addBubbleToQueue(dest) }
    }

    fun launchReviewFlow() {
        viewModelScope.launch {
            inAppReviewManager.launchReviewFlow()
        }
    }

    fun rejectReview() {
        inAppReviewManager.rejectReviewing()
    }

    suspend fun showNotificationPermissionHint() {
        snackbarSender.send(
            message = Res.string.notification_permission_hint,
            actionLabel = Res.string.cta_open_settings,
            action = openAppSettingsAction
        )
    }

    fun editCurrency() {
        if (bookRepo.canEdit) {
            navController.navigate(BookDest.CurrencyPicker(purpose = Purpose.Book))
        }
    }

    fun editPreferredCurrency() {
        if (isPremium.value) {
            navController.navigate(BookDest.CurrencyPicker(purpose = Purpose.Preferred))
        } else {
            navController.navigate(BookDest.UnlockPremium)
        }
        tracker.logEvent("currency_exchange_edit_preferred")
    }

    /**
     * Tapping the book's currency symbol selects it, or edits it when it's already selected.
     */
    fun onBookCurrencyClick() {
        if (selectedCurrency.value == SelectedCurrency.Book) {
            editCurrency()
        } else {
            setSelectedCurrency(SelectedCurrency.Book)
        }
    }

    /**
     * Tapping the preferred currency symbol selects it, or edits it when it's already selected.
     * Non-premium users are always routed to the paywall.
     */
    fun onPreferredCurrencyClick() {
        if (selectedCurrency.value == SelectedCurrency.Preferred) {
            editPreferredCurrency()
        } else {
            if (isPremium.value) {
                setSelectedCurrency(SelectedCurrency.Preferred)
            } else {
                navController.navigate(BookDest.UnlockPremium)
            }
        }
    }

    private fun record() {
        val category = categoriesVm.category.value
        val price = calculatorVm.priceText.text.parseToPrice()

        if (category == null) {
            viewModelScope.launch { snackbarSender.send(message = Res.string.record_empty_category) }
            return
        }

        if (price <= 0.0) {
            viewModelScope.launch { snackbarSender.send(Res.string.record_empty_price) }
            return
        }

        // Resolve the book price depending on which currency the user typed the price in.
        val priceToRecord: Double
        val preferredPrice: Double?
        val preferredCurrencyCode: String?
        if (selectedCurrency.value == SelectedCurrency.Book) {
            priceToRecord = price
            preferredPrice = null
            preferredCurrencyCode = null
        } else {
            val converted = currencyExchangeRepo.convertToBookCurrency(price)
            if (converted == null) {
                viewModelScope.launch {
                    snackbarSender.send(Res.string.record_currency_rate_unavailable)
                    Logger.e("Fail to convert price to book currency: $price ${currencyExchangeRepo.preferredCurrencyCode}")
                }
                return
            }
            priceToRecord = converted
            preferredPrice = price
            preferredCurrencyCode = currencyExchangeRepo.preferredCurrencyCode
        }

        val record = Record(
            type = type.value,
            date = recordDate.value.date.toEpochDays(),
            timestamp = recordDate.value.date.withCurrentTime,
            category = category,
            name = note.text.trim().ifEmpty { category }.toString(),
            price = priceToRecord,
            preferredPrice = preferredPrice,
            preferredCurrencyCode = preferredCurrencyCode,
            author = authorVm.author?.toAuthor(),
            createdBy = authManager.userState.value?.id
        )

        recordRepo.createRecord(record)
        recordEvent.sendEvent(Unit)
        if (isPrefilledFromWidget) {
            tracker.logEvent("record_widget_record_created")
        }
        resetScreen()

        viewModelScope.launch {
            preference.update(recordCountKey, (recordCount.first() ?: 0) + 1)
            onRecordCreated()
        }
    }

    private fun resetScreen() {
        isPrefilledFromWidget = false
        categoriesVm.setCategory(null)
        authorVm.reset()
        note.clearText()
        calculatorVm.clearPrice()
    }

    /**
     *  This callback does several things
     *  - Show full screen Ad on every [RECORD_COUNT_CYCLE] records, if the [InterstitialPlacement.RecordSaved]
     *    placement is enabled
     *  - Request notification permission after the 1st record
     *  - Request in-app review after the 5th record
     */
    private suspend fun onRecordCreated() {
        when ((recordCount.first() ?: 0) % RECORD_COUNT_CYCLE) {
            RECORD_SHOW_AD -> interstitialAdsHandler.showAd(InterstitialPlacement.RecordSaved)
            RECORD_REQUEST_PERMISSION -> requestPermissionEvent.sendEvent()
            // Request the in-app review away from the record saved fullscreen ad slot,
            // just to have a better UX while user reviewing.
            RECORD_REQUEST_REVIEW -> if (inAppReviewManager.isEligibleForReview()) {
                requestReviewEvent.sendEvent()
            }
        }
    }

    private companion object {
        /**
         *  Show full screen Ad on every [RECORD_COUNT_CYCLE] records
         */
        const val RECORD_COUNT_CYCLE = 7
        const val RECORD_SHOW_AD = 0
        const val RECORD_REQUEST_PERMISSION = 1
        const val RECORD_REQUEST_REVIEW = 5
    }
}

/**
 * Represents which currency the typed price on the record screen is expressed in.
 */
@Serializable
enum class SelectedCurrency {
    Book,
    Preferred,
}