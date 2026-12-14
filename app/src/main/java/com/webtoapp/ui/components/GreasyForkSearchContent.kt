package com.webtoapp.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.market.GfBrowseCategory
import com.webtoapp.core.market.GfSort
import com.webtoapp.ui.design.*

@Composable
internal fun GreasyForkFilters(
    browsing: Boolean, category: GfBrowseCategory, sort: GfSort,
    selectCategory: (GfBrowseCategory) -> Unit, selectSort: (GfSort) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        if (browsing) LazyRow(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
            items(GfBrowseCategory.browseOrder(), key = { it.name }) { value ->
                WtaChip(category == value, { selectCategory(value) }, gfBrowseCategoryLabel(value), showSelectedCheck = false)
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = WtaSpacing.Small), verticalAlignment = Alignment.CenterVertically) {
            Text(if (browsing && category == GfBrowseCategory.HOT) Strings.gfHotTitle else Strings.greasyForkTab,
                Modifier.weight(1f), style = MaterialTheme.typography.titleSmallEmphasized)
            Box {
                TextButton({ expanded = true }) {
                    Icon(Icons.Outlined.SwapVert, Strings.gfSortLabel, Modifier.size(WtaSize.IconSmall))
                    Spacer(Modifier.width(4.dp))
                    Text(gfSortLabel(sort))
                    Icon(Icons.Outlined.ArrowDropDown, null)
                }
                WtaDropdownMenu(expanded, { expanded = false }) {
                    GfSort.entries.forEach { value ->
                        WtaDropdownMenuItem(gfSortLabel(value), { expanded = false; selectSort(value) },
                            leadingIcon = if (value == sort) Icons.Outlined.Check else null)
                    }
                }
            }
        }
    }
}

private fun gfBrowseCategoryLabel(category: GfBrowseCategory): String = when (category) {
    GfBrowseCategory.HOT -> Strings.gfCategoryHot
    GfBrowseCategory.AD_BLOCKING -> Strings.cwsCategoryAdBlocking
    GfBrowseCategory.PRIVACY -> Strings.cwsCategoryPrivacy
    GfBrowseCategory.YOUTUBE -> Strings.cwsCategoryYoutube
    GfBrowseCategory.PRODUCTIVITY -> Strings.cwsCategoryProductivity
    GfBrowseCategory.DEVELOPER -> Strings.cwsCategoryDeveloper
    GfBrowseCategory.STYLING -> Strings.cwsCategoryStyling
}

private fun gfSortLabel(mode: GfSort): String = when (mode) {
    GfSort.DAILY -> Strings.gfSortDaily
    GfSort.TOTAL -> Strings.gfSortTotal
    GfSort.SCORE -> Strings.gfSortScore
    GfSort.RATINGS -> Strings.gfSortRatings
    GfSort.UPDATED -> Strings.gfSortUpdated
}
