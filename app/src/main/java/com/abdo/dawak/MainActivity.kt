package com.abdo.dawak

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.abdo.dawak.data.Prefs
import com.abdo.dawak.ui.DetailScreen
import com.abdo.dawak.ui.HomeScreen
import com.abdo.dawak.ui.PrivacyScreen
import com.abdo.dawak.ui.SettingsScreen
import com.abdo.dawak.ui.theme.DawakTheme
import com.abdo.dawak.vm.DetailViewModel
import com.abdo.dawak.vm.HomeViewModel

/**
 * One activity, four screens. The app is Arabic-first, so the whole tree is laid out right to
 * left; English text inside a card asks for its own direction where it needs it.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // screenshots are allowed: he takes them on his own phone to compare cards
        enableEdgeToEdge()
        val repo = (application as DawakApp).repo

        setContent {
            // the render tests open a screen directly; a release build always starts on the list
            val startRoute = if (BuildConfig.DEBUG) intent.getStringExtra("route") ?: "home" else "home"
            var route by rememberSaveable { mutableStateOf(startRoute) }
            var themeMode by remember { mutableIntStateOf(Prefs.themeMode(this)) }
            var showUs by remember { mutableStateOf(Prefs.showUsLabel(this)) }

            DawakTheme(mode = themeMode) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    AppNav(
                        route = route,
                        onRoute = { route = it },
                        themeMode = themeMode,
                        onTheme = {
                            themeMode = it
                            Prefs.setThemeMode(this, it)
                        },
                        showUs = showUs,
                        onShowUs = {
                            showUs = it
                            Prefs.setShowUsLabel(this, it)
                        },
                    )
                }
            }
        }
    }

    @Composable
    private fun AppNav(
        route: String,
        onRoute: (String) -> Unit,
        themeMode: Int,
        onTheme: (Int) -> Unit,
        showUs: Boolean,
        onShowUs: (Boolean) -> Unit,
    ) {
        val repo = (application as DawakApp).repo
        val scope = rememberCoroutineScope()
        // The search screen leaves the composition when a medicine opens, so its list state and its
        // view model are held here: opening a row and coming back must land on the same row, not on
        // the top of a 400-row list.
        val startQuery = if (BuildConfig.DEBUG) intent.getStringExtra("query") ?: "" else ""
        val homeVm: HomeViewModel = viewModel(factory = viewModelFactory { initializer { HomeViewModel(repo, startQuery) } })
        val homeState by homeVm.state.collectAsStateWithLifecycle()
        val homeListState = rememberLazyListState()
        // a new search starts at the top; the rows of the search he is on keep their place
        LaunchedEffect(homeState.query) { homeListState.scrollToItem(0) }
        when {
            route.startsWith("detail:") -> {
                val id = route.removePrefix("detail:").toLongOrNull() ?: -1L
                val vm: DetailViewModel = viewModel(
                    key = "detail-$id-$showUs",
                    factory = viewModelFactory { initializer { DetailViewModel(repo, id, showUs) } },
                )
                val state by vm.state.collectAsStateWithLifecycle()
                BackHandler { onRoute("home") }
                DetailScreen(state, onBack = { onRoute("home") }, onToggleFavorite = vm::toggleFavorite)
            }
            route == "settings" -> {
                BackHandler { onRoute("home") }
                SettingsScreen(
                    themeMode = themeMode,
                    showUsLabel = showUs,
                    onTheme = onTheme,
                    onShowUsLabel = onShowUs,
                    onClearSearchHistory = { scope.launch { repo.clearSearchHistory() } },
                    onPrivacy = { onRoute("privacy") },
                    onBack = { onRoute("home") },
                )
            }
            route == "privacy" -> {
                BackHandler { onRoute("settings") }
                PrivacyScreen(onBack = { onRoute("settings") })
            }
            else -> {
                // coming back from a detail screen: a star may have changed
                LaunchedEffect(Unit) { homeVm.refresh() }
                HomeScreen(
                    state = homeState,
                    listState = homeListState,
                    onQuery = homeVm::setQuery,
                    onHistory = homeVm::openHistory,
                    onToggleFavorites = homeVm::toggleFavoritesFilter,
                    onOpen = {
                        homeVm.logCurrentQuery()
                        onRoute("detail:$it")
                    },
                    onSettings = { onRoute("settings") },
                )
            }
        }
    }
}
