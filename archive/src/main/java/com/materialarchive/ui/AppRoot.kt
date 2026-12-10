package com.materialarchive.ui

import android.net.Uri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LocalLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LocalLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.materialarchive.ui.components.FloatingNavBar
import com.materialarchive.ui.components.NavItem
import com.materialarchive.ui.screens.FandomsScreen
import com.materialarchive.ui.screens.HomeScreen
import com.materialarchive.ui.screens.LibraryScreen
import com.materialarchive.ui.screens.LoginScreen
import com.materialarchive.ui.screens.ReaderScreen
import com.materialarchive.ui.screens.SearchScreen
import com.materialarchive.ui.screens.SettingsScreen
import com.materialarchive.ui.screens.TagWorksScreen
import com.materialarchive.ui.screens.WorkScreen
import com.materialarchive.ui.theme.LocalMotionPrefs

/** Ruang bawah untuk layar tab supaya isi terakhir tidak tertutup navigasi pil. */
val TabBarClearance = 104.dp

object Routes {
    const val HOME = "home"
    const val SEARCH = "search"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val LOGIN = "login"

    const val FANDOMS = "fandoms?medium={medium}"
    const val TAG = "tag?name={name}&id={id}"
    const val WORK = "work/{id}"
    const val READER = "reader/{id}?ch={ch}"

    val tabs = listOf(HOME, SEARCH, LIBRARY, SETTINGS)

    fun fandoms(medium: String) = "fandoms?medium=${Uri.encode(medium)}"
    fun tag(name: String, id: String) = "tag?name=${Uri.encode(name)}&id=${Uri.encode(id)}"
    fun work(id: Long) = "work/$id"
    fun reader(id: Long, chapter: Int = -1) = "reader/$id?ch=$chapter"
}

private fun String?.isTab() = this != null && this in Routes.tabs
private fun String?.isReader() = this?.startsWith("reader") == true

