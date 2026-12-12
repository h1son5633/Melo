package io.github.h1son5633.melo.ui.playlist

import android.content.Intent
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.palette.graphics.Palette
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.crossfade
import io.github.h1son5633.melo.data.model.PlaylistSummary
import io.github.h1son5633.melo.data.model.Track
import io.github.h1son5633.melo.ui.MainViewModel
import io.github.h1son5633.melo.ui.components.PlayingBars
import io.github.h1son5633.melo.ui.glass.GlassRole
import io.github.h1son5633.melo.ui.glass.GlassSampling
import io.github.h1son5633.melo.ui.glass.GlassSurface
import io.github.h1son5633.melo.ui.glass.MeloIcons
import io.github.h1son5633.melo.ui.glass.entrance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 歌单/专辑详情页（Apple Music 逆向骨架的 Compose 等效）：
 * - playlist_fragment_main_view 最外层 BlurTarget → Melo 场景层共享 layerBackdrop，
 *   本页在场景层内，底栏/圆按钮玻璃真采样本页背景；
 * - epoxy_layout_collection_page_uber_header → 3:4 全宽头图 + 动态封面模糊层 +
 *   渐变遮罩融进整页染色（官方歌单形态）；
 * - CoordinatorLayout/AppBarLayout/CollapsingToolbarLayout → LazyColumn 滚动驱动
 *   头图视差缩放渐隐、标题收进顶栏；
 * - PlaylistPageController 分段拼装 → LazyColumn 依次 header/按钮组/简介/歌曲行；
 * - 服务端 bgColor/textColor → 封面本地 Palette 取色等效，整页/播放胶囊/玻璃统一跟随。
 * 截图结构同时满足：
 * 封面取色沉浸式全屏背景、文字随明暗反色；顶部玻璃圆按钮（返回/分享/更多）；
 * 全幅大图头部渐变融进背景色，标题居中；随机圆钮 + 大胶囊播放 + 收藏圆钮；
 * 简介后曲目列表（小封面 + 排名 + 歌名/歌手 + ⋯ + 细分隔线）；
 * 滚动时大图视差渐隐、标题收进顶栏。
 */
