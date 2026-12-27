package com.kevlina.budgetplus.feature.add.record.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import budgetplus.core.common.generated.resources.Res
import budgetplus.core.common.generated.resources.ic_arrow_drop_down
import budgetplus.core.common.generated.resources.ic_person
import com.kevlina.budgetplus.core.common.UiTestFlags
import com.kevlina.budgetplus.core.data.remote.User
import com.kevlina.budgetplus.core.theme.LocalAppColors
import com.kevlina.budgetplus.core.ui.AppTheme
import com.kevlina.budgetplus.core.ui.Icon
import com.kevlina.budgetplus.core.ui.SelectionDropdownMenu
import com.kevlina.budgetplus.core.ui.Text
import com.kevlina.budgetplus.core.ui.rippleClick
import com.kevlina.budgetplus.core.ui.thenIf
import com.kevlina.budgetplus.feature.add.record.RecordAuthorViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.resources.vectorResource

/**
 * Picks the member who spent or earned the record.
 */
@Composable
internal fun RecordAuthorSelector(
    state: RecordAuthorState,
    modifier: Modifier = Modifier,
) {
    val members by state.members.collectAsStateWithLifecycle()
    val author by state.authorFlow.collectAsStateWithLifecycle(initialValue = state.initialAuthor)

    var isMenuShown by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .thenIf(UiTestFlags.enabled) {
                    // Distinguish the current author from the names in the menu.
                    Modifier.semantics { contentDescription = "record_author_${author?.name}" }
                }
                .rippleClick { isMenuShown = true }
                .padding(vertical = 6.dp)
        ) {
            Icon(
                imageVector = vectorResource(Res.drawable.ic_person),
                tint = LocalAppColors.current.dark,
                size = 20.dp
            )

            Text(
                text = author?.name.orEmpty(),
                singleLine = true,
                modifier = Modifier
                    .weight(1F, fill = false)
                    .padding(start = 8.dp)
            )

            Icon(
                imageVector = vectorResource(Res.drawable.ic_arrow_drop_down),
                tint = LocalAppColors.current.dark
            )
        }

        SelectionDropdownMenu(
            expanded = isMenuShown,
            options = members,
            isSelected = { it.id == author?.id },
            name = { it.name.orEmpty() },
            onSelect = state.setAuthor,
            onDismissRequest = { isMenuShown = false }
        )
    }
}

@Stable
internal class RecordAuthorState(
    val members: StateFlow<List<User>>,
    val authorFlow: Flow<User?>,
    val initialAuthor: User?,
    val setAuthor: (User) -> Unit,
) {
    companion object {
        private val kevin = User(id = "kevin", name = "Kevin")

        val preview = RecordAuthorState(
            members = MutableStateFlow(listOf(kevin, User(id = "alina", name = "Alina"))),
            authorFlow = MutableStateFlow(kevin),
            initialAuthor = kevin,
            setAuthor = {}
        )
    }
}

internal fun RecordAuthorViewModel.toState() = RecordAuthorState(
    members = members,
    authorFlow = authorFlow,
    initialAuthor = author,
    setAuthor = ::setAuthor
)

@Preview
@Composable
private fun RecordAuthorSelector_Preview() = AppTheme {
    RecordAuthorSelector(
        state = RecordAuthorState.preview,
        modifier = Modifier
            .background(LocalAppColors.current.light)
            .padding(16.dp)
    )
}
