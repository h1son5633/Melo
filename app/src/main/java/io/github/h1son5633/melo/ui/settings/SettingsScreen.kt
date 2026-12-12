package io.github.h1son5633.melo.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.h1son5633.melo.BuildConfig
import io.github.h1son5633.melo.data.model.SessionStatus
import io.github.h1son5633.melo.ui.MainViewModel
import io.github.h1son5633.melo.ui.glass.GlassRole
import io.github.h1son5633.melo.ui.glass.GlassSegmented
import io.github.h1son5633.melo.ui.glass.GlassSlider
import io.github.h1son5633.melo.ui.glass.GlassSurface
import io.github.h1son5633.melo.ui.glass.GlassSwitch
import io.github.h1son5633.melo.ui.glass.MeloIcons
import io.github.h1son5633.melo.ui.glass.entrance
import io.github.h1son5633.melo.ui.glass.onGlassColor
import io.github.h1son5633.melo.ui.glass.statusBarTopPadding
import io.github.h1son5633.melo.ui.glass.secondaryGlassColor

const val COMPLIANCE_TEXT =
    "Melo 不是任何音乐平台的官方客户端；本应用不存储、不分发音频，不破解会员或付费限制；" +
        "播放依赖你本人账号的权益或你的本地文件；全部数据只保存在本机。"

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onLoginClick: () -> Unit,
    onSleepTimer: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onQualityChange: ((String) -> Unit)? = null,
    onNcblSyncChange: ((Boolean) -> Unit)? = null,
) {
    val settings by viewModel.settings.collectAsState()
    val account by viewModel.account.collectAsState()
    val status by viewModel.sessionStatus.collectAsState()
    val sourceId by viewModel.sourceId.collectAsState()
    var sleepIndex by remember { mutableStateOf(0) }
    var glassStrengthDraft by remember(settings.glassStrength) {
        mutableStateOf(settings.glassStrength)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = statusBarTopPadding() + 18.dp, bottom = 196.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "title", contentType = "title") {
            Column(Modifier.entrance(0, "settings-title")) {
                Text(
                    "偏好与账号", color = secondaryGlassColor(), fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    "设置", color = onGlassColor(), fontSize = 34.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp,
                )
            }
        }
        item(key = "account", contentType = "card") {
            SettingsCard(index = 1, title = "账号与音源", icon = MeloIcons.User) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier.size(52.dp).clip(CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (account?.avatarUrl != null) {
                            AsyncImage(
                                account!!.avatarUrl, null, contentScale = ContentScale.Crop,
                                modifier = Modifier.size(52.dp).clip(CircleShape),
                            )
                        } else {
                            Icon(MeloIcons.User, null, tint = secondaryGlassColor(), modifier = Modifier.size(28.dp))
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            when (status) {
                                SessionStatus.AUTHENTICATED -> account?.displayName ?: "已登录"
                                SessionStatus.EXPIRED -> "登录已过期"
                                SessionStatus.GUEST -> "未登录"
                            },
                            color = onGlassColor(), fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "当前平台：${viewModel.sources.first { it.id == sourceId }.displayName}（点底栏账号圆圈切换）" +
                                if (status == SessionStatus.GUEST) " · 游客可浏览与搜索" else "",
                            color = secondaryGlassColor(), fontSize = 13.sp,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassSurface(shape = CircleShape, role = GlassRole.Card, onClick = onLoginClick) {
                        Text(
                            "登录 / 切换账号", color = onGlassColor(), fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                        )
                    }
                    AnimatedVisibility(
                        visible = status == SessionStatus.AUTHENTICATED,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        GlassSurface(
                            shape = CircleShape, role = GlassRole.Card,
                            onClick = { viewModel.logout() },
                        ) {
                            Text(
                                "退出登录", color = onGlassColor(), fontSize = 14.sp,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                            )
                        }
                    }
                }
            }
        }
        item(key = "quality", contentType = "card") {
            SettingsCard(index = 2, title = "音质", icon = MeloIcons.Quality) {
                GlassSegmented(
                    options = listOf("标准", "高品质", "无损"),
                    selectedIndex = when (settings.quality) { "standard" -> 0; "lossless" -> 2; else -> 1 },
                    onSelect = { index ->
                        val quality = when (index) { 0 -> "standard"; 2 -> "lossless"; else -> "high" }
                        viewModel.updateSettings { it.copy(quality = quality) }
                        onQualityChange?.invoke(quality)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "实际播放音质取决于你的账号权益",
                    color = secondaryGlassColor(), fontSize = 12.sp,
                )
            }
        }
        item(key = "appearance", contentType = "card") {
            SettingsCard(index = 3, title = "外观", icon = MeloIcons.Moon) {
                GlassSegmented(
                    options = listOf("跟随系统", "浅色", "深色"),
                    selectedIndex = settings.themeMode,
                    onSelect = { index -> viewModel.updateSettings { it.copy(themeMode = index) } },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "玻璃强度", color = onGlassColor(), fontSize = 15.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "${(glassStrengthDraft * 100).toInt()}",
                        color = secondaryGlassColor(), fontSize = 14.sp,
                    )
                }
                GlassSlider(
                    value = glassStrengthDraft,
                    onValueChange = { value -> glassStrengthDraft = value },
                    onValueChangeFinished = {
                        viewModel.updateSettings { it.copy(glassStrength = glassStrengthDraft) }
                    },
                )
                SettingSwitchRow("减少动效", settings.reduceMotion) { value ->
                    viewModel.updateSettings { it.copy(reduceMotion = value) }
                }
                SettingSwitchRow("减少透明度", settings.reduceTransparency) { value ->
                    viewModel.updateSettings { it.copy(reduceTransparency = value) }
                }
                SettingSwitchRow("同步聆听时长到网易云", settings.ncblListenSyncEnabled) { value ->
                    viewModel.updateSettings { it.copy(ncblListenSyncEnabled = value) }
                    onNcblSyncChange?.invoke(value)
                }
            }
        }
        item(key = "sleep", contentType = "card") {
            SettingsCard(index = 4, title = "睡眠定时与缓存", icon = MeloIcons.Moon) {
                GlassSegmented(
                    options = listOf("关闭", "15 分钟", "30 分钟", "60 分钟"),
                    selectedIndex = sleepIndex,
                    onSelect = { index ->
                        sleepIndex = index
                        onSleepTimer(listOf(0, 15, 30, 60)[index])
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                AnimatedVisibility(
                    visible = sleepIndex > 0,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Text(
                        "将在 ${listOf(0, 15, 30, 60)[sleepIndex]} 分钟后停止播放",
                        color = secondaryGlassColor(), fontSize = 13.sp,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "播放缓存上限", color = onGlassColor(), fontSize = 15.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "${settings.cacheMb} MB",
                        color = secondaryGlassColor(), fontSize = 14.sp,
                    )
                }
                GlassSlider(
                    value = settings.cacheMb.toFloat(),
                    onValueChange = { value ->
                        viewModel.updateSettings {
                            it.copy(cacheMb = kotlin.math.round(value).toInt().coerceIn(64, 2048))
                        }
                    },
                    valueRange = 64f..2048f,
                )
                Text(
                    "位于应用缓存目录，可在系统设置中清除",
                    color = secondaryGlassColor(), fontSize = 12.sp,
                )
            }
        }
        item(key = "about", contentType = "card") {
            SettingsCard(index = 5, title = "关于与使用声明", icon = MeloIcons.Music) {
                Text(
                    "Melo ${BuildConfig.VERSION_NAME} · GPL-3.0 开源",
                    color = onGlassColor(), fontSize = 14.sp, fontWeight = FontWeight.Medium,
                )
                Text(COMPLIANCE_TEXT, color = secondaryGlassColor(), fontSize = 13.sp, lineHeight = 19.sp)
                // 与登录按钮同一组件同一玻璃材质（GlassSurface 胶囊）
                val context = androidx.compose.ui.platform.LocalContext.current
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassSurface(
                        shape = CircleShape, role = GlassRole.Card,
                        onClick = {
                            val log = io.github.h1son5633.melo.util.CrashLog.read(context)
                            if (log == null) {
                                android.widget.Toast.makeText(
                                    context, "暂无崩溃日志", android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            } else {
                                val clipboard = context.getSystemService(
                                    android.content.Context.CLIPBOARD_SERVICE,
                                ) as android.content.ClipboardManager
                                clipboard.setPrimaryClip(
                                    android.content.ClipData.newPlainText("Melo 崩溃日志", log),
                                )
                                android.widget.Toast.makeText(
                                    context, "崩溃日志已复制", android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                    ) {
                        Text(
                            "复制崩溃日志", color = onGlassColor(), fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                        )
                    }
                    GlassSurface(
                        shape = CircleShape, role = GlassRole.Card,
                        onClick = {
                            val log = io.github.h1son5633.melo.util.CrashLog.read(context)
                            if (log == null) {
                                android.widget.Toast.makeText(
                                    context, "暂无崩溃日志", android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            } else {
                                val intent = android.content.Intent(
                                    android.content.Intent.ACTION_SEND,
                                ).apply {
                                    type = "text/plain"
                                    putExtra(android.content.Intent.EXTRA_SUBJECT, "Melo 崩溃日志")
                                    putExtra(android.content.Intent.EXTRA_TEXT, log)
                                }
                                runCatching {
                                    context.startActivity(
                                        android.content.Intent.createChooser(intent, "分享崩溃日志"),
                                    )
                                }
                            }
                        },
                    ) {
                        Text(
                            "分享崩溃日志", color = onGlassColor(), fontSize = 14.sp,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    index: Int,
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScopeContent.() -> Unit,
) {
    GlassSurface(
        modifier = Modifier.fillMaxWidth().entrance(index, "settings-$title"),
        role = GlassRole.Card,
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(icon, null, tint = onGlassColor(), modifier = Modifier.size(20.dp))
                Text(title, color = onGlassColor(), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            ColumnScopeContent.content()
        }
    }
}

private object ColumnScopeContent

@Composable
private fun SettingSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = onGlassColor(), fontSize = 15.sp, modifier = Modifier.weight(1f))
        GlassSwitch(checked = checked, onCheckedChange = onChange)
    }
}

