package com.kodastream.app.ui

import androidx.compose.foundation.background
import com.kodastream.app.ui.components.GlassWallpaper
import com.kodastream.app.ui.components.liquidGlass
import com.kodastream.app.ui.components.rememberLiquidGlass
import dev.liquiddroid.portable.RuneBackdrop
import dev.liquiddroid.portable.rememberRuneBackdrop
import dev.liquiddroid.portable.runeSource
import android.app.Application
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.filled.Home as HomeFilled
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.kodastream.app.R
import com.kodastream.app.data.AppEvents
import com.kodastream.app.data.AppPrefs
import com.kodastream.app.data.DetailsArgs
import com.kodastream.app.data.NavArgs
import com.kodastream.app.data.PlayerArgs
import com.kodastream.app.manga.MangaPrefs
import com.kodastream.app.manga.MangaRef
import com.kodastream.app.manga.extension.MangaSourceManager
import com.kodastream.app.manga.reader.MangaReaderActivity
import com.kodastream.app.manga.store.MangaStoreRepository
import com.kodastream.app.ui.community.CommunityScreen
import com.kodastream.app.ui.components.AnimatedBackground
import com.kodastream.app.ui.components.SectionTab
import com.kodastream.app.ui.components.SectionTabs
import com.kodastream.app.ui.components.softSpring
import com.kodastream.app.ui.details.DetailsScreen
import com.kodastream.app.ui.details.DetailsViewModel
import com.kodastream.app.ui.extensions.ExtensionsScreen
import com.kodastream.app.ui.history.HistoryScreen
import com.kodastream.app.ui.home.ExpandedHomeViewModel
import com.kodastream.app.ui.home.HomeScreen
import com.kodastream.app.ui.home.SectionScreen
import com.kodastream.app.ui.home.hero.LocalScreenActive
import com.kodastream.app.ui.library.LibraryScreen
import com.kodastream.app.ui.manga.MangaBrowseScreen
import com.kodastream.app.ui.manga.MangaDetailsScreen
import com.kodastream.app.ui.manga.MangaExtensionsScreen
import com.kodastream.app.ui.manga.MangaHistoryScreen
import com.kodastream.app.ui.manga.MangaLibraryScreen
import com.kodastream.app.ui.manga.MangaSearchScreen
import com.kodastream.app.ui.manga.MangaStoresScreen
import com.kodastream.app.ui.manga.SourcePreferencesScreen
import com.kodastream.app.ui.player.PlayerActivity
import com.kodastream.app.ui.search.SearchScreen
import com.kodastream.app.ui.settings.AppIconScreen
import com.kodastream.app.ui.settings.SettingsCategory
import com.kodastream.app.ui.settings.SettingsCategoryScreen
import com.kodastream.app.ui.settings.SettingsScreen
import com.kodastream.app.ui.sources.SourceSheet
import com.kodastream.app.ui.sources.SourceViewModel
import com.kodastream.app.ui.theme.ColorPaletteScreen
import com.kodastream.app.ui.theme.ThemeMode
import com.kodastream.app.ui.theme.ThemeViewModel
import com.lagradost.cloudstream3.SearchResponse

private object Routes {
    const val HOME = "home"
    const val COMMUNITY = "community"
    const val SEARCH = "search"
    const val LIBRARY = "library"
    const val HISTORY = "history"
    const val EXTENSIONS = "extensions"
    const val SETTINGS = "settings"
    const val SECTION = "section"
    const val DETAILS = "details/{id}"
}

/** Manga navigation stays on its own graph; no route here is used by the video side. */
/** Set on the browse entry when a genre chip sends the user there. */
private const val GenreQueryKey = "manga_genre_query"
private const val GenreSourceKey = "manga_genre_source"

private object MangaRoutes {
    const val BROWSE = "manga_browse"
    const val SEARCH = "manga_search"
    const val LIBRARY = "manga_library"
    const val HISTORY = "manga_history"
    const val EXTENSIONS = "manga_extensions"
    const val SETTINGS = "manga_settings"
    const val STORES = "manga_stores"
    const val DOWNLOADS = "manga_downloads"
    const val SOURCE = "manga_source/{id}"
    const val DETAILS = "manga_details/{id}"

    fun source(id: Long) = "manga_source/$id"

    fun details(ref: MangaRef) = "manga_details/${NavArgs.put(ref)}"
}

internal data class TopLevel(
    val route: String,
    val labelRes: Int,
    val filledIcon: ImageVector,
    val outlinedIcon: ImageVector,
    /** The Nuvio bar's own icon for this tab; 0 uses [nuvioIcon], else [filledIcon]. */
    val nuvioIconRes: Int = 0,
    val nuvioIcon: ImageVector = filledIcon,
)

private val watchTopLevelDestinations = listOf(
    TopLevel(
        Routes.HOME,
        R.string.nav_home,
        Icons.Rounded.Home,
        Icons.Outlined.Home,
        nuvioIcon = Icons.Filled.HomeFilled,
    ),
    TopLevel(Routes.COMMUNITY, R.string.nav_community, Icons.Rounded.Forum, Icons.Outlined.Forum),
    TopLevel(Routes.SEARCH, R.string.nav_search, Icons.Rounded.Search, Icons.Outlined.Search, R.drawable.sidebar_search),
    TopLevel(Routes.LIBRARY, R.string.nav_library, Icons.Rounded.VideoLibrary, Icons.Outlined.VideoLibrary, R.drawable.sidebar_library),
    TopLevel(Routes.SETTINGS, R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, R.drawable.sidebar_settings),
)

