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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import ava.music.data.TagStore
import ava.music.ui.AppViewModel
import ava.music.ui.LibraryState
import ava.music.ui.components.AmbientGlow
import ava.music.ui.components.AvaDialog
import ava.music.ui.components.DefaultPlayerPromptDialog
import ava.music.ui.components.DefaultPlayerStepsDialog
import ava.music.ui.components.GlassCard
import ava.music.ui.components.LyricsSheet
import ava.music.ui.components.MiniPlayer
import ava.music.ui.components.SongOptionsSheet
import ava.music.ui.components.openFileManager
import ava.music.ui.screens.AlbumDetailScreen
import ava.music.ui.screens.AlbumsScreen
import ava.music.ui.screens.ArtistDetailScreen
import ava.music.ui.screens.ArtistsScreen
import ava.music.ui.screens.CarScreen
import ava.music.ui.screens.CropScreen
import ava.music.ui.screens.DuplicatesScreen
import ava.music.ui.screens.EqualizerScreen
import ava.music.ui.screens.FolderDetailScreen
import ava.music.ui.screens.FoldersScreen
import ava.music.ui.screens.LibraryScreen
import ava.music.ui.screens.ListenScreen
import ava.music.ui.screens.ThemesScreen
import ava.music.ui.screens.ThemeBuilderScreen
import ava.music.ui.screens.NowPlayingScreen
import ava.music.ui.screens.PermissionScreen
import ava.music.ui.screens.PlaylistDetailScreen
import ava.music.ui.screens.PlaylistNameSheet
import ava.music.ui.screens.PlaylistsScreen
import ava.music.ui.screens.QueueScreen
import ava.music.ui.screens.RingtoneScreen
import ava.music.ui.screens.SearchScreen
import ava.music.ui.screens.SettingsScreen
import ava.music.ui.screens.SmartDetailScreen
import ava.music.ui.screens.SmartScreen
import ava.music.ui.screens.StatsScreen
import ava.music.ui.theme.AvaTheme
import ava.music.ui.theme.LocalAvaExtras
import ava.music.util.BackupManager
import ava.music.util.CrashReporter
import ava.music.util.Format
import ava.music.util.IncomingIntent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : androidx.fragment.app.FragmentActivity() {

    /** Audio VIEW/SEND and play-from-search intents, consumed by the UI. */
    val incomingIntents = Channel<Intent>(Channel.UNLIMITED)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) offerIncoming(intent)
        setContent {
            val vm: AppViewModel = viewModel()
            val themeSpec by vm.themeSpec.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AvaTheme(themeSpec) {
                    // Surface guarantees readable content color + proper background
                    // in BOTH themes (fixes dark-on-dark / light-on-dark text).
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        AppRoot(vm)
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Private playlists re-lock as soon as the app goes to background.
        (application as App).lockStore.lock()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        offerIncoming(intent)
    }

    private fun offerIncoming(intent: Intent?) {
        if (intent == null || intent.action == Intent.ACTION_MAIN) return
        incomingIntents.trySend(intent)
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
    val activity = context as MainActivity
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
                cm.setPrimaryClip(ClipData.newPlainText("Pezhvak error report", report))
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

    // Audio files opened from other apps / voice search: play immediately.
    // Runs BEFORE the permission gate so a shared file plays even without
    // library permission (the content URI itself is granted by the sender).
    LaunchedEffect(Unit) {
        activity.incomingIntents.consumeAsFlow().collect { intent ->
            val uri = IncomingIntent.audioUri(intent)
            val listenCode = IncomingIntent.listenCode(intent)
            when {
                listenCode != null -> vm.setPendingListenCode(listenCode)
                uri != null -> vm.playExternalUri(uri)
                IncomingIntent.isPlayFromSearch(intent) ->
                    if (!vm.playFromSearch(IncomingIntent.searchQuery(intent))) {
                        vm.notify("آهنگی مطابق جست‌وجو پیدا نشد")
                    }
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
    val isPlayer = currentRoute == "player" || currentRoute == "car"
    val showMini = playerUi.hasItems && !isPlayer

    // Overlap-proof bottom padding: measured from the REAL floating stack
    // (mini player + nav pill + system navigation insets), never a guess.
    val density = LocalDensity.current
    var bottomStackPx by remember { mutableStateOf(with(density) { 140.dp.roundToPx() }) }
    val listBottomPadding = with(density) { bottomStackPx.toDp() } + 24.dp

    // External playback / voice search → open the Now Playing screen.
    val openPlayer by vm.openPlayer.collectAsStateWithLifecycle()
    LaunchedEffect(openPlayer, currentRoute) {
        if (openPlayer) {
            if (currentRoute != "player") {
                navController.navigate("player") { launchSingleTop = true }
            }
            vm.consumeOpenPlayer()
        }
    }

    // Scanned listen-together QR → open the join screen.
    val pendingListenCode by vm.pendingListenCode.collectAsStateWithLifecycle()
    LaunchedEffect(pendingListenCode) {
        pendingListenCode?.let { code ->
            navController.navigate("listen/$code") { launchSingleTop = true }
            vm.consumePendingListenCode()
        }
    }

    // Private session expiry ticker (2 minutes), only while unlocked.
    val sessionUnlocked by vm.lock.unlocked.collectAsStateWithLifecycle()
    LaunchedEffect(sessionUnlocked) {
        while (sessionUnlocked) {
            kotlinx.coroutines.delay(1000)
            vm.lock.checkExpiry()
        }
    }

    // First-launch default-player prompt (shown once; also reachable from Settings).
    val defaultPromptShown by vm.settings.defaultPromptShown.collectAsStateWithLifecycle()
    var showDefaultPrompt by remember { mutableStateOf(false) }
    var showDefaultSteps by remember { mutableStateOf(false) }
    LaunchedEffect(defaultPromptShown, libraryState, crashReport) {
        if (!defaultPromptShown && crashReport == null && libraryState !is LibraryState.Scanning) {
            showDefaultPrompt = true
        }
    }
    if (showDefaultPrompt) {
        DefaultPlayerPromptDialog(
            onConfirm = {
                vm.settings.setDefaultPromptShown()
                showDefaultPrompt = false
                showDefaultSteps = true
            },
            onDecline = {
                vm.settings.setDefaultPromptShown()
                showDefaultPrompt = false
            },
        )
    }
    if (showDefaultSteps) {
        DefaultPlayerStepsDialog(
            onOpenFileManager = { showDefaultSteps = false; openFileManager(context) },
            onDismiss = { showDefaultSteps = false },
        )
    }

    var optionsSong by remember { mutableStateOf<Song?>(null) }
    var optionsRemove by remember { mutableStateOf<(() -> Unit)?>(null) }
    var createForSong by remember { mutableStateOf<Song?>(null) }
    var lyricsSong by remember { mutableStateOf<Song?>(null) }
    var tagSong by remember { mutableStateOf<Song?>(null) }
    val coverRev by vm.coverRev.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    // ---- Custom cover flow: pick photo → square crop → save in app storage ----
    var coverTarget by remember { mutableStateOf<CoverTarget?>(null) } // pending pick
    var cropRequest by remember { mutableStateOf<CropRequest?>(null) } // picked, cropping
    val pickCoverLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val target = coverTarget
        coverTarget = null
        if (uri != null && target != null) cropRequest = CropRequest(target, uri)
    }
    fun pickCover(isPlaylist: Boolean, id: Long) {
        coverTarget = CoverTarget(isPlaylist, id)
        runCatching {
            pickCoverLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }

    // ---- Backup / restore (single file, user-chosen location) ----
    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { BackupManager.write(context, uri) }
            vm.notify(if (ok) "پشتیبان گرفته شد" else "گرفتن پشتیبان ممکن نشد")
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { BackupManager.read(context, uri) }
            vm.notify(if (ok) "بازیابی شد؛ کتابخانه دوباره خوانده می‌شود" else "فایل پشتیبان معتبر نیست")
            if (ok) { vm.rescan(); vm.onPlaylistCoverChanged() }
        }
    }

    // ---- Bluetooth permission (only when enabling auto-start on Android 12+) ----
    val btPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val snackbarHost = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        message?.let {
            snackbarHost.showSnackbar(it)
            vm.consumeMessage()
        }
    }

    Box(Modifier.fillMaxSize()) {
        // Theme background: aurora / solid / blurred cover / custom photo.
        if (!isPlayer) {
            when (extras.bgStyle) {
                2, 3 -> {
                    val app = context.applicationContext as ava.music.App
                    val bgData: Any? = if (extras.bgStyle == 3) {
                        remember(extras.bgPhoto) { app.themeStore.photoUri(extras.bgPhoto) }
                    } else {
                        val song = vm.currentSong
                        remember(song?.id, coverRev) { song?.let { app.coverStore.effectiveArtwork(it) } }
                    }
                    if (bgData != null) {
                        val blurPx = (64 - extras.bgBlur * 56).toInt().coerceIn(8, 64)
                        coil.compose.AsyncImage(
                            model = coil.request.ImageRequest.Builder(context)
                                .data(bgData).size(coil.size.Size(blurPx, blurPx))
                                .placeholder(android.R.color.transparent).error(android.R.color.transparent).build(),
                            contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = extras.bgDarken)))
                    }
                }
                0 -> AmbientGlow(
                    playing = playerUi.isPlaying,
                    palette = listOf(artColors.primary, artColors.secondary, artColors.primary.copy(alpha = 0.78f)),
                    modifier = Modifier.fillMaxSize(),
                )
                // 1 = solid: nothing behind the Surface background
            }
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
                        onBrowse = { route -> navController.navigate(route) },
                    )
                }
            }
            composable("search") {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    SearchScreen(vm, listBottomPadding, onMore = { song -> optionsRemove = null; optionsSong = song },
                        onOpenArtist = { name ->
                            val idx = vm.artists.value.indexOfFirst { it.name == name }
                            if (idx >= 0) navController.navigate("artist/$idx")
                        })
                }
            }
            composable("playlists") {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    PlaylistsScreen(vm, listBottomPadding,
                        onOpen = { key -> navController.navigate("detail/$key") },
                        onPickCover = { playlist -> pickCover(true, playlist.id) },
                        onRemoveCover = { playlist ->
                            vm.covers.removePlaylistCover(playlist.id)
                            vm.onPlaylistCoverChanged()
                            vm.notify("عکس کاور حذف شد")
                        },
                    )
                }
            }
            composable("settings") {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    SettingsScreen(vm, listBottomPadding,
                        onOpenEqualizer = { navController.navigate("eq") },
                        onOpenCar = { navController.navigate("car") },
                        onOpenThemes = { navController.navigate("themes") },
                        onOpenListen = { navController.navigate("listen") },
                        onBackup = { runCatching { backupLauncher.launch("pezhvak-backup.pezhvak") } },
                        onRestore = { runCatching { restoreLauncher.launch(arrayOf("*/*")) } },
                        onRequestBtPermission = {
                            if (Build.VERSION.SDK_INT >= 31) {
                                runCatching { btPermLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) }
                            }
                        },
                    )
                }
            }
            composable("detail/{key}") { entry ->
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    val key = entry.arguments?.getString("key") ?: "fav"
                    val playlistId = key.toLongOrNull()
                    PlaylistDetailScreen(
                        vm = vm,
                        playlistKey = key,
                        bottomPadding = listBottomPadding,
                        onBack = { navController.popBackStack() },
                        onMore = { song, remove -> optionsRemove = remove; optionsSong = song },
                        onPickCover = { playlistId?.let { pickCover(true, it) } },
                        onRemoveCover = {
                            playlistId?.let {
                                vm.covers.removePlaylistCover(it)
                                vm.onPlaylistCoverChanged()
                                vm.notify("عکس کاور حذف شد")
                            }
                        },
                    )
                }
            }
            composable("player") {
                NowPlayingScreen(
                    vm = vm,
                    onBack = { navController.popBackStack() },
                    onAddToPlaylist = { song -> optionsRemove = null; optionsSong = song },
                    onLyrics = { lyricsSong = vm.currentSong },
                    onOpenQueue = { navController.navigate("queue") },
                    onOpenCar = { navController.navigate("car") },
                )
            }
            composable("queue") {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    QueueScreen(vm, listBottomPadding) { navController.popBackStack() }
                }
            }
            composable("eq") {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    EqualizerScreen(vm, listBottomPadding) { navController.popBackStack() }
                }
            }
            composable("artists") {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    ArtistsScreen(vm, listBottomPadding, { navController.popBackStack() }) { idx -> navController.navigate("artist/$idx") }
                }
            }
            composable("artist/{index}") { entry ->
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    ArtistDetailScreen(vm, entry.arguments?.getString("index")?.toIntOrNull() ?: 0, listBottomPadding,
                        { navController.popBackStack() }) { song -> optionsRemove = null; optionsSong = song }
                }
            }
            composable("albums") {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    AlbumsScreen(vm, listBottomPadding, { navController.popBackStack() }) { id -> navController.navigate("album/$id") }
                }
            }
            composable("album/{id}") { entry ->
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    AlbumDetailScreen(vm, entry.arguments?.getString("id")?.toLongOrNull() ?: 0L, listBottomPadding,
                        { navController.popBackStack() }) { song -> optionsRemove = null; optionsSong = song }
                }
            }
            composable("folders") {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    FoldersScreen(vm, listBottomPadding, { navController.popBackStack() }) { idx -> navController.navigate("folder/$idx") }
                }
            }
            composable("folder/{index}") { entry ->
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    FolderDetailScreen(vm, entry.arguments?.getString("index")?.toIntOrNull() ?: 0, listBottomPadding,
                        { navController.popBackStack() }) { song -> optionsRemove = null; optionsSong = song }
                }
            }
            composable("smart") {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    SmartScreen(vm, listBottomPadding, { navController.popBackStack() }) { key -> navController.navigate("smart/$key") }
                }
            }
            composable("smart/{key}") { entry ->
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    SmartDetailScreen(vm, entry.arguments?.getString("key") ?: "", listBottomPadding,
                        { navController.popBackStack() }) { song -> optionsRemove = null; optionsSong = song }
                }
            }
            composable("stats") {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    StatsScreen(vm, listBottomPadding, { navController.popBackStack() }) { navController.navigate("duplicates") }
                }
            }
            composable("duplicates") {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    DuplicatesScreen(vm, listBottomPadding) { navController.popBackStack() }
                }
            }
            composable("car") {
                CarScreen(vm) { navController.popBackStack() }
            }
            composable("themes") {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    ThemesScreen(vm, listBottomPadding,
                        onBack = { navController.popBackStack() },
                        onEditTheme = { id -> navController.navigate("themeBuilder/$id") },
                    )
                }
            }
            composable("themeBuilder/{id}") { entry ->
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    ThemeBuilderScreen(
                        vm, entry.arguments?.getString("id") ?: "new", listBottomPadding,
                    ) { navController.popBackStack() }
                }
            }
            composable("listen") {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    ListenScreen(vm, listBottomPadding) { navController.popBackStack() }
                }
            }
            composable("listen/{code}") { entry ->
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    ListenScreen(vm, listBottomPadding, entry.arguments?.getString("code") ?: "") { navController.popBackStack() }
                }
            }
            composable("ringtone/{songId}") { entry ->
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    val allSongs by vm.songs.collectAsStateWithLifecycle()
                    val song = allSongs.find { it.id.toString() == entry.arguments?.getString("songId") }
                    if (song != null) {
                        RingtoneScreen(vm, song, listBottomPadding) { navController.popBackStack() }
                    }
                }
            }
        }

        // Gradient fade so list content dissolves behind the floating stack —
        // combined with the measured bottom padding, nothing is ever hidden.
        if (!isPlayer) {
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .height(with(density) { bottomStackPx.toDp() } + 34.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, MaterialTheme.colorScheme.background.copy(alpha = 0.92f))
                        )
                    )
            )
        }

        // Floating stack: mini player cleanly ABOVE the nav pill, never overlapping.
        if (!isPlayer) {
            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                    .onSizeChanged { bottomStackPx = it.height }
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
                        coverRev = coverRev,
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
            Modifier.align(Alignment.BottomCenter).padding(bottom = listBottomPadding),
        )
    }

    optionsSong?.let { song ->
        SongOptionsSheet(
            song = song,
            isFavorite = song.id in favorites,
            playlists = playlists,
            hasCustomCover = vm.covers.hasSongCover(song.id),
            coverRev = coverRev,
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
            onPlayNext = { vm.playNext(song); optionsSong = null },
            onAddToQueue = { vm.addToQueue(song); optionsSong = null },
            onPickCover = { pickCover(false, song.id); optionsSong = null },
            onRemoveCover = {
                vm.covers.removeSongCover(song.id)
                vm.onSongCoverChanged(song.id)
                vm.notify("کاور به حالت اصلی برگشت")
                optionsSong = null
            },
            onLyrics = { lyricsSong = song; optionsSong = null },
            onEditTags = { tagSong = song; optionsSong = null },
            onOpenArtist = {
                val idx = vm.artists.value.indexOfFirst { it.name == song.artist }
                if (idx >= 0) navController.navigate("artist/$idx")
                optionsSong = null
            },
            onOpenAlbum = { navController.navigate("album/${song.albumId}"); optionsSong = null },
            onRingtone = { navController.navigate("ringtone/${song.id}"); optionsSong = null },
        )
    }

    // ---- Overlays: crop, lyrics, tag editor ----

    cropRequest?.let { request ->
        CropScreen(
            uri = request.uri,
            onDone = { bitmap ->
                cropRequest = null
                if (bitmap != null) {
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            if (request.target.isPlaylist) vm.covers.savePlaylistCover(request.target.id, bitmap)
                            else vm.covers.saveSongCover(request.target.id, bitmap)
                        }
                        bitmap.recycle()
                        if (ok) {
                            if (request.target.isPlaylist) vm.onPlaylistCoverChanged()
                            else vm.onSongCoverChanged(request.target.id)
                            vm.notify("عکس کاور ذخیره شد")
                        } else vm.notify("ذخیره کاور ممکن نشد")
                    }
                }
            },
            onCancel = { cropRequest = null },
        )
    }

    lyricsSong?.let { song ->
        LyricsSheet(vm = vm, song = song, onDismiss = { lyricsSong = null })
    }

    tagSong?.let { song ->
        TagEditDialog(
            song = song,
            onDismiss = { tagSong = null },
            onSave = { title, artist, album ->
                vm.saveTags(song.id, title, artist, album)
                tagSong = null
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

    // ---- In-app update dialog (Persian, optional, never forced) ----
    val updateInfo by vm.updateInfo.collectAsStateWithLifecycle()
    val updateProgress by vm.updateProgress.collectAsStateWithLifecycle()
    val pendingInstall by vm.pendingInstall.collectAsStateWithLifecycle()
    updateInfo?.let { info ->
        if (updateProgress == null) {
            AvaDialog(
                onDismiss = { vm.dismissUpdate() },
                title = "نسخه جدید پژواک ${Format.persianDigits(info.version)}",
                confirmText = "دانلود و نصب",
                onConfirm = { vm.downloadAndInstallUpdate() },
                dismissText = "بعداً",
            ) {
                Column {
                    Text(
                        "نسخه جدید آماده است" + if (info.sizeBytes > 0) " (${Format.persianDigits("%.1f".format(java.util.Locale.US, info.sizeBytes / 1048576f))} مگابایت)" else "",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                        Text(
                            info.notes.ifBlank { "بهبودها و رفع اشکال" },
                            style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.material3.TextButton(onClick = { vm.skipUpdateVersion() }) {
                        Text("این نسخه را نشان نده", color = extras.textDim, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
    updateProgress?.let { pct ->
        AvaDialog(
            onDismiss = { },
            title = "دانلود به‌روزرسانی",
            dismissText = "ادامه در پس‌زمینه",
        ) {
            Column {
                Text(
                    "${Format.persianDigits(pct.toString())}٪ دانلود شد…",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(10.dp))
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { pct / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    if (pendingInstall != null) {
        AvaDialog(
            onDismiss = { vm.cancelPendingInstall() },
            title = "اجازه نصب به‌روزرسانی",
            confirmText = "باز کردن تنظیمات اجازه",
            onConfirm = { ava.music.util.UpdateChecker.openInstallPermission(context) },
            dismissText = "بعداً",
        ) {
            Column {
                Text(
                    "برای نصب مستقیم، به پژواک اجازه «نصب برنامه‌های ناشناس» بدهید، سپس برگردید و «نصب» را بزنید.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(10.dp))
                androidx.compose.material3.TextButton(onClick = { vm.retryInstall() }) {
                    Text("نصب کردم؛ ادامه بده", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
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

    GlassCard(
        modifier.fillMaxWidth(), corner = 30.dp, strong = true,
        background = if (extras.navStyle == 1) Brush.linearGradient(listOf(extras.bg2, extras.bg2)) else null,
    ) {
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
/** Target of a custom-cover pick: song or playlist. */
private data class CoverTarget(val isPlaylist: Boolean, val id: Long)
private data class CropRequest(val target: CoverTarget, val uri: Uri)

/** In-app tag editor — never touches the audio file itself. */
@Composable
private fun TagEditDialog(song: Song, onDismiss: () -> Unit, onSave: (String, String, String) -> Unit) {
    var title by remember { mutableStateOf(song.title) }
    var artist by remember { mutableStateOf(song.artist) }
    var album by remember { mutableStateOf(song.album) }
    val extras = LocalAvaExtras.current
    AvaDialog(
        onDismiss = onDismiss,
        title = "ویرایش اطلاعات آهنگ",
        confirmText = "ذخیره",
        onConfirm = { if (title.isNotBlank()) onSave(title, artist, album) },
        dismissText = "انصراف",
    ) {
        Column {
            Text(
                "فقط داخل پژواک ذخیره می‌شود؛ فایل آهنگ تغییر نمی‌کند.",
                style = MaterialTheme.typography.bodySmall, color = extras.textDim,
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(value = title, onValueChange = { title = it }, singleLine = true,
                label = { Text("عنوان") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = artist, onValueChange = { artist = it }, singleLine = true,
                label = { Text("خواننده") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = album, onValueChange = { album = it }, singleLine = true,
                label = { Text("آلبوم") }, modifier = Modifier.fillMaxWidth())
        }
    }
}
