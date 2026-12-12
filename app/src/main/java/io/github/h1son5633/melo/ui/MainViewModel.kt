package io.github.h1son5633.melo.ui

import android.app.Application
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.h1son5633.melo.data.local.FavoriteEntity
import io.github.h1son5633.melo.data.local.MeloDatabase
import io.github.h1son5633.melo.data.local.SessionStore
import io.github.h1son5633.melo.data.model.AccountInfo
import io.github.h1son5633.melo.data.model.Lyrics
import io.github.h1son5633.melo.data.model.PlaylistSummary
import io.github.h1son5633.melo.data.model.SessionStatus
import io.github.h1son5633.melo.data.model.Track
import io.github.h1son5633.melo.source.HomeFeed
import io.github.h1son5633.melo.source.MusicSource
import io.github.h1son5633.melo.source.QrChallenge
import io.github.h1son5633.melo.source.QrStatus
import io.github.h1son5633.melo.source.SearchType
import io.github.h1son5633.melo.source.SourceRegistry
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject

data class SettingsState(
    val themeMode: Int = 0, // 0 跟随系统 1 浅色 2 深色
    val glassStrength: Float = 0.7f,
    val reduceMotion: Boolean = false,
    val reduceTransparency: Boolean = false,
    val quality: String = "high",
    val cacheMb: Int = 512,
    val ncblListenSyncEnabled: Boolean = true,
)

data class HomeUiState(val loading: Boolean = true, val feed: HomeFeed? = null, val error: String? = null, val needsLogin: Boolean = false)

data class SearchUiState(
    val query: String = "",
    val typeIndex: Int = 0,
    val loading: Boolean = false,
    val tracks: List<Track> = emptyList(),
    val playlists: List<PlaylistSummary> = emptyList(),
    val history: List<String> = emptyList(),
    val error: String? = null,
)

data class AuthUiState(
    val qr: QrChallenge? = null,
    val qrStatus: QrStatus? = null,
    val phone: String = "",
    val smsSent: Boolean = false,
    /** 发送验证码冷却剩余秒数，>0 时禁止重复发送。 */
    val smsCountdown: Int = 0,
    val message: String? = null,
    val busy: Boolean = false,
    /** 登录成功事件：弹层据此自动关闭，主页已在拉推荐、账号圆已刷新头像。 */
    val loggedIn: Boolean = false,
)

