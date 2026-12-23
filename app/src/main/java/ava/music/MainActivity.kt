package ava.music

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import ava.music.data.Song
import ava.music.ui.AppViewModel
import ava.music.ui.LibraryState
import ava.music.ui.components.AmbientGlow
import ava.music.ui.components.AvaDialog
import ava.music.ui.components.GlassCard
import ava.music.ui.components.MiniPlayer
import ava.music.ui.components.SongOptionsSheet
import ava.music.ui.screens.LibraryScreen
import ava.music.ui.screens.NowPlayingScreen
import ava.music.ui.screens.PermissionScreen
import ava.music.ui.screens.PlaylistDetailScreen
import ava.music.ui.screens.PlaylistNameSheet
import ava.music.ui.screens.PlaylistsScreen
import ava.music.ui.screens.SearchScreen
import ava.music.ui.screens.SettingsScreen
import ava.music.ui.theme.AvaTheme
import ava.music.ui.theme.LocalAvaExtras
import ava.music.util.CrashReporter

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: AppViewModel = viewModel()
            val theme by vm.settings.theme.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AvaTheme(theme) {
                    // Surface guarantees readable content color + proper background
                    // in BOTH themes (fixes dark-on-dark / light-on-dark text).
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        AppRoot(vm)
                    }
                }
            }
        }
    }
}

private data class Tab(val route: String, val icon: ImageVector, val label: String)

private val tabs = listOf(
    Tab("library", Icons.Rounded.Home, "خانه"),
    Tab("search", Icons.Rounded.Search, "جست‌وجو"),
    Tab("playlists", Icons.AutoMirrored.Rounded.QueueMusic, "فهرست‌ها"),
    Tab("settings", Icons.Rounded.Settings, "تنظیمات"),
)

@Composable
private fun AppRoot(vm: AppViewModel) {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val extras = LocalAvaExtras.current
    val view = LocalView.current
    val libraryState by vm.libraryState.collectAsStateWithLifecycle()
    val playerUi by vm.playerUi.collectAsStateWithLifecycle()
    val artColors by vm.artColors.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()

    SideEffect {
        WindowCompat.getInsetsController(activity.window, view).isAppearanceLightStatusBars = !extras.isDark
    }

    var permanentlyDenied by remember { mutableStateOf(false) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val audioPerm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
    else Manifest.permission.READ_EXTERNAL_STORAGE
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permanentlyDenied = !granted && !activity.shouldShowRequestPermissionRationale(audioPerm)
        vm.rescan()
        if (granted && Build.VERSION.SDK_INT >= 33) {
            runCatching { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }
    LaunchedEffect(libraryState) {
        if (Build.VERSION.SDK_INT >= 33 && libraryState !is LibraryState.NoPermission) {
            val prefs = context.getSharedPreferences("ava_settings", Context.MODE_PRIVATE)
            if (!prefs.getBoolean("notif_requested", false)) {
                prefs.edit().putBoolean("notif_requested", true).apply()
                runCatching { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
            }
        }
    }

    // Crash report from a previous run: show once, copyable.
    var crashReport by remember { mutableStateOf(CrashReporter.read(context)) }
    crashReport?.let { report ->
        AvaDialog(
            onDismiss = { CrashReporter.clear(context); crashReport = null },
            title = "گزارش خطای قبلی",
            confirmText = "کپی گزارش",
            onConfirm = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Ava error report", report))
                vm.notify("گزارش کپی شد")
            },
            dismissText = "بستن و پاک کردن",
        ) {
            Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                Text(
                    "در اجرای قبلی مشکلی پیش آمد. می‌توانید گزارش را کپی کنید:",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
                Text(report, style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr))
            }
        }
    }

    if (libraryState is LibraryState.NoPermission) {
        PermissionScreen(
            onRequest = { permissionLauncher.launch(audioPerm) },
            onOpenSettings = {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    )
                }
            },
            permanentlyDenied = permanentlyDenied,
        )
        return
    }

    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val isPlayer = currentRoute == "player"
    val showMini = playerUi.hasItems && !isPlayer
    // Generous bottom padding so nothing ever hides behind mini player + nav.
    val listBottomPadding = if (showMini) 200.dp else 130.dp

    var optionsSong by remember { mutableStateOf<Song?>(null) }
    var optionsRemove by remember { mutableStateOf<(() -> Unit)?>(null) }
    var createForSong by remember { mutableStateOf<Song?>(null) }

    val snackbarHost = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        message?.let {
            snackbarHost.showSnackbar(it)
            vm.consumeMessage()
        }
    }

    Box(Modifier.fillMaxSize()) {
        // Subtle animated aurora behind everything (draw-phase only, cheap).
        if (!isPlayer) {
            AmbientGlow(playing = playerUi.isPlaying, Modifier.fillMaxSize())
        }

        NavHost(
            navController = navController,
            startDestination = "library",
            modifier = Modifier.fillMaxSize(),
            enterTransition = { fadeIn(tween(280)) + slideInVertically(tween(280)) { it / 30 } },
            exitTransition = { fadeOut(tween(180)) },
            popEnterTransition = { fadeIn(tween(280)) },
            popExitTransition = { fadeOut(tween(180)) + slideOutVertically(tween(240)) { it / 30 } },
        ) {
            composable("library") {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    LibraryScreen(
                        vm, listBottomPadding,
                        onMore = { song -> optionsRemove = null; optionsSong = song },
                        onOpenFavorites = { navController.navigate("detail/fav") },
                    )
                }
            }
            composable("search") {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    SearchScreen(vm, listBottomPadding) { song -> optionsRemove = null; optionsSong = song }
                }
            }
            composable("playlists") {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    PlaylistsScreen(vm, listBottomPadding) { key -> navController.navigate("detail/$key") }
                }
            }
            composable("settings") {
                Box(Modifier.fillMaxSize().statusBarsPadding()) { SettingsScreen(vm, listBottomPadding) }
            }
            composable("detail/{key}") { entry ->
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    PlaylistDetailScreen(
                        vm = vm,
                        playlistKey = entry.arguments?.getString("key") ?: "fav",
                        bottomPadding = listBottomPadding,
                        onBack = { navController.popBackStack() },
                        onMore = { song, remove -> optionsRemove = remove; optionsSong = song },
                    )
                }
            }
            composable("player") {
                NowPlayingScreen(
                    vm = vm,
                    onBack = { navController.popBackStack() },
                    onAddToPlaylist = { song -> optionsRemove = null; optionsSong = song },
                )
            }
        }

        // Floating stack: mini player cleanly ABOVE the nav pill, never overlapping.
        if (!isPlayer) {
            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
            ) {
                AnimatedVisibility(
                    visible = showMini,
                    enter = fadeIn(tween(250)) + slideInVertically(tween(320)) { it / 2 },
                    exit = fadeOut(tween(200)) + slideOutVertically(tween(250)) { it / 2 },
                    modifier = Modifier.padding(horizontal = 14.dp),
                ) {
                    MiniPlayer(
                        song = vm.currentSong,
                        ui = playerUi,
                        artColors = artColors,
                        onOpen = { navController.navigate("player") { launchSingleTop = true } },
                        onTogglePlay = { vm.togglePlayPause() },
                        onNext = { vm.next() },
                    )
                }
                Spacer(Modifier.height(10.dp))
                GlassNavBar(
                    currentRoute,
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) { route ->
                    navController.navigate(route) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }

        SnackbarHost(
            snackbarHost,
            Modifier.align(Alignment.BottomCenter).padding(bottom = 210.dp),
        )
    }

    optionsSong?.let { song ->
        SongOptionsSheet(
            song = song,
            isFavorite = song.id in favorites,
            playlists = playlists,
            onDismiss = { optionsSong = null; optionsRemove = null },
            onToggleFavorite = {
                vm.library.toggleFavorite(song.id)
                optionsSong = null
            },
            onAddToPlaylist = { playlist ->
                val added = vm.library.addToPlaylist(playlist.id, song.id)
                vm.notify(if (added) "به «${playlist.name}» اضافه شد" else "این آهنگ قبلاً در فهرست هست")
                optionsSong = null
            },
            onCreatePlaylist = { createForSong = song; optionsSong = null },
            onRemoveFromPlaylist = optionsRemove?.let { remove ->
                { remove(); optionsSong = null; optionsRemove = null }
            },
        )
    }

    createForSong?.let { song ->
        PlaylistNameSheet(
            title = "فهرست جدید",
            initial = "",
            confirmLabel = "ساخت و افزودن آهنگ",
            onConfirm = { name ->
                val playlist = vm.library.createPlaylist(name)
                if (playlist != null) {
                    vm.library.addToPlaylist(playlist.id, song.id)
                    vm.notify("فهرست ساخته و آهنگ اضافه شد")
                }
                createForSong = null
            },
            onDismiss = { createForSong = null },
        )
    }
}