private val mangaTopLevelDestinations = listOf(
    TopLevel(MangaRoutes.BROWSE, R.string.nav_browse, Icons.Rounded.Explore, Icons.Outlined.Explore),
    TopLevel(MangaRoutes.SEARCH, R.string.nav_search, Icons.Rounded.Search, Icons.Outlined.Search, R.drawable.sidebar_search),
    TopLevel(
        MangaRoutes.LIBRARY,
        R.string.nav_library,
        Icons.AutoMirrored.Rounded.MenuBook,
        Icons.AutoMirrored.Outlined.MenuBook,
    ),
    TopLevel(
        MangaRoutes.SETTINGS,
        R.string.nav_settings,
        Icons.Rounded.Settings,
        Icons.Outlined.Settings,
        R.drawable.sidebar_settings,
    ),
)

private val watchTabs = watchTopLevelDestinations.mapTo(HashSet()) { it.route }
private val mangaTabs = mangaTopLevelDestinations.mapTo(HashSet()) { it.route }

/** Tab switches cross-fade; pushed screens slide in from the reading edge. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch(
    tabs: Set<String>,
): Boolean {
    val from = initialState.destination.route
    val to = targetState.destination.route
    return from != null && from in tabs && to != null && to in tabs
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.enterScreen(
    tabs: Set<String>,
    forward: Int,
) = if (isTabSwitch(tabs)) {
    fadeIn(tween(160))
} else {
    slideInHorizontally(softSpring()) { forward * it / 5 } + fadeIn(tween(200))
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.exitScreen(
    tabs: Set<String>,
) = fadeOut(tween(if (isTabSwitch(tabs)) 100 else 150))

private fun AnimatedContentTransitionScope<NavBackStackEntry>.popEnterScreen(
    tabs: Set<String>,
) = fadeIn(tween(if (isTabSwitch(tabs)) 160 else 200))

private fun AnimatedContentTransitionScope<NavBackStackEntry>.popExitScreen(
    tabs: Set<String>,
    forward: Int,
) = if (isTabSwitch(tabs)) {
    fadeOut(tween(100))
} else {
    slideOutHorizontally(softSpring()) { forward * it / 5 } + fadeOut(tween(150))
}

// ------------------------------------------------------------------ shared nav motion

/**
 * The animation language both navigation bars speak, extracted so the side
 * pill and the bottom pill feel identical: colours cross-fade on one 200ms
 * tween, the item's inner padding and the label's appearance/disappearance
 * ride the expressive fast-spatial spring, and the label shows only for the
 * open tab. The bars differ only in the axis the active pill expands on -
 * horizontally in the bottom bar with the label beside the icon, vertically
 * in the side bar with the label under it.
 */
private const val NAV_COLOR_MS = 200

private val NavItemPaddingCollapsed = 12.dp
private val NavItemPaddingExpanded = 20.dp

/** The shared size of every nav icon, active or not. */
private val NavIconSize = 24.dp

/** The gap between an item's icon and its expanding label. */
private val NavLabelGap = 8.dp

@Composable
private fun navItemPadding(selected: Boolean): Dp =
    animateDpAsState(
        targetValue = if (selected) NavItemPaddingExpanded else NavItemPaddingCollapsed,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "navItemPadding",
    ).value

@Composable
private fun navContainerColor(selected: Boolean, activeContainer: Color): Color =
    animateColorAsState(
        targetValue = if (selected) activeContainer else Color.Transparent,
        animationSpec = tween(durationMillis = NAV_COLOR_MS),
        label = "navContainerColor",
    ).value

@Composable
private fun navContentColor(selected: Boolean, activeContent: Color): Color =
    animateColorAsState(
        targetValue = if (selected) activeContent else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(durationMillis = NAV_COLOR_MS),
        label = "navContentColor",
    ).value

// The side bar's fixed geometry: the pill is 64dp wide, its items get a
// 48dp touch target inside, and the whole bar floats 14dp off the edge.
private val SideBarWidth = 64.dp
private val SideBarMargin = 14.dp

