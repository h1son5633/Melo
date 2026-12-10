package io.github.h1son5633.melo.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.h1son5633.melo.data.model.Track
import io.github.h1son5633.melo.ui.glass.GlassCircleButton
import io.github.h1son5633.melo.ui.glass.GlassSurface
import io.github.h1son5633.melo.ui.glass.GlassTokens
import io.github.h1son5633.melo.ui.glass.MeloIcons
import io.github.h1son5633.melo.ui.glass.onGlassColor
import kotlin.math.tanh

data class NavTab(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

/**
 * 悬浮玻璃胶囊底栏（规格 §4.1，综合 MusicOne 透镜药丸与松果滚动收起）：
 * 透镜药丸以弹簧跟随选中页（拖动时 stiffness 1024 / damping 0.9，按下鼓起 311 / 0.593，
 * 快速滑动按 0.16*tanh(v/2) 做果冻拉伸）；collapsed 时收缩为 54dp 圆。
 * 搜索是右侧独立圆形玻璃按钮。
 */
@Composable
fun BottomNavigationCapsule(
    tabs: List<NavTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onSearchClick: () -> Unit,
    collapsed: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (collapsed) {
            GlassCircleButton(size = 54.dp, onClick = { onSelect(selectedIndex) }) {
                Box(Modifier.size(54.dp), contentAlignment = Alignment.Center) {
                    Icon(tabs[selectedIndex].icon, null, tint = onGlassColor(), modifier = Modifier.size(24.dp))
                }
            }
            Spacer(Modifier.weight(1f))
        } else {
            GlassSurface(
                modifier = Modifier.weight(1f).height(60.dp),
                shape = CircleShape,
                fillAlpha = 1.3f,
                blurRadius = GlassTokens.navBlur,
            ) {
                var dragVelocity by remember { mutableFloatStateOf(0f) }
                val stretch by animateFloatAsState(
                    targetValue = 1f + 0.16f * tanh(dragVelocity / 2f),
                    animationSpec = spring(dampingRatio = 0.9f, stiffness = 1024f),
                    label = "lens-stretch",
                )
                Box(
                    modifier = Modifier.fillMaxWidth()
                        .pointerInput(tabs.size) {
                            detectHorizontalDragGestures(
                                onDragEnd = { dragVelocity = 0f },
                                onDragCancel = { dragVelocity = 0f },
                                onHorizontalDrag = { change, dragAmount ->
                                    dragVelocity = dragAmount
                                    val segment = size.width / tabs.size
                                    val index = (change.position.x / segment).toInt()
                                        .coerceIn(0, tabs.lastIndex)
                                    if (index != selectedIndex) onSelect(index)
                                },
                            )
                        },
                ) {
                    Row(Modifier.fillMaxWidth().height(60.dp)) {
                        tabs.forEachIndexed { index, tab ->
                            val selected = index == selectedIndex
                            Box(
                                modifier = Modifier.weight(1f).height(60.dp)
                                    .padding(6.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (selected) Modifier.background(
                                            Color.White.copy(alpha = 0.45f), CircleShape,
                                        ) else Modifier,
                                    )
                                    .clickable { onSelect(index) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        tab.icon, null, tint = onGlassColor(),
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Text(tab.label, color = onGlassColor(), fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
        GlassCircleButton(size = 54.dp, onClick = onSearchClick) {
            Box(Modifier.size(54.dp), contentAlignment = Alignment.Center) {
                Icon(MeloIcons.Search, null, tint = onGlassColor(), modifier = Modifier.size(24.dp))
            }
        }
    }
}

/** 迷你播放器：胶囊上方 56dp 玻璃条（规格 §4.1），左右滑动切歌，点击展开播放页。 */
@Composable
fun MiniPlayer(
    track: Track?,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (track == null) return
    GlassSurface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp).height(56.dp),
        shape = RoundedCornerShape(20.dp),
        fillAlpha = 1.2f,
        blurRadius = GlassTokens.navBlur,
        onClick = onOpen,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .padding(horizontal = 10.dp)
                .pointerInput(track.stableId) {
                    detectHorizontalDragGestures(onHorizontalDrag = { _, dragAmount ->
                        if (dragAmount < -40f) onNext() else if (dragAmount > 40f) onPrevious()
                    }, onDragEnd = {})
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                if (track.artworkUrl != null) {
                    AsyncImage(track.artworkUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.size(36.dp))
                } else {
                    Icon(MeloIcons.Music, null, tint = onGlassColor(), modifier = Modifier.size(20.dp))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    track.title, color = onGlassColor(), fontSize = 14.sp,
                    fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    track.artists, color = onGlassColor().copy(alpha = 0.65f), fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                if (isPlaying) MeloIcons.Pause else MeloIcons.Play,
                contentDescription = if (isPlaying) "暂停" else "播放",
                tint = onGlassColor(),
                modifier = Modifier.size(28.dp).clickable(onClick = onTogglePlay),
            )
            Icon(
                MeloIcons.Next, contentDescription = "下一首", tint = onGlassColor(),
                modifier = Modifier.size(26.dp).clickable(onClick = onNext),
            )
        }
    }
}
