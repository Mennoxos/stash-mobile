package com.mennoxos.stash.ui.nav

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import com.mennoxos.stash.ui.components.LocalNavScope
import com.mennoxos.stash.ui.components.LocalSharedScope
import com.mennoxos.stash.ui.components.Hero
import com.mennoxos.stash.ui.components.SharedKeys
import com.mennoxos.stash.ui.components.MenuPage
import com.mennoxos.stash.ui.components.rememberHaptics
import com.mennoxos.stash.ui.theme.Motion
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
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
import com.mennoxos.stash.ui.screens.GalleryTabScreen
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
import com.mennoxos.stash.ui.theme.Matte
import com.mennoxos.stash.ratings.RKind
import com.mennoxos.stash.ratings.RatingsHubScreen
import com.mennoxos.stash.ratings.VsScreen

/** Navigation for every screen. Screens get a [Nav] instead of the controller, so routes live here. */
class Nav(private val c: NavHostController) {
    private fun e(s: String) = Uri.encode(s)
    /**
     * Goes back one page. Never pops the last page: a second tap on back while the first pop
     * is still animating used to pop the tab underneath too and leave a blank screen.
     */
    fun back(): Boolean {
        if (c.previousBackStackEntry == null) return false
        return c.popBackStack()
    }
    /** Pushes [route]; when a card or tile was just tapped, the new entry is marked to morph out of it. */
    private fun go(route: String) { c.navigate(route); SharedKeys.bind(c.currentBackStackEntry?.id) }
    fun scene(id: String, t: Double? = null) = go("scene/$id" + (t?.let { "?t=$it" } ?: ""))
    /** Opens [id] in place of the current scene (up next), so back still goes where you came from. */
    fun replaceScene(id: String) {
        val current = c.currentBackStackEntry?.destination?.id
        SharedKeys.disarm()
        c.navigate("scene/$id") { if (current != null) popUpTo(current) { inclusive = true } }
    }
    fun performer(id: String) = go("performer/$id")
    fun studio(id: String) = go("entity/studio/$id")
    fun tag(id: String) = go("entity/tag/$id")
    fun group(id: String) = go("entity/group/$id")
    fun gallery(id: String) = go("gallery/$id")
    fun list(kind: String) = go("list/$kind")
    fun scenes(scope: Scope) = go("scenes?kind=${e(scope.kind)}&id=${e(scope.id)}&name=${e(scope.name)}")
    fun shorts(scope: Scope) = go("shortsfor?kind=${e(scope.kind)}&id=${e(scope.id)}&name=${e(scope.name)}")
    fun images(startIndex: Int) = go("viewer/$startIndex")
    fun settings() = go("settings")
    fun organize() = go("organize")
    fun queue() = go("queue")
    fun insights() = go("insights")
    /** Ratings hub: VS ranking, top rated and VS stats. */
    fun ratings(kind: String = "performer") = go("ratings?kind=$kind")
    /** VS arena, optionally starting with one performer or scene. */
    fun vs(kind: String = "performer", focus: String? = null) = go("vs?kind=$kind" + (focus?.let { "&focus=$it" } ?: ""))
    fun search() = go("search")
    fun tab(route: String) = SharedKeys.disarm().also { c.navigate(route) {
        // Home is always the root page once signed in (the graph's start can be the login page).
        popUpTo(Tab.Home.route) { saveState = true }
        launchSingleTop = true
        restoreState = true
    } }
    fun loggedIn() = c.navigate(Tab.Home.route) { popUpTo(0) { inclusive = true } }
    fun loggedOut() = c.navigate("login") { popUpTo(0) { inclusive = true } }
}

