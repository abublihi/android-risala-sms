package com.risala.app.core

import java.io.ByteArrayOutputStream

/**
 * The small part of the MMS format (OMA MMS encapsulation) the app needs: reading «a message is waiting» and
 * the downloaded message, and writing an outgoing message and the «received» reply. Plain Kotlin, no Android.
 */
object Pdu {
    class Part(val type: String, val name: String, val data: ByteArray)
    class Notification(val location: String, val transaction: String, val from: String?)
    class Message(val from: String?, val to: List<String>, val subject: String?, val dateMs: Long, val id: String?, val transaction: String?, val parts: List<Part>)

    // Header numbers (with the high bit set) and values from the specification.
    private const val BCC = 0x81; private const val CC = 0x82; private const val LOCATION = 0x83; private const val CONTENT_TYPE = 0x84
    private const val DATE = 0x85; private const val DELIVERY = 0x86; private const val FROM = 0x89; private const val MSG_ID = 0x8B
    private const val MSG_TYPE = 0x8C; private const val VERSION = 0x8D; private const val READ_REPORT = 0x90; private const val SUBJECT = 0x96
    private const val TO = 0x97; private const val TRANSACTION = 0x98
    const val SEND_REQ = 0x80; const val SEND_CONF = 0x81; const val NOTIFICATION = 0x82; const val RETRIEVED = 0x84; const val ACK = 0x85

    private val TYPES = arrayOf(
        "*/*", "text/*", "text/html", "text/plain", "text/x-hdml", "text/x-ttml", "text/x-vCalendar", "text/x-vCard", "text/vnd.wap.wml",
        "text/vnd.wap.wmlscript", "text/vnd.wap.wta-event", "multipart/*", "multipart/mixed", "multipart/form-data", "multipart/byterantes",
        "multipart/alternative", "application/*", "application/java-vm", "application/x-www-form-urlencoded", "application/x-hdmlc",
        "application/vnd.wap.wmlc", "application/vnd.wap.wmlscriptc", "application/vnd.wap.wta-eventc", "application/vnd.wap.uaprof",
        "application/vnd.wap.wtls-ca-certificate", "application/vnd.wap.wtls-user-certificate", "application/x-x509-ca-cert",
        "application/x-x509-user-cert", "image/*", "image/gif", "image/jpeg", "image/tiff", "image/png", "image/vnd.wap.wbmp",
        "application/vnd.wap.multipart.*", "application/vnd.wap.multipart.mixed", "application/vnd.wap.multipart.form-data",
        "application/vnd.wap.multipart.byteranges", "application/vnd.wap.multipart.alternative", "application/xml", "text/xml",
        "application/vnd.wap.wbxml", "application/x-x968-cross-cert", "application/x-x968-ca-cert", "application/x-x968-user-cert",
        "text/vnd.wap.si", "application/vnd.wap.sic", "text/vnd.wap.sl", "application/vnd.wap.slc", "text/vnd.wap.co", "application/vnd.wap.coc",
        "application/vnd.wap.multipart.related", "application/vnd.wap.sia",
    )

    // ------------------------------------------------------------------ reading

    private class In(val b: ByteArray, var p: Int = 0, var end: Int = b.size) {
        fun more() = p < end
        fun peek() = b[p].toInt() and 255
        fun u8() = b[p++].toInt() and 255
        fun uintvar(): Int { var v = 0; while (more()) { val x = u8(); v = (v shl 7) or (x and 127); if (x and 128 == 0) break }; return v }
        fun length(): Int { val x = u8(); return if (x == 31) uintvar() else x }
        fun raw(): ByteArray { val s = p; while (more() && b[p].toInt() != 0) p++; val r = b.copyOfRange(s, p); if (more()) p++; return r }
        fun text(): String { if (more() && peek() == 127) p++; if (more() && peek() == 34) p++; return String(raw(), Charsets.UTF_8) }
        fun long(): Long { val n = u8(); var v = 0L; repeat(n) { v = (v shl 8) or u8().toLong() }; return v }
        /** Encoded-string: plain text, or a length, a character set and text. */
        fun encoded(): String {
            if (peek() > 31) return text()
            val n = length(); val stop = p + n
            val cs = if (peek() and 128 != 0) u8() and 127 else long().toInt()
            if (more() && peek() == 127) p++
            val r = raw(); p = stop
            return String(r, charset(cs))
        }
        fun charset(id: Int) = when (id) { 1000, 1015 -> Charsets.UTF_16; 4 -> Charsets.ISO_8859_1; else -> Charsets.UTF_8 }
        /** Skips a value whose header the app does not use. */
        fun skip() { val x = peek(); when { x < 31 -> { p++; p += x }; x == 31 -> { p++; val n = uintvar(); p += n }; x < 128 -> text(); else -> p++ } }
    }