private fun NavHostController.navigateTopLevel(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** A screen pushed above the current tab, without the bar. */
private fun NavHostController.openScreen(route: String) {
    navigate(route) { launchSingleTop = true }
}

private fun NavHostController.openDetails(args: DetailsArgs) {
    navigate("details/${NavArgs.put(args)}")
}

private fun NavHostController.openDetails(item: SearchResponse) {
    openDetails(
        DetailsArgs(
            apiName = item.apiName,
            url = item.url,
            title = item.name,
            posterUrl = item.posterUrl,
            posterHeaders = item.posterHeaders,
        )
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppRoot(themeViewModel: ThemeViewModel) {
    val context = LocalContext.current
    val watchNavController = rememberNavController()
    val mangaNavController = rememberNavController()

    var appMode by remember {
        mutableStateOf(
            if (MangaPrefs.mangaSectionEnabled(context)) AppPrefs.appMode(context)
            else AppPrefs.MODE_WATCH
        )
    }
    var mangaSection by remember { mutableStateOf(MangaPrefs.mangaSectionEnabled(context)) }
    val mangaActive = mangaSection && appMode == AppPrefs.MODE_MANGA
    val destinations = if (mangaActive) mangaTopLevelDestinations else watchTopLevelDestinations
    val navController = if (mangaActive) mangaNavController else watchNavController
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route
    val showBar = destinations.any { it.route == route }

    val sources: SourceViewModel = viewModel()
    // Activity-scoped: paged Home sections survive rotation and Back to Home.
    val expanded: ExpandedHomeViewModel = viewModel()

    // The source sheet is hosted here so both routes and both shells share it.
    var sourceSheetOpen by remember { mutableStateOf(false) }
    val sourceList by sources.providers.collectAsState()
    val homeSource by sources.home.collectAsState()
    val searchScope by sources.search.collectAsState()

    val setMangaSection: (Boolean) -> Unit = { enabled ->
        mangaSection = enabled
        if (!enabled) {
            appMode = AppPrefs.MODE_WATCH
            AppPrefs.setAppMode(context, AppPrefs.MODE_WATCH)
        }
    }
    val switchMode: () -> Unit = {
        val next = if (mangaActive) AppPrefs.MODE_WATCH else AppPrefs.MODE_MANGA
        appMode = next
        AppPrefs.setAppMode(context, next)
        sourceSheetOpen = false
    }

    // Turning the manga section off always leaves Watch selected, including after a restart.
    LaunchedEffect(mangaSection) {
        if (!mangaSection && appMode == AppPrefs.MODE_MANGA) {
            appMode = AppPrefs.MODE_WATCH
            AppPrefs.setAppMode(context, AppPrefs.MODE_WATCH)
        }
    }

    // A repository link opened from outside the app: open Extensions, which shows the dialog.
    val pendingRepo by AppEvents.pendingRepoUrl.collectAsState()
    LaunchedEffect(pendingRepo) {
        if (pendingRepo != null) {
            appMode = AppPrefs.MODE_WATCH
            AppPrefs.setAppMode(context, AppPrefs.MODE_WATCH)
            watchNavController.openScreen(Routes.EXTENSIONS)
        }
    }

    // Installed extensions are loaded on Dispatchers.IO once manga mode is entered, never at app start.
    LaunchedEffect(mangaActive) {
        if (mangaActive) {
            val stores = MangaStoreRepository.get(context)
            stores.ensureDefaultStore()
            MangaSourceManager.get(context).ensureLoaded { stores.stores.value }
        }
    }

    val navPosition by AppPrefs.navPosition.collectAsState(initial = AppPrefs.navPosition(context))
    val animatedBackground by AppPrefs.animatedBackground.collectAsState(
        initial = AppPrefs.animatedBackground(context)
    )
    val navBarStyle by AppPrefs.navBarStyle.collectAsState(initial = AppPrefs.navBarStyle(context))
    // The flow is nullable and emits null before anything is saved: only an
    // explicit "side" switches shells, so an unset pref lands on the bottom bar.
    val sideMode = showBar && navPosition == AppPrefs.NAV_SIDE
    // Liquid Glass brings its own bar, in place of both bottom bar styles.
    val glass = rememberLiquidGlass()
    val backdrop = rememberRuneBackdrop()
    val nuvioBar = showBar && !sideMode && !glass && navBarStyle == AppPrefs.NAV_BAR_NUVIO
    val navBarScrollState = rememberNuvioNavBarScrollState()

    // Either shell hands the screens the same contract: system-bar insets,
    // plus the pill's strip (and the source button above it) when it is there.
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val contentPadding = when {
        !showBar -> PaddingValues(0.dp)
        sideMode -> PaddingValues(top = topInset, bottom = navInset)
        else -> PaddingValues(
            top = topInset,
            bottom = 84.dp + navInset + if (mangaSection) 60.dp else 0.dp,
        )
    }

    Box(Modifier.fillMaxSize()) {
        // Everything the glass bars look through; the bars stay outside it.
        Box(
            Modifier
                .fillMaxSize()
                .then(
                    if (glass) Modifier.runeSource(backdrop).background(MaterialTheme.colorScheme.background)
                    else Modifier
                )
        ) {
            if (animatedBackground != false) {
                AnimatedBackground()
            }
            if (glass) GlassWallpaper()
            // The bar mirrors with the locale: left in LTR, right in Arabic.
            // `start` on both the content padding and the bar keeps them on the
            // same side without direction-dependent branches.
            Box(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (nuvioBar) Modifier.nestedScroll(navBarScrollState.nestedScrollConnection)
                        else Modifier
                    )
                    .then(
                        if (sideMode) Modifier.padding(start = SideBarWidth + SideBarMargin)
                        else Modifier
                    )
            ) {
                if (mangaActive) {
                    MangaNavGraph(
                        navController = mangaNavController,
                        themeViewModel = themeViewModel,
                        contentPadding = contentPadding,
                        onMangaSectionChanged = setMangaSection,
                    )
                } else {
                    AppNavGraph(
                        navController = watchNavController,
                        themeViewModel = themeViewModel,
                        contentPadding = contentPadding,
                        sources = sources,
                        expanded = expanded,
                        onOpenSources = { sourceSheetOpen = true },
                        onMangaSectionChanged = setMangaSection,
                    )
                }
            }
        }

        if (sideMode) {
            FloatingSideBar(
                destinations = destinations,
                selectedRoute = route,
                onSelect = { navController.navigateTopLevel(it) },
                showModeSwitch = mangaSection,
                inMangaMode = mangaActive,
                onToggleMode = switchMode,
                backdrop = backdrop,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(start = SideBarMargin),
            )
        } else {
            AnimatedVisibility(
                visible = showBar,
                enter = fadeIn(tween(220)) +
                    slideInVertically(animationSpec = softSpring()) { it * 2 },
                exit = fadeOut(tween(180)) +
                    slideOutVertically(animationSpec = softSpring()) { it * 2 },
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Column(
                    modifier = Modifier
                        .navigationBarsPadding()
                        // Nuvio sits 14dp above the inset (6dp + 8dp); Cloud's
                        // own pill keeps its 20dp.
                        .padding(bottom = if (glass) 16.dp else if (nuvioBar) 14.dp else 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // The mode belongs to the navigation shell; it sits with
                    // the pill, not over the page.
                    AnimatedVisibility(
                        visible = mangaSection,
                        enter = fadeIn(tween(180)) +
                            expandVertically(animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()),
                        exit = fadeOut(tween(140)) +
                            shrinkVertically(animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()),
                    ) {
                        ModeSwitchGroup(
                            inMangaMode = mangaActive,
                            onSelect = { manga ->
                                if (manga != mangaActive) switchMode()
                            },
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                    }
                    if (glass) {
                        LiquidNavBar(
                            destinations = destinations,
                            selectedRoute = route,
                            onSelect = { navController.navigateTopLevel(it) },
                            backdrop = backdrop,
                        )
                    } else if (navBarStyle == AppPrefs.NAV_BAR_NUVIO) {
                        NuvioNavBar(
                            destinations = destinations,
                            selectedRoute = route,
                            onSelect = { navController.navigateTopLevel(it) },
                            scrollState = navBarScrollState,
                            iconSize = AppPrefs.navBarIconSize(context).dp,
                            maxWidth = AppPrefs.navBarWidth(context).dp,
                            expandedHeight = AppPrefs.navBarHeight(context).dp,
                        )
                    } else {
                        FloatingNavPill(
                            destinations = destinations,
                            selectedRoute = route,
                            onSelect = { navController.navigateTopLevel(it) },
                        )
                    }
                }
            }
        }
    }

    if (sourceSheetOpen) {
        val search = route == Routes.SEARCH
        SourceSheet(
            providers = sourceList,
            selected = if (search) searchScope else homeSource,
            showAllSources = search,
            onSelect = { name ->
                sourceSheetOpen = false
                if (search) sources.selectSearch(name) else if (name != null) sources.selectHome(name)
            },
            onOpenExtensions = {
                sourceSheetOpen = false
                navController.openScreen(Routes.EXTENSIONS)
            },
            onDismiss = { sourceSheetOpen = false },
        )
    }
}

/** The routes themselves, shared verbatim by both navigation shells. */
@Composable
private fun AppNavGraph(
    navController: NavHostController,
    themeViewModel: ThemeViewModel,
    contentPadding: PaddingValues,
    sources: SourceViewModel,
    expanded: ExpandedHomeViewModel,
    onOpenSources: () -> Unit,
    onMangaSectionChanged: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    fun openPlayer(playerArgs: PlayerArgs) {
        context.startActivity(PlayerActivity.newIntent(context, NavArgs.put(playerArgs)))
    }

    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        modifier = Modifier.fillMaxSize(),
        enterTransition = { enterScreen(watchTabs, forward) },
        exitTransition = { exitScreen(watchTabs) },
        popEnterTransition = { popEnterScreen(watchTabs) },
        popExitTransition = { popExitScreen(watchTabs, forward) },
    ) {
        composable(Routes.HOME) { entry ->
            val lifecycleState by entry.lifecycle.currentStateFlow.collectAsState()
            CompositionLocalProvider(
                LocalScreenActive provides lifecycleState.isAtLeast(Lifecycle.State.RESUMED),
            ) {
                val context = LocalContext.current
                HomeScreen(
                    contentPadding = contentPadding,
                    onOpenItem = navController::openDetails,
                    onOpenDetails = navController::openDetails,
                    onResume = { playerArgs -> openPlayer(playerArgs) },
                    onOpenExtensions = { navController.openScreen(Routes.EXTENSIONS) },
                    onOpenSources = onOpenSources,
                    sourceViewModel = sources,
                    expandedViewModel = expanded,
                    onOpenSection = { navController.navigate(Routes.SECTION) },
                )
            }
        }
        composable(Routes.COMMUNITY) {
            CommunityScreen(
                contentPadding = contentPadding,
                onSearchTitle = { title ->
                    AppEvents.pendingSearch.value = title
                    navController.navigateTopLevel(Routes.SEARCH)
                },
                onOpenAccount = {
                    navController.navigate(SettingsCategory.route(SettingsCategory.ACCOUNT))
                },
            )
        }
        composable(Routes.SEARCH) {
            SearchScreen(
                contentPadding = contentPadding,
                onOpenItem = navController::openDetails,
                onOpenSources = onOpenSources,
                sourceViewModel = sources,
            )
        }
        composable(Routes.LIBRARY) {
            LibraryScreen(
                contentPadding = contentPadding,
                onOpenItem = navController::openDetails,
                onResume = { playerArgs -> openPlayer(playerArgs) },
            )
        }
        composable(Routes.HISTORY) {
            HistoryScreen(
                contentPadding = contentPadding,
                onOpenItem = navController::openDetails,
                onResume = { playerArgs -> openPlayer(playerArgs) },
            )
        }
        composable(Routes.EXTENSIONS) {
            ExtensionsScreen(contentPadding = contentPadding, onBack = { navController.popBackStack() })
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                contentPadding = contentPadding,
                onOpenCategory = {
                    if (it == SettingsCategory.EXTENSIONS) {
                        navController.openScreen(Routes.EXTENSIONS)
                    } else {
                        navController.navigate(SettingsCategory.route(it))
                    }
                },
            )
        }
        settingsCategoryRoute(
            navController = navController,
            themeViewModel = themeViewModel,
            onOpenMangaExtensions = { navController.navigate(MangaRoutes.EXTENSIONS) },
            onOpenMangaStores = { navController.navigate(MangaRoutes.STORES) },
            onOpenMangaDownloads = { navController.navigate(MangaRoutes.DOWNLOADS) },
            onMangaSectionChanged = onMangaSectionChanged,
        )
        composable(MangaRoutes.EXTENSIONS) {
            MangaExtensionsScreen(
                contentPadding = contentPadding,
                onOpenStores = { navController.navigate(MangaRoutes.STORES) },
                onOpenSourcePreferences = { navController.navigate(MangaRoutes.source(it)) },
                onBack = { navController.popBackStack() },
            )
        }
        mangaPushedRoutes(navController, contentPadding)
        composable(Routes.SECTION) {
            SectionScreen(
                viewModel = expanded,
                onBack = { navController.popBackStack() },
                onOpenItem = navController::openDetails,
            )
        }
        composable(
            route = Routes.DETAILS,
            arguments = listOf(navArgument("id") { type = NavType.IntType }),
        ) { entry ->
            val args = NavArgs.details(entry.arguments?.getInt("id") ?: -1)
            if (args == null) {
                // The process was recreated and the in-memory arguments are gone.
                LaunchedEffect(Unit) { navController.popBackStack() }
            } else {
                val viewModel: DetailsViewModel = viewModel(
                    factory = viewModelFactory { initializer { DetailsViewModel(args) } }
                )
                DetailsScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenItem = navController::openDetails,
                    onOpenDownloads = { navController.navigateTopLevel(Routes.LIBRARY) },
                    onPlay = { playerArgs -> openPlayer(playerArgs) },
                )
            }
        }
    }
}

/**
 * The manga graph: its own start destination and back stack, so switching modes
 * keeps each side where it was. Only Extensions and Settings exist in Part 10.
 */
@Composable
private fun MangaNavGraph(
    navController: NavHostController,
    themeViewModel: ThemeViewModel,
    contentPadding: PaddingValues,
    onMangaSectionChanged: (Boolean) -> Unit,
) {
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    NavHost(
        navController = navController,
        startDestination = MangaRoutes.BROWSE,
        modifier = Modifier.fillMaxSize(),
        enterTransition = { enterScreen(mangaTabs, forward) },
        exitTransition = { exitScreen(mangaTabs) },
        popEnterTransition = { popEnterScreen(mangaTabs) },
        popExitTransition = { popExitScreen(mangaTabs, forward) },
    ) {
        composable(MangaRoutes.BROWSE) { entry ->
            val genre = entry.savedStateHandle.get<String>(GenreQueryKey)
            val genreSource = entry.savedStateHandle.get<Long>(GenreSourceKey) ?: 0L
            MangaBrowseScreen(
                contentPadding = contentPadding,
                onOpenDetails = { ref -> navController.navigate(MangaRoutes.details(ref)) },
                onOpenExtensions = { navController.openScreen(MangaRoutes.EXTENSIONS) },
                pendingGenre = if (genre.isNullOrBlank()) null else genreSource to genre,
                onPendingGenreConsumed = {
                    entry.savedStateHandle.remove<String>(GenreQueryKey)
                    entry.savedStateHandle.remove<Long>(GenreSourceKey)
                },
            )
        }
        composable(MangaRoutes.SEARCH) {
            MangaSearchScreen(
                contentPadding = contentPadding,
                onOpenDetails = { ref -> navController.navigate(MangaRoutes.details(ref)) },
            )
        }
        composable(MangaRoutes.LIBRARY) {
            MangaLibraryHub(navController, contentPadding)
        }
        composable(MangaRoutes.HISTORY) {
            val context = LocalContext.current
            MangaHistoryScreen(
                contentPadding = contentPadding,
                onOpenDetails = { ref -> navController.navigate(MangaRoutes.details(ref)) },
                onResume = { ref, chapterUrl, page ->
                    context.startActivity(
                        MangaReaderActivity.intent(context, ref, chapterUrl, page),
                    )
                },
            )
        }
        composable(MangaRoutes.EXTENSIONS) {
            MangaExtensionsScreen(
                contentPadding = contentPadding,
                onOpenStores = { navController.navigate(MangaRoutes.STORES) },
                onOpenSourcePreferences = { navController.navigate(MangaRoutes.source(it)) },
                onBack = { navController.popBackStack() },
            )
        }
        composable(MangaRoutes.SETTINGS) {
            SettingsScreen(
                contentPadding = contentPadding,
                onOpenCategory = {
                    if (it == SettingsCategory.EXTENSIONS) {
                        navController.openScreen(MangaRoutes.EXTENSIONS)
                    } else {
                        navController.navigate(SettingsCategory.route(it))
                    }
                },
            )
        }
        settingsCategoryRoute(
            navController = navController,
            themeViewModel = themeViewModel,
            onOpenMangaExtensions = { navController.openScreen(MangaRoutes.EXTENSIONS) },
            onOpenMangaStores = { navController.navigate(MangaRoutes.STORES) },
            onOpenMangaDownloads = { navController.navigate(MangaRoutes.DOWNLOADS) },
            onMangaSectionChanged = onMangaSectionChanged,
        )
        mangaPushedRoutes(navController, contentPadding)
        mangaDetailsRoute(navController, contentPadding)
    }
}

/** The manga library and reading history, which share one tab. */
@Composable
private fun MangaLibraryHub(navController: NavHostController, contentPadding: PaddingValues) {
    var history by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    // The switch takes the top inset; the screens below keep the bottom one.
    val inner = PaddingValues(bottom = contentPadding.calculateBottomPadding())
    Column(Modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding())) {
        SectionTabs(
            tabs = listOf(
                SectionTab(
                    stringResource(R.string.nav_library),
                    Icons.Outlined.VideoLibrary,
                    Icons.Rounded.VideoLibrary,
                ),
                SectionTab(stringResource(R.string.nav_history), Icons.Rounded.History, Icons.Rounded.History),
            ),
            selectedIndex = if (history) 1 else 0,
            onSelect = { history = it == 1 },
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        )
        Box(Modifier.weight(1f)) {
            if (history) {
                MangaHistoryScreen(
                    contentPadding = inner,
                    onOpenDetails = { ref -> navController.navigate(MangaRoutes.details(ref)) },
                    onResume = { ref, chapterUrl, page ->
                        context.startActivity(MangaReaderActivity.intent(context, ref, chapterUrl, page))
                    },
                    embedded = true,
                )
            } else {
                MangaLibraryScreen(
                    contentPadding = inner,
                    onOpenDetails = { ref -> navController.navigate(MangaRoutes.details(ref)) },
                    onOpenBrowse = { navController.navigateTopLevel(MangaRoutes.BROWSE) },
                )
            }
        }
    }
}