enum class Tab(val route: String, val label: String, val icon: ImageVector, val iconOn: ImageVector) {
    Home("home", "Home", Icons.Outlined.Home, Icons.Filled.Home),
    Scenes("scenes_tab", "Scenes", Icons.Outlined.PlayCircle, Icons.Filled.PlayCircle),
    Gallery("gallery_tab", "Gallery", Icons.Outlined.PhotoLibrary, Icons.Filled.PhotoLibrary),
    Shorts("shorts", "Shorts", Icons.Outlined.Bolt, Icons.Filled.Bolt),
    Library("library", "Library", Icons.Outlined.VideoLibrary, Icons.Filled.VideoLibrary),
}

private fun scopeArgs() = listOf(
    navArgument("kind") { type = NavType.StringType; defaultValue = "" },
    navArgument("id") { type = NavType.StringType; defaultValue = "" },
    navArgument("name") { type = NavType.StringType; defaultValue = "" },
)

/** Tapping the tab you are already on: screens scroll back to the top. */
object TabReselect {
    val events = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 4)
}

@Composable
fun ScrollToTopOnReselect(route: String, onReselect: suspend () -> Unit) {
    androidx.compose.runtime.LaunchedEffect(route) {
        TabReselect.events.collect { if (it == route) onReselect() }
    }
}

// Pushing a page: it glides in from the right over the old one, which drifts left and dims.
private val forwardEnter = slideInHorizontally(tween(Motion.PAGE, easing = Motion.emphasizedDecel)) { it / 3 } +
    fadeIn(tween(Motion.MEDIUM, easing = LinearOutSlowInEasing))
private val forwardExit = slideOutHorizontally(tween(Motion.PAGE, easing = Motion.emphasized)) { -it / 5 } +
    fadeOut(tween(Motion.PAGE), targetAlpha = 0.35f)

// Going back (button, gesture or predictive back): the page shrinks into a card and slides off to the
// right while the one underneath comes forward. The gesture scrubs through this same animation.
private val backEnter = slideInHorizontally(tween(Motion.PAGE, easing = Motion.emphasized)) { -it / 5 } +
    fadeIn(tween(Motion.PAGE), initialAlpha = 0.35f) +
    scaleIn(tween(Motion.PAGE, easing = Motion.emphasized), initialScale = 0.96f)
private val backExit = slideOutHorizontally(tween(Motion.PAGE, easing = Motion.emphasized)) { it } +
    scaleOut(tween(Motion.PAGE, easing = Motion.emphasized), targetScale = 0.88f)

// Switching tabs: a short sideways drift in the direction of the tab you picked.
private fun tabEnter(dir: Int) = slideInHorizontally(tween(Motion.MEDIUM, easing = Motion.emphasizedDecel)) { dir * it / 8 } +
    fadeIn(tween(Motion.MEDIUM, delayMillis = 40))
private fun tabExit(dir: Int) = slideOutHorizontally(tween(Motion.MEDIUM, easing = Motion.emphasizedAccel)) { -dir * it / 8 } +
    fadeOut(tween(Motion.SHORT))

// A card's picture flies into the page: the page itself only fades, so nothing slides under the
// picture, and the page you left stays put behind it.
private val heroEnter = fadeIn(tween(Motion.MEDIUM, delayMillis = 60, easing = LinearOutSlowInEasing))
private val heroExit = fadeOut(tween(Motion.PAGE, easing = LinearOutSlowInEasing), targetAlpha = 0.999f)
private val heroPopEnter = fadeIn(tween(Motion.PAGE), initialAlpha = 0.999f)
private val heroPopExit = fadeOut(tween(Motion.SHORT + 40, easing = LinearEasing))

// A menu tile grows into the page: the menu sinks back into the dark (shrinks, dims) while the tile
// takes over the screen. Going back runs it in reverse and the gesture scrubs it.
private val menuEnter = fadeIn(tween(Motion.PAGE), initialAlpha = 0.999f)
private val menuExit = scaleOut(tween(Motion.PAGE, easing = Motion.emphasized), targetScale = 0.9f) +
    fadeOut(tween(Motion.PAGE, easing = Motion.emphasized), targetAlpha = 0.12f)
