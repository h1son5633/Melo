package io.github.h1son5633.melo.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.h1son5633.melo.data.model.PlaylistSummary
import io.github.h1son5633.melo.data.model.Track
import io.github.h1son5633.melo.ui.MainViewModel
import io.github.h1son5633.melo.ui.components.TrackRow
import io.github.h1son5633.melo.ui.glass.GlassSearchField
import io.github.h1son5633.melo.ui.glass.GlassSegmented
import io.github.h1son5633.melo.ui.glass.GlassSurface
import io.github.h1son5633.melo.ui.glass.onGlassColor

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    viewModel: MainViewModel,
    onPlay: (List<Track>, Int) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    val search by viewModel.search.collectAsState()
    Column(modifier = modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Text("搜索", color = onGlassColor(), fontSize = 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 24.dp, bottom = 16.dp))
        GlassSearchField(
            value = search.query,
            onValueChange = { viewModel.updateSearchQuery(it) },
            placeholder = "搜索歌曲、专辑、歌手、歌单",
            modifier = Modifier.fillMaxWidth(),
        )
        androidx.compose.foundation.layout.Spacer(Modifier.size(12.dp))
        GlassSegmented(
            options = listOf("歌曲", "专辑", "歌手", "歌单"),
            selectedIndex = search.typeIndex,
            onSelect = { viewModel.updateSearchType(it) },
            modifier = Modifier.fillMaxWidth(),
        )
        GlassSurface(
            modifier = Modifier.padding(top = 12.dp),
            shape = RoundedCornerShape(20.dp),
            onClick = { viewModel.performSearch() },
        ) {
            Text(
                "搜索", color = onGlassColor(), fontSize = 15.sp,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
            )
        }

        if (search.tracks.isEmpty() && search.playlists.isEmpty() && search.history.isNotEmpty()) {
            Text("搜索历史", color = onGlassColor(), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                search.history.forEach { item ->
                    GlassSurface(shape = RoundedCornerShape(18.dp), onClick = {
                        viewModel.updateSearchQuery(item); viewModel.performSearch()
                    }) {
                        Text(item, color = onGlassColor(), fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 16.dp, bottom = 190.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (search.typeIndex == 3) {
                items(search.playlists, key = { it.remoteId }, contentType = { "playlist" }) { playlist ->
                    GlassSurface(
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
                        fillAlpha = 0.55f, onClick = { onOpenPlaylist(playlist) },
                    ) {
                        Row(Modifier.padding(12.dp)) {
                            if (playlist.coverUrl != null) {
                                AsyncImage(playlist.coverUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)))
                            }
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(playlist.name, color = onGlassColor(), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${playlist.trackCount} 首", color = onGlassColor().copy(alpha = 0.65f), fontSize = 13.sp)
                            }
                        }
                    }
                }
            } else {
                items(search.tracks, key = { it.stableId }, contentType = { "track" }) { track ->
                    TrackRow(track = track, onClick = { onPlay(search.tracks, search.tracks.indexOf(track)) })
                }
            }
        }
    }
}
