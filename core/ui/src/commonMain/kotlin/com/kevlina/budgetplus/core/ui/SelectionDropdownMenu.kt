package com.kevlina.budgetplus.core.ui

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import budgetplus.core.common.generated.resources.Res
import budgetplus.core.common.generated.resources.ic_check
import org.jetbrains.compose.resources.vectorResource

/**
 * A [DropdownMenu] to pick one of the [options], the selected one is marked with a check.
 */
@Composable
fun <T> BoxScope.SelectionDropdownMenu(
    expanded: Boolean,
    options: List<T>,
    isSelected: (T) -> Boolean,
    name: (T) -> String,
    onSelect: (T) -> Unit,
    onDismissRequest: () -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        items = options.map { option ->
            val selected = isSelected(option)
            DropdownItemModel(
                name = name(option),
                trailingIcon = if (selected) vectorResource(Res.drawable.ic_check) else null,
                iosSfSymbol = if (selected) "checkmark" else null,
                onClick = {
                    onSelect(option)
                    onDismissRequest()
                }
            )
        },
        modifier = Modifier.heightIn(max = 300.dp)
    )
}