/** Floating glass pill with a sliding gradient indicator. */
@Composable
private fun GlassNavBar(currentRoute: String?, modifier: Modifier = Modifier, onNavigate: (String) -> Unit) {
    val extras = LocalAvaExtras.current
    val activeTab = when {
        currentRoute == null -> "library"
        currentRoute.startsWith("detail") -> "playlists"
        else -> currentRoute
    }
    val activeIndex = tabs.indexOfFirst { it.route == activeTab }.coerceAtLeast(0)

    GlassCard(modifier.fillMaxWidth(), corner = 30.dp, strong = true) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(68.dp)) {
            val itemWidth = maxWidth / tabs.size
            val indicatorX by animateDpAsState(
                targetValue = itemWidth * activeIndex,
                animationSpec = spring(dampingRatio = 0.8f, stiffness = 380f),
                label = "navIndicator",
            )
            // Sliding gradient pill. Lambda offset reads state in the layout
            // phase (no recomposition per frame); sign flips for RTL.
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset {
                        val x = (indicatorX + 7.dp).roundToPx()
                        androidx.compose.ui.unit.IntOffset(if (rtl) -x else x, 0)
                    }
                    .width(itemWidth - 14.dp)
                    .height(52.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(extras.gradient)
            )
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                tabs.forEach { tab ->
                    val selected = tab.route == activeTab
                    val scale by animateFloatAsState(if (selected) 1.05f else 1f, tween(220), label = "tabScale")
                    Column(
                        Modifier.weight(1f).scale(scale)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(interactionSource = null, indication = null) { onNavigate(tab.route) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            tab.icon, tab.label, Modifier.size(22.dp),
                            tint = if (selected) Color.White else extras.textDim,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) Color.White else extras.textDim,
                        )
                    }
                }
            }
        }
    }
}