package com.mennoxos.stash.ui.nav

import android.net.Uri
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mennoxos.stash.MainActivity
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.Scope
import com.mennoxos.stash.ui.components.LoadingBox
import com.mennoxos.stash.ui.screens.EntityListScreen
import com.mennoxos.stash.ui.screens.EntityScreen
import com.mennoxos.stash.ui.screens.GalleryScreen
import com.mennoxos.stash.ui.screens.HomeScreen
import com.mennoxos.stash.ui.screens.ImageViewerScreen
import com.mennoxos.stash.ui.screens.LibraryScreen
import com.mennoxos.stash.ui.screens.LoginScreen
import com.mennoxos.stash.ui.screens.PerformerScreen
import com.mennoxos.stash.ui.screens.SceneScreen
import com.mennoxos.stash.ui.screens.ScenesScreen
import com.mennoxos.stash.ui.screens.SearchScreen
import com.mennoxos.stash.ui.screens.SettingsScreen
import com.mennoxos.stash.ui.screens.ShortsScreen
import com.mennoxos.stash.ui.screens.SocialScreen
import com.mennoxos.stash.ui.screens.StatsScreen
import com.mennoxos.stash.ui.theme.Matte

/** Navigation for every screen. Screens get a [Nav] instead of the controller, so routes live here. */
class Nav(private val c: NavHostController) {
    private fun e(s: String) = Uri.encode(s)
    fun back() = c.popBackStack()
    fun scene(id: String, t: Double? = null) = c.navigate("scene/$id" + (t?.let { "?t=$it" } ?: ""))
    fun performer(id: String) = c.navigate("performer/$id")
    fun studio(id: String) = c.navigate("entity/studio/$id")
    fun tag(id: String) = c.navigate("entity/tag/$id")
    fun group(id: String) = c.navigate("entity/group/$id")
    fun gallery(id: String) = c.navigate("gallery/$id")
    fun list(kind: String) = c.navigate("list/$kind")
    fun scenes(scope: Scope) = c.navigate("scenes?kind=${e(scope.kind)}&id=${e(scope.id)}&name=${e(scope.name)}")
    fun shorts(scope: Scope) = c.navigate("shortsfor?kind=${e(scope.kind)}&id=${e(scope.id)}&name=${e(scope.name)}")
    fun images(startIndex: Int) = c.navigate("viewer/$startIndex")
    fun stats() = c.navigate("stats")
    fun settings() = c.navigate("settings")
    fun search() = c.navigate("search")
    fun social() = c.navigate("social")
    fun tab(route: String) = c.navigate(route) {
        popUpTo(c.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
    fun loggedIn() = c.navigate(Tab.Home.route) { popUpTo(0) { inclusive = true } }
    fun loggedOut() = c.navigate("login") { popUpTo(0) { inclusive = true } }
}

enum class Tab(val route: String, val label: String, val icon: ImageVector, val iconOn: ImageVector) {
    Home("home", "Home", Icons.Outlined.Home, Icons.Filled.Home),
    Scenes("scenes_tab", "Scenes", Icons.Outlined.PlayCircle, Icons.Filled.PlayCircle),
    Shorts("shorts", "Shorts", Icons.Outlined.Swipe, Icons.Filled.Swipe),
    Social("social_tab", "Social", Icons.Outlined.Forum, Icons.Filled.Forum),
    Library("library", "Library", Icons.Outlined.VideoLibrary, Icons.Filled.VideoLibrary),
}

private fun scopeArgs() = listOf(
    navArgument("kind") { type = NavType.StringType; defaultValue = "" },
    navArgument("id") { type = NavType.StringType; defaultValue = "" },
    navArgument("name") { type = NavType.StringType; defaultValue = "" },
)

@Composable
fun AppRoot(activity: MainActivity) {
    val container = StashApp.container
    val server by container.server.collectAsStateWithLifecycle()
    val cfg = server
    if (cfg == null) { LoadingBox(); return }
    val controller = rememberNavController()
    val nav = Nav(controller)
    val entry by controller.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val tab = Tab.entries.firstOrNull { it.route == route }
    val c = Matte.colors

    Scaffold(
        containerColor = c.bg,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        bottomBar = {
            if (tab != null && !activity.inPip) {
                NavigationBar(containerColor = if (tab == Tab.Shorts) androidx.compose.ui.graphics.Color.Black else c.surface, tonalElevation = androidx.compose.ui.unit.Dp(0f)) {
                    Tab.entries.forEach { t ->
                        val on = t == tab
                        NavigationBarItem(
                            selected = on,
                            onClick = { if (!on) nav.tab(t.route) },
                            icon = { Icon(if (on) t.iconOn else t.icon, t.label) },
                            label = { Text(t.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = c.textStrong, selectedTextColor = c.textStrong,
                                indicatorColor = c.surface3, unselectedIconColor = c.muted, unselectedTextColor = c.muted,
                            ),
                        )
                    }
                }
            }
        },
    ) { pad ->
        NavHost(
            navController = controller,
            startDestination = if (cfg.isSet) Tab.Home.route else "login",
            modifier = Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad),
            enterTransition = { fadeIn() }, exitTransition = { fadeOut() },
            popEnterTransition = { fadeIn() }, popExitTransition = { fadeOut() },
        ) {
            composable("login") { LoginScreen(onDone = { nav.loggedIn() }) }
            composable(Tab.Home.route) { HomeScreen(nav) }
            composable(Tab.Scenes.route) { ScenesScreen(nav, Scope(), isTab = true) }
            composable(Tab.Shorts.route) { ShortsScreen(nav, Scope(), isTab = true) }
            composable(Tab.Social.route) { SocialScreen(nav, isTab = true) }
            composable(Tab.Library.route) { LibraryScreen(nav) }
            composable("scene/{id}?t={t}", listOf(navArgument("id") { type = NavType.StringType }, navArgument("t") { type = NavType.StringType; nullable = true; defaultValue = null })) {
                SceneScreen(nav, activity, it.arguments?.getString("id")!!, it.arguments?.getString("t")?.toDoubleOrNull())
            }
            composable("performer/{id}") { PerformerScreen(nav, it.arguments?.getString("id")!!) }
            composable("entity/{kind}/{id}") { EntityScreen(nav, it.arguments?.getString("kind")!!, it.arguments?.getString("id")!!) }
            composable("gallery/{id}") { GalleryScreen(nav, it.arguments?.getString("id")!!) }
            composable("list/{kind}") { EntityListScreen(nav, it.arguments?.getString("kind")!!) }
            composable("scenes?kind={kind}&id={id}&name={name}", scopeArgs()) {
                val a = it.arguments!!
                ScenesScreen(nav, Scope(a.getString("kind")!!, a.getString("id")!!, a.getString("name")!!), isTab = false)
            }
            composable("shortsfor?kind={kind}&id={id}&name={name}", scopeArgs()) {
                val a = it.arguments!!
                ShortsScreen(nav, Scope(a.getString("kind")!!, a.getString("id")!!, a.getString("name")!!), isTab = false)
            }
            composable("viewer/{start}") { ImageViewerScreen(nav, it.arguments?.getString("start")?.toIntOrNull() ?: 0) }
            composable("stats") { StatsScreen(nav) }
            composable("settings") { SettingsScreen(nav) }
            composable("search") { SearchScreen(nav) }
            composable("social") { SocialScreen(nav, isTab = false) }
        }
    }
}