/**
 * One Settings category page, pushed on top of the Settings tab. Both graphs
 * register it; Back returns to the category list.
 */
private fun NavGraphBuilder.settingsCategoryRoute(
    navController: NavHostController,
    themeViewModel: ThemeViewModel,
    onOpenMangaExtensions: () -> Unit,
    onOpenMangaStores: () -> Unit,
    onOpenMangaDownloads: () -> Unit,
    onMangaSectionChanged: (Boolean) -> Unit,
) {
    composable(
        route = SettingsCategory.ROUTE,
        arguments = listOf(
            navArgument(SettingsCategory.ARG_ID) { type = NavType.StringType },
        ),
    ) { entry ->
        val category = SettingsCategory.fromId(entry.arguments?.getString(SettingsCategory.ARG_ID))
        if (category == null) {
            LaunchedEffect(Unit) { navController.popBackStack() }
        } else {
            SettingsCategoryScreen(
                category = category,
                themeViewModel = themeViewModel,
                onBack = { navController.popBackStack() },
                onOpenColors = { navController.navigate(SettingsCategory.COLORS_ROUTE) },
                onOpenAppIcon = { navController.navigate(SettingsCategory.APP_ICON_ROUTE) },
                onOpenMangaExtensions = onOpenMangaExtensions,
                onOpenMangaStores = onOpenMangaStores,
                onOpenMangaDownloads = onOpenMangaDownloads,
                onMangaSectionChanged = onMangaSectionChanged,
            )
        }
    }
    composable(SettingsCategory.COLORS_ROUTE) {
        val dark = when (themeViewModel.mode) {
            ThemeMode.SYSTEM -> isSystemInDarkTheme()
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }
        ColorPaletteScreen(
            currentPalette = themeViewModel.palette,
            onPaletteSelected = themeViewModel::updatePalette,
            isDarkMode = dark,
            onBack = { navController.popBackStack() },
            paletteStyle = themeViewModel.style,
            onPaletteStyleSelected = themeViewModel::updateStyle,
            amoledDark = themeViewModel.amoled,
        )
    }
    composable(SettingsCategory.APP_ICON_ROUTE) {
        AppIconScreen(onBack = { navController.popBackStack() })
    }
}

