package io.github.h1son5633.melo.util

import io.github.h1son5633.melo.data.model.LyricLine
import io.github.h1son5633.melo.data.model.Lyrics

/**
 * LRC 与逐字时间轴解析。思路迁移自松果 LrcParser / WordTimedLyricsParser：
 * 标准 [mm:ss.xx] 行时间轴；逐字格式 [mm:ss.xx]<mm:ss.xx>字… 解析为行级时间轴并标记 wordTimed，
 * 逐字片段文本拼接为整行（播放页按行滚动，逐字数据保留标记供高亮使用）。
 */
object LrcParser {
    private val timeTag = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val wordTag = Regex("""<(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?>""")

    fun parse(lrc: String?, translationLrc: String? = null): Lyrics {
        if (lrc.isNullOrBlank()) return Lyrics(emptyList())
        val translations = parseRaw(translationLrc).toMap()
        var wordTimed = false
        val lines = mutableListOf<LyricLine>()
        for (raw in lrc.lineSequence()) {
            val tags = timeTag.findAll(raw).toList()
            if (tags.isEmpty()) continue
            var text = raw.substring(tags.last().range.last + 1).trim()
            if (wordTag.containsMatchIn(text)) {
                wordTimed = true
                text = wordTag.replace(text, "").trim()
            }
            if (text.isBlank()) continue
            for (tag in tags) {
                val ms = tagToMs(tag)
                lines += LyricLine(ms, text, translations[ms])
            }
        }
        return Lyrics(lines.sortedBy { it.timeMs }, wordTimed)
    }

    private fun parseRaw(lrc: String?): List<Pair<Long, String>> {
        if (lrc.isNullOrBlank()) return emptyList()
        val out = mutableListOf<Pair<Long, String>>()
        for (raw in lrc.lineSequence()) {
            val tags = timeTag.findAll(raw).toList()
            if (tags.isEmpty()) continue
            val text = raw.substring(tags.last().range.last + 1).trim()
            if (text.isBlank()) continue
            tags.forEach { out += tagToMs(it) to text }
        }
        return out
    }

    private fun tagToMs(match: MatchResult): Long {
        val min = match.groupValues[1].toLong()
        val sec = match.groupValues[2].toLong()
        val fracRaw = match.groupValues[3]
        val frac = when (fracRaw.length) {
            0 -> 0L
            1 -> fracRaw.toLong() * 100
            2 -> fracRaw.toLong() * 10
            else -> fracRaw.take(3).toLong()
        }
        return (min * 60 + sec) * 1000 + frac
    }
}
