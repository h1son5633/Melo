package io.github.h1son5633.melo.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.h1son5633.melo.data.model.Track
import io.github.h1son5633.melo.ui.MainViewModel
import io.github.h1son5633.melo.ui.components.TrackRow
import io.github.h1son5633.melo.ui.glass.GlassSegmented
import io.github.h1son5633.melo.ui.glass.onGlassColor

@Composable
fun LibraryScreen(
    viewModel: MainViewModel,
    onPlay: (List<Track>, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val favorites by viewModel.favorites.collectAsState()
    val history by viewModel.history.collectAsState()
    val local by viewModel.localTracks.collectAsState()
    var tab by remember { mutableStateOf(0) }
    val tracks = when (tab) { 0 -> favorites; 1 -> history; else -> local }

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Text("资料库", color = onGlassColor(), fontSize = 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 24.dp, bottom = 16.dp))
        GlassSegmented(
            options = listOf("我喜欢", "最近播放", "本地音乐"),
            selectedIndex = tab,
            onSelect = { tab = it; if (it == 2) viewModel.loadLocalTracks() },
            modifier = Modifier.fillMaxWidth(),
        )
        if (tracks.isEmpty()) {
            Text(
                when (tab) { 0 -> "还没有喜欢的歌曲"; 1 -> "还没有播放记录"; else -> "没有扫描到本地音乐（需要音频权限）" },
                color = onGlassColor().copy(alpha = 0.6f), fontSize = 14.sp,
                modifier = Modifier.padding(top = 24.dp),
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 16.dp, bottom = 190.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(tracks, key = { it.stableId }, contentType = { "track" }) { track ->
                TrackRow(track = track, onClick = { onPlay(tracks, tracks.indexOf(track)) })
            }
        }
    }
}
