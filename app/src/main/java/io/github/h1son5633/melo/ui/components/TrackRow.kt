package io.github.h1son5633.melo.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import io.github.h1son5633.melo.data.model.Track
import io.github.h1son5633.melo.ui.glass.GlassRole
import io.github.h1son5633.melo.ui.glass.GlassSurface
import io.github.h1son5633.melo.ui.glass.GlassTokens
import io.github.h1son5633.melo.ui.glass.LocalGlass
import io.github.h1son5633.melo.ui.glass.MeloIcons
import io.github.h1son5633.melo.ui.glass.formatDuration
import io.github.h1son5633.melo.ui.glass.onGlassColor
import kotlin.math.sin

/**
 * Apple Music 式列表行：56dp 封面 + 两行文字 + 右侧时长/更多。
 * 玻璃底采样背景渐变，按下鼓起；当前播放行显示律动条。
 */
@Composable
fun TrackRow(
    track: Track,
    onClick: () -> Unit,
    onMore: (() -> Unit)? = null,
    moreIcon: androidx.compose.ui.graphics.vector.ImageVector = MeloIcons.More,
    moreDescription: String = "更多",
    modifier: Modifier = Modifier,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    // 播放页队列行须采 playerBackdrop（播放页背景层），默认 Page 采主页背景会与播放页舞台脱节、看起来不是玻璃
    backdropOverride: com.kyant.backdrop.Backdrop? = null,
) {
    val context = LocalContext.current
    val artworkRequest = remember(track.artworkUrl) {
        track.artworkUrl?.let {
            ImageRequest.Builder(context).data(it).crossfade(280).build()
        }
    }
    GlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        role = GlassRole.ContentCard,
        fillAlpha = if (isCurrent) 1.3f else 1f,
        backdropOverride = backdropOverride,
        pressScale = 0.018f,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(14.dp))
                    .background(onGlassColor().copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                if (artworkRequest != null) {
                    AsyncImage(
                        model = artworkRequest, contentDescription = null,
                        contentScale = ContentScale.Crop, modifier = Modifier.size(56.dp),
                    )
                } else {
                    Icon(MeloIcons.Music, null, tint = onGlassColor().copy(alpha = 0.6f), modifier = Modifier.size(24.dp))
                }
                if (isCurrent) {
                    Box(
                        Modifier.size(56.dp).background(Color.Black.copy(alpha = 0.28f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        PlayingBars(isPlaying = isPlaying)
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    track.title,
                    color = if (isCurrent) GlassTokens.accent else onGlassColor(),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    track.artists, color = onGlassColor().copy(alpha = 0.62f), fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (track.durationMs > 0) {
                Text(
                    formatDuration(track.durationMs),
                    color = onGlassColor().copy(alpha = 0.45f), fontSize = 12.sp,
                )
            }
            if (onMore != null) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onMore),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        moreIcon, contentDescription = moreDescription,
                        tint = onGlassColor().copy(alpha = 0.7f),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

/** 当前播放律动条：三根竖条正弦律动，暂停时静止。 */
@Composable
fun PlayingBars(isPlaying: Boolean, modifier: Modifier = Modifier) {
    val env = LocalGlass.current
    val transition = rememberInfiniteTransition(label = "playing-bars")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "bars-phase",
    )
    Row(
        modifier = modifier.height(18.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        repeat(3) { index ->
            val fraction = if (isPlaying && !env.reduceMotion) {
                0.35f + 0.65f * (0.5f + 0.5f * sin(phase + index * 2.1f))
            } else {
                0.4f
            }
            Box(
                Modifier.width(3.5.dp).height((18f * fraction).dp)
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
    }
}
