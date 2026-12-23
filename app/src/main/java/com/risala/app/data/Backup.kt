package com.risala.app.data

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** One file with every text message, the user's choices and (if unlocked) the private chats, locked with a password. */
object Backup {
    private const val MAGIC = 0x52534C42
    private const val ROUNDS = 210_000

    private fun key(password: CharArray, salt: ByteArray) =
        SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(password, salt, ROUNDS, 256)).encoded, "AES")

    fun seal(json: ByteArray, password: CharArray, out: java.io.OutputStream) {
        val r = SecureRandom(); val salt = ByteArray(16).also(r::nextBytes); val iv = ByteArray(12).also(r::nextBytes)
        val d = DataOutputStream(out.buffered())
        d.writeInt(MAGIC); d.write(salt); d.write(iv); d.flush()
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv)) }
        GZIPOutputStream(CipherOutputStream(d, c)).use { it.write(json) }
    }

    /** Null when the file is not a backup or the password is wrong. */
    fun unseal(input: java.io.InputStream, password: CharArray): ByteArray? = runCatching {
        val d = DataInputStream(input.buffered())
        if (d.readInt() != MAGIC) return null
        val salt = ByteArray(16).also(d::readFully); val iv = ByteArray(12).also(d::readFully)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv)) }
        GZIPInputStream(c.doFinal(d.readBytes()).inputStream()).readBytes()
    }.getOrNull()

    suspend fun write(st: Store, uri: Uri, password: CharArray): Int {
        val list = JSONArray(); var n = 0
        for (t in st.dao.threads()) for (m in st.dao.allOfThread(t)) if (!m.mms) { list.put(JSONArray().put(m.address).put(m.body).put(m.date).put(if (m.mine) 1 else 0).put(if (m.star) 1 else 0)); n++ }
        val hidden = JSONArray()
        if (st.prefs.now.privateOn) for (t in st.dao.vaultThreadList()) for (m in st.dao.vaultMsgList(t.hash)) { val o = st.vault.read(m); hidden.put(JSONArray().put(o.address).put(o.body).put(m.date).put(if (m.mine) 1 else 0)); n++ }
        val rules = JSONArray(); st.dao.rules().forEach { rules.put(JSONArray().put(it.key).put(it.cat).put(it.address)) }
        val j = JSONObject().put("v", 1).put("messages", list).put("private", hidden).put("rules", rules)
        st.ctx.contentResolver.openOutputStream(uri, "wt")!!.use { seal(j.toString().toByteArray(), password, it) }
        return n
    }

    /** The number of messages added, or -1 when the password or the file is wrong. */
    suspend fun read(st: Store, uri: Uri, password: CharArray): Int {
        val b = st.ctx.contentResolver.openInputStream(uri)?.use { unseal(it, password) } ?: return -1
        val j = JSONObject(String(b)); var n = 0
        j.optJSONArray("rules")?.let { a -> for (i in 0 until a.length()) a.getJSONArray(i).let { st.dao.putRule(Rule(it.getString(0), it.getInt(1), it.getString(2))) } }
        // Private chats come back as ordinary ones when the feature is off on this phone.
        for (name in listOf("messages", "private")) j.optJSONArray(name)?.let { a ->
            for (i in 0 until a.length()) a.getJSONArray(i).let { if (st.restoreIfMissing(it.getString(0), it.getString(1), it.getLong(2), it.getInt(3) == 1)) n++ }
        }
        st.sync()
        return n
    }
}
