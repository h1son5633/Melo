package io.github.h1son5633.melo.ui.auth

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import io.github.h1son5633.melo.source.QrStatus
import io.github.h1son5633.melo.ui.MainViewModel
import io.github.h1son5633.melo.ui.glass.GlassSegmented
import io.github.h1son5633.melo.ui.glass.GlassSurface
import io.github.h1son5633.melo.ui.glass.onGlassColor

/** 玻璃登录弹层内容（规格 §5）：扫码（ZXing 生成二维码 + 轮询）/ 手机号验证码 / 网页登录。 */
@Composable
fun AuthSheetContent(
    viewModel: MainViewModel,
    onWebLogin: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val auth by viewModel.auth.collectAsState()
    val sources = viewModel.sources
    val sourceId by viewModel.sourceId.collectAsState()
    var tab by remember { mutableStateOf(0) }
    var smsCode by remember { mutableStateOf("") }

    GlassSurface(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(32.dp), fillAlpha = 1.2f) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("登录", color = onGlassColor(), fontSize = 22.sp, fontWeight = FontWeight.Bold)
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
            when (tab) {
                0 -> {
                    if (auth.qr == null) {
                        GlassSurface(onClick = { viewModel.startQrLogin() }) {
                            Text("生成登录二维码", color = onGlassColor(), fontSize = 15.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
                        }
                    } else {
                        val bitmap = remember(auth.qr!!.content) { qrBitmap(auth.qr!!.content) }
                        bitmap?.let {
                            Image(it.asImageBitmap(), contentDescription = "登录二维码", modifier = Modifier.size(200.dp))
                        }
                        Text(
                            when (auth.qrStatus) {
                                QrStatus.WAITING -> "请用 App 扫码"
                                QrStatus.SCANNED -> "已扫码，请在手机上确认"
                                QrStatus.EXPIRED -> "二维码已过期，正在刷新"
                                QrStatus.SUCCESS -> "登录成功"
                                null -> ""
                            },
                            color = onGlassColor().copy(alpha = 0.7f), fontSize = 14.sp,
                        )
                    }
                }
                1 -> {
                    AuthTextField(
                        value = auth.phone, onValueChange = { viewModel.updatePhone(it) },
                        placeholder = "手机号",
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AuthTextField(
                            value = smsCode, onValueChange = { smsCode = it },
                            placeholder = "验证码", modifier = Modifier.weight(1f),
                        )
                        GlassSurface(onClick = { viewModel.sendSms() }) {
                            Text("发送验证码", color = onGlassColor(), fontSize = 14.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp))
                        }
                    }
                    GlassSurface(onClick = { viewModel.loginSms(smsCode) }) {
                        Text("登录", color = onGlassColor(), fontSize = 15.sp, modifier = Modifier.padding(horizontal = 32.dp, vertical = 12.dp))
                    }
                }
                else -> {
                    Text(
                        "在网页完成登录后，Melo 会自动读取登录状态。",
                        color = onGlassColor().copy(alpha = 0.7f), fontSize = 14.sp,
                    )
                    GlassSurface(onClick = { onWebLogin(sourceId) }) {
                        Text("打开网页登录", color = onGlassColor(), fontSize = 15.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
                    }
                }
            }
            auth.message?.let {
                Text(it, color = onGlassColor().copy(alpha = 0.75f), fontSize = 13.sp)
            }
            Spacer(Modifier.height(4.dp))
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
    GlassSurface(modifier = modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(16.dp)) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = onGlassColor(), fontSize = 16.sp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            decorationBox = { inner ->
                if (value.isEmpty()) Text(placeholder, color = onGlassColor().copy(alpha = 0.5f), fontSize = 16.sp)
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
