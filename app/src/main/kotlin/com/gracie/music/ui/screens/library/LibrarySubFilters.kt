/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.ui.screens.library

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** Sub-filters and item count of the "Artists" and "Albums" filters of the library. */
fun <T> LazyGridScope.librarySubFilters(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    @StringRes label: (T) -> Int,
    @PluralsRes countPlural: Int,
    count: Int,
) {
    item(key = "sub_filters", span = { GridItemSpan(maxLineSpan) }) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { option ->
                    FilterChip(
                        selected = selected == option,
                        onClick = { onSelect(option) },
                        label = { Text(stringResource(label(option))) },
                    )
                }
            }
            Text(
                text = pluralStringResource(countPlural, count, count),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
    }
}
