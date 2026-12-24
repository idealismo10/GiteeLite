package com.dsh.giteelite.core.ui

import kotlin.math.roundToInt

/** SVG 识别与尺寸换算（纯 Kotlin，便于单元测试）。 */
object SvgSniffer {
    private val svgRootRe = Regex(
        """^\s*(?:<\?xml[^>]*\?>\s*)?(?:<!--.*?-->\s*)*(?:<!DOCTYPE[^>]*>\s*)?<svg\b""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    fun looksLikeSvg(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        val head = String(bytes, 0, minOf(bytes.size, 2048), Charsets.UTF_8).removePrefix("﻿")
        return svgRootRe.containsMatchIn(head)
    }

    /** 按比例放大到目标像素尺寸，超过 maxDim 时等比缩小。 */
    fun scaleDimensions(width: Float, height: Float, scale: Float, maxDim: Int): Pair<Int, Int> {
        val w = if (width > 0f) width else 300f
        val h = if (height > 0f) height else 150f
        var tw = (w * scale).roundToInt().coerceAtLeast(1)
        var th = (h * scale).roundToInt().coerceAtLeast(1)
        val longest = maxOf(tw, th)
        if (longest > maxDim) {
            val factor = maxDim.toFloat() / longest
            tw = (tw * factor).roundToInt().coerceAtLeast(1)
            th = (th * factor).roundToInt().coerceAtLeast(1)
        }
        return tw to th
    }
}
