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
    var origin: Rect? = null
        private set
    var coverUrl: String? = null
        private set

    fun record(playlist: PlaylistSummary, bounds: Rect) {
        if (boundsByKey.size > 200) boundsByKey.clear()
        boundsByKey[playlist.sourceId + ":" + playlist.remoteId] = bounds
    }

    fun capture(playlist: PlaylistSummary) {
        origin = boundsByKey[playlist.sourceId + ":" + playlist.remoteId]
        coverUrl = playlist.coverUrl
    }
}

/** 挂在歌单卡封面容器上，持续记录其根坐标 bounds。 */
fun Modifier.playlistMorphSource(playlist: PlaylistSummary): Modifier =
    this.onGloballyPositioned { PlaylistMorphOrigin.record(playlist, it.boundsInRoot()) }
