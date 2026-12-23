package com.risala.app.data

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.spec.MGF1ParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec

/**
 * Private chats. Each message is locked with a random AES key; that key is locked with a public key whose
 * private half stays in the phone's secure hardware and opens only after the user's fingerprint or screen
 * lock. So a message can be stored while the phone is locked, but not read.
 */
class Vault(private val ctx: Context, private val dao: MsgDao) {
    class Opened(val address: String, val body: String, val media: String? = null)
    private val dir get() = java.io.File(ctx.filesDir, "vault").apply { mkdirs() }

    private var writeKey: Pair<Long, SecretKey>? = null
    private val open = ConcurrentHashMap<Long, SecretKey>()
    private val rnd = SecureRandom()

    fun lock() { open.clear() }

    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun ready() = runCatching { store().containsAlias(ALIAS) }.getOrDefault(false)

    fun create() {
        if (ready()) return
        val g = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore")
        val b = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(2048).setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA1)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP)
            .setUserAuthenticationRequired(true)
        if (Build.VERSION.SDK_INT >= 30) b.setUserAuthenticationParameters(AUTH_SECONDS, KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL)
        else @Suppress("DEPRECATION") b.setUserAuthenticationValidityDurationSeconds(AUTH_SECONDS)
        g.initialize(b.build())
        g.generateKeyPair()
        writeKey = null
    }

    fun destroy() { runCatching { store().deleteEntry(ALIAS) }; writeKey = null; open.clear() }

    private val oaep = OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT)

    private suspend fun keyForWriting(): Pair<Long, SecretKey> {
        writeKey?.let { return it }
        val k = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val pub = store().getCertificate(ALIAS).publicKey
        val plain = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(pub.encoded))
        val c = Cipher.getInstance("RSA/ECB/OAEPPadding").apply { init(Cipher.ENCRYPT_MODE, plain, oaep) }
        val id = dao.addKey(VaultKey(wrapped = c.doFinal(k.encoded)))
        open[id] = k
        return (id to k).also { writeKey = it }
    }

    /** Throws when the user has not just unlocked with a fingerprint or the screen lock. */
    private suspend fun keyForReading(id: Long): SecretKey {
        open[id]?.let { return it }
        val w = dao.vaultKey(id) ?: error("no key")
        val c = Cipher.getInstance("RSA/ECB/OAEPPadding").apply { init(Cipher.DECRYPT_MODE, store().getKey(ALIAS, null) as PrivateKey, oaep) }
        return SecretKeySpec(c.doFinal(w.wrapped), "AES").also { open[id] = it }
    }

    private fun seal(k: SecretKey, vararg s: String): ByteArray {
        val plain = ByteArrayOutputStream().also { o -> DataOutputStream(o).use { d -> s.forEach { x -> val b = x.toByteArray(); d.writeInt(b.size); d.write(b) } } }.toByteArray()
        val iv = ByteArray(12).also(rnd::nextBytes)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(128, iv)) }
        return iv + c.doFinal(plain)
    }

    private fun unseal(k: SecretKey, data: ByteArray): List<String> {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, data, 0, 12)) }
        val d = DataInputStream(ByteArrayInputStream(c.doFinal(data, 12, data.size - 12)))
        val out = ArrayList<String>()
        while (d.available() > 0) { val b = ByteArray(d.readInt()); d.readFully(b); out += String(b) }
        return out
    }

    /** A sender's number is stored only as a fingerprint of it, mixed with a random value of this phone. */
    fun hash(key: String): String {
        val p = ctx.getSharedPreferences("vault", Context.MODE_PRIVATE)
        val salt = p.getString("salt", null) ?: ByteArray(16).also(rnd::nextBytes).joinToString("") { "%02x".format(it) }.also { p.edit().putString("salt", it).apply() }
        return MessageDigest.getInstance("SHA-256").digest((salt + key).toByteArray()).joinToString("") { "%02x".format(it) }
    }

    suspend fun has(key: String): Boolean { val h = hash(key); return dao.vaultThreadList().any { it.hash == h } }

    suspend fun addThread(key: String, address: String): String {
        val (id, k) = keyForWriting(); val h = hash(key)
        dao.putVaultThread(VaultThread(h, id, seal(k, address)))
        return h
    }

    /** Locks an attachment into a file of its own. Its name starts with the chat, so that all of a chat's files can be deleted. */
    suspend fun keep(hash: String, data: ByteArray, type: String): Att {
        val (id, k) = keyForWriting(); val name = hash.take(32) + "-" + java.util.UUID.randomUUID()
        val iv = ByteArray(12).also(rnd::nextBytes); val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(128, iv)) }
        java.io.File(dir, name).writeBytes(iv + c.doFinal(data))
        return Att("vault:$name:$id", type)
    }
    suspend fun file(uri: String): ByteArray {
        val (_, name, id) = uri.split(':'); val b = java.io.File(dir, name).readBytes()
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, keyForReading(id.toLong()), GCMParameterSpec(128, b, 0, 12)) }.doFinal(b, 12, b.size - 12)
    }
    suspend fun drop(hash: String) { dao.dropVaultMsgs(hash); dao.dropVaultThread(hash); dir.listFiles()?.filter { it.name.startsWith(hash.take(32) + "-") }?.forEach { it.delete() } }

    suspend fun add(hash: String, address: String, list: List<Msg>): List<Long> {
        val (id, k) = keyForWriting()
        return dao.addVault(list.map { VaultMsg(hash = hash, keyId = id, date = it.date, mine = it.mine, read = it.read, status = it.status, data = seal(k, address, it.body, it.media.orEmpty())) })
    }

    suspend fun read(m: VaultMsg): Opened = unseal(keyForReading(m.keyId), m.data).let { Opened(it[0], it[1], it.getOrNull(2)?.ifEmpty { null }) }
    suspend fun address(t: VaultThread): String = unseal(keyForReading(t.keyId), t.data)[0]

    companion object { private const val ALIAS = "private_chats"; const val AUTH_SECONDS = 300 }
}