    private class Type(val name: String, val params: Map<Int, String>)

    private fun type(i: In): Type {
        val x = i.peek()
        if (x > 127) { i.p++; return Type(TYPES.getOrElse(x and 127) { "application/octet-stream" }, emptyMap()) }
        if (x in 32..127) return Type(i.text(), emptyMap())
        val n = i.length(); val stop = i.p + n
        val name = if (i.peek() > 127) TYPES.getOrElse(i.u8() and 127) { "application/octet-stream" } else i.text()
        val ps = HashMap<Int, String>()
        while (i.p < stop) {
            val k = if (i.peek() > 127) i.u8() and 127 else { i.text(); -1 }
            when (k) {
                1 -> ps[1] = if (i.peek() > 127) (i.u8() and 127).toString() else i.long().toString() // charset
                5, 0x17, 6, 0x18, 9, 0x19, 10 -> ps[k] = if (i.peek() > 127) { i.u8(); "" } else i.text()
                else -> i.skip()
            }
        }
        i.p = stop
        return Type(name, ps)
    }

    private fun address(s: String) = s.substringBefore("/TYPE=").trim()

    private class Head(val type: Int, val location: String?, val tx: String?, val from: String?, val to: List<String>, val subject: String?, val date: Long, val id: String?, val content: Type?)

    private fun head(i: In): Head {
        var type = 0; var loc: String? = null; var tx: String? = null; var from: String? = null; var sub: String? = null; var date = 0L; var id: String? = null; var ct: Type? = null
        val to = ArrayList<String>()
        while (i.more() && ct == null) {
            when (val h = i.u8()) {
                MSG_TYPE -> type = i.u8()
                TRANSACTION -> tx = i.text()
                LOCATION -> loc = i.text()
                MSG_ID -> id = i.text()
                DATE -> date = i.long()
                SUBJECT -> sub = i.encoded()
                TO, CC -> to += address(i.encoded())
                FROM -> { val n = i.length(); val stop = i.p + n; if (i.u8() == 128) from = address(i.encoded()); i.p = stop }
                CONTENT_TYPE -> ct = type(i)
                else -> if (h and 128 != 0) i.skip() else { i.p--; i.text(); i.text() }
            }
        }
        return Head(type, loc, tx, from, to, sub, date, id, ct)
    }

    fun typeOf(b: ByteArray): Int = runCatching { head(In(b)).type }.getOrDefault(0)

    fun notification(b: ByteArray): Notification? = runCatching {
        val h = head(In(b))
        if (h.type != NOTIFICATION || h.location == null) null else Notification(h.location, h.tx ?: "", h.from)
    }.getOrNull()

    fun message(b: ByteArray): Message? = runCatching {
        val i = In(b); val h = head(i)
        if (h.content == null) return null
        val parts = ArrayList<Part>()
        if (h.content.name.contains("multipart")) {
            var left = i.uintvar()
            while (left-- > 0 && i.more()) {
                val headLen = i.uintvar(); val dataLen = i.uintvar(); val stop = i.p + headLen
                val sub = In(b, i.p, stop)
                val t = type(sub)
                var name = t.params[5] ?: t.params[0x17] ?: ""
                while (sub.more()) {
                    when (val k = sub.u8()) {
                        0x8E -> name = sub.text() // content-location
                        0xC0 -> { val id = sub.text().trim('<', '>'); if (name.isEmpty()) name = id }
                        else -> if (k and 128 != 0) sub.skip() else { sub.p--; sub.text(); sub.text() }
                    }
                }
                val data = b.copyOfRange(stop, (stop + dataLen).coerceAtMost(b.size))
                val cs = t.params[1]?.toIntOrNull()
                val fixed = if (t.name.startsWith("text/") && cs != null && cs != 106 && cs != 3) String(data, i.charset(cs)).toByteArray() else data
                parts += Part(t.name, name.ifEmpty { "part${parts.size}" }, fixed)
                i.p = stop + dataLen
            }
        } else parts += Part(h.content.name, "part0", b.copyOfRange(i.p, b.size))
        Message(h.from, h.to, h.subject, h.date * 1000, h.id, h.tx, parts)
    }.getOrNull()

