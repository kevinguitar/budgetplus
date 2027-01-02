package com.kevlina.budgetplus.book.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import budgetplus.core.common.generated.resources.Res
import budgetplus.core.common.generated.resources.cta_save
import budgetplus.core.common.generated.resources.name_prompt_message
import budgetplus.core.common.generated.resources.username_title
import com.kevlina.budgetplus.book.NamePromptViewModel
import com.kevlina.budgetplus.core.ui.InputDialog
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun NamePrompt() {
    val vm = metroViewModel<NamePromptViewModel>()
    val isShown by vm.isShown.collectAsStateWithLifecycle()

    if (isShown) {
        InputDialog(
            title = stringResource(Res.string.username_title),
            message = stringResource(Res.string.name_prompt_message),
            buttonText = stringResource(Res.string.cta_save),
            onButtonClicked = vm::saveName,
            onDismiss = vm::dismiss
        )
    }
}
