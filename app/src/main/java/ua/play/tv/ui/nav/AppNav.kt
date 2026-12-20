package ua.play.tv.ui.nav

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ua.play.tv.domain.Category
import ua.play.tv.domain.MediaItem
import ua.play.tv.domain.MediaType
import ua.play.tv.ui.components.uaClickable
import ua.play.tv.ui.detail.DetailScreen
import ua.play.tv.ui.home.HomeScreen
import ua.play.tv.ui.library.LibraryScreen
import ua.play.tv.ui.library.LibraryTab
import ua.play.tv.ui.list.CategoryScreen
import ua.play.tv.ui.player.PlayerScreen
import ua.play.tv.ui.search.SearchScreen
import ua.play.tv.ui.settings.SettingsScreen
import ua.play.tv.ui.theme.FormFactor
import ua.play.tv.ui.theme.LocalFormFactor
import ua.play.tv.ui.theme.UaColors
import ua.play.tv.ui.theme.UaTheme
import ua.play.tv.ui.theme.fs
import ua.play.tv.ui.theme.sz

object Routes {
    const val HOME = "home"
    const val SEARCH = "search"
    const val SETTINGS = "settings"
    const val LIST = "list/{category}"
    const val LIBRARY = "library/{tab}"
    const val DETAIL = "detail/{type}/{id}"
    const val PLAYER = "player/{type}/{id}?season={season}&episode={episode}&voice={voice}"

    fun list(category: Category) = "list/${category.route}"
    fun library(tab: LibraryTab) = "library/${tab.route}"
    fun detail(item: MediaItem) = "detail/${item.type.api}/${item.id}"
    fun player(type: MediaType, id: Int, season: Int?, episode: Int?, voice: String?) =
        "player/${type.api}/$id?season=${season ?: -1}&episode=${episode ?: -1}&voice=${Uri.encode(voice?.ifBlank { null } ?: "-")}"
}

enum class TopDest(val id: String, val label: String, val icon: ImageVector, val route: String) {
    SEARCH("search", "Пошук", Icons.Rounded.Search, Routes.SEARCH),
    HOME("home", "Головна", Icons.Rounded.Home, Routes.HOME),
    CONTINUE("continue", "Продовжити", Icons.Rounded.PlayCircle, "library/continue"),
    MOVIES("movies", "Фільми", Icons.Rounded.Movie, "list/movies"),
    SERIES("series", "Серіали", Icons.Rounded.Tv, "list/series"),
    CARTOONS("cartoons", "Мультфільми", Icons.Rounded.ChildCare, "list/cartoons"),
    LIBRARY("library", "Бібліотека", Icons.Rounded.Bookmarks, "library/bookmarks"),
    SETTINGS("settings", "Налаштування", Icons.Rounded.Settings, Routes.SETTINGS),
}

private val phoneDests = listOf(TopDest.HOME, TopDest.SEARCH, TopDest.MOVIES, TopDest.SERIES, TopDest.LIBRARY)

/** Який пункт меню активний. null означає повноекранний екран (фільм, плеєр) без меню. */
private fun activeId(entry: NavBackStackEntry?): String? {
    val route = entry?.destination?.route ?: return null
    return when {
        route == Routes.HOME -> "home"
        route == Routes.SEARCH -> "search"
        route == Routes.SETTINGS -> "settings"
        route.startsWith("list/") -> when (val c = entry.arguments?.getString("category")) {
            "popular", "new" -> "home"
            else -> c
        }
        route.startsWith("library/") ->
            if (entry.arguments?.getString("tab") == "continue") "continue" else "library"
        else -> null
    }
}

@Composable
fun UaPlayRoot() {
    UaTheme {
        val nav = rememberNavController()
        val form = LocalFormFactor.current
        val entry by nav.currentBackStackEntryAsState()
        val active = activeId(entry)
        val showChrome = active != null

        val goTop: (String) -> Unit = { route ->
            nav.navigate(route) {
                popUpTo(Routes.HOME) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }

        Box(Modifier.fillMaxSize().background(UaColors.Bg).then(if (showChrome) Modifier.systemBarsPadding() else Modifier)) {
            when (form) {
                FormFactor.PHONE -> Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f)) { AppHost(nav, goTop) }
                    if (showChrome) BottomBar(active, goTop)
                }
                else -> Row(Modifier.fillMaxSize()) {
                    if (showChrome) SideNav(active, expanded = form == FormFactor.TV, onSelect = goTop)
                    Box(Modifier.weight(1f)) { AppHost(nav, goTop) }
                }
            }
        }
    }
}

