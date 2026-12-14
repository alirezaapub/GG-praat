package com.example.io

import com.example.model.IntervalTier
import com.example.model.PointTier
import com.example.model.TextGridObject
import com.example.model.TextGridTier
import com.example.model.TextInterval
import com.example.model.TextPoint

/**
 * Parser and serializer for Praat's canonical `ooTextFile` `"TextGrid"` format
 * (both Long Text and Short Text variants).
 */
object TextGridCodec {

    fun parse(rawText: String, name: String = "TextGrid"): TextGridObject {
        val tokens = tokenizePraatText(rawText)
        require(tokens.isNotEmpty()) { "Empty TextGrid file" }

        // Detect Long vs Short format by checking for `xmin =` / `item [` keywords
        val isLong = rawText.contains("item [") || rawText.contains("intervals [") || rawText.contains("xmin =")
        return if (isLong) parseLongOrTokenStream(rawText, name) else parseShortFormat(tokens, name)
    }

    private fun parseLongOrTokenStream(rawText: String, name: String): TextGridObject {
        // Tokenize stripping key names before '=' and extracting quoted strings and numbers
        val values = ArrayList<String>()
        var i = 0
        while (i < rawText.length) {
            val ch = rawText[i]
            when {
                ch.isWhitespace() -> i++
                ch == '"' -> {
                    val sb = StringBuilder()
                    i++
                    while (i < rawText.length) {
                        if (rawText[i] == '"') {
                            if (i + 1 < rawText.length && rawText[i + 1] == '"') {
                                sb.append('"')
                                i += 2
                            } else {
                                i++
                                break
                            }
                        } else {
                            sb.append(rawText[i])
                            i++
                        }
                    }
                    values.add("\"$sb\"")
                }
                ch == '[' -> {
                    val end = rawText.indexOf(']', i)
                    i = if (end >= 0) end + 1 else i + 1
                }
                ch == '<' -> {
                    val end = rawText.indexOf('>', i)
                    if (end >= 0) {
                        values.add(rawText.substring(i, end + 1))
                        i = end + 1
                    } else i++
                }
                ch.isDigit() || ch == '-' || ch == '.' -> {
                    val start = i
                    while (i < rawText.length && (rawText[i].isDigit() || rawText[i] in ".eE+-")) i++
                    val tok = rawText.substring(start, i)
                    if (tok.toDoubleOrNull() != null) values.add(tok)
                }
                else -> i++
            }
        }
        return parseTokenValues(values, name)
    }

    private fun tokenizePraatText(rawText: String): List<String> = parseLongOrTokenStreamTokens(rawText)

    private fun parseLongOrTokenStreamTokens(rawText: String): List<String> {
        val tokens = ArrayList<String>()
        var i = 0
        while (i < rawText.length) {
            val ch = rawText[i]
            when {
                ch.isWhitespace() -> i++
                ch == '"' -> {
                    val sb = StringBuilder()
                    i++
                    while (i < rawText.length) {
                        if (rawText[i] == '"') {
                            if (i + 1 < rawText.length && rawText[i + 1] == '"') {
                                sb.append('"')
                                i += 2
                            } else {
                                i++
                                break
                            }
                        } else {
                            sb.append(rawText[i])
                            i++
                        }
                    }
                    tokens.add("\"$sb\"")
                }
                ch == '<' -> {
                    val end = rawText.indexOf('>', i)
                    if (end >= 0) {
                        tokens.add(rawText.substring(i, end + 1))
                        i = end + 1
                    } else i++
                }
                else -> {
                    val start = i
                    while (i < rawText.length && !rawText[i].isWhitespace()) i++
                    tokens.add(rawText.substring(start, i))
                }
            }
        }
        return tokens
    }

    private fun parseShortFormat(tokens: List<String>, name: String): TextGridObject =
        parseTokenValues(tokens, name)