/** Routes both graphs push on top of their tabs; Back always returns. */
private fun NavGraphBuilder.mangaPushedRoutes(
    navController: NavHostController,
    contentPadding: PaddingValues,
) {
    composable(MangaRoutes.STORES) {
        MangaStoresScreen(
            contentPadding = contentPadding,
            onBack = { navController.popBackStack() },
        )
    }
    composable(MangaRoutes.DOWNLOADS) {
        com.kodastream.app.ui.manga.MangaDownloadsScreen(
            contentPadding = contentPadding,
            onBack = { navController.popBackStack() },
        )
    }
    composable(
        route = MangaRoutes.SOURCE,
        arguments = listOf(navArgument("id") { type = NavType.LongType }),
    ) { entry ->
        SourcePreferencesScreen(
            sourceId = entry.arguments?.getLong("id") ?: 0L,
            onBack = { navController.popBackStack() },
        )
    }
}

/**
 * The manga details route. Arguments are in-memory like the video details;
 * after process death there is nothing to show, so Back is the only action.
 */
private fun NavGraphBuilder.mangaDetailsRoute(
    navController: NavHostController,
    contentPadding: PaddingValues,
) {
    composable(
        route = MangaRoutes.DETAILS,
        arguments = listOf(navArgument("id") { type = NavType.IntType }),
    ) { entry ->
        val ref = NavArgs.manga(entry.arguments?.getInt("id") ?: -1)
        if (ref == null) {
            LaunchedEffect(Unit) { navController.popBackStack() }
        } else {
            val context = LocalContext.current
            MangaDetailsScreen(
                ref = ref,
                contentPadding = contentPadding,
                onBack = { navController.popBackStack() },
                onOpenChapter = { chapter, page ->
                    context.startActivity(
                        MangaReaderActivity.intent(context, ref, chapter.url, page),
                    )
                },
                onSearchGenre = { genre ->
                    // Browse is the source's own search: land there with the
                    // genre typed in, on the source this title came from.
                    navController.navigateTopLevel(MangaRoutes.BROWSE)
                    navController.currentBackStackEntry?.savedStateHandle?.let { handle ->
                        handle[GenreQueryKey] = genre
                        handle[GenreSourceKey] = ref.sourceId
                    }
                },
                onOpenDownloads = { navController.navigate(MangaRoutes.DOWNLOADS) },
            )
        }
    }
}

