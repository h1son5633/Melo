package io.github.h1son5633.melo.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import io.github.h1son5633.melo.data.model.SessionStatus
import io.github.h1son5633.melo.ui.MainViewModel
import io.github.h1son5633.melo.ui.glass.GlassSegmented
import io.github.h1son5633.melo.ui.glass.GlassSlider
import io.github.h1son5633.melo.ui.glass.GlassSurface
import io.github.h1son5633.melo.ui.glass.GlassSwitch
import io.github.h1son5633.melo.ui.glass.onGlassColor

const val COMPLIANCE_TEXT =
    "Melo 不是任何音乐平台的官方客户端；本应用不存储、不分发音频，不破解会员或付费限制；" +
        "播放依赖你本人账号的权益或你的本地文件；全部数据只保存在本机。"

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onLoginClick: () -> Unit,
    onSleepTimer: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings by viewModel.settings.collectAsState()
    val account by viewModel.account.collectAsState()
    val status by viewModel.sessionStatus.collectAsState()
    val sourceId by viewModel.sourceId.collectAsState()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 190.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "title", contentType = "title") {
            Text("设置", color = onGlassColor(), fontSize = 34.sp, fontWeight = FontWeight.Bold)
        }
        item(key = "account", contentType = "card") {
            GlassSurface(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("账号与音源", color = onGlassColor(), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "当前音源：${viewModel.sources.first { it.id == sourceId }.displayName}",
                        color = onGlassColor().copy(alpha = 0.7f), fontSize = 14.sp,
                    )
                    Text(
                        when (status) {
                            SessionStatus.AUTHENTICATED -> "已登录：${account?.displayName ?: ""}"
                            SessionStatus.EXPIRED -> "登录已过期，请重新登录"
                            SessionStatus.GUEST -> "未登录（游客可浏览与搜索，播放可能需要登录）"
                        },
                        color = onGlassColor().copy(alpha = 0.7f), fontSize = 14.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassSurface(onClick = onLoginClick) {
                            Text("登录 / 切换账号", color = onGlassColor(), fontSize = 14.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                        }
                        if (status == SessionStatus.AUTHENTICATED) {
                            GlassSurface(onClick = { viewModel.logout() }) {
                                Text("退出登录", color = onGlassColor(), fontSize = 14.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                            }
                        }
                    }
                }
            }
        }
        item(key = "quality", contentType = "card") {
            GlassSurface(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("音质", color = onGlassColor(), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    GlassSegmented(
                        options = listOf("标准", "高品质", "无损"),
                        selectedIndex = when (settings.quality) { "standard" -> 0; "lossless" -> 2; else -> 1 },
                        onSelect = { index ->
                            viewModel.updateSettings {
                                it.copy(quality = when (index) { 0 -> "standard"; 2 -> "lossless"; else -> "high" })
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        item(key = "appearance", contentType = "card") {
            GlassSurface(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("外观", color = onGlassColor(), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    GlassSegmented(
                        options = listOf("跟随系统", "浅色", "深色"),
                        selectedIndex = settings.themeMode,
                        onSelect = { index -> viewModel.updateSettings { it.copy(themeMode = index) } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("玻璃强度 ${(settings.glassStrength * 100).toInt()}", color = onGlassColor().copy(alpha = 0.7f), fontSize = 14.sp)
                    GlassSlider(
                        value = settings.glassStrength,
                        onValueChange = { value -> viewModel.updateSettings { it.copy(glassStrength = value) } },
                    )
                    SettingSwitchRow("减少动效", settings.reduceMotion) { value ->
                        viewModel.updateSettings { it.copy(reduceMotion = value) }
                    }
                    SettingSwitchRow("减少透明度", settings.reduceTransparency) { value ->
                        viewModel.updateSettings { it.copy(reduceTransparency = value) }
                    }
                }
            }
        }
        item(key = "sleep", contentType = "card") {
            GlassSurface(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("睡眠定时", color = onGlassColor(), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    GlassSegmented(
                        options = listOf("关闭", "15 分钟", "30 分钟", "60 分钟"),
                        selectedIndex = 0,
                        onSelect = { index -> onSleepTimer(listOf(0, 15, 30, 60)[index]) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "缓存上限 ${settings.cacheMb} MB（播放缓存位于应用缓存目录，可在系统设置中清除）",
                        color = onGlassColor().copy(alpha = 0.7f), fontSize = 13.sp,
                    )
                    GlassSlider(
                        value = settings.cacheMb.toFloat(),
                        onValueChange = { value ->
                            viewModel.updateSettings { it.copy(cacheMb = value.roundToInt().coerceIn(64, 2048)) }
                        },
                        valueRange = 64f..2048f,
                    )
                }
            }
        }
        item(key = "about", contentType = "card") {
            GlassSurface(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("关于与使用声明", color = onGlassColor(), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text("Melo 1.0.0 · GPL-3.0 开源", color = onGlassColor().copy(alpha = 0.7f), fontSize = 14.sp)
                    Text(COMPLIANCE_TEXT, color = onGlassColor().copy(alpha = 0.7f), fontSize = 13.sp)
                }
            }
        }
    }
}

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
