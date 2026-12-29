package com.kevlina.budgetplus.feature.overview

import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kevlina.budgetplus.core.common.mapState
import com.kevlina.budgetplus.core.data.BookRepo
import com.kevlina.budgetplus.core.data.RecordsObserver
import com.kevlina.budgetplus.core.data.local.Preference
import com.kevlina.budgetplus.core.data.remote.TimePeriod
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

@Inject
class OverviewTimeViewModel(
    private val recordsObserver: RecordsObserver,
    private val bookRepo: BookRepo,
    private val preference: Preference,
) : ViewModel() {

    val timePeriod = recordsObserver.timePeriod
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), TimePeriod.Month)

    val fromDate = timePeriod.mapState { it.from }
    val untilDate = timePeriod.mapState { it.until }
    val isOneDayPeriod = timePeriod.mapState { it.from == it.until }

    private fun buildCustomPeriodKey(bookId: String) =
        stringPreferencesKey("custom_period_for_$bookId")

    val customPeriod = bookRepo.bookState
        .flatMapLatest { book ->
            val bookId = book?.id ?: return@flatMapLatest emptyFlow()
            preference.of(
                key = buildCustomPeriodKey(bookId),
                serializer = TimePeriod.serializer()
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    fun setTimePeriod(timePeriod: TimePeriod, isCustomized: Boolean = false) {
        val bookId = bookRepo.currentBookId ?: return
        recordsObserver.setTimePeriod(bookId, timePeriod)

        if (isCustomized) {
            viewModelScope.launch {
                preference.update(
                    key = buildCustomPeriodKey(bookId),
                    serializer = TimePeriod.serializer(),
                    value = timePeriod
                )
            }
        }
    }

    fun setDateRange(from: LocalDate, until: LocalDate, isCustomized: Boolean = false) {
        setTimePeriod(TimePeriod.Custom(from = from, until = until), isCustomized)
    }

    fun previousDay() {
        val previousDay = fromDate.value.minus(1, DateTimeUnit.DAY)
        setDateRange(from = previousDay, until = previousDay)
    }

    fun nextDay() {
        val nextDay = fromDate.value.plus(1, DateTimeUnit.DAY)
        setDateRange(from = nextDay, until = nextDay)
    }
}