/**
 * The floating side pill: a stadium-ended vertical bar on the start edge
 * (left in LTR, right in Arabic), wrapping its content, over the page
 * rather than attached to it. Same five destinations, same icons, same
 * order as the bottom bar. Scrollable for short screens in landscape; the
 * insets in [modifier]'s chain cap its height to the space between the
 * status and nav bars.
 */
@Composable
private fun FloatingSideBar(
    destinations: List<TopLevel>,
    selectedRoute: String?,
    onSelect: (String) -> Unit,
    showModeSwitch: Boolean,
    inMangaMode: Boolean,
    onToggleMode: () -> Unit,
    backdrop: RuneBackdrop,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val uiStyleState by AppPrefs.uiStyle.collectAsState(initial = AppPrefs.uiStyle(context))
    val isGlass = (uiStyleState ?: AppPrefs.uiStyle(context)) == AppPrefs.UI_STYLE_GLASS
    val shape = RoundedCornerShape(50)

    Surface(
        modifier = if (isGlass) modifier.liquidGlass(backdrop, shape) else modifier,
        shape = shape,
        color = if (isGlass) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = if (isGlass) 0.dp else 2.dp,
    ) {
        Column(
            modifier = Modifier
                .width(SideBarWidth)
                .padding(horizontal = 8.dp, vertical = 10.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showModeSwitch) {
                ModeRailGroup(
                    inMangaMode = inMangaMode,
                    onSelect = { manga -> if (manga != inMangaMode) onToggleMode() },
                )
            }
            destinations.forEach { destination ->
                SideNavItem(
                    destination = destination,
                    selected = selectedRoute == destination.route,
                    onClick = { onSelect(destination.route) },
                )
            }
        }
    }
}