@HiltViewModel
class MainViewModel @Inject constructor(
    application: Application,
    private val registry: SourceRegistry,
    private val database: MeloDatabase,
    private val store: SessionStore,
) : AndroidViewModel(application) {

    val sources: List<MusicSource> = registry.all()

    private val _sourceId = MutableStateFlow("netease")
    val sourceId: StateFlow<String> = _sourceId.asStateFlow()
    val source: MusicSource get() = registry.get(_sourceId.value)

    private val _settings = MutableStateFlow(SettingsState())
    val settings: StateFlow<SettingsState> = _settings.asStateFlow()

    private val _home = MutableStateFlow(HomeUiState())
    val home: StateFlow<HomeUiState> = _home.asStateFlow()

    private val _search = MutableStateFlow(SearchUiState())
    val search: StateFlow<SearchUiState> = _search.asStateFlow()

    private val _auth = MutableStateFlow(AuthUiState())
    val auth: StateFlow<AuthUiState> = _auth.asStateFlow()

    private val _account = MutableStateFlow<AccountInfo?>(null)
    val account: StateFlow<AccountInfo?> = _account.asStateFlow()

    private val _sessionStatus = MutableStateFlow(SessionStatus.GUEST)
    val sessionStatus: StateFlow<SessionStatus> = _sessionStatus.asStateFlow()

    private val _lyrics = MutableStateFlow<Lyrics?>(null)
    val lyrics: StateFlow<Lyrics?> = _lyrics.asStateFlow()

    private val _playlistTracks = MutableStateFlow<List<Track>>(emptyList())
    val playlistTracks: StateFlow<List<Track>> = _playlistTracks.asStateFlow()
    private val _playlistLoading = MutableStateFlow(false)
    val playlistLoading: StateFlow<Boolean> = _playlistLoading.asStateFlow()
    private val _playlistError = MutableStateFlow<String?>(null)
    val playlistError: StateFlow<String?> = _playlistError.asStateFlow()

    private val _localTracks = MutableStateFlow<List<Track>>(emptyList())
    val localTracks: StateFlow<List<Track>> = _localTracks.asStateFlow()
    // 本地音乐只在用户主动点「加载本地音乐」后才扫描，默认不读音频库
    private val _localLoaded = MutableStateFlow(false)
    val localLoaded: StateFlow<Boolean> = _localLoaded.asStateFlow()

    val favorites: StateFlow<List<Track>> = database.dao().observeFavorites()
        .map { list -> list.map { it.toTrack() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val history: StateFlow<List<Track>> = database.dao().observeHistory()
        .map { list -> list.map { it.toTrack() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val savedPlaylists: StateFlow<List<PlaylistSummary>> =
        database.dao().observeSavedPlaylists()
            .map { list ->
                list.map {
                    PlaylistSummary(
                        sourceId = it.sourceId, remoteId = it.remoteId, name = it.name,
                        coverUrl = it.coverUrl, trackCount = it.trackCount,
                        creator = it.creator, description = it.description,
                    )
                }
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun isPlaylistSaved(playlist: PlaylistSummary): Boolean =
        savedPlaylists.value.any {
            it.sourceId == playlist.sourceId && it.remoteId == playlist.remoteId
        }

    /** 收藏歌单本身：网易云已登录走账号订阅接口；本地资料库同步留一份可打开。
     *  绝不批量收藏曲目。 */
    fun toggleSavedPlaylist(playlist: PlaylistSummary) {
        viewModelScope.launch {
            val save = !isPlaylistSaved(playlist)
            runCatching { registry.get(playlist.sourceId).setPlaylistSaved(playlist, save) }
            runCatching {
                val dao = database.dao()
                val key = playlist.sourceId + ":" + playlist.remoteId
                if (save) {
                    dao.upsertSavedPlaylist(
                        io.github.h1son5633.melo.data.local.SavedPlaylistEntity(
                            key = key, sourceId = playlist.sourceId,
                            remoteId = playlist.remoteId, name = playlist.name,
                            coverUrl = playlist.coverUrl, trackCount = playlist.trackCount,
                            creator = playlist.creator, description = playlist.description,
                            savedAtEpochMs = System.currentTimeMillis(),
                        ),
                    )
                } else {
                    dao.removeSavedPlaylist(key)
                }
            }
        }
    }

    fun clearFavorites() {
        viewModelScope.launch { runCatching { database.dao().clearFavorites() } }
    }

    private var qrJob: Job? = null

    init {
        viewModelScope.launch {
          runCatching {
            store.getPlain("settings.theme")?.toIntOrNull()?.let { v ->
                _settings.value = _settings.value.copy(themeMode = v)
            }
            store.getPlain("settings.glass")?.toFloatOrNull()?.let { v ->
                _settings.value = _settings.value.copy(glassStrength = v)
            }
            store.getPlain("settings.reduceMotion")?.toBooleanStrictOrNull()?.let { v ->
                _settings.value = _settings.value.copy(reduceMotion = v)
            }
            store.getPlain("settings.reduceTransparency")?.toBooleanStrictOrNull()?.let { v ->
                _settings.value = _settings.value.copy(reduceTransparency = v)
            }
            store.getPlain("settings.quality")?.let { v ->
                _settings.value = _settings.value.copy(quality = v)
            }
            store.getPlain("settings.cacheMb")?.toIntOrNull()?.let { v ->
                _settings.value = _settings.value.copy(cacheMb = v.coerceIn(64, 2048))
            }
            store.getPlain("settings.ncblListenSync")?.toBooleanStrictOrNull()?.let { v ->
                _settings.value = _settings.value.copy(ncblListenSyncEnabled = v)
            }
            // 平台由账号决定：上次在账号里选的平台优先；该平台没登录而另一平台
            // 已登录则切到已登录的；都没登录默认网易云。页面上不再有音源选择器。
            val stored = store.getPlain("source.current")
            val loggedIn = sources.filter { src ->
                runCatching { src.sessionStatus() }.getOrDefault(SessionStatus.GUEST) ==
                    SessionStatus.AUTHENTICATED
            }.map { it.id }
            _sourceId.value = when {
                stored != null && stored in loggedIn -> stored
                loggedIn.isNotEmpty() -> loggedIn.first()
                stored != null && sources.any { it.id == stored } -> stored
                else -> "netease"
            }
            store.getPlain("search.history")?.let { raw ->
                runCatching {
                    val arr = org.json.JSONArray(raw)
                    _search.value = _search.value.copy(
                        history = (0 until arr.length()).map { arr.optString(it) },
                    )
                }
            }
          }
            loadHome()
            refreshAccount()
        }
    }

    /** 仅账号选择（底栏账号圆圈弹层）调用：选/登哪个平台，全 App 就走哪个平台。 */
    fun selectSource(id: String) {
        if (_sourceId.value == id) return
        _sourceId.value = id
        // 切平台停掉旧平台扫码轮询，清掉旧二维码/提示，避免串台
        qrJob?.cancel()
        _auth.value = _auth.value.copy(
            qr = null, qrStatus = null, message = null, busy = false, loggedIn = false,
        )
        viewModelScope.launch { store.putPlain("source.current", id) }
        loadHome()
        refreshAccount()
    }

    fun loadHome() {
        viewModelScope.launch {
            // 松果同款：未登录不拉匿名个性化数据，主页显示「登录后显示」
            val status = runCatching { source.sessionStatus() }.getOrDefault(SessionStatus.GUEST)
            _sessionStatus.value = status
            if (status != SessionStatus.AUTHENTICATED) {
                _home.value = HomeUiState(loading = false, feed = null, needsLogin = true)
                return@launch
            }
            // 先读上次快照（规格 §4.2：启动先显示缓存再静默刷新）
            val cached = store.getPlain("home.snapshot.${_sourceId.value}")
            if (cached != null && _home.value.feed == null) {
                runCatching { parseHomeSnapshot(cached) }.getOrNull()?.let {
                    _home.value = HomeUiState(loading = false, feed = it)
                }
            }
            _home.value = _home.value.copy(loading = _home.value.feed == null)
            runCatching { source.homeFeed() }
                .onSuccess { rawFeed ->
                    // 去重防 Lazy 重复 key 组合期崩溃；空 feed 不覆盖旧快照
                    val feed = HomeFeed(
                        rawFeed.dailyTracks.filter { it.remoteId.isNotBlank() && it.remoteId != "0" }
                            .distinctBy { it.stableId },
                        rawFeed.playlists.filter { it.remoteId.isNotBlank() && it.remoteId != "0" }
                            .distinctBy { it.sourceId + it.remoteId },
                    )
                    if (feed.dailyTracks.isEmpty() && feed.playlists.isEmpty() && _home.value.feed != null) {
                        _home.value = _home.value.copy(loading = false)
                    } else {
                        _home.value = HomeUiState(
                            loading = false, feed = feed,
                            error = if (feed.dailyTracks.isEmpty() && feed.playlists.isEmpty()) {
                                "暂时没有推荐内容，检查网络后重试"
                            } else {
                                null
                            },
                        )
                        if (feed.dailyTracks.isNotEmpty() || feed.playlists.isNotEmpty()) {
                            runCatching {
                                store.putPlain("home.snapshot.${_sourceId.value}", homeSnapshotJson(feed))
                            }
                        }
                    }
                }
                .onFailure { error ->
                    _home.value = _home.value.copy(
                        loading = false,
                        error = if (_home.value.feed == null) (error.message ?: "首页加载失败") else null,
                    )
                }
        }
    }

    fun refreshAccount() {
        viewModelScope.launch { refreshAccountNow() }
    }

    /** 刷新账号并在已登录时拉主页推荐；返回账号（头像供底栏账号圆显示）。 */
    private suspend fun refreshAccountNow(): AccountInfo? {
        _sessionStatus.value = runCatching { source.sessionStatus() }.getOrDefault(SessionStatus.GUEST)
        _account.value = runCatching { source.account() }.getOrNull()
        if (_sessionStatus.value == SessionStatus.AUTHENTICATED) {
            loadHome()
        }
        return _account.value
    }

    /** 登录成功统一收尾：刷新账号头像 + 主页拉推荐 + 通知弹层关闭。 */
    private suspend fun onLoginSuccess(message: String) {
        refreshAccountNow()
        _auth.value = _auth.value.copy(busy = false, message = message, loggedIn = true)
    }

    fun consumeLoggedIn() {
        _auth.value = _auth.value.copy(loggedIn = false)
    }

    fun logout() {
        viewModelScope.launch {
            runCatching { source.logout() }
            _account.value = null
            _sessionStatus.value = SessionStatus.GUEST
            _home.value = HomeUiState(loading = false, feed = null, needsLogin = true)
        }
    }

    fun startQrLogin() {
        qrJob?.cancel()
        val forSource = _sourceId.value
        viewModelScope.launch {
            _auth.value = _auth.value.copy(busy = true, message = null, loggedIn = false)
            val challenge = runCatching { source.beginQrLogin() }.getOrNull()
            if (_sourceId.value != forSource) return@launch
            if (challenge == null) {
                _auth.value = _auth.value.copy(
                    busy = false, qr = null, qrStatus = null,
                    message = "该音源请使用网页登录",
                )
                return@launch
            }
            _auth.value = _auth.value.copy(
                busy = false, qr = challenge, qrStatus = QrStatus.WAITING,
            )
            qrJob = viewModelScope.launch {
                repeat(90) {
                    delay(2000)
                    if (_sourceId.value != forSource) return@launch
                    val status = runCatching { source.pollQrLogin(challenge.key) }
                        .getOrDefault(QrStatus.WAITING)
                    _auth.value = _auth.value.copy(qrStatus = status)
                    when (status) {
                        QrStatus.SUCCESS -> { onLoginSuccess("登录成功"); return@launch }
                        QrStatus.EXPIRED -> { startQrLogin(); return@launch }
                        else -> Unit
                    }
                }
            }
        }
    }

    fun updatePhone(phone: String) {
        val digits = phone.filter { it.isDigit() }.take(11)
        _auth.value = _auth.value.copy(phone = digits)
    }

    private var smsCountdownJob: Job? = null

    fun sendSms() {
        val state = _auth.value
        if (state.busy || state.smsCountdown > 0) return
        val phone = state.phone.trim()
        if (!PHONE_REGEX.matches(phone)) {
            _auth.value = state.copy(message = "请输入正确的 11 位手机号")
            return
        }
        _auth.value = state.copy(busy = true, message = null)
        viewModelScope.launch {
            val result = runCatching { source.sendSmsCode(phone) }
                .getOrElse { e ->
                    io.github.h1son5633.melo.source.AuthResult(
                        false, null, "验证码发送失败：${e.message ?: "网络异常"}",
                    )
                }
            if (result.success) {
                _auth.value = _auth.value.copy(
                    busy = false, smsSent = true, smsCountdown = 60,
                    message = result.message,
                )
                smsCountdownJob?.cancel()
                smsCountdownJob = viewModelScope.launch {
                    while (_auth.value.smsCountdown > 0) {
                        delay(1000)
                        _auth.value = _auth.value.copy(
                            smsCountdown = (_auth.value.smsCountdown - 1).coerceAtLeast(0),
                        )
                    }
                }
            } else {
                _auth.value = _auth.value.copy(
                    busy = false, smsSent = false, message = result.message,
                )
            }
        }
    }

    fun loginSms(code: String) {
        val state = _auth.value
        if (state.busy) return
        val phone = state.phone.trim()
        val smsCode = code.filter { it.isDigit() }
        when {
            !PHONE_REGEX.matches(phone) -> {
                _auth.value = state.copy(message = "请输入正确的 11 位手机号"); return
            }
            smsCode.length !in 4..6 -> {
                _auth.value = state.copy(message = "请输入 4–6 位验证码"); return
            }
        }
        _auth.value = state.copy(busy = true, message = null)
        viewModelScope.launch {
            val result = runCatching { source.loginWithSms(phone, smsCode) }
                .getOrElse { e ->
                    io.github.h1son5633.melo.source.AuthResult(
                        false, null, "登录失败：${e.message ?: "网络异常"}",
                    )
                }
            if (result.success) {
                onLoginSuccess(result.message)
            } else {
                _auth.value = _auth.value.copy(busy = false, message = result.message)
            }
        }
    }

    fun onWebLoginFinished(sourceIdForLogin: String) {
        viewModelScope.launch {
            _auth.value = _auth.value.copy(busy = true, message = null)
            val cookie = store.getSecret("web.cookies.$sourceIdForLogin")
            if (cookie.isNullOrBlank()) {
                _auth.value = _auth.value.copy(
                    busy = false,
                    message = "网页登录未拿到登录状态，请重试",
                )
                return@launch
            }
            val target = registry.get(sourceIdForLogin)
            val imported = runCatching { target.importWebCookies(cookie) }.isSuccess
            val account = if (imported) runCatching { target.account() }.getOrNull() else null
            if (account == null) {
                _auth.value = _auth.value.copy(
                    busy = false,
                    message = "网页登录凭据未通过账号校验，请重新登录",
                )
                return@launch
            }
            // 网页登录了哪个平台，当前平台就切到哪个；账号已验过，直接收尾
            if (_sourceId.value != sourceIdForLogin) {
                _sourceId.value = sourceIdForLogin
                store.putPlain("source.current", sourceIdForLogin)
            }
            _account.value = account
            _sessionStatus.value = SessionStatus.AUTHENTICATED
            loadHome()
            _auth.value = _auth.value.copy(
                busy = false, message = "登录成功", loggedIn = true,
            )
        }
    }

    private companion object {
        val PHONE_REGEX = Regex("^1[3-9]\\d{9}$")
    }

    fun updateSearchQuery(query: String) { _search.value = _search.value.copy(query = query) }

    fun updateSearchType(index: Int) {
        _search.value = _search.value.copy(typeIndex = index)
        if (_search.value.query.isNotBlank()) performSearch()
    }

    fun performSearch() {
        viewModelScope.launch {
            val query = _search.value.query.trim()
            if (query.isBlank()) return@launch
            _search.value = _search.value.copy(loading = true)
            val type = when (_search.value.typeIndex) {
                1 -> SearchType.ALBUM; 2 -> SearchType.ARTIST; else -> SearchType.SONG
            }
            val isPlaylistTab = _search.value.typeIndex == 3
            runCatching {
                if (isPlaylistTab) {
                    SearchUiState(query = query, typeIndex = 3, playlists = source.searchPlaylists(query))
                } else {
                    SearchUiState(query = query, typeIndex = _search.value.typeIndex, tracks = source.search(query, type))
                }
            }.onSuccess { result ->
                val newHistory = (listOf(query) + _search.value.history).distinct().take(12)
                _search.value = result.copy(history = newHistory)
                store.putPlain("search.history", org.json.JSONArray(newHistory).toString())
            }.onFailure { e ->
                _search.value = _search.value.copy(
                    loading = false,
                    error = if (e is java.net.SocketTimeoutException || e is java.io.InterruptedIOException) {
                        "搜索超时，检查网络后重试"
                    } else {
                        "搜索失败，稍后重试"
                    },
                )
            }
        }
    }

    fun openPlaylist(playlist: PlaylistSummary) {
        viewModelScope.launch {
            _playlistLoading.value = true
            _playlistError.value = null
            _playlistTracks.value = emptyList()
            runCatching {
                registry.get(playlist.sourceId).playlistTracks(playlist.remoteId)
            }.onSuccess { _playlistTracks.value = it }
                .onFailure { _playlistError.value = it.message ?: "歌单加载失败" }
            _playlistLoading.value = false
        }
    }

    fun loadLyrics(track: Track) {
        viewModelScope.launch {
            _lyrics.value = null
            _lyrics.value = runCatching { registry.get(track.sourceId).lyrics(track) }.getOrNull()
        }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            runCatching {
                val dao = database.dao()
                if (dao.isFavorite(track.stableId)) dao.removeFavorite(track.stableId)
                else dao.upsertFavorite(track.toFavoriteEntity())
            }
        }
    }

    fun isFavorite(track: Track): Boolean =
        favorites.value.any { it.stableId == track.stableId }

    fun updateSettings(transform: (SettingsState) -> SettingsState) {
        _settings.value = transform(_settings.value)
        val s = _settings.value
        viewModelScope.launch {
            store.putPlain("settings.theme", s.themeMode.toString())
            store.putPlain("settings.glass", s.glassStrength.toString())
            store.putPlain("settings.reduceMotion", s.reduceMotion.toString())
            store.putPlain("settings.reduceTransparency", s.reduceTransparency.toString())
            store.putPlain("settings.quality", s.quality)
            store.putPlain("settings.cacheMb", s.cacheMb.toString())
            store.putPlain("settings.ncblListenSync", s.ncblListenSyncEnabled.toString())
        }
    }

    fun loadLocalTracks() {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            val tracks = mutableListOf<Track>()
            runCatching {
                val uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                val projection = mutableListOf(
                    MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.DISPLAY_NAME,
                )
                if (android.os.Build.VERSION.SDK_INT >= 29) {
                    projection += MediaStore.Audio.Media.RELATIVE_PATH
                }
                if (android.os.Build.VERSION.SDK_INT >= 31) {
                    projection += MediaStore.Audio.Media.IS_RECORDING
                }
                context.contentResolver.query(
                    uri, projection.toTypedArray(),
                    "${MediaStore.Audio.Media.IS_MUSIC} != 0",
                    null, "${MediaStore.Audio.Media.TITLE} ASC",
                )?.use { cursor ->
                    fun idx(name: String) = cursor.getColumnIndex(name)
                    val idIdx = idx(MediaStore.Audio.Media._ID)
                    val titleIdx = idx(MediaStore.Audio.Media.TITLE)
                    val artistIdx = idx(MediaStore.Audio.Media.ARTIST)
                    val albumIdx = idx(MediaStore.Audio.Media.ALBUM)
                    val durationIdx = idx(MediaStore.Audio.Media.DURATION)
                    val nameIdx = idx(MediaStore.Audio.Media.DISPLAY_NAME)
                    val pathIdx = if (android.os.Build.VERSION.SDK_INT >= 29) {
                        idx(MediaStore.Audio.Media.RELATIVE_PATH)
                    } else {
                        -1
                    }
                    val recordingIdx = if (android.os.Build.VERSION.SDK_INT >= 31) {
                        idx(MediaStore.Audio.Media.IS_RECORDING)
                    } else {
                        -1
                    }
                    while (cursor.moveToNext()) {
                        val duration = if (durationIdx >= 0) cursor.getLong(durationIdx) else 0L
                        val artist = if (artistIdx >= 0) cursor.getString(artistIdx).orEmpty() else ""
                        val album = if (albumIdx >= 0) cursor.getString(albumIdx).orEmpty() else ""
                        val displayName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                        val relativePath = if (pathIdx >= 0) cursor.getString(pathIdx).orEmpty() else ""
                        val isRecording = recordingIdx >= 0 && cursor.getInt(recordingIdx) != 0
                        // 通话录音/录音文件不进本地音乐：系统标记、录音目录、
                        // 文件名特征、无歌手专辑的短音频一律过滤。
                        if (isRecording) continue
                        val pathLower = relativePath.lowercase()
                        if (RECORDING_PATH_HINTS.any { it in pathLower }) continue
                        val nameLower = displayName.lowercase()
                        if (RECORDING_NAME_HINTS.any { it in nameLower }) continue
                        val unknownArtist = artist.isBlank() ||
                            artist.equals("<unknown>", ignoreCase = true)
                        val unknownAlbum = album.isBlank() ||
                            album.equals("<unknown>", ignoreCase = true)
                        if (duration in 1 until 30_000L) continue
                        if (unknownArtist && unknownAlbum && duration in 1 until 90_000L) continue
                        val id = cursor.getLong(idIdx)
                        val contentUri = android.content.ContentUris.withAppendedId(uri, id).toString()
                        tracks += Track(
                            sourceId = "local", remoteId = contentUri,
                            title = if (titleIdx >= 0) {
                                cursor.getString(titleIdx) ?: "未知歌曲"
                            } else {
                                "未知歌曲"
                            },
                            artists = if (unknownArtist) "" else artist,
                            album = if (unknownAlbum) "" else album,
                            durationMs = duration,
                        )
                    }
                }
            }
            _localTracks.value = tracks
            _localLoaded.value = true
        }
    }

    private fun homeSnapshotJson(feed: HomeFeed): String {
        val obj = JSONObject()
        val tracks = org.json.JSONArray()
        feed.dailyTracks.forEach { tracks.put(trackJson(it)) }
        val playlists = org.json.JSONArray()
        feed.playlists.forEach { p ->
            playlists.put(JSONObject().apply {
                put("sourceId", p.sourceId); put("remoteId", p.remoteId); put("name", p.name)
                put("coverUrl", p.coverUrl ?: ""); put("trackCount", p.trackCount); put("creator", p.creator); put("description", p.description)
            })
        }
        obj.put("tracks", tracks); obj.put("playlists", playlists)
        return obj.toString()
    }

    private fun parseHomeSnapshot(raw: String): HomeFeed {
        val obj = JSONObject(raw)
        val tracksArr = obj.optJSONArray("tracks")
        val tracks = (0 until (tracksArr?.length() ?: 0)).map { i ->
            val t = tracksArr!!.getJSONObject(i)
            Track(
                t.optString("sourceId"), t.optString("remoteId"), t.optString("title"),
                t.optString("artists"), t.optString("album"),
                t.optString("artworkUrl").ifBlank { null }, t.optLong("durationMs"),
            )
        }
        val plArr = obj.optJSONArray("playlists")
        val playlists = (0 until (plArr?.length() ?: 0)).map { i ->
            val p = plArr!!.getJSONObject(i)
            PlaylistSummary(
                p.optString("sourceId"), p.optString("remoteId"), p.optString("name"),
                p.optString("coverUrl").ifBlank { null }, p.optInt("trackCount"), p.optString("creator"),
                p.optString("description"),
            )
        }
        return HomeFeed(tracks, playlists)
    }

    private fun trackJson(track: Track): JSONObject = JSONObject().apply {
        put("sourceId", track.sourceId); put("remoteId", track.remoteId)
        put("title", track.title); put("artists", track.artists); put("album", track.album)
        put("artworkUrl", track.artworkUrl ?: ""); put("durationMs", track.durationMs)
    }
}

fun Track.toFavoriteEntity(): FavoriteEntity = FavoriteEntity(
    stableId = stableId, sourceId = sourceId, remoteId = remoteId, title = title,
    artists = artists, album = album, artworkUrl = artworkUrl, durationMs = durationMs,
    opaqueJson = JSONObject(opaque).toString(), addedAtEpochMs = System.currentTimeMillis(),
)

fun FavoriteEntity.toTrack(): Track {
    val opaqueObj = runCatching { JSONObject(opaqueJson) }.getOrNull()
    val opaque = mutableMapOf<String, String>()
    opaqueObj?.keys()?.forEach { k -> opaque[k] = opaqueObj.optString(k) }
    return Track(sourceId, remoteId, title, artists, album, artworkUrl, durationMs, opaque)
}

fun io.github.h1son5633.melo.data.local.HistoryEntity.toTrack(): Track {
    val opaqueObj = runCatching { JSONObject(opaqueJson) }.getOrNull()
    val opaque = mutableMapOf<String, String>()
    opaqueObj?.keys()?.forEach { k -> opaque[k] = opaqueObj.optString(k) }
    return Track(sourceId, remoteId, title, artists, album, artworkUrl, durationMs, opaque)
}

private val RECORDING_PATH_HINTS = listOf(
    "recordings/call", "callrecord", "call_record", "phone record",
    "录音", "通话", "/record/", "recordings/",
)
private val RECORDING_NAME_HINTS = listOf(
    "通话录音", "call record", "callrecord", "录音-",
)