    private fun parseTokenValues(tokens: List<String>, name: String): TextGridObject {
        var idx = 0
        fun next(): String = if (idx < tokens.size) tokens[idx++] else ""
        fun nextUnquoted(): String = next().let { if (it.startsWith("\"") && it.endsWith("\"") && it.length >= 2) it.substring(1, it.length - 1) else it }
        fun nextDouble(): Double = nextUnquoted().toDoubleOrNull() ?: 0.0
        fun nextInt(): Int = nextUnquoted().toIntOrNull() ?: 0

        // Skip header strings ("ooTextFile", "TextGrid")
        while (idx < tokens.size && tokens[idx].startsWith("\"")) {
            val s = nextUnquoted()
            if (s == "IntervalTier" || s == "TextTier") {
                idx--
                break
            }
        }
        // If tokens start with numbers now: global xmin, xmax, <exists>, size
        val globalXmin = nextDouble()
        val globalXmax = nextDouble()
        if (idx < tokens.size && tokens[idx].startsWith("<")) next() // <exists>
        val tierCount = nextInt().coerceIn(0, 64)

        val tiers = ArrayList<TextGridTier>(tierCount)
        for (t in 0 until tierCount) {
            val tierClass = nextUnquoted()
            val tierName = nextUnquoted()
            val tXmin = nextDouble()
            val tXmax = nextDouble()
            val itemCount = nextInt().coerceIn(0, 100_000)

            if (tierClass == "TextTier" || tierClass == "PointTier") {
                val points = ArrayList<TextPoint>(itemCount)
                for (p in 0 until itemCount) {
                    val time = nextDouble()
                    val mark = nextUnquoted()
                    points.add(TextPoint(time, mark))
                }
                tiers.add(PointTier(tierName, tXmin, tXmax, points))
            } else {
                val intervals = ArrayList<TextInterval>(itemCount)
                for (k in 0 until itemCount) {
                    val iXmin = nextDouble()
                    val iXmax = nextDouble()
                    val text = nextUnquoted()
                    intervals.add(TextInterval(iXmin, iXmax, text))
                }
                tiers.add(IntervalTier(tierName, tXmin, tXmax, intervals))
            }
        }

        return TextGridObject(
            id = "tg_${System.nanoTime()}",
            name = name.removeSuffix(".TextGrid").removeSuffix(".textgrid").ifBlank { "TextGrid" },
            xmin = globalXmin,
            xmax = globalXmax,
            tiers = tiers
        )
    }

    fun serializeLong(tg: TextGridObject): String {
        fun esc(s: String): String = s.replace("\"", "\"\"")
        return buildString {
            appendLine("File type = \"ooTextFile\"")
            appendLine("Object class = \"TextGrid\"")
            appendLine()
            appendLine("xmin = ${tg.xmin}")
            appendLine("xmax = ${tg.xmax}")
            appendLine("tiers? <exists>")
            appendLine("size = ${tg.tiers.size}")
            appendLine("item []:")
            tg.tiers.forEachIndexed { idx, tier ->
                appendLine("    item [${idx + 1}]:")
                when (tier) {
                    is IntervalTier -> {
                        appendLine("        class = \"IntervalTier\"")
                        appendLine("        name = \"${esc(tier.name)}\"")
                        appendLine("        xmin = ${tier.xmin}")
                        appendLine("        xmax = ${tier.xmax}")
                        appendLine("        intervals: size = ${tier.intervals.size}")
                        tier.intervals.forEachIndexed { iIdx, iv ->
                            appendLine("        intervals [${iIdx + 1}]:")
                            appendLine("            xmin = ${iv.xmin}")
                            appendLine("            xmax = ${iv.xmax}")
                            appendLine("            text = \"${esc(iv.text)}\"")
                        }
                    }
                    is PointTier -> {
                        appendLine("        class = \"TextTier\"")
                        appendLine("        name = \"${esc(tier.name)}\"")
                        appendLine("        xmin = ${tier.xmin}")
                        appendLine("        xmax = ${tier.xmax}")
                        appendLine("        points: size = ${tier.points.size}")
                        tier.points.forEachIndexed { pIdx, pt ->
                            appendLine("        points [${pIdx + 1}]:")
                            appendLine("            number = ${pt.time}")
                            appendLine("            mark = \"${esc(pt.mark)}\"")
                        }
                    }
                }
            }
        }
    }
}