/**
 * The Watch/Manga switch, expressed as one connected M3E button group. It is
 * app navigation, so the bottom shell keeps it above the nav pill and the
 * side rail stacks it at the top. The open mode is a filled pill inside the
 * group; the other stays a quiet surface, so the current context reads at a
 * glance without a second bright accent.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ModeSwitchGroup(
    inMangaMode: Boolean,
    onSelect: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ModeToggle(
            checked = !inMangaMode,
            label = stringResource(R.string.mode_watch),
            icon = Icons.Rounded.VideoLibrary,
            shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
            onClick = { onSelect(false) },
        )
        ModeToggle(
            checked = inMangaMode,
            label = stringResource(R.string.mode_manga),
            icon = Icons.Rounded.AutoStories,
            shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
            onClick = { onSelect(true) },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ModeToggle(
    checked: Boolean,
    label: String,
    icon: ImageVector,
    shapes: ToggleButtonShapes,
    onClick: () -> Unit,
) {
    ToggleButton(
        checked = checked,
        onCheckedChange = { if (it) onClick() },
        shapes = shapes,
        icon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(ToggleButtonDefaults.IconSize),
            )
        },
        colors = ToggleButtonDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            checkedContainerColor = MaterialTheme.colorScheme.primary,
            checkedContentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        contentPadding = PaddingValues(start = 14.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .semantics { role = Role.RadioButton },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
    }
}

/** The rail is 48dp wide inside its padding, so the group stacks icon over label. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ModeRailGroup(
    inMangaMode: Boolean,
    onSelect: (Boolean) -> Unit,
) {
    val topShape = RoundedCornerShape(
        topStart = 24.dp,
        topEnd = 24.dp,
        bottomStart = 8.dp,
        bottomEnd = 8.dp,
    )
    val bottomShape = RoundedCornerShape(
        topStart = 8.dp,
        topEnd = 8.dp,
        bottomStart = 24.dp,
        bottomEnd = 24.dp,
    )
    Column(
        modifier = Modifier.selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RailModeToggle(
            checked = !inMangaMode,
            label = stringResource(R.string.mode_watch),
            icon = Icons.Rounded.VideoLibrary,
            shape = topShape,
            onClick = { onSelect(false) },
        )
        RailModeToggle(
            checked = inMangaMode,
            label = stringResource(R.string.mode_manga),
            icon = Icons.Rounded.AutoStories,
            shape = bottomShape,
            onClick = { onSelect(true) },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RailModeToggle(
    checked: Boolean,
    label: String,
    icon: ImageVector,
    shape: Shape,
    onClick: () -> Unit,
) {
    ToggleButton(
        checked = checked,
        onCheckedChange = { if (it) onClick() },
        shapes = ToggleButtonShapes(
            shape = shape,
            pressedShape = shape,
            checkedShape = CircleShape,
        ),
        colors = ToggleButtonDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            checkedContainerColor = MaterialTheme.colorScheme.primary,
            checkedContentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics { role = Role.RadioButton },
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )
        }
    }
}

/**
 * One side-bar item: the open tab's pill expands vertically with its label
 * sliding in under the icon, on exactly the shared specs - the same 200ms
 * colour tween, the same fast-spatial spring, the same 12-to-20dp padding
 * growth - as the bottom bar's item.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SideNavItem(
    destination: TopLevel,
    selected: Boolean,
    onClick: () -> Unit,
) {    val animatedPadding = navItemPadding(selected)
    val animatedContainerColor = navContainerColor(
        selected = selected,
        activeContainer = MaterialTheme.colorScheme.secondaryContainer,
    )
    val animatedContentColor = navContentColor(
        selected = selected,
        activeContent = MaterialTheme.colorScheme.onSecondaryContainer,
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = animatedContainerColor,
        contentColor = animatedContentColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .padding(vertical = animatedPadding)
                .animateContentSize(
                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = if (selected) destination.filledIcon else destination.outlinedIcon,
                contentDescription = stringResource(destination.labelRes),
                modifier = Modifier.size(NavIconSize),
            )
            // The pill names only the open tab, under its icon.
            AnimatedVisibility(
                visible = selected,
                enter = fadeIn() + expandVertically(
                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()
                ),
                exit = fadeOut() + shrinkVertically(
                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()
                ),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(modifier = Modifier.height(NavLabelGap))
                    SideBarLabel(text = stringResource(destination.labelRes))
                }
            }
        }
    }
}

/** The label column is 48dp wide; long labels and font scale 1.3 must still fit. */
private val SideLabelWidth = 48.dp

