package com.risala.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri

/** Something sent with a message. [uri] is in the phone's store, or «vault:file:key» for a private chat. */
data class Att(val uri: String, val type: String) {
    val image get() = type.startsWith("image/")
    val line get() = "$uri|$type"
    companion object {
        /** What is kept in a message's `media`: one attachment a line. A line with no kind is a picture. */
        fun read(media: String?): List<Att> = media.orEmpty().lines().filter { it.isNotBlank() }.map { Att(it.substringBeforeLast('|'), if ('|' in it) it.substringAfterLast('|') else "image/*") }
        fun write(l: List<Att>): String? = l.joinToString("\n") { it.line }.ifEmpty { null }
        /** Parts of a picture message that are not for the reader. */
        fun hidden(type: String) = type == "application/smil" || type == "text/plain"
    }
}

object Pictures {
    /** Decodes no larger than needed, the right way up (a camera writes how it was held beside the picture). */
    fun decode(b: ByteArray, max: Int): Bitmap? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(b, 0, b.size, o)
        var k = 1; while (maxOf(o.outWidth, o.outHeight) / (k * 2) >= max) k *= 2
        val p = BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = k }) ?: return null
        val turn = when (runCatching { ExifInterface(b.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)) { 3 -> 180f; 6 -> 90f; 8 -> 270f; else -> 0f }
        if (turn == 0f) p else Bitmap.createBitmap(p, 0, 0, p.width, p.height, Matrix().apply { postRotate(turn) }, true)
    }.getOrNull()

    fun bytes(ctx: Context, uri: String): ByteArray? = runCatching { ctx.contentResolver.openInputStream(Uri.parse(uri))?.use { it.readBytes() } }.getOrNull()
}