    // ------------------------------------------------------------------ writing

    private class Out { val o = ByteArrayOutputStream()
        fun u8(v: Int) = apply { o.write(v) }
        fun text(s: String) = apply { val b = s.toByteArray(); if (b.isNotEmpty() && (b[0].toInt() and 255) > 127) o.write(127); o.write(b); o.write(0) }
        fun uintvar(v: Int) = apply { var n = 4; while (n > 0 && (v ushr (7 * n)) == 0) n--; for (k in n downTo 0) o.write(((v ushr (7 * k)) and 127) or (if (k > 0) 128 else 0)) }
        fun length(n: Int) = apply { if (n < 31) o.write(n) else { o.write(31); uintvar(n) } }
        fun bytes(b: ByteArray) = apply { o.write(b) }
        fun encoded(s: String) = apply { val t = Out().u8(0x80 or 106).text(s).o.toByteArray(); length(t.size); bytes(t) }
    }

    private fun phone(a: String) = if ('@' in a) a else "$a/TYPE=PLMN"

    /** An outgoing message with text and pictures, plus the small layout file some networks insist on. */
    fun send(to: List<String>, parts: List<Part>, transaction: String): ByteArray {
        val o = Out()
        o.u8(MSG_TYPE).u8(SEND_REQ).u8(TRANSACTION).text(transaction).u8(VERSION).u8(0x92)
        o.u8(FROM).u8(1).u8(0x81) // the network fills in the sender
        to.forEach { o.u8(TO).encoded(phone(it)) }
        o.u8(DELIVERY).u8(0x81).u8(READ_REPORT).u8(0x81)
        val ct = Out().u8(0x80 or 0x33).u8(0x8A).text("<smil>").u8(0x89).text("application/smil").o.toByteArray()
        o.u8(CONTENT_TYPE).length(ct.size).bytes(ct)
        val all = listOf(Part("application/smil", "smil.xml", smil(parts).toByteArray())) + parts
        o.uintvar(all.size)
        for (p in all) {
            val h = Out()
            val t = Out().also { x ->
                val at = TYPES.indexOf(p.type)
                if (at >= 0) x.u8(0x80 or at) else x.text(p.type)
                if (p.type.startsWith("text/")) x.u8(0x81).u8(0x80 or 106)
                x.u8(0x85).text(p.name)
            }.o.toByteArray()
            h.length(t.size).bytes(t)
            h.u8(0xC0).u8(34).text(if (p.name == "smil.xml") "<smil>" else "<${p.name}>")
            h.u8(0x8E).text(p.name)
            val hb = h.o.toByteArray()
            o.uintvar(hb.size).uintvar(p.data.size).bytes(hb).bytes(p.data)
        }
        return o.o.toByteArray()
    }

    fun ack(transaction: String): ByteArray = Out().u8(MSG_TYPE).u8(ACK).u8(TRANSACTION).text(transaction).u8(VERSION).u8(0x92).o.toByteArray()

    private fun smil(parts: List<Part>) = buildString {
        append("<smil><head><layout><root-layout/><region id=\"Image\" top=\"0\" left=\"0\" height=\"80%\" width=\"100%\" fit=\"meet\"/><region id=\"Text\" top=\"80%\" left=\"0\" height=\"20%\" width=\"100%\"/></layout></head><body><par dur=\"8000ms\">")
        for (p in parts) if (p.type.startsWith("image/")) append("<img src=\"${p.name}\" region=\"Image\"/>") else if (p.type.startsWith("text/")) append("<text src=\"${p.name}\" region=\"Text\"/>")
        append("</par></body></smil>")
    }
}