@Composable
fun AppRoot(pendingWorkId: Long?, onPendingConsumed: () -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val motion = LocalMotionPrefs.current

    // Pegas dihitung di sini karena lambda transisi NavHost bukan composable.
    val floatSpec = remember(motion) { motion.screenSpec<Float>() }
    val offsetSpec = remember(motion) { motion.screenSpec<IntOffset>() }

    LaunchedEffect(pendingWorkId) {
        val id = pendingWorkId ?: return@LaunchedEffect
        nav.navigate(Routes.work(id)) { launchSingleTop = true }
        onPendingConsumed()
    }

    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        val target = targetState.destination.route
        val initial = initialState.destination.route
        when {
            target.isReader() -> slideInVertically(offsetSpec) { it / 3 } + fadeIn(floatSpec)
            target.isTab() && initial.isTab() -> scaleIn(floatSpec, initialScale = 0.96f) + fadeIn(floatSpec)
            else -> slideInHorizontally(offsetSpec) { it / 4 } + fadeIn(floatSpec)
        }
    }
    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        val target = targetState.destination.route
        val initial = initialState.destination.route
        when {
            target.isReader() -> fadeOut(floatSpec)
            target.isTab() && initial.isTab() -> scaleOut(floatSpec, targetScale = 0.96f) + fadeOut(floatSpec)
            else -> slideOutHorizontally(offsetSpec) { -it / 10 } + fadeOut(floatSpec)
        }
    }
    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        val initial = initialState.destination.route
        when {
            initial.isReader() -> fadeIn(floatSpec)
            else -> slideInHorizontally(offsetSpec) { -it / 10 } + fadeIn(floatSpec)
        }
    }
    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        val initial = initialState.destination.route
        when {
            initial.isReader() -> slideOutVertically(offsetSpec) { it / 3 } + fadeOut(floatSpec)
            else -> slideOutHorizontally(offsetSpec) { it / 4 } + fadeOut(floatSpec)
        }
    }

    fun openTab(target: String) {
        if (route == target) return
        nav.navigate(target) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        NavHost(
            navController = nav,
            startDestination = Routes.HOME,
            modifier = Modifier.fillMaxSize(),
            enterTransition = enter,
            exitTransition = exit,
            popEnterTransition = popEnter,
            popExitTransition = popExit,
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onOpenSearch = { openTab(Routes.SEARCH) },
                    onOpenMedium = { nav.navigate(Routes.fandoms(it)) },
                    onOpenTag = { name, id -> nav.navigate(Routes.tag(name, id)) },
                    onContinue = { nav.navigate(Routes.reader(it)) },
                )
            }
            composable(Routes.SEARCH) {
                SearchScreen(onOpenWork = { nav.navigate(Routes.work(it)) })
            }
            composable(Routes.LIBRARY) {
                LibraryScreen(
                    onContinue = { nav.navigate(Routes.reader(it)) },
                    onOpenWork = { nav.navigate(Routes.work(it)) },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(onLogin = { nav.navigate(Routes.LOGIN) { launchSingleTop = true } })
            }
            composable(
                route = Routes.FANDOMS,
                arguments = listOf(navArgument("medium") { type = NavType.StringType; defaultValue = "" }),
            ) { backStack ->
                FandomsScreen(
                    medium = backStack.arguments?.getString("medium").orEmpty(),
                    onBack = { nav.popBackStack() },
                    onOpenTag = { name, id -> nav.navigate(Routes.tag(name, id)) },
                )
            }
            composable(
                route = Routes.TAG,
                arguments = listOf(
                    navArgument("name") { type = NavType.StringType; defaultValue = "" },
                    navArgument("id") { type = NavType.StringType; defaultValue = "" },
                ),
            ) { backStack ->
                TagWorksScreen(
                    name = backStack.arguments?.getString("name").orEmpty(),
                    tagId = backStack.arguments?.getString("id").orEmpty(),
                    onBack = { nav.popBackStack() },
                    onOpenWork = { nav.navigate(Routes.work(it)) },
                )
            }
            composable(
                route = Routes.WORK,
                arguments = listOf(navArgument("id") { type = NavType.LongType }),
            ) { backStack ->
                val id = backStack.arguments?.getLong("id") ?: 0L
                WorkScreen(
                    workId = id,
                    onBack = { nav.popBackStack() },
                    onRead = { ch -> nav.navigate(Routes.reader(id, ch)) },
                    onOpenTag = { name, tagId -> nav.navigate(Routes.tag(name, tagId)) },
                )
            }
            composable(
                route = Routes.READER,
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType },
                    navArgument("ch") { type = NavType.IntType; defaultValue = -1 },
                ),
            ) { backStack ->
                ReaderScreen(
                    workId = backStack.arguments?.getLong("id") ?: 0L,
                    initialChapter = backStack.arguments?.getInt("ch") ?: -1,
                    onBack = { nav.popBackStack() },
                )
            }
            composable(Routes.LOGIN) {
                LoginScreen(onDone = { nav.popBackStack() })
            }
        }

        // ---------- Navigasi pil ----------
        val isTab = route.isTab()
        val shown by animateFloatAsState(
            targetValue = if (isTab) 1f else 0f,
            animationSpec = floatSpec,
            label = "navPill",
        )
        if (isTab || shown > 0.01f) {
            val items = remember {
                listOf(
                    NavItem("Jelajah", Icons.Outlined.Explore, Icons.Rounded.Explore),
                    NavItem("Cari", Icons.Rounded.Search),
                    NavItem("Pustaka", Icons.Outlined.LocalLibrary, Icons.Rounded.LocalLibrary),
                    NavItem("Setelan", Icons.Outlined.Settings, Icons.Rounded.Settings),
                )
            }
            val current = Routes.tabs.indexOf(route).coerceAtLeast(0)
            FloatingNavBar(
                items = items,
                current = current,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp)
                    .graphicsLayer {
                        alpha = shown.coerceIn(0f, 1f)
                        translationY = (1f - shown) * (size.height + 64.dp.toPx())
                    },
                onSelect = { openTab(Routes.tabs[it]) },
            )
        }
    }
}