@Composable
fun PlaylistScreen(
    viewModel: MainViewModel,
    playlist: PlaylistSummary,
    onBack: () -> Unit,
    onPlay: (List<Track>, Int) -> Unit,
    onPlayNext: (Track) -> Unit = {},
    onEnqueue: (Track) -> Unit = {},
    modifier: Modifier = Modifier,
    onThemeColor: (Color?) -> Unit = {},
    currentStableId: String? = null,
    isPlaying: Boolean = false,
) {
    val tracks by viewModel.playlistTracks.collectAsState()
    val playlistLoading by viewModel.playlistLoading.collectAsState()
    val playlistError by viewModel.playlistError.collectAsState()
    val savedPlaylists by viewModel.savedPlaylists.collectAsState()
    val playlistSaved = savedPlaylists.any {
        it.sourceId == playlist.sourceId && it.remoteId == playlist.remoteId
    }
    val context = LocalContext.current
    val listState = rememberLazyListState()
    // 不再嵌套全屏 playlistBackdrop 录制：sceneBackdrop 已包住整场景，
    // 再全屏录制一层 + hero 大模糊极易 GPU 内存/渲染卡退。顶钮改采背景层。
    var showMenu by remember { mutableStateOf(false) }
    var menuTrack by remember { mutableStateOf<Track?>(null) }
    var descExpanded by remember(playlist.remoteId) { mutableStateOf(false) }

    // 封面取色
    var dominant by remember(playlist.coverUrl) { mutableStateOf<Color?>(null) }
    LaunchedEffect(playlist.coverUrl) {
        val url = playlist.coverUrl ?: return@LaunchedEffect
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val loader = ImageLoader(context)
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .allowHardware(false)
                    .size(256, 256)
                    .build()
                val result = loader.execute(request) as? SuccessResult
                (result?.image as? BitmapDrawable)?.bitmap
            }.getOrNull()
        }
        if (bitmap != null) {
            val palette = withContext(Dispatchers.Default) {
                runCatching { Palette.from(bitmap).generate() }.getOrNull()
            }
            val swatch = palette?.vibrantSwatch ?: palette?.dominantSwatch
            if (swatch != null) dominant = Color(swatch.rgb)
        }
    }

    val fallback = Color(0xFF2A2A4A)
    val bgColor by animateColorAsState(
        targetValue = dominant ?: fallback,
        animationSpec = tween(600),
        label = "playlist-bg",
    )
    LaunchedEffect(bgColor) { onThemeColor(bgColor) }
    val darkBg = bgColor.luminance() < 0.42f
    val ink = if (darkBg) Color.White else Color(0xFF14141F)
    val inkSecondary = ink.copy(alpha = 0.72f)
    val playButtonBg = if (darkBg) Color.White else Color.Black
    val playButtonInk = if (darkBg) bgColor else Color.White

    val scrollOffset by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex == 0) {
                listState.firstVisibleItemScrollOffset.toFloat()
            } else {
                600f
            }
        }
    }
    val headerProgress = (scrollOffset / 420f).coerceIn(0f, 1f)
    val topBarTitleAlpha by animateFloatAsState(
        targetValue = if (headerProgress > 0.72f) 1f else 0f,
        animationSpec = tween(240),
        label = "playlist-topbar-title",
    )

    fun sharePlaylist() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Melo 歌单：${playlist.name}")
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "分享歌单"))
        }
    }

    // 收藏歌单本身（网易云账号订阅 + 本地资料库），不是批量收藏曲目
    fun toggleSavePlaylist() = viewModel.toggleSavedPlaylist(playlist)

    // 整页统一主题色（苹果 extend_color_background）：按钮行/描述/列表同底色，不许横带断层
    Box(
        modifier = modifier.fillMaxSize().background(bgColor),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 196.dp),
        ) {
            item(key = "hero", contentType = "hero") {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(0.78f)
                        .clip(androidx.compose.ui.graphics.RectangleShape),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    // 全幅大图，视差 + 渐隐
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            translationY = scrollOffset * 0.38f
                            alpha = 1f - headerProgress * 0.55f
                            val s = 1f + headerProgress * 0.06f
                            scaleX = s
                            scaleY = s
                        },
                    ) {
                        if (playlist.coverUrl != null) {
                            // 模糊铺底层用小图 + 降级模糊：全尺寸图 + 48dp 全屏 blur
                            // 与嵌套 backdrop 叠加极易 GPU 内存卡退
                            AsyncImage(
                                model = remember(playlist.coverUrl) {
                                    ImageRequest.Builder(context)
                                        .data(coverThumb(playlist.coverUrl, 200))
                                        .size(200, 200)
                                        .build()
                                },
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                                    .graphicsLayer { scaleX = 1.15f; scaleY = 1.15f }
                                    .blur(24.dp),
                            )
                            AsyncImage(
                                model = remember(playlist.coverUrl) {
                                    ImageRequest.Builder(context)
                                        .data(coverThumb(playlist.coverUrl, 800))
                                        .size(800, 800)
                                        .crossfade(420)
                                        .build()
                                },
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        // legibility_gradient：顶部 120dp 压暗，保状态栏/浮动按钮可读
                        Box(
                            Modifier.align(Alignment.TopCenter).fillMaxWidth().height(120.dp)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Black.copy(alpha = 0.28f), Color.Transparent),
                                    ),
                                ),
                        )
                    }
                    // extend_color_gradient：250dp 透明→底色，置于视差层外不随其淡出，
                    // 封面底部融进整页底色，与按钮行/列表无硬切
                    Box(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(250.dp)
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.55f to bgColor.copy(alpha = 0.55f),
                                    1f to bgColor,
                                ),
                            ),
                    )
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp)
                            .graphicsLayer {
                                alpha = 1f - headerProgress * 1.15f
                                translationY = -scrollOffset * 0.18f
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            playlist.name,
                            color = ink, fontSize = 28.sp, fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center, lineHeight = 34.sp,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            playlist.creator.ifBlank { "Melo 精选" },
                            color = ink, fontSize = 19.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 5.dp),
                        )
                        Text(
                            listOf(
                                if (playlist.trackCount > 0) "${playlist.trackCount} 首歌曲" else null,
                                if (tracks.isNotEmpty()) "已加载 ${tracks.size} 首" else null,
                            ).filterNotNull().joinToString(" · "),
                            color = inkSecondary, fontSize = 13.sp,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }

            item(key = "actions", contentType = "actions") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)
                        .entrance(0, "playlist-actions"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    GlassSurface(
                        modifier = Modifier.size(48.dp),
                        shape = CircleShape,
                        role = GlassRole.Card,
                        tint = bgColor,
                        haloScale = 1f,
                        pressScale = 0.08f,
                        onClick = { if (tracks.isNotEmpty()) onPlay(tracks.shuffled(), 0) },
                    ) {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            Icon(MeloIcons.Shuffle, "随机播放", tint = ink, modifier = Modifier.size(24.dp))
                        }
                    }
                    Box(
                        modifier = Modifier.size(width = 160.dp, height = 48.dp)
                            .clip(CircleShape)
                            .background(playButtonBg)
                            .clickable { if (tracks.isNotEmpty()) onPlay(tracks, 0) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(MeloIcons.Play, null, tint = playButtonInk, modifier = Modifier.size(20.dp))
                            Text(
                                "播放", color = playButtonInk, fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    GlassSurface(
                        modifier = Modifier.size(48.dp),
                        shape = CircleShape,
                        role = GlassRole.Card,
                        tint = bgColor,
                        haloScale = 1f,
                        pressScale = 0.08f,
                        onClick = { toggleSavePlaylist() },
                    ) {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                if (playlistSaved) MeloIcons.Check else MeloIcons.Plus,
                                if (playlistSaved) "取消收藏歌单" else "收藏歌单", tint = ink, modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }

            if (playlist.description.isNotBlank()) {
                item(key = "description", contentType = "description") {
                    Text(
                        playlist.description,
                        color = inkSecondary, fontSize = 15.sp, lineHeight = 21.sp,
                        maxLines = if (descExpanded) 6 else 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                            .clickable { descExpanded = !descExpanded }
                            .entrance(1, "playlist-desc"),
                    )
                }
            }

            if (tracks.isEmpty()) {
                item(key = "loading", contentType = "loading") {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        when {
                            playlistLoading -> {
                                androidx.compose.material3.CircularProgressIndicator(
                                    color = ink, modifier = Modifier.size(28.dp),
                                )
                                Text("正在加载歌单…", color = inkSecondary, fontSize = 14.sp)
                            }
                            playlistError != null -> {
                                Text("加载失败", color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Text(playlistError!!, color = inkSecondary, fontSize = 13.sp)
                                GlassSurface(
                                    shape = CircleShape, role = GlassRole.Card, tint = bgColor,
                                    haloScale = 1f, onClick = { viewModel.openPlaylist(playlist) },
                                ) {
                                    Text(
                                        "重试", color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
                                    )
                                }
                            }
                            else -> Text("这个歌单暂时没有歌曲", color = inkSecondary, fontSize = 14.sp)
                        }
                    }
                }
            }

            itemsIndexed(
                tracks,
                key = { _, track -> track.stableId },
                contentType = { _, _ -> "track" },
            ) { index, track ->
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onPlay(tracks, index) }
                            .padding(vertical = 9.dp, horizontal = 0.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(13.dp),
                    ) {
                        Box(
                            Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))
                                .background(ink.copy(alpha = 0.10f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(MeloIcons.Music, null, tint = inkSecondary, modifier = Modifier.size(20.dp))
                            if (track.artworkUrl != null) {
                                AsyncImage(
                                    // 网易云图片 CDN 缩略图参数，小图快载；失败露出占位图标
                                    coverThumb(track.artworkUrl, 120),
                                    null, contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(48.dp),
                                )
                            }
                            if (track.stableId == currentStableId) {
                                Box(
                                    Modifier.size(48.dp).background(Color.Black.copy(alpha = 0.30f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    PlayingBars(isPlaying = isPlaying)
                                }
                            }
                        }
                        Text(
                            "${index + 1}",
                            color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.size(width = 26.dp, height = 24.dp),
                            textAlign = TextAlign.Center,
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                track.title, color = ink, fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                track.artists, color = inkSecondary, fontSize = 13.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                Modifier.size(38.dp).clip(CircleShape)
                                    .clickable { menuTrack = track },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    MeloIcons.MoreVertical, "更多",
                                    tint = inkSecondary, modifier = Modifier.size(20.dp),
                                )
                            }
                            // 真菜单：绝对定位锚定 ⋯ 下方，松果玻璃 Popover，页面不跑位
                            if (menuTrack?.stableId == track.stableId) {
                                Popup(
                                    alignment = Alignment.TopEnd,
                                    offset = IntOffset(
                                        0,
                                        with(androidx.compose.ui.platform.LocalDensity.current) {
                                            42.dp.roundToPx()
                                        },
                                    ),
                                    onDismissRequest = { menuTrack = null },
                                    properties = PopupProperties(focusable = true),
                                ) {
                                    GlassSurface(
                                        modifier = Modifier.width(208.dp),
                                        shape = RoundedCornerShape(22.dp),
                                        role = GlassRole.Popover,
                                        sampling = GlassSampling.Chrome,
                                        tint = bgColor,
                                        haloScale = 0.8f,
                                    ) {
                                        Column(Modifier.padding(8.dp)) {
                                            MenuRow("下一首播放", ink) {
                                                menuTrack = null
                                                onPlayNext(track)
                                            }
                                            MenuRow("加入队列", ink) {
                                                menuTrack = null
                                                onEnqueue(track)
                                            }
                                            MenuRow(
                                                if (viewModel.isFavorite(track)) "取消收藏" else "收藏",
                                                ink,
                                            ) {
                                                menuTrack = null
                                                viewModel.toggleFavorite(track)
                                            }
                                            MenuRow("分享歌曲", ink) {
                                                menuTrack = null
                                                val intent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(
                                                        Intent.EXTRA_TEXT,
                                                        "Melo：${track.title} - ${track.artists}",
                                                    )
                                                }
                                                runCatching {
                                                    context.startActivity(
                                                        Intent.createChooser(intent, "分享歌曲"),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Box(
                        Modifier.fillMaxWidth().height(0.7.dp)
                            .background(ink.copy(alpha = 0.16f)),
                    )
                }
            }

            // footer：歌曲数 + 总时长（playlist_page_footer 等效）
            if (tracks.isNotEmpty()) {
                item(key = "footer", contentType = "footer") {
                    val totalMinutes = tracks.sumOf { it.durationMs } / 60000
                    Text(
                        "${tracks.size} 首歌" +
                            if (totalMinutes > 0) "，${totalMinutes / 60} 小时 ${totalMinutes % 60} 分钟" else "",
                        color = inkSecondary, fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
                    )
                }
            }
        }

        // 顶部玻璃圆按钮 + 收进顶栏的标题；滚动后顶栏垫整页实色，
        // 播放胶囊从其下滚过不重叠成团（苹果 floating elements + extend color）
        Row(
            Modifier.fillMaxWidth()
                // 沉浸顶栏：无实色带，滚动后仅渐变罩（底色→透明）保标题可读
                .background(
                    Brush.verticalGradient(
                        listOf(
                            bgColor.copy(alpha = (headerProgress * 1.2f).coerceIn(0f, 0.92f)),
                            bgColor.copy(alpha = (headerProgress * 0.55f).coerceIn(0f, 0.45f)),
                            Color.Transparent,
                        ),
                    ),
                )
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopCircleButton(MeloIcons.Back, "返回", ink, bgColor, onBack)
            Text(
                playlist.name,
                color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
                    .graphicsLayer { alpha = topBarTitleAlpha },
            )
            TopCircleButton(MeloIcons.Share, "分享", ink, bgColor) { sharePlaylist() }
            Spacer(Modifier.size(10.dp))
            Box {
                TopCircleButton(MeloIcons.MoreVertical, "更多", ink, bgColor) { showMenu = !showMenu }
                // 绝对定位浮层：锚定 ⋯ 按钮下方展开，顶部按钮纹丝不动；
                // 真玻璃 Popover 材质 + 主题染色，文字用 ink 保证对比
                if (showMenu) {
                    Popup(
                        alignment = Alignment.TopEnd,
                        offset = IntOffset(0, with(androidx.compose.ui.platform.LocalDensity.current) { 54.dp.roundToPx() }),
                        onDismissRequest = { showMenu = false },
                        properties = PopupProperties(focusable = true),
                    ) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = true,
                            enter = fadeIn(tween(180)) + scaleIn(
                                spring(dampingRatio = 0.82f, stiffness = 420f),
                                initialScale = 0.86f,
                                transformOrigin = TransformOrigin(1f, 0f),
                            ),
                            exit = fadeOut(tween(140)),
                        ) {
                            GlassSurface(
                                modifier = Modifier.width(196.dp),
                                shape = RoundedCornerShape(22.dp),
                                role = GlassRole.Popover,
                                sampling = GlassSampling.Chrome,
                                tint = bgColor,
                                haloScale = 0.8f,
                            ) {
                                Column(Modifier.padding(8.dp)) {
                                    MenuRow("播放全部", ink) {
                                        showMenu = false
                                        if (tracks.isNotEmpty()) onPlay(tracks, 0)
                                    }
                                    MenuRow("随机播放", ink) {
                                        showMenu = false
                                        if (tracks.isNotEmpty()) onPlay(tracks.shuffled(), 0)
                                    }
                                    MenuRow(
                                        if (playlistSaved) "取消收藏歌单" else "收藏歌单",
                                        ink,
                                    ) {
                                        showMenu = false
                                        toggleSavePlaylist()
                                    }
                                    MenuRow("分享歌单", ink) {
                                        showMenu = false
                                        sharePlaylist()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    tint: Color,
    theme: Color,
    onClick: () -> Unit,
) {
    GlassSurface(
        modifier = Modifier.size(46.dp),
        shape = CircleShape,
        role = GlassRole.Card,
        // 采背景层（封面氛围），不再嵌套全屏录制；tint 0.08 松果量级
        sampling = GlassSampling.Page,
        tint = theme,
        haloScale = 1f,
        pressScale = 0.09f,
        onClick = onClick,
    ) {
        Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
            Icon(icon, description, tint = tint, modifier = Modifier.size(21.dp))
        }
    }
}

@Composable
private fun MenuRow(label: String, ink: Color, onClick: () -> Unit) {
    Text(
        label, color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 11.dp),
    )
}

/** 网易云封面缩略参数，避免 hero 全尺寸解码 OOM；非网易云图原样返回并升 https。 */
private fun coverThumb(url: String, size: Int): String {
    val https = url.replaceFirst("http://", "https://")
    return if (https.contains("music.126.net") && !https.contains("param=")) {
        https + (if (https.contains("?")) "&" else "?") + "param=${size}y$size"
    } else {
        https
    }
}

private fun darken(color: Color, factor: Float): Color = Color(
    red = color.red * factor,
    green = color.green * factor,
    blue = color.blue * factor,
    alpha = color.alpha,
)