private val menuPopEnter = scaleIn(tween(Motion.PAGE, easing = Motion.emphasized), initialScale = 0.9f) +
    fadeIn(tween(Motion.PAGE, easing = Motion.emphasized), initialAlpha = 0.12f)
private val menuPopExit = fadeOut(tween(Motion.PAGE), targetAlpha = 0.999f)

private fun tabIndex(route: String?) = Tab.entries.indexOfFirst { it.route == route }


@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppRoot(activity: MainActivity) {
    val container = StashApp.container
    val server by container.server.collectAsStateWithLifecycle()
    val cfg = server
    if (cfg == null) { LoadingBox(); return }
    val controller = rememberNavController()
    // Fixed for the life of the screen: signing in navigates to Home itself. When this flipped with
    // the saved server, the graph was rebuilt mid-navigation and the first sign-in could crash.
    val startRoute = remember { if (cfg.isSet) Tab.Home.route else "login" }
    val nav = Nav(controller)
    val entry by controller.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val tab = Tab.entries.firstOrNull { it.route == route }
    val c = Matte.colors
    val reduce = Matte.look.reduceMotion

    // Launcher shortcuts: open the page they name once signed in.
    androidx.compose.runtime.LaunchedEffect(activity.pendingRoute, cfg.isSet) {
        val r = activity.pendingRoute ?: return@LaunchedEffect
        if (!cfg.isSet) return@LaunchedEffect
        activity.pendingRoute = null
        when (r) {
            "shorts" -> nav.tab(Tab.Shorts.route)
            "queue" -> nav.queue()
            "organize" -> nav.organize()
            "search" -> nav.search()
            "random" -> runCatching { container.repo.randomScene() }.getOrNull()?.let { nav.scene(it.id) }
        }
    }

    Scaffold(
        containerColor = c.bg,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            AnimatedVisibility(
                visible = tab != null && !activity.inPip,
                enter = slideInVertically(tween(Motion.MEDIUM, easing = Motion.emphasizedDecel)) { it } + fadeIn(),
                exit = slideOutVertically(tween(Motion.SHORT)) { it } + fadeOut(),
            ) {
                BottomBar(current = tab ?: Tab.Home, dark = tab == Tab.Shorts) { t ->
                    if (t == tab) TabReselect.events.tryEmit(t.route) else nav.tab(t.route)
                }
            }
        },
    ) { pad ->
        SharedTransitionLayout {
            CompositionLocalProvider(LocalSharedScope provides this) {
                NavHost(
                    navController = controller,
                    startDestination = startRoute,
                    modifier = Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad),
                    // Pushing: the new page (targetState) decides; going back: the page leaving (initialState) does.
                    enterTransition = {
                        val from = tabIndex(initialState.destination.route); val to = tabIndex(targetState.destination.route)
                        when {
                            reduce -> fadeIn(); from >= 0 && to >= 0 -> tabEnter(if (to > from) 1 else -1)
                            else -> when (SharedKeys.heroOf(targetState.id)) { Hero.Media -> heroEnter; Hero.Menu -> menuEnter; null -> forwardEnter }
                        }
                    },
                    exitTransition = {
                        val from = tabIndex(initialState.destination.route); val to = tabIndex(targetState.destination.route)
                        when {
                            reduce -> fadeOut(); from >= 0 && to >= 0 -> tabExit(if (to > from) 1 else -1)
                            else -> when (SharedKeys.heroOf(targetState.id)) { Hero.Media -> heroExit; Hero.Menu -> menuExit; null -> forwardExit }
                        }
                    },
                    popEnterTransition = {
                        val from = tabIndex(initialState.destination.route); val to = tabIndex(targetState.destination.route)
                        when {
                            reduce -> fadeIn(); from >= 0 && to >= 0 -> tabEnter(if (to > from) 1 else -1)
                            else -> when (SharedKeys.heroOf(initialState.id)) { Hero.Media -> heroPopEnter; Hero.Menu -> menuPopEnter; null -> backEnter }
                        }
                    },
                    popExitTransition = {
                        val from = tabIndex(initialState.destination.route); val to = tabIndex(targetState.destination.route)
                        when {
                            reduce -> fadeOut(); from >= 0 && to >= 0 -> tabExit(if (to > from) 1 else -1)
                            else -> when (SharedKeys.heroOf(initialState.id)) { Hero.Media -> heroPopExit; Hero.Menu -> menuPopExit; null -> backExit }
                        }
                    },
                    // The back gesture scrubs exactly the same animation as a tap on back (the default
                    // here shrinks the page, which fought the flying picture).
                    predictivePopEnterTransition = { _ ->
                        val from = tabIndex(initialState.destination.route); val to = tabIndex(targetState.destination.route)
                        when {
                            reduce -> fadeIn(); from >= 0 && to >= 0 -> tabEnter(if (to > from) 1 else -1)
                            else -> when (SharedKeys.heroOf(initialState.id)) { Hero.Media -> heroPopEnter; Hero.Menu -> menuPopEnter; null -> backEnter }
                        }
                    },
                    predictivePopExitTransition = { _ ->
                        val from = tabIndex(initialState.destination.route); val to = tabIndex(targetState.destination.route)
                        when {
                            reduce -> fadeOut(); from >= 0 && to >= 0 -> tabExit(if (to > from) 1 else -1)
                            else -> when (SharedKeys.heroOf(initialState.id)) { Hero.Media -> heroPopExit; Hero.Menu -> menuPopExit; null -> backExit }
                        }
                    },
                ) {
                    screen("login") { LoginScreen(onDone = { nav.loggedIn() }) }
                    screen(Tab.Home.route) { HomeScreen(nav) }
                    screen(Tab.Scenes.route) { ScenesScreen(nav, Scope(), isTab = true) }
                    screen(Tab.Gallery.route) { GalleryTabScreen(nav) }
                    screen(Tab.Shorts.route) { ShortsScreen(nav, Scope(), isTab = true) }
                    screen(Tab.Library.route) { LibraryScreen(nav) }
                    screen("scene/{id}?t={t}", listOf(navArgument("id") { type = NavType.StringType }, navArgument("t") { type = NavType.StringType; nullable = true; defaultValue = null })) {
                        SceneScreen(nav, activity, it.arguments?.getString("id")!!, it.arguments?.getString("t")?.toDoubleOrNull())
                    }
                    screen("performer/{id}") { PerformerScreen(nav, it.arguments?.getString("id")!!) }
                    screen("entity/{kind}/{id}") { EntityScreen(nav, it.arguments?.getString("kind")!!, it.arguments?.getString("id")!!) }
                    screen("gallery/{id}") { GalleryScreen(nav, it.arguments?.getString("id")!!) }
                    screen("list/{kind}") { val k = it.arguments?.getString("kind")!!; MenuPage("list/$k") { EntityListScreen(nav, k) } }
                    screen("scenes?kind={kind}&id={id}&name={name}", scopeArgs()) {
                        val a = it.arguments!!
                        ScenesScreen(nav, Scope(a.getString("kind")!!, a.getString("id")!!, a.getString("name")!!), isTab = false)
                    }
                    screen("shortsfor?kind={kind}&id={id}&name={name}", scopeArgs()) {
                        val a = it.arguments!!
                        ShortsScreen(nav, Scope(a.getString("kind")!!, a.getString("id")!!, a.getString("name")!!), isTab = false)
                    }
                    screen("viewer/{start}") { ImageViewerScreen(nav, it.arguments?.getString("start")?.toIntOrNull() ?: 0) }
                    screen("settings") { MenuPage("settings") { SettingsScreen(nav) } }
                    screen("search") { MenuPage("search") { SearchScreen(nav) } }
                    screen("queue") { MenuPage("queue") { com.mennoxos.stash.ui.screens.QueueScreen(nav) } }
                    screen("insights") { MenuPage("insights") { com.mennoxos.stash.ui.screens.InsightsScreen(nav) } }
                    screen("organize") { MenuPage("organize") { com.mennoxos.stash.ui.screens.OrganizeScreen(nav) } }
                    screen("ratings?kind={kind}", listOf(navArgument("kind") { type = NavType.StringType; defaultValue = "performer" })) {
                        MenuPage("ratings") { RatingsHubScreen(nav, RKind.of(it.arguments?.getString("kind"))) }
                    }
                    screen("vs?kind={kind}&focus={focus}", listOf(
                        navArgument("kind") { type = NavType.StringType; defaultValue = "performer" },
                        navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null },
                    )) {
                        VsScreen(nav, RKind.of(it.arguments?.getString("kind")), it.arguments?.getString("focus"))
                    }
                }
            }
        }
    }
}