@Composable
private fun SideBarLabel(text: String) {
    val base = MaterialTheme.typography.labelSmall
    val measurer = rememberTextMeasurer()
    val available = with(LocalDensity.current) { SideLabelWidth.toPx() }
    val style = remember(text, base, available, measurer) {
        val width = measurer.measure(
            text = AnnotatedString(text),
            style = base,
            maxLines = 1,
            softWrap = false,
        ).size.width
        if (width <= 0 || width <= available) {
            base
        } else {
            // Shrink to the measured ratio, but never below an 8sp legible floor.
            base.copy(fontSize = (base.fontSize.value * available / width).coerceAtLeast(8f).sp)
        }
    }
    Text(
        text = text,
        style = style,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * The floating bottom pill: one tonal capsule, the open tab expanding to
 * say its name, the rest as icons. Its items use the same shared specs as
 * the side bar's, expanding on the horizontal axis instead.
 */@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FloatingNavPill(
    destinations: List<TopLevel>,
    selectedRoute: String?,
    onSelect: (String) -> Unit,
) {
    val context = LocalContext.current
    val uiStyleState by AppPrefs.uiStyle.collectAsState(initial = AppPrefs.uiStyle(context))
    val isGlass = (uiStyleState ?: AppPrefs.uiStyle(context)) == AppPrefs.UI_STYLE_GLASS
    val pillShape = CircleShape

    HorizontalFloatingToolbar(
        expanded = true,
        modifier = if (isGlass) {
            Modifier
                .shadow(elevation = 8.dp, shape = pillShape)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f),
                    shape = pillShape,
                )
        } else {
            Modifier
        },
        colors = if (isGlass) {
            FloatingToolbarDefaults.standardFloatingToolbarColors(
                toolbarContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
            )
        } else {
            FloatingToolbarDefaults.standardFloatingToolbarColors()
        },
        expandedShadowElevation = if (isGlass) 0.dp else FloatingToolbarDefaults.ContainerExpandedElevation,
        content = {
            // Scrollable instead of clipped: with the open tab's label the
            // six destinations do not fit on every width or font scale.
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                destinations.forEach { destination ->
                    val selected = selectedRoute == destination.route

                    val animatedPadding = navItemPadding(selected)
                    val animatedContainerColor = navContainerColor(
                        selected = selected,
                        activeContainer = MaterialTheme.colorScheme.primaryContainer,
                    )
                    val animatedContentColor = navContentColor(
                        selected = selected,
                        activeContent = MaterialTheme.colorScheme.onPrimaryContainer,
                    )

                    Surface(
                        onClick = { onSelect(destination.route) },
                        shape = CircleShape,
                        color = animatedContainerColor,
                        contentColor = animatedContentColor,
                        modifier = Modifier.height(48.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = animatedPadding)
                                .animateContentSize(
                                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()
                                ),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (selected) destination.filledIcon else destination.outlinedIcon,
                                contentDescription = stringResource(destination.labelRes),
                                modifier = Modifier.size(NavIconSize)
                            )
                            // The pill names only the open tab.
                            AnimatedVisibility(
                                visible = selected,
                                enter = fadeIn() + expandHorizontally(
                                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()
                                ),
                                exit = fadeOut() + shrinkHorizontally(
                                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()
                                ),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Spacer(modifier = Modifier.width(NavLabelGap))
                                    Text(
                                        text = stringResource(destination.labelRes),
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
    )
}
