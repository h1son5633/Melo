package io.github.h1son5633.melo.ui.playlist

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import io.github.h1son5633.melo.data.model.PlaylistSummary

/**
 * 松果 ReferenceCardMorph / SongPlayerOrigin 等效：记录被点歌单卡封面
 * 在根坐标系的 bounds，歌单页头图从源位置/尺寸/圆角 morph 展开，
 * 返回反向收回源卡。所有歌单入口共用同一记录。
 */
object PlaylistMorphOrigin {
    private val boundsByKey = mutableMapOf<String, Rect>()
    private val radiusByKey = mutableMapOf<String, Float>()
    var origin: Rect? = null
        private set
    var originRadiusDp: Float = 24f
        private set
    var coverUrl: String? = null
        private set

    fun record(playlist: PlaylistSummary, bounds: Rect, radiusDp: Float = 24f) {
        if (!bounds.isValid()) return
        if (boundsByKey.size > 200) { boundsByKey.clear(); radiusByKey.clear() }
        boundsByKey[playlist.sourceId + ":" + playlist.remoteId] = bounds
        radiusByKey[playlist.sourceId + ":" + playlist.remoteId] = radiusDp
    }

    fun capture(playlist: PlaylistSummary) {
        // bounds 无效/缺失时跳过 morph 直接打开，绝不让飞行层用坏坐标布局
        origin = boundsByKey[playlist.sourceId + ":" + playlist.remoteId]
            ?.takeIf { it.isValid() }
        originRadiusDp = radiusByKey[playlist.sourceId + ":" + playlist.remoteId] ?: 24f
        coverUrl = playlist.coverUrl?.takeIf { it.isNotBlank() }
    }

    private fun Rect.isValid(): Boolean =
        width > 1f && height > 1f &&
            left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite() &&
            width < 10000f && height < 10000f
}

/** 挂在歌单卡封面容器上，持续记录其根坐标 bounds。 */
fun Modifier.playlistMorphSource(playlist: PlaylistSummary, radiusDp: Float = 24f): Modifier =
    this.onGloballyPositioned { PlaylistMorphOrigin.record(playlist, it.boundsInRoot(), radiusDp) }