@Composable
private fun AppHost(nav: NavHostController, goTop: (String) -> Unit) {
    val openDetail: (MediaItem) -> Unit = { nav.navigate(Routes.detail(it)) }

    NavHost(navController = nav, startDestination = Routes.HOME, modifier = Modifier.fillMaxSize()) {
        composable(Routes.HOME) {
            HomeScreen(
                onOpen = openDetail,
                onMore = { nav.navigate(Routes.list(it)) },
                onSettings = { nav.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.LIST) { entry ->
            CategoryScreen(
                category = Category.fromRoute(entry.arguments?.getString("category")),
                onOpen = openDetail,
                onBack = { nav.popBackStack() },
                onSwitchCategory = { c ->
                    nav.navigate(Routes.list(c)) {
                        popUpTo(Routes.HOME)
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(Routes.SEARCH) { SearchScreen(onOpen = openDetail) }
        composable(Routes.LIBRARY) { entry ->
            LibraryScreen(
                initialTab = LibraryTab.fromRoute(entry.arguments?.getString("tab")),
                onOpen = openDetail,
                onResume = { p -> nav.navigate(Routes.player(p.item.type, p.item.id, null, null, null)) },
            )
        }
        composable(Routes.SETTINGS) { SettingsScreen() }
        composable(
            Routes.DETAIL,
            arguments = listOf(navArgument("id") { type = NavType.IntType }),
        ) { entry ->
            val type = MediaType.from(entry.arguments?.getString("type"))
            val id = entry.arguments?.getInt("id") ?: 0
            DetailScreen(
                type = type,
                id = id,
                onBack = { nav.popBackStack() },
                onOpen = openDetail,
                onPlay = { season, episode, voice -> nav.navigate(Routes.player(type, id, season, episode, voice)) },
            )
        }
        composable(
            Routes.PLAYER,
            arguments = listOf(
                navArgument("id") { type = NavType.IntType },
                navArgument("season") { type = NavType.IntType; defaultValue = -1 },
                navArgument("episode") { type = NavType.IntType; defaultValue = -1 },
                navArgument("voice") { type = NavType.StringType; defaultValue = "-" },
            ),
        ) { entry ->
            val args = entry.arguments
            PlayerScreen(
                type = MediaType.from(args?.getString("type")),
                id = args?.getInt("id") ?: 0,
                season = args?.getInt("season")?.takeIf { it >= 0 },
                episode = args?.getInt("episode")?.takeIf { it >= 0 },
                voice = args?.getString("voice")?.takeIf { it != "-" },
                onBack = { nav.popBackStack() },
            )
        }
    }
}

/** ТВ: ліве меню з підписами. Планшет: вузька рейка. Керується і пультом, і дотиком. */
@Composable
private fun SideNav(active: String?, expanded: Boolean, onSelect: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxHeight()
            .width(if (expanded) 250.dp else 76.dp)
            .background(UaColors.Sidebar)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (expanded) 16.dp else 8.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.padding(start = 6.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(sz(40f))
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.verticalGradient(0.5f to UaColors.FlagBlue, 0.5f to UaColors.FlagYellow)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.PlayCircle, null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(sz(20f)))
            }
            if (expanded) Text("UA Play", color = UaColors.Text, fontSize = fs(20f), fontWeight = FontWeight.ExtraBold)
        }
        TopDest.entries.forEach { dest ->
            NavItem(dest, selected = dest.id == active, expanded = expanded) { onSelect(dest.route) }
        }
    }
}

@Composable
private fun NavItem(dest: TopDest, selected: Boolean, expanded: Boolean, onClick: () -> Unit) {
    val fg = if (selected) UaColors.Text else UaColors.TextDim
    val shape = RoundedCornerShape(14.dp)
    if (expanded) {
        Row(
            Modifier
                .fillMaxWidth()
                .uaClickable(shape, focusScale = 1.02f, onClick = onClick)
                .background(if (selected) UaColors.SurfaceHi else androidx.compose.ui.graphics.Color.Transparent)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(dest.icon, null, tint = if (selected) UaColors.Accent else fg, modifier = Modifier.size(sz(24f)))
            Text(dest.label, color = fg, fontSize = fs(16f), fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
        }
    } else {
        Column(
            Modifier
                .fillMaxWidth()
                .uaClickable(shape, focusScale = 1.02f, onClick = onClick)
                .background(if (selected) UaColors.SurfaceHi else androidx.compose.ui.graphics.Color.Transparent)
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(dest.icon, null, tint = if (selected) UaColors.Accent else fg, modifier = Modifier.size(22.dp))
            Text(dest.label, color = fg, fontSize = fs(10f), maxLines = 1)
        }
    }
}

/** Телефон: нижня панель з п'яти розділів. Решта розділів доступна через чипи на екранах. */
@Composable
private fun BottomBar(active: String?, onSelect: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(UaColors.Sidebar)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        phoneDests.forEach { dest ->
            val selected = dest.id == active
            val fg = if (selected) UaColors.Accent else UaColors.TextDim
            Column(
                Modifier
                    .weight(1f)
                    .uaClickable(RoundedCornerShape(12.dp), focusScale = 1.0f) { onSelect(dest.route) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(dest.icon, dest.label, tint = fg, modifier = Modifier.size(24.dp))
                Text(dest.label, color = fg, fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}

