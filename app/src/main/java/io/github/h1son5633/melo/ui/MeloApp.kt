package io.github.h1son5633.melo.ui

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.h1son5633.melo.data.model.PlaylistSummary
import io.github.h1son5633.melo.player.PlayerController
import io.github.h1son5633.melo.ui.auth.AuthSheetContent
import io.github.h1son5633.melo.ui.auth.WebSignInActivity
import io.github.h1son5633.melo.ui.components.BottomNavigationCapsule
import io.github.h1son5633.melo.ui.components.MiniPlayer
import io.github.h1son5633.melo.ui.components.NavTab
import io.github.h1son5633.melo.ui.components.TrackRow
import io.github.h1son5633.melo.ui.glass.GlassEnvironment
import io.github.h1son5633.melo.ui.glass.GlassSurface
import io.github.h1son5633.melo.ui.glass.LocalGlass
import io.github.h1son5633.melo.ui.glass.MeloBackground
import io.github.h1son5633.melo.ui.glass.MeloIcons
import io.github.h1son5633.melo.ui.glass.onGlassColor
import io.github.h1son5633.melo.ui.home.HomeScreen
import io.github.h1son5633.melo.ui.library.LibraryScreen
import io.github.h1son5633.melo.ui.player.NowPlayingScreen
import io.github.h1son5633.melo.ui.search.SearchScreen
import io.github.h1son5633.melo.ui.settings.SettingsScreen
import kotlinx.coroutines.launch

@Composable
fun MeloApp(viewModel: MainViewModel, player: PlayerController) {
    val settings by viewModel.settings.collectAsState()
    val playerState by player.state.collectAsState()
    val context = LocalContext.current

    val dark = when (settings.themeMode) {
        1 -> false
        2 -> true
        else -> androidx.compose.foundation.isSystemInDarkTheme()
    }
    val env = GlassEnvironment(
        dark = dark,
        strength = settings.glassStrength,
        reduceMotion = settings.reduceMotion,
        reduceTransparency = settings.reduceTransparency,
    )

    var showSearch by remember { mutableStateOf(false) }
    var showPlayer by remember { mutableStateOf(false) }
    var showAuth by remember { mutableStateOf(false) }
    var openedPlaylist by remember { mutableStateOf<PlaylistSummary?>(null) }

    val webLoginLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val sourceId = result.data?.getStringExtra(WebSignInActivity.EXTRA_SOURCE_ID)
            if (sourceId != null) viewModel.onWebLoginFinished(sourceId)
        }
    }

    CompositionLocalProvider(LocalGlass provides env) {
        MeloBackground {
            val tabs = remember {
                listOf(
                    NavTab("主页", MeloIcons.Home),
                    NavTab("资料库", MeloIcons.Library),
                    NavTab("设置", MeloIcons.Settings),
                )
            }
            val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabs.size })
            val scope = rememberCoroutineScope()

            when {
                showPlayer -> {
                    NowPlayingScreen(
                        viewModel = viewModel, player = player,
                        onClose = { showPlayer = false },
                    )
                }
                openedPlaylist != null -> {
                    PlaylistScreen(
                        viewModel = viewModel,
                        playlist = openedPlaylist!!,
                        onBack = { openedPlaylist = null },
                        onPlay = { tracks, index -> player.playQueue(tracks, index) },
                    )
                }
                showSearch -> {
                    SearchScreen(
                        viewModel = viewModel,
                        onPlay = { tracks, index -> player.playQueue(tracks, index) },
                        onOpenPlaylist = { playlist ->
                            viewModel.openPlaylist(playlist); openedPlaylist = playlist
                        },
                    )
                    LaunchedEffect(Unit) { }
                }
                else -> {
                    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                        when (page) {
                            0 -> HomeScreen(
                                viewModel = viewModel,
                                onPlay = { tracks, index -> player.playQueue(tracks, index) },
                                onOpenPlaylist = { playlist ->
                                    viewModel.openPlaylist(playlist); openedPlaylist = playlist
                                },
                                onAccountClick = { showAuth = true },
                            )
                            1 -> LibraryScreen(
                                viewModel = viewModel,
                                onPlay = { tracks, index -> player.playQueue(tracks, index) },
                            )
                            else -> SettingsScreen(
                                viewModel = viewModel,
                                onLoginClick = { showAuth = true },
                                onSleepTimer = { minutes -> player.setSleepTimer(minutes) },
                            )
                        }
                    }
                }
            }

            if (!showPlayer) {
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    MiniPlayer(
                        track = playerState.current,
                        isPlaying = playerState.isPlaying,
                        onTogglePlay = { player.togglePlay() },
                        onNext = { player.next() },
                        onPrevious = { player.previous() },
                        onOpen = { showPlayer = true },
                    )
                    if (playerState.current != null) Spacer(Modifier.height(12.dp))
                    BottomNavigationCapsule(
                        tabs = tabs,
                        selectedIndex = pagerState.currentPage,
                        onSelect = { index ->
                            showSearch = false
                            scope.launch { pagerState.animateScrollToPage(index) }
                        },
                        onSearchClick = { showSearch = true },
                        collapsed = false,
                    )
                }
            }

            playerState.message?.let { message ->
                GlassSurface(
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 56.dp, start = 24.dp, end = 24.dp),
                    onClick = { player.clearMessage() },
                ) {
                    Text(
                        message, color = onGlassColor(), fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    )
                }
            }

            if (showAuth) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    AuthSheetContent(
                        viewModel = viewModel,
                        onWebLogin = { sourceIdForLogin ->
                            val source = viewModel.sources.first { it.id == sourceIdForLogin }
                            val domain = if (sourceIdForLogin == "netease") "https://music.163.com" else "https://www.kugou.com"
                            webLoginLauncher.launch(
                                WebSignInActivity.intent(context, source.webLoginUrl ?: domain, sourceIdForLogin, domain),
                            )
                        },
                        modifier = Modifier.padding(bottom = 24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistScreen(
    viewModel: MainViewModel,
    playlist: PlaylistSummary,
    onBack: () -> Unit,
    onPlay: (List<io.github.h1son5633.melo.data.model.Track>, Int) -> Unit,
) {
    val tracks by viewModel.playlistTracks.collectAsState()
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(20.dp))
        GlassSurface(onClick = onBack) {
            Text("返回", color = onGlassColor(), fontSize = 14.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(playlist.name, color = onGlassColor(), fontSize = 26.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        androidx.compose.foundation.lazy.LazyColumn(
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 190.dp),
        ) {
            items(tracks.size, key = { tracks[it].stableId }, contentType = { "track" }) { index ->
                TrackRow(track = tracks[index], onClick = { onPlay(tracks, index) })
            }
        }
    }
}
