package io.github.h1son5633.melo.ui.auth

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import io.github.h1son5633.melo.source.QrStatus
import io.github.h1son5633.melo.ui.MainViewModel
import io.github.h1son5633.melo.ui.glass.GlassIconButton
import io.github.h1son5633.melo.ui.glass.GlassRole
import io.github.h1son5633.melo.ui.glass.GlassSampling
import io.github.h1son5633.melo.ui.glass.GlassSegmented
import io.github.h1son5633.melo.ui.glass.GlassSurface
import io.github.h1son5633.melo.ui.glass.MeloIcons
import io.github.h1son5633.melo.ui.glass.onGlassColor
import io.github.h1son5633.melo.ui.glass.secondaryGlassColor

/** 玻璃登录弹层内容（规格 §5）：扫码（ZXing 二维码 + 轮询）/ 手机号验证码 / 网页登录。 */
@Composable
fun AuthSheetContent(
    viewModel: MainViewModel,
    onWebLogin: (String) -> Unit,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
) {
    val auth by viewModel.auth.collectAsState()
    val sources = viewModel.sources
    val sourceId by viewModel.sourceId.collectAsState()
    var tab by remember { mutableStateOf(0) }
    var smsCode by remember { mutableStateOf("") }

    // 任一登录路径成功（扫码/验证码/网页）都自动关弹层
    LaunchedEffect(auth.loggedIn) {
        if (auth.loggedIn) {
            kotlinx.coroutines.delay(650)
            viewModel.consumeLoggedIn()
            onClose?.invoke()
        }
    }

    GlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        role = GlassRole.Popover,
        sampling = GlassSampling.Chrome,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(width = 42.dp, height = 5.dp)
                    .clip(CircleShape)
                    .background(onGlassColor().copy(alpha = 0.28f)),
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("登录", color = onGlassColor(), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "登哪个平台的号，就在哪个平台听歌与搜索",
                        color = secondaryGlassColor(), fontSize = 13.sp,
                    )
                }
                if (onClose != null) {
                    GlassIconButton(MeloIcons.Close, "关闭", onClick = onClose, size = 38.dp, iconSize = 18.dp)
                }
            }
            GlassSegmented(
                options = sources.map { it.displayName },
                selectedIndex = sources.indexOfFirst { it.id == sourceId }.coerceAtLeast(0),
                onSelect = { viewModel.selectSource(sources[it].id) },
                modifier = Modifier.fillMaxWidth(),
            )
            GlassSegmented(
                options = listOf("扫码", "验证码", "网页"),
                selectedIndex = tab,
                onSelect = { tab = it; if (it == 0) viewModel.startQrLogin() },
                modifier = Modifier.fillMaxWidth(),
            )
            AnimatedContent(
                targetState = tab,
                transitionSpec = { fadeIn(tween(240)).togetherWith(fadeOut(tween(160))) },
                label = "auth-tab",
            ) { currentTab ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    when (currentTab) {
                        0 -> {
                            if (auth.qr == null) {
                                GlassSurface(
                                    shape = CircleShape, role = GlassRole.Card,
                                    onClick = { viewModel.startQrLogin() },
                                ) {
                                    Text(
                                        "生成登录二维码", color = onGlassColor(), fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 13.dp),
                                    )
                                }
                            } else {
                                val bitmap = remember(auth.qr!!.content) { qrBitmap(auth.qr!!.content) }
                                Box(
                                    Modifier.clip(RoundedCornerShape(24.dp))
                                        .background(Color.White)
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    bitmap?.let {
                                        Image(
                                            it.asImageBitmap(),
                                            contentDescription = "登录二维码",
                                            modifier = Modifier.size(196.dp),
                                        )
                                    }
                                }
                                AnimatedContent(
                                    targetState = auth.qrStatus,
                                    transitionSpec = { fadeIn(tween(220)).togetherWith(fadeOut(tween(140))) },
                                    label = "qr-status",
                                ) { status ->
                                    Text(
                                        when (status) {
                                            QrStatus.WAITING -> "请用 App 扫码"
                                            QrStatus.SCANNED -> "已扫码，请在手机上确认"
                                            QrStatus.EXPIRED -> "二维码已过期，正在刷新"
                                            QrStatus.SUCCESS -> "登录成功"
                                            null -> ""
                                        },
                                        color = if (status == QrStatus.SUCCESS) {
                                            Color(0xFF30D158)
                                        } else {
                                            secondaryGlassColor()
                                        },
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                        1 -> {
                            AuthTextField(
                                value = auth.phone, onValueChange = { viewModel.updatePhone(it) },
                                placeholder = "手机号",
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                AuthTextField(
                                    value = smsCode,
                                    onValueChange = { smsCode = it.filter { c -> c.isDigit() }.take(6) },
                                    placeholder = "验证码", modifier = Modifier.weight(1f),
                                )
                                GlassSurface(
                                    shape = CircleShape, role = GlassRole.Card,
                                    onClick = { viewModel.sendSms() },
                                ) {
                                    Text(
                                        when {
                                            auth.smsCountdown > 0 -> "${auth.smsCountdown} 秒后重发"
                                            auth.smsSent -> "重新发送"
                                            else -> "发送验证码"
                                        },
                                        color = onGlassColor().copy(
                                            alpha = if (auth.smsCountdown > 0 || auth.busy) 0.45f else 1f,
                                        ),
                                        fontSize = 14.sp,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                                    )
                                }
                            }
                            GlassSurface(
                                shape = CircleShape, role = GlassRole.Card,
                                fillAlpha = 1.35f,
                                onClick = { viewModel.loginSms(smsCode) },
                            ) {
                                Text(
                                    "登录", color = onGlassColor(), fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 40.dp, vertical = 13.dp),
                                )
                            }
                        }
                        else -> {
                            Text(
                                "在网页完成登录后，Melo 会自动读取登录状态。",
                                color = secondaryGlassColor(), fontSize = 14.sp,
                            )
                            GlassSurface(
                                shape = CircleShape, role = GlassRole.Card,
                                onClick = { onWebLogin(sourceId) },
                            ) {
                                Text(
                                    "打开网页登录", color = onGlassColor(), fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 13.dp),
                                )
                            }
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = auth.busy,
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(160)),
            ) {
                BusyDots()
            }
            AnimatedVisibility(
                visible = auth.message != null,
                enter = fadeIn(tween(220)),
                exit = fadeOut(tween(160)),
            ) {
                Text(
                    auth.message.orEmpty(),
                    color = secondaryGlassColor(), fontSize = 13.sp,
                )
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun BusyDots() {
    val transition = rememberInfiniteTransition(label = "busy-dots")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(tween(900), androidx.compose.animation.core.RepeatMode.Restart),
        label = "busy-phase",
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(3) { index ->
            val scale = 0.7f + 0.5f * (0.5f + 0.5f * kotlin.math.sin(phase + index * 2.1f))
            Box(
                Modifier.size(8.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(CircleShape)
                    .background(onGlassColor().copy(alpha = 0.65f)),
            )
        }
    }
}

@Composable
private fun AuthTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    GlassSurface(
        modifier = modifier.fillMaxWidth().height(50.dp),
        shape = RoundedCornerShape(16.dp),
        role = GlassRole.Card,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
            ),
            textStyle = TextStyle(color = onGlassColor(), fontSize = 16.sp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(placeholder, color = onGlassColor().copy(alpha = 0.5f), fontSize = 16.sp)
                }
                inner()
            },
        )
    }
}

private fun qrBitmap(content: String): Bitmap? = runCatching {
    val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 512, 512)
    val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.RGB_565)
    for (x in 0 until 512) for (y in 0 until 512) {
        bitmap.setPixel(x, y, if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
    }
    bitmap
}.getOrNull()
