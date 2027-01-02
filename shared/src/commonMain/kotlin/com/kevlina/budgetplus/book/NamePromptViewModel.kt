package com.kevlina.budgetplus.book

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import budgetplus.core.common.generated.resources.Res
import budgetplus.core.common.generated.resources.settings_rename_user_success
import com.kevlina.budgetplus.core.common.SnackbarSender
import com.kevlina.budgetplus.core.common.Tracker
import com.kevlina.budgetplus.core.common.nav.BookDest
import com.kevlina.budgetplus.core.common.nav.NavController
import com.kevlina.budgetplus.core.data.AuthManager
import com.kevlina.budgetplus.core.data.BookRepo
import com.kevlina.budgetplus.core.data.local.Preference
import com.kevlina.budgetplus.core.data.remote.isAnonymous
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Asks the anonymous users for their name. The app used to drop the name from Sign in with Apple, and
 * Apple never provides it again, so asking is the only way to get it.
 *
 * It's only asked once, and only in a shared book, because nobody else sees the name otherwise.
 */
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class NamePromptViewModel(
    private val authManager: AuthManager,
    private val preference: Preference,
    private val snackbarSender: SnackbarSender,
    private val tracker: Tracker,
    bookRepo: BookRepo,
    navController: NavController<BookDest>,
) : ViewModel() {

    private val isDismissedKey = booleanPreferencesKey("isNamePromptDismissed")
    private val isClosed = MutableStateFlow(false)

    val isShown: StateFlow<Boolean> = combine(
        authManager.userState,
        bookRepo.bookState,
        navController.currentNavKeyFlow,
        preference.of(isDismissedKey),
        isClosed,
    ) { user, book, navKey, isDismissed, isClosed ->
        user?.isAnonymous == true &&
            book != null && book.authors.size > 1 &&
            navKey == BookDest.Record &&
            isDismissed != true &&
            !isClosed
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), false)

    fun saveName(name: String) {
        // If it fails, ask again on the next launch.
        isClosed.value = true
        viewModelScope.launch {
            try {
                authManager.renameUser(name)
                tracker.logEvent("name_prompt_saved")
                snackbarSender.send(Res.string.settings_rename_user_success, formatArgs = listOf(name))
            } catch (e: Exception) {
                snackbarSender.sendError(e)
            }
        }
    }

    fun dismiss() {
        // The dialog is also dismissed after saving the name.
        if (isClosed.value) return
        isClosed.value = true
        tracker.logEvent("name_prompt_dismissed")
        viewModelScope.launch { preference.update(isDismissedKey, true) }
    }
}
