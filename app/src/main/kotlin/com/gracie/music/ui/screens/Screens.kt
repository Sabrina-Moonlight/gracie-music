/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.ui.screens

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.gracie.music.R

@Immutable
sealed class Screens(
    @StringRes val titleId: Int,
    @DrawableRes val iconIdInactive: Int,
    @DrawableRes val iconIdActive: Int,
    val route: String,
) {
    object Home : Screens(
        titleId = R.string.home,
        iconIdInactive = R.drawable.nav_home_outlined,
        iconIdActive = R.drawable.nav_home_filled,
        route = "home"
    )

    object Search : Screens(
        titleId = R.string.search,
        iconIdInactive = R.drawable.nav_search,
        iconIdActive = R.drawable.nav_search,
        route = "search_input"
    )

    object Local : Screens(
        titleId = R.string.local_music,
        iconIdInactive = R.drawable.nav_music_note,
        iconIdActive = R.drawable.nav_music_note,
        route = "local"
    )

    object Library : Screens(
        titleId = R.string.filter_library,
        iconIdInactive = R.drawable.nav_library_outlined,
        iconIdActive = R.drawable.nav_library_filled,
        route = "library"
    )

    companion object {
        val MainScreens = listOf(Home, Search, Library, Local)
    }
}
