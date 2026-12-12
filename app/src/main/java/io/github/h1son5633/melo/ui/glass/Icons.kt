package io.github.h1son5633.melo.ui.glass

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * 应用内图标：与松果同一套 Material 实心图标（material-icons-extended），
 * 底栏四格照 Apple Music 截图的实心粗线条风格（房子/四宫格/资料库/放大镜），
 * 全应用统一风格与比例，不再手绘细线。
 */
object MeloIcons {
    val Home: ImageVector = Icons.Filled.Home
    val Browse: ImageVector = Icons.Filled.GridView
    val Library: ImageVector = Icons.Filled.LibraryMusic
    val Search: ImageVector = Icons.Filled.Search
    val ListenNow: ImageVector = Icons.Filled.PlayArrow
    val Play: ImageVector = Icons.Filled.PlayArrow
    val Pause: ImageVector = Icons.Filled.Pause
    val Previous: ImageVector = Icons.Filled.SkipPrevious
    val Next: ImageVector = Icons.Filled.SkipNext
    val Heart: ImageVector = Icons.Filled.FavoriteBorder
    val HeartFilled: ImageVector = Icons.Filled.Favorite
    val Shuffle: ImageVector = Icons.Filled.Shuffle
    val Repeat: ImageVector = Icons.Filled.Repeat
    val RepeatOne: ImageVector = Icons.Filled.RepeatOne
    val More: ImageVector = Icons.Filled.MoreHoriz
    val MoreVertical: ImageVector = Icons.Filled.MoreVert
    val Back: ImageVector = Icons.AutoMirrored.Filled.ArrowBack
    val Share: ImageVector = Icons.Filled.Share
    val Plus: ImageVector = Icons.Filled.Add
    val Check: ImageVector = Icons.Filled.Check
    val Close: ImageVector = Icons.Filled.Close
    val ChevronDown: ImageVector = Icons.Filled.KeyboardArrowDown
    val List: ImageVector = Icons.AutoMirrored.Filled.QueueMusic
    val Lyrics: ImageVector = Icons.Filled.Lyrics
    val Quality: ImageVector = Icons.Filled.GraphicEq
    val Settings: ImageVector = Icons.Filled.Settings
    val User: ImageVector = Icons.Filled.Person
    val Music: ImageVector = Icons.Filled.MusicNote
    val Moon: ImageVector = Icons.Filled.DarkMode
    val Queue: ImageVector = Icons.AutoMirrored.Filled.List
}
