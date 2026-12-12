package io.github.h1son5633.melo.data.model

import androidx.compose.runtime.Immutable

/** 统一曲目模型，字段语义对齐 MusicOne SourceContract 的 SourceTrack / PlaybackAddress。 */
@Immutable
data class Track(
    val sourceId: String,
    val remoteId: String,
    val title: String,
    val artists: String,
    val album: String = "",
    val artworkUrl: String? = null,
    val durationMs: Long = 0L,
    /** 音源私有解析参数（如酷狗 hash），不含任何凭据。 */
    val opaque: Map<String, String> = emptyMap(),
) {
    val stableId: String get() = "$sourceId:$remoteId"
}

@Immutable
data class PlaylistSummary(
    val sourceId: String,
    val remoteId: String,
    val name: String,
    val coverUrl: String? = null,
    val trackCount: Int = 0,
    val creator: String = "",
    val description: String = "",
)

@Immutable
data class AccountInfo(
    val id: String,
    val displayName: String,
    val avatarUrl: String? = null,
)

data class PlaybackAddress(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val alternatives: List<String> = emptyList(),
    val cacheIdentity: String,
    val expiresAtEpochMs: Long? = null,
) {
    fun isValid(nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        expiresAtEpochMs == null || expiresAtEpochMs > nowEpochMs

    fun playableUrls(): List<String> = listOf(url) + alternatives.filter { it.isNotBlank() }

    fun urlAt(index: Int): String? = playableUrls().getOrNull(index)
}

data class LyricLine(val timeMs: Long, val text: String, val translation: String? = null)

data class Lyrics(val lines: List<LyricLine>, val wordTimed: Boolean = false)

enum class SessionStatus { GUEST, AUTHENTICATED, EXPIRED }

class PlaybackPermissionException(message: String) : Exception(message)
class SessionExpiredException(message: String = "登录已过期") : Exception(message)
