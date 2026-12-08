package com.kevlina.budgetplus.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import budgetplus.core.common.generated.resources.Res
import budgetplus.core.common.generated.resources.settings_book_deleted
import budgetplus.core.common.generated.resources.settings_book_left
import budgetplus.core.common.generated.resources.settings_rename_book_success
import budgetplus.core.common.generated.resources.settings_rename_user_success
import budgetplus.core.common.generated.resources.settings_speak_to_record_local_llm_not_supported
import com.kevlina.budgetplus.core.ads.AdsConsentManager
import com.kevlina.budgetplus.core.common.SnackbarSender
import com.kevlina.budgetplus.core.common.Tracker
import com.kevlina.budgetplus.core.common.VibratorManager
import com.kevlina.budgetplus.core.common.combineState
import com.kevlina.budgetplus.core.common.mapState
import com.kevlina.budgetplus.core.common.nav.BookDest
import com.kevlina.budgetplus.core.common.nav.NavController
import com.kevlina.budgetplus.core.data.AuthManager
import com.kevlina.budgetplus.core.data.BookRepo
import com.kevlina.budgetplus.core.settings.api.CalculatorSettings
import com.kevlina.budgetplus.core.settings.api.ChartModeSettings
import com.kevlina.budgetplus.core.settings.api.SpeakToRecordSettings
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class SettingsViewModel(
    private val bookRepo: BookRepo,
    private val authManager: AuthManager,
    private val snackbarSender: SnackbarSender,
    private val tracker: Tracker,
    private val adsConsentManager: AdsConsentManager,
    private val speakToRecordSettings: SpeakToRecordSettings,
    val vibrator: VibratorManager,
    val chartModeSettings: ChartModeSettings,
    val calculatorSettings: CalculatorSettings,
    val navController: NavController<BookDest>,
    val navigation: SettingsNavigationViewModel,
) : ViewModel() {

    val bookName = bookRepo.bookState.mapState { it?.name }
    val isBookOwner = bookRepo.bookState.combineState(
        other = authManager.userState,
        scope = viewModelScope
    ) { book, user ->
        book != null && book.ownerId == user?.id
    }

    val canEditBook: Boolean get() = bookRepo.canEdit
    val allowMembersEdit = bookRepo.bookState.mapState { it?.allowMembersEdit != false }

    val isPremium = authManager.isPremium

    // Only the users in the regions which require the consent, e.g. the EEA, get the entry.
    val isAdPrivacySettingsShown = adsConsentManager.isPrivacyOptionsRequired

    val currentUsername get() = authManager.userState.value?.name
    val currentBookName get() = bookRepo.bookState.value?.name

    val isDeletingAccount: StateFlow<Boolean>
        field = MutableStateFlow(false)

    val useLocalLlmForSpeakToRecord = speakToRecordSettings.useLocalLlm

    init {
        // Apple Intelligence can be turned on and off in the system settings meanwhile.
        viewModelScope.launch { speakToRecordSettings.refreshSupport() }
    }

    fun trackBatchRecordClicked() {
        tracker.logEvent("settings_batch_record_click")
    }

    fun trackRecordWidgetClicked() {
        tracker.logEvent("settings_record_widget_click")
    }

    fun showAdPrivacySettings() {
        adsConsentManager.showPrivacyOptionsForm()
        tracker.logEvent("settings_ad_privacy_settings_click")
    }

    fun renameUser(newName: String) {
        viewModelScope.launch {
            try {
                authManager.renameUser(newName)
                snackbarSender.send(getString(Res.string.settings_rename_user_success, newName))
            } catch (e: Exception) {
                snackbarSender.sendError(e)
            }
        }
    }

    fun renameBook(newName: String) {
        viewModelScope.launch {
            try {
                bookRepo.renameBook(newName)
                snackbarSender.send(getString(Res.string.settings_rename_book_success, newName))
            } catch (e: Exception) {
                snackbarSender.sendError(e)
            }
        }
    }

    fun setUseLocalLlmForSpeakToRecord(enabled: Boolean) {
        viewModelScope.launch {
            if (!speakToRecordSettings.setUseLocalLlm(enabled)) {
                snackbarSender.send(Res.string.settings_speak_to_record_local_llm_not_supported)
            }
        }
    }

    fun setAllowMembersEdit(allow: Boolean) {
        viewModelScope.launch {
            try {
                bookRepo.setAllowMembersEdit(allow)
            } catch (e: Exception) {
                snackbarSender.sendError(e)
            }
        }
    }

    fun deleteOrLeaveBook() {
        viewModelScope.launch {
            val isBookOwner = isBookOwner.value
            val bookName = bookName.value
            try {
                bookRepo.leaveOrDeleteBook()
                snackbarSender.send(getString(if (isBookOwner) {
                    Res.string.settings_book_deleted
                } else {
                    Res.string.settings_book_left
                }, bookName.orEmpty()))
            } catch (e: Exception) {
                snackbarSender.sendError(e)
            }
        }
    }

    fun deleteAccount() {
        viewModelScope.launch {
            isDeletingAccount.value = true
            authManager.deleteUserAccount().join()
            isDeletingAccount.value = false
        }
    }
}