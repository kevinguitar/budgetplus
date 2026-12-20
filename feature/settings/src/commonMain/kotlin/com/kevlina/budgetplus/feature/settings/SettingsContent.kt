package com.kevlina.budgetplus.feature.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import budgetplus.core.common.generated.resources.Res
import budgetplus.core.common.generated.resources.batch_record_title
import budgetplus.core.common.generated.resources.book_name_title
import budgetplus.core.common.generated.resources.color_tone_picker_title
import budgetplus.core.common.generated.resources.cta_rename
import budgetplus.core.common.generated.resources.ic_account_circle
import budgetplus.core.common.generated.resources.ic_admin_panel_settings
import budgetplus.core.common.generated.resources.ic_calculate
import budgetplus.core.common.generated.resources.ic_color_lens
import budgetplus.core.common.generated.resources.ic_currency_exchange
import budgetplus.core.common.generated.resources.ic_delete
import budgetplus.core.common.generated.resources.ic_directions_run
import budgetplus.core.common.generated.resources.ic_edit_note
import budgetplus.core.common.generated.resources.ic_forward_to_inbox
import budgetplus.core.common.generated.resources.ic_heart_broken
import budgetplus.core.common.generated.resources.ic_instagram
import budgetplus.core.common.generated.resources.ic_language
import budgetplus.core.common.generated.resources.ic_lock_person
import budgetplus.core.common.generated.resources.ic_logout
import budgetplus.core.common.generated.resources.ic_mic
import budgetplus.core.common.generated.resources.ic_paid
import budgetplus.core.common.generated.resources.ic_privacy_tip
import budgetplus.core.common.generated.resources.ic_share
import budgetplus.core.common.generated.resources.ic_show_chart
import budgetplus.core.common.generated.resources.ic_star
import budgetplus.core.common.generated.resources.ic_supervised_user_circle
import budgetplus.core.common.generated.resources.ic_vibration
import budgetplus.core.common.generated.resources.ic_widgets
import budgetplus.core.common.generated.resources.premium_hide_ads
import budgetplus.core.common.generated.resources.record_widget_title
import budgetplus.core.common.generated.resources.settings_ad_privacy_settings
import budgetplus.core.common.generated.resources.settings_allow_members_edit
import budgetplus.core.common.generated.resources.settings_allow_members_edit_desc
import budgetplus.core.common.generated.resources.settings_bar_chart
import budgetplus.core.common.generated.resources.settings_calculator_button
import budgetplus.core.common.generated.resources.settings_calculator_dot
import budgetplus.core.common.generated.resources.settings_chart_mode
import budgetplus.core.common.generated.resources.settings_confirm_delete
import budgetplus.core.common.generated.resources.settings_confirm_leave
import budgetplus.core.common.generated.resources.settings_contact_us
import budgetplus.core.common.generated.resources.settings_delete_account
import budgetplus.core.common.generated.resources.settings_delete_account_description
import budgetplus.core.common.generated.resources.settings_delete_account_description2
import budgetplus.core.common.generated.resources.settings_delete_book
import budgetplus.core.common.generated.resources.settings_edit_book_currency
import budgetplus.core.common.generated.resources.settings_edit_preferred_currency
import budgetplus.core.common.generated.resources.settings_edit_preferred_currency_desc
import budgetplus.core.common.generated.resources.settings_follow_on_instagram
import budgetplus.core.common.generated.resources.settings_input_vibration
import budgetplus.core.common.generated.resources.settings_language
import budgetplus.core.common.generated.resources.settings_leave_book
import budgetplus.core.common.generated.resources.settings_logout
import budgetplus.core.common.generated.resources.settings_pie_chart
import budgetplus.core.common.generated.resources.settings_privacy_policy
import budgetplus.core.common.generated.resources.settings_rate_us
import budgetplus.core.common.generated.resources.settings_rename_book
import budgetplus.core.common.generated.resources.settings_rename_user
import budgetplus.core.common.generated.resources.settings_share_app
import budgetplus.core.common.generated.resources.settings_speak_to_record_local_llm
import budgetplus.core.common.generated.resources.settings_speak_to_record_local_llm_desc
import budgetplus.core.common.generated.resources.settings_view_members
import budgetplus.core.common.generated.resources.username_title
import com.kevlina.budgetplus.core.common.Logger
import com.kevlina.budgetplus.core.common.UiTestFlags
import com.kevlina.budgetplus.core.common.languageSelectionState
import com.kevlina.budgetplus.core.common.isRecordWidgetSupported
import com.kevlina.budgetplus.core.common.nav.BookDest
import com.kevlina.budgetplus.core.common.nav.BookDest.CurrencyPicker.Purpose
import com.kevlina.budgetplus.core.common.nav.NavController
import com.kevlina.budgetplus.core.settings.api.CalculatorButtonType
import com.kevlina.budgetplus.core.settings.api.ChartMode
import com.kevlina.budgetplus.core.settings.api.icon
import com.kevlina.budgetplus.core.theme.LocalAppColors
import com.kevlina.budgetplus.core.theme.typographyScale
import com.kevlina.budgetplus.core.ui.ConfirmDialog
import com.kevlina.budgetplus.core.ui.DropdownItemModel
import com.kevlina.budgetplus.core.ui.DropdownMenu
import com.kevlina.budgetplus.core.ui.InfiniteCircularProgress
import com.kevlina.budgetplus.core.ui.InputDialog
import com.kevlina.budgetplus.core.ui.Switch
import com.kevlina.budgetplus.core.ui.Text
import com.kevlina.budgetplus.core.ui.containerPadding
import com.kevlina.budgetplus.core.ui.thenIf
import com.kevlina.budgetplus.feature.settings.member.MembersDialog
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

