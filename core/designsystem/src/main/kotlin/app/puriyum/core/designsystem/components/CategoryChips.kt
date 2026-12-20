@file:Suppress("MatchingDeclarationName")

package app.puriyum.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget

/** One chip: a stable [id] chosen by the caller and its translated [label]. */
@Immutable
public data class CategoryChip(
    val id: String,
    val label: String,
)

/**
 * Horizontally scrolling category filter (All, Health, Needs, ...). Selected chip is solid ink with white text.
 * Each chip is at least 48 dp tall and exposes selection state.
 */
@Composable
public fun CategoryChips(
    chips: List<CategoryChip>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = Spacing.screenHorizontal),
) {
    val colors = PuriyumTheme.colors
    LazyRow(
        modifier = modifier,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(chips, key = { it.id }) { chip ->
            val isSelected = chip.id == selectedId
            Surface(
                modifier =
                    Modifier
                        .heightIn(min = TouchTarget.minimum)
                        .widthIn(min = TouchTarget.minimum)
                        .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(chip.id) }),
                shape = PuriyumTheme.shapes.pill,
                color = if (isSelected) colors.ink else colors.surface,
                border = BorderStroke(1.dp, if (isSelected) colors.ink else colors.lineStrong),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    PuriyumText(
                        chip.label,
                        modifier = Modifier.padding(horizontal = Spacing.s16, vertical = Spacing.s12),
                        style = PuriyumTheme.typography.label,
                        color = if (isSelected) colors.surface else colors.ink,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
internal fun CategoryChipsPreview() {
    PuriyumTheme {
        val chips = listOf(CategoryChip("all", "All"), CategoryChip("health", "Health"), CategoryChip("needs", "Needs"))
        CategoryChips(chips, "health", {})
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
internal fun CategoryChipsTamilPreview() {
    PuriyumTheme {
        val chips =
            listOf(CategoryChip("all", "எல்லாம்"), CategoryChip("health", "மருந்து"), CategoryChip("needs", "தேவை"))
        CategoryChips(chips, "all", {})
    }
}
