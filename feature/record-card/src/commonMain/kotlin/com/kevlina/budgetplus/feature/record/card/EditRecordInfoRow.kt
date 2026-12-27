package com.kevlina.budgetplus.feature.record.card

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import budgetplus.core.common.generated.resources.Res
import budgetplus.core.common.generated.resources.ic_arrow_drop_down
import com.kevlina.budgetplus.core.data.remote.Author
import com.kevlina.budgetplus.core.data.remote.User
import com.kevlina.budgetplus.core.data.remote.toAuthor
import com.kevlina.budgetplus.core.theme.LocalAppColors
import com.kevlina.budgetplus.core.ui.AppTheme
import com.kevlina.budgetplus.core.ui.Icon
import com.kevlina.budgetplus.core.ui.SelectionDropdownMenu
import com.kevlina.budgetplus.core.ui.SingleDatePicker
import com.kevlina.budgetplus.core.ui.Text
import com.kevlina.budgetplus.core.ui.rippleClick
import com.kevlina.budgetplus.feature.category.pills.CategoryCard
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.vectorResource

// Same as the padding of AppDialog
private val DialogPadding = 16.dp

/**
 * The category, date and author of the record. They're centered when they fit in the dialog,
 * otherwise the row scrolls all the way to the dialog's edges.
 */
@Composable
internal fun EditRecordInfoRow(
    category: String,
    date: LocalDate,
    author: Author?,
    members: List<User>,
    onCategoryClick: () -> Unit,
    onDateClick: () -> Unit,
    setAuthor: (Author) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        modifier = Modifier
            .bleedHorizontally(DialogPadding)
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = DialogPadding)
    ) {
        CategoryCard(
            category = category,
            isSelected = false,
            onClick = onCategoryClick
        )

        SingleDatePicker(
            date = date,
            modifier = Modifier
                .rippleClick(onClick = onDateClick)
                .padding(vertical = 4.dp)
        )

        if (members.size > 1) {
            Spacer(
                modifier = Modifier
                    .size(width = 2.dp, height = 20.dp)
                    .background(
                        color = LocalAppColors.current.dark,
                        shape = CircleShape
                    )
            )

            AuthorPicker(
                author = author,
                members = members,
                setAuthor = setAuthor
            )
        }
    }
}

@Composable
private fun AuthorPicker(
    author: Author?,
    members: List<User>,
    setAuthor: (Author) -> Unit,
) {
    var isMenuShown by remember { mutableStateOf(false) }

    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .rippleClick { isMenuShown = true }
                .padding(vertical = 4.dp)
        ) {
            Text(
                text = author?.name.orEmpty(),
                singleLine = true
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
            onSelect = { setAuthor(it.toAuthor()) },
            onDismissRequest = { isMenuShown = false }
        )
    }
}

/**
 * Extends the content over the parent's horizontal padding.
 */
private fun Modifier.bleedHorizontally(padding: Dp) = layout { measurable, constraints ->
    val extra = padding.roundToPx() * 2
    val placeable = measurable.measure(constraints.offset(horizontal = extra))
    layout(width = placeable.width - extra, height = placeable.height) {
        placeable.place(x = -extra / 2, y = 0)
    }
}

@Preview(widthDp = 360)
@Composable
private fun EditRecordInfoRow_Preview() = AppTheme {
    Box(
        modifier = Modifier
            .background(LocalAppColors.current.light)
            .padding(DialogPadding)
    ) {
        EditRecordInfoRow(
            category = "Food",
            date = LocalDate(2026, 11, 7),
            author = Author(id = "alina", name = "Alina"),
            members = listOf(User(id = "kevin", name = "Kevin"), User(id = "alina", name = "Alina")),
            onCategoryClick = {},
            onDateClick = {},
            setAuthor = {}
        )
    }
}

@Preview(widthDp = 360)
@Composable
private fun EditRecordInfoRow_Long_Preview() = AppTheme {
    Box(
        modifier = Modifier
            .background(LocalAppColors.current.light)
            .padding(DialogPadding)
    ) {
        EditRecordInfoRow(
            category = "Entertainment",
            date = LocalDate(2026, 11, 21),
            author = Author(id = "sebastian", name = "Sebastian"),
            members = listOf(User(id = "kevin", name = "Kevin"), User(id = "sebastian", name = "Sebastian")),
            onCategoryClick = {},
            onDateClick = {},
            setAuthor = {}
        )
    }
}