@Composable
internal fun SettingsContent(
    navController: NavController<BookDest>,
    vm: SettingsViewModel,
    scrollState: ScrollState,
    showMembers: Boolean,
    modifier: Modifier = Modifier,
) {
    val isBookOwner by vm.isBookOwner.collectAsStateWithLifecycle()
    val allowMembersEdit by vm.allowMembersEdit.collectAsStateWithLifecycle()
    val isPremium by vm.isPremium.collectAsStateWithLifecycle()
    val isAdPrivacySettingsShown by vm.isAdPrivacySettingsShown.collectAsStateWithLifecycle()
    val vibrateOnInput by vm.vibrator.vibrateOnInput.collectAsStateWithLifecycle()
    val chartMode by vm.chartModeSettings.chartMode.collectAsStateWithLifecycle()
    val calculatorButtonType by vm.calculatorSettings.buttonType.collectAsStateWithLifecycle()
    val useLocalLlmForSpeakToRecord by vm.useLocalLlmForSpeakToRecord.collectAsStateWithLifecycle()

    var isRenameUserDialogShown by remember { mutableStateOf(false) }
    var isRenameBookDialogShown by remember { mutableStateOf(false) }
    var isMembersDialogShown by rememberSaveable { mutableStateOf(showMembers) }
    var isChartModeDropdownShown by remember { mutableStateOf(false) }
    var isCalculatorButtonDropdownShown by remember { mutableStateOf(false) }

    var isDeleteOrLeaveDialogShown by remember { mutableStateOf(false) }
    var isDeleteAccountDialogShown by remember { mutableStateOf(false) }
    var isDeleteAccountConfirmationDialogShown by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .containerPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {

        // Content section
        SettingsItem(
            text = stringResource(Res.string.batch_record_title),
            showCrownAnimation = true,
            roundTop = true,
            onClick = {
                vm.trackBatchRecordClicked()
                if (isPremium) {
                    navController.navigate(BookDest.BatchRecord)
                } else {
                    navController.navigate(BookDest.UnlockPremium)
                }
            }
        )

        if (!isPremium) {
            SettingsItem(
                text = stringResource(Res.string.premium_hide_ads),
                showCrownAnimation = true,
                onClick = { navController.navigate(BookDest.UnlockPremium) }
            )
        }

        SettingsItem(
            text = stringResource(Res.string.settings_rename_user),
            icon = vectorResource(Res.drawable.ic_account_circle),
            onClick = { isRenameUserDialogShown = true }
        )

        SettingsItem(
            text = stringResource(Res.string.settings_view_members),
            icon = vectorResource(Res.drawable.ic_supervised_user_circle),
            onClick = { isMembersDialogShown = true }
        )

        if (vm.canEditBook) {
            SettingsItem(
                text = stringResource(Res.string.settings_rename_book),
                icon = vectorResource(Res.drawable.ic_edit_note),
                onClick = { isRenameBookDialogShown = true }
            )

            SettingsItem(
                text = stringResource(Res.string.settings_edit_book_currency),
                icon = vectorResource(Res.drawable.ic_paid),
                onClick = { navController.navigate(BookDest.CurrencyPicker(Purpose.Book)) }
            )
        }

        SettingsItem(
            text = stringResource(Res.string.settings_edit_preferred_currency),
            description = stringResource(Res.string.settings_edit_preferred_currency_desc),
            icon = vectorResource(Res.drawable.ic_currency_exchange),
            roundBottom = !isBookOwner,
            onClick = { navController.navigate(BookDest.CurrencyPicker(Purpose.Preferred)) }
        )

        if (isBookOwner) {
            SettingsItem(
                text = stringResource(Res.string.settings_allow_members_edit),
                description = stringResource(Res.string.settings_allow_members_edit_desc),
                icon = vectorResource(Res.drawable.ic_lock_person),
                roundBottom = true,
                // Read the real state on the row, independent of native switch semantics.
                modifier = Modifier.thenIf(UiTestFlags.enabled) {
                    Modifier.semantics {
                        contentDescription = "settings_allow_members_edit_${if (allowMembersEdit) "on" else "off"}"
                    }
                },
                action = {
                    Switch(
                        checked = allowMembersEdit,
                        onCheckedChange = vm::setAllowMembersEdit,
                        modifier = Modifier
                            .scale(0.8F)
                            .padding(end = 10.dp)
                            .uiTestSwitch("settings_allow_members_edit")
                    )
                },
                onClick = { vm.setAllowMembersEdit(!allowMembersEdit) }
            )
        }

        // General section
        if (canSelectLanguage) {
            SettingsItem(
                text = stringResource(Res.string.settings_language),
                icon = vectorResource(Res.drawable.ic_language),
                roundTop = true,
                onClick = {
                    vm.navigation.openLanguageSettings { languageCode ->
                        Logger.i("SettingsScreen provides: $languageCode")
                        languageSelectionState.value = languageCode
                    }
                }
            )
        }

        SettingsItem(
            text = stringResource(Res.string.color_tone_picker_title),
            icon = vectorResource(Res.drawable.ic_color_lens),
            roundTop = !canSelectLanguage,
            onClick = { navController.navigate(BookDest.Colors()) }
        )

        if (isRecordWidgetSupported) {
            SettingsItem(
                text = stringResource(Res.string.record_widget_title),
                icon = vectorResource(Res.drawable.ic_widgets),
                onClick = {
                    vm.trackRecordWidgetClicked()
                    navController.navigate(BookDest.RecordWidget)
                }
            )
        }

        SettingsItem(
            text = stringResource(Res.string.settings_input_vibration),
            icon = vectorResource(Res.drawable.ic_vibration),
            verticalPadding = 4.dp,
            modifier = Modifier.thenIf(UiTestFlags.enabled) {
                Modifier.semantics {
                    contentDescription = "settings_input_vibration_${if (vibrateOnInput) "on" else "off"}"
                }
            },
            action = {
                val hapticFeedback = LocalHapticFeedback.current

                Switch(
                    checked = vibrateOnInput,
                    onCheckedChange = { checked ->
                        val feedbackType = if (checked) {
                            HapticFeedbackType.ToggleOn
                        } else {
                            HapticFeedbackType.ToggleOff
                        }
                        hapticFeedback.performHapticFeedback(feedbackType)
                        vm.vibrator.toggleVibrateOnInput()
                    },
                    modifier = Modifier
                        .scale(0.8F)
                        .padding(end = 10.dp)
                        .uiTestSwitch("settings_input_vibration")
                )
            },
            onClick = vm.vibrator::toggleVibrateOnInput
        )

        SettingsItem(
            text = stringResource(Res.string.settings_speak_to_record_local_llm),
            description = stringResource(Res.string.settings_speak_to_record_local_llm_desc),
            icon = vectorResource(Res.drawable.ic_mic),
            modifier = Modifier.thenIf(UiTestFlags.enabled) {
                Modifier.semantics {
                    contentDescription = "settings_speak_to_record_local_llm_" +
                        if (useLocalLlmForSpeakToRecord) "on" else "off"
                }
            },
            action = {
                Switch(
                    checked = useLocalLlmForSpeakToRecord,
                    onCheckedChange = vm::setUseLocalLlmForSpeakToRecord,
                    modifier = Modifier
                        .scale(0.8F)
                        .padding(end = 10.dp)
                        .uiTestSwitch("settings_speak_to_record_local_llm")
                )
            },
            onClick = { vm.setUseLocalLlmForSpeakToRecord(!useLocalLlmForSpeakToRecord) }
        )

        SettingsItem(
            text = stringResource(Res.string.settings_calculator_button),
            icon = vectorResource(Res.drawable.ic_calculate),
            onClick = { isCalculatorButtonDropdownShown = true },
            action = {
                Box {
                    Text(
                        text = when (calculatorButtonType) {
                            CalculatorButtonType.Dot -> stringResource(Res.string.settings_calculator_dot)
                            CalculatorButtonType.DoubleZero -> CalculatorButtonType.DoubleZero.text
                        },
                        color = LocalAppColors.current.dark,
                        modifier = Modifier.padding(end = 16.dp)
                    )

                    DropdownMenu(
                        expanded = isCalculatorButtonDropdownShown,
                        onDismissRequest = { isCalculatorButtonDropdownShown = false },
                        items = listOf(
                            DropdownItemModel(
                                name = stringResource(Res.string.settings_calculator_dot),
                                onClick = {
                                    vm.calculatorSettings.setButtonType(CalculatorButtonType.Dot)
                                    isCalculatorButtonDropdownShown = false
                                }
                            ),
                            DropdownItemModel(
                                name = CalculatorButtonType.DoubleZero.text,
                                onClick = {
                                    vm.calculatorSettings.setButtonType(CalculatorButtonType.DoubleZero)
                                    isCalculatorButtonDropdownShown = false
                                }
                            )
                        )
                    )
                }
            }
        )

        SettingsItem(
            text = stringResource(Res.string.settings_chart_mode),
            icon = vectorResource(Res.drawable.ic_show_chart),
            onClick = { isChartModeDropdownShown = true },
            action = {
                Box {
                    Image(
                        imageVector = chartMode.icon,
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(LocalAppColors.current.dark),
                        modifier = Modifier.padding(end = 16.dp).typographyScale()
                    )

                    DropdownMenu(
                        expanded = isChartModeDropdownShown,
                        onDismissRequest = { isChartModeDropdownShown = false },
                        items = listOf(
                            DropdownItemModel(
                                name = stringResource(Res.string.settings_bar_chart),
                                leadingIcon = ChartMode.BarChart.icon,
                                iosSfSymbol = "chart.bar.fill",
                                onClick = {
                                    vm.chartModeSettings.setChartMode(ChartMode.BarChart)
                                    isChartModeDropdownShown = false
                                }
                            ),
                            DropdownItemModel(
                                name = stringResource(Res.string.settings_pie_chart),
                                leadingIcon = ChartMode.PieChart.icon,
                                iosSfSymbol = "chart.pie.fill",
                                onClick = {
                                    vm.chartModeSettings.setChartMode(ChartMode.PieChart)
                                    isChartModeDropdownShown = false
                                }
                            )
                        )
                    )
                }
            }
        )

        SettingsItem(
            text = stringResource(Res.string.settings_share_app),
            icon = vectorResource(Res.drawable.ic_share),
            onClick = vm.navigation::share
        )

        SettingsItem(
            text = stringResource(Res.string.settings_rate_us, storeName),
            icon = vectorResource(Res.drawable.ic_star),
            onClick = vm.navigation::rateUs
        )

        SettingsItem(
            text = stringResource(Res.string.settings_follow_on_instagram),
            drawableRes = Res.drawable.ic_instagram,
            onClick = vm.navigation::followOnInstagram
        )

        SettingsItem(
            text = stringResource(Res.string.settings_contact_us),
            icon = vectorResource(Res.drawable.ic_forward_to_inbox),
            onClick = vm.navigation::contactUs
        )

        SettingsItem(
            text = stringResource(Res.string.settings_privacy_policy),
            icon = vectorResource(Res.drawable.ic_privacy_tip),
            onClick = vm.navigation::viewPrivacyPolicy
        )

        if (isAdPrivacySettingsShown) {
            SettingsItem(
                text = stringResource(Res.string.settings_ad_privacy_settings),
                icon = vectorResource(Res.drawable.ic_admin_panel_settings),
                onClick = vm::showAdPrivacySettings
            )
        }

        SettingsItem(
            text = stringResource(Res.string.settings_logout),
            icon = vectorResource(Res.drawable.ic_logout),
            roundBottom = true,
            onClick = vm.navigation::logout
        )

        // Danger zone
        SettingsItem(
            text = stringResource(if (isBookOwner) {
                Res.string.settings_delete_book
            } else {
                Res.string.settings_leave_book
            }),
            icon = if (isBookOwner) {
                vectorResource(Res.drawable.ic_delete)
            } else {
                vectorResource(Res.drawable.ic_directions_run)
            },
            roundTop = true,
            onClick = { isDeleteOrLeaveDialogShown = true }
        )

        val isDeletingAccount by vm.isDeletingAccount.collectAsStateWithLifecycle()

        SettingsItem(
            text = stringResource(Res.string.settings_delete_account),
            icon = vectorResource(Res.drawable.ic_heart_broken),
            roundBottom = true,
            onClick = { isDeleteAccountDialogShown = true },
            action = {
                if (isDeletingAccount) {
                    InfiniteCircularProgress(
                        strokeWidth = 2.dp,
                        modifier = Modifier
                            .padding(end = 16.dp)
                            .size(24.dp),
                    )
                }
            }
        )
    }

    if (isRenameUserDialogShown) {
        InputDialog(
            currentInput = vm.currentUsername,
            title = stringResource(Res.string.username_title),
            buttonText = stringResource(Res.string.cta_rename),
            onButtonClicked = vm::renameUser,
            onDismiss = { isRenameUserDialogShown = false }
        )
    }

    if (isRenameBookDialogShown) {
        InputDialog(
            currentInput = vm.currentBookName,
            title = stringResource(Res.string.book_name_title),
            buttonText = stringResource(Res.string.cta_rename),
            onButtonClicked = vm::renameBook,
            onDismiss = { isRenameBookDialogShown = false }
        )
    }

    if (isMembersDialogShown) {
        MembersDialog(
            onDismiss = { isMembersDialogShown = false }
        )
    }

    if (isDeleteOrLeaveDialogShown) {
        ConfirmDialog(
            message = stringResource(
                if (isBookOwner) Res.string.settings_confirm_delete else Res.string.settings_confirm_leave,
                vm.currentBookName.orEmpty()
            ),
            onConfirm = {
                vm.deleteOrLeaveBook()
                isDeleteOrLeaveDialogShown = false
            },
            onDismiss = { isDeleteOrLeaveDialogShown = false }
        )
    }

    if (isDeleteAccountDialogShown) {
        ConfirmDialog(
            message = stringResource(Res.string.settings_delete_account_description),
            onConfirm = {
                isDeleteAccountDialogShown = false
                isDeleteAccountConfirmationDialogShown = true
            },
            onDismiss = { isDeleteAccountDialogShown = false }
        )
    }

    if (isDeleteAccountConfirmationDialogShown) {
        ConfirmDialog(
            message = stringResource(Res.string.settings_delete_account_description2),
            onConfirm = {
                isDeleteAccountConfirmationDialogShown = false
                vm.deleteAccount()
            },
            onDismiss = { isDeleteAccountConfirmationDialogShown = false }
        )
    }
}

/**
 * Labels a settings switch for UI tests. On iOS the switch is its own accessibility element
 * beside its row, not a child of it, so tests tap the switch by this label.
 */
private fun Modifier.uiTestSwitch(settingId: String): Modifier = thenIf(UiTestFlags.enabled) {
    Modifier.semantics { contentDescription = "${settingId}_switch" }
}