/**
 * A destination whose content can take part in shared element transitions. While a page moves
 * (pushing, going back, or mid back-gesture) with a plain slide it becomes a card: rounded corners
 * and a soft shadow, so the page underneath reads as a separate layer. Pages that morph out of a
 * card or menu tile skip that: the flying element is the motion, and a shadowed, clipped page
 * under it is what caused the ghosting.
 */
@OptIn(ExperimentalAnimationApi::class)
private fun NavGraphBuilder.screen(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    content: @Composable (NavBackStackEntry) -> Unit,
) = composable(route, arguments) { e ->
    val reduce = Matte.look.reduceMotion
    val hero = SharedKeys.heroOf(e.id)
    val card = hero == null && !reduce
    val corner by transition.animateDp(
        transitionSpec = { tween(Motion.PAGE, easing = Motion.emphasized) },
        label = "pageCorner",
    ) { if (it == EnterExitState.Visible || !card) 0.dp else 32.dp }
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                if (corner > 0.dp) {
                    shape = RoundedCornerShape(corner)
                    clip = true
                    shadowElevation = 24.dp.toPx() * (corner / 32.dp)
                }
            }
            // A page that grows out of a menu tile paints its own background inside the tile, so the
            // menu stays visible around it while it grows.
            .then(if (hero == Hero.Menu) Modifier else Modifier.background(Matte.colors.bg)),
    ) {
        CompositionLocalProvider(LocalNavScope provides this@composable) { content(e) }
    }
}

