package com.nuvio.tv.ui.dpad.widgets

import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan

/**
 * Lightweight zero-dependency Markdown formatter for GitHub release notes and notices.
 * Replaces `com.mikepenz:multiplatform-markdown-renderer-m3` with native [SpannableStringBuilder].
 */
object TvMarkdownFormatter {
    private val boldRegex = Regex("\\*\\*(.+?)\\*\\*")
    private val codeRegex = Regex("`([^`]+)`")

    data class SpanRun(val text: String, val isBold: Boolean = false, val isCode: Boolean = false)
    data class FormattedLine(val headingLevel: Int, val isBullet: Boolean, val runs: List<SpanRun>)

    fun parse(markdown: String): List<FormattedLine> {
        return markdown.replace("\r\n", "\n").lines().map { rawLine ->
            val line = rawLine.trimEnd()
            when {
                line.startsWith("### ") -> FormattedLine(3, false, parseInline(line.removePrefix("### ").trim()))
                line.startsWith("## ") -> FormattedLine(2, false, parseInline(line.removePrefix("## ").trim()))
                line.startsWith("# ") -> FormattedLine(1, false, parseInline(line.removePrefix("# ").trim()))
                line.trimStart().startsWith("- ") || line.trimStart().startsWith("* ") ->
                    FormattedLine(0, true, parseInline(line.trimStart().drop(2)))
                else -> FormattedLine(0, false, parseInline(line))
            }
        }
    }

    fun toPlainText(markdown: String): String = buildString {
        parse(markdown).forEachIndexed { idx, line ->
            if (idx > 0) append('\n')
            if (line.isBullet) append("• ")
            line.runs.forEach { append(it.text) }
        }
    }

    fun format(
        markdown: String,
        headingColor: Int,
        codeColor: Int
    ): CharSequence {
        val builder = SpannableStringBuilder()
        parse(markdown).forEachIndexed { index, line ->
            if (index > 0) builder.append('\n')
            val lineStart = builder.length
            if (line.isBullet) builder.append("• ")
            for (run in line.runs) {
                val start = builder.length
                builder.append(run.text)
                if (run.isBold) {
                    builder.setSpan(StyleSpan(Typeface.BOLD), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                } else if (run.isCode) {
                    builder.setSpan(TypefaceSpan("monospace"), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    builder.setSpan(ForegroundColorSpan(codeColor), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
            if (line.headingLevel > 0) {
                val scale = when (line.headingLevel) {
                    1 -> 1.26f
                    2 -> 1.18f
                    else -> 1.08f
                }
                builder.setSpan(StyleSpan(Typeface.BOLD), lineStart, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                builder.setSpan(RelativeSizeSpan(scale), lineStart, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                builder.setSpan(ForegroundColorSpan(headingColor), lineStart, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        return builder
    }

    private fun parseInline(text: String): List<SpanRun> {
        val result = ArrayList<SpanRun>()
        var cursor = 0
        val matches = (boldRegex.findAll(text).map { it to true } + codeRegex.findAll(text).map { it to false })
            .sortedBy { it.first.range.first }
        for ((match, isBold) in matches) {
            if (match.range.first < cursor) continue
            if (match.range.first > cursor) {
                result.add(SpanRun(text.substring(cursor, match.range.first)))
            }
            result.add(SpanRun(match.groupValues[1], isBold = isBold, isCode = !isBold))
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            result.add(SpanRun(text.substring(cursor)))
        }
        return result
    }
}
