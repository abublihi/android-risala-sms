package com.risala.app.core

import java.io.DataInputStream
import java.io.InputStream

/**
 * A linear model over groups of 2 to 4 letters, so spelling and dialect matter little. The file is a small
 * table of one-byte weights (tools/train.py makes it); reading it and scoring a message take no libraries.
 */
class TextModel private constructor(
    private val bits: Int,
    private val cats: Array<Cat>,
    private val scale: FloatArray,
    private val bias: FloatArray,
    private val w: ByteArray,
) {
    class Guess(val cat: Cat, val p: Float)

    fun predict(normalized: String): Guess? {
        val s = shape(normalized)
        if (s.length < 6) return null
        val n = cats.size
        val sum = FloatArray(n)
        val mask = (1 shl bits) - 1
        var grams = 0
        for (i in s.indices) {
            var h = -0x7ee3623b
            for (k in 0 until 4) {
                if (i + k >= s.length) break
                h = (h xor s[i + k].code) * 0x01000193
                if (k == 0) continue
                val at = ((h xor (h ushr 15)) and mask) * n
                for (c in 0 until n) sum[c] += w[at + c]
                grams++
            }
        }
        if (grams == 0) return null
        val norm = kotlin.math.sqrt(grams.toFloat())
        var max = Float.NEGATIVE_INFINITY
        for (c in 0 until n) { sum[c] = sum[c] * scale[c] / norm + bias[c]; if (sum[c] > max) max = sum[c] }
        var total = 0f; var best = 0
        for (c in 0 until n) { val e = kotlin.math.exp(sum[c] - max); total += e; if (sum[c] > sum[best]) best = c; sum[c] = sum[c] }
        return Guess(cats[best], 1f / total)
    }

    companion object {
        /** Digits become 0, runs of other signs one space: the model sees the form of a text, not its numbers. */
        fun shape(t: String): String {
            val b = StringBuilder(t.length + 2).append(' ')
            for (c in t) {
                val x = when { c in '0'..'9' -> '0'; c.isLetter() || c == '%' || c == '/' -> c; else -> ' ' }
                if (x == ' ' && b.last() == ' ') continue
                if (x == '0' && b.length > 1 && b.last() == '0' && b[b.length - 2] == '0') continue
                b.append(x)
            }
            if (b.last() != ' ') b.append(' ')
            return b.toString()
        }

        fun read(input: InputStream): TextModel = DataInputStream(input.buffered()).use { d ->
            require(d.readInt() == 0x52534C31)
            val bits = d.readByte().toInt(); val n = d.readByte().toInt()
            val cats = Array(n) { Cat.of(d.readByte().toInt()) }
            val scale = FloatArray(n) { d.readFloat() }
            val bias = FloatArray(n) { d.readFloat() }
            val w = ByteArray((1 shl bits) * n).also { d.readFully(it) }
            TextModel(bits, cats, scale, bias, w)
        }
    }
}