/** Bottom navigation: a pill slides behind the selected tab and its icon pops. */
@Composable
private fun BottomBar(current: Tab, dark: Boolean, onSelect: (Tab) -> Unit) {
    val c = Matte.colors
    val bg by animateColorAsState(if (dark) Color.Black else c.surface, tween(Motion.MEDIUM), label = "barBg")
    Column(Modifier.fillMaxWidth().background(bg)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(if (dark) Color(0x22FFFFFF) else c.border))
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().height(64.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab.entries.forEach { t ->
                val on = t == current
                val haptic = rememberHaptics()
                val pill by animateFloatAsState(if (on) 1f else 0f, Motion.bouncy(), label = "pill")
                val tint by animateColorAsState(if (on) (if (dark) Color.White else c.textStrong) else c.muted, label = "tint")
                Column(
                    Modifier.weight(1f).fillMaxHeight()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            haptic(HapticFeedbackType.TextHandleMove); onSelect(t)
                        }
                        .semantics { role = Role.Tab; selected = on },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.width(56.dp).height(30.dp)
                                .graphicsLayer { scaleX = 0.5f + pill * 0.5f; alpha = pill.coerceIn(0f, 1f) }
                                .clip(RoundedCornerShape(50)).background(c.accent.copy(alpha = 0.22f)),
                        )
                        Icon(if (on) t.iconOn else t.icon, null, tint = if (on) c.accent else tint,
                            modifier = Modifier.size(24.dp).graphicsLayer { val s = 1f + pill * 0.08f; scaleX = s; scaleY = s })
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(t.label, color = tint, fontSize = 11.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
}
