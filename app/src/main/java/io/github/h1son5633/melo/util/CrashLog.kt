package io.github.h1son5633.melo.util

import android.content.Context
import android.os.Build
import io.github.h1son5633.melo.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 崩溃日志：保留最近一次，设置页可复制。只记录版本/设备/崩溃栈，
 * 不记录账号 cookie、密码、token（写入前再脱敏一遍栈文本）。
 */
object CrashLog {

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { write(appContext, thread, throwable) }
            if (previous != null) {
                previous.uncaughtException(thread, throwable)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
    }

    fun read(context: Context): String? =
        runCatching {
            file(context).takeIf { it.isFile && it.length() > 0 }
                ?.readText(Charsets.UTF_8)?.takeIf { it.isNotBlank() }
        }.getOrNull()

    private fun file(context: Context): File =
        File(File(context.filesDir, "crash"), "latest.txt")

    private fun write(context: Context, thread: Thread, throwable: Throwable) {
        val stack = StringWriter().also { throwable.printStackTrace(PrintWriter(it)) }
            .toString()
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date())
        val text = buildString {
            appendLine("Melo 崩溃日志")
            appendLine("时间：$time")
            appendLine("版本：${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine(
                "设备：${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE}" +
                    " (SDK ${Build.VERSION.SDK_INT})",
            )
            appendLine("线程：${thread.name}")
            appendLine()
            append(sanitize(stack))
        }
        val target = file(context)
        target.parentFile?.mkdirs()
        target.writeText(text, Charsets.UTF_8)
    }

    /** 脱敏：栈文本里若混入 cookie/密码/token 值，一律抹掉。 */
    private fun sanitize(text: String): String =
        text.replace(
            Regex("(?i)(MUSIC_U|MUSIC_A|KuGoo|cookie|password|passwd|token|secret)(\\s*[:=]\\s*)[^\\s;,]+"),
            "$1$2***",
        )
}
