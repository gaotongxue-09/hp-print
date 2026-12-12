package com.hpprint.app.data.scan.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** 一份已保存的证件：原件与 A4 排版图都按文件加密落盘。 */
data class CertEntry(
    val id: String,
    val kind: CardKind,
    val created: Long,
    val hasFront: Boolean,
    val hasBack: Boolean,
    val hasA4: Boolean,
    /** 用户自定义名称；空串表示未命名，展示时回退为证件类型名。 */
    val name: String = "",
)

/**
 * 证件缓存（本地加密）。
 *
 * 目录：`files/certs/<id>/{front.enc,back.enc,a4.enc}` + `files/certs/index.json`
 * 图片字节用 Android Keystore 里的 AES-256-GCM 密钥加密，密钥不出安全硬件；
 * 索引只保存类型/时间等元数据，不含任何明文图像。
 */
class CertStore private constructor(context: Context) {

    private val root = File(context.filesDir, "certs").apply { mkdirs() }
    private val indexFile = File(root, "index.json")
    private val lock = Any()

    fun entries(): List<CertEntry> = synchronized(lock) {
        val list = mutableListOf<CertEntry>()
        if (!indexFile.exists()) return list
        runCatching {
            val arr = JSONArray(indexFile.readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val id = o.optString("id")
                if (id.isEmpty()) continue
                val dir = File(root, id)
                val front = File(dir, FRONT).exists()
                val back = File(dir, BACK).exists()
                val a4 = File(dir, A4).exists()
                if (!front && !back && !a4) continue
                list.add(
                    CertEntry(
                        id = id,
                        kind = runCatching { CardKind.valueOf(o.optString("kind")) }
                            .getOrDefault(CardKind.default),
                        created = o.optLong("created", 0L),
                        hasFront = front,
                        hasBack = back,
                        hasA4 = a4,
                        name = o.optString("name", ""),
                    )
                )
            }
        }
        list.sortedByDescending { it.created }
    }

    fun hasEntries(): Boolean = entries().isNotEmpty()

    fun latest(): CertEntry? = entries().firstOrNull()

    fun find(id: String): CertEntry? = entries().firstOrNull { it.id == id }

    /** 重命名一份证件；空名视为清除自定义名称。 */
    fun rename(entry: CertEntry, name: String): Boolean = synchronized(lock) {
        val arr = readIndex()
        var found = false
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("id") != entry.id) continue
            o.put("name", name.trim())
            found = true
        }
        if (!found) return false
        runCatching { indexFile.writeText(arr.toString()) }.isSuccess
    }

    /** 保存一份证件；front/back/a4 至少有一个非空才落盘。返回写入后的条目。 */
    fun save(kind: CardKind, front: Bitmap?, back: Bitmap?, a4: Bitmap?): CertEntry? {
        val payload = listOfNotNull(
            front?.let { FRONT to it },
            back?.let { BACK to it },
            a4?.let { A4 to it },
        )
        if (payload.isEmpty()) return null
        val id = "c" + System.currentTimeMillis()
        val dir = File(root, id).apply { mkdirs() }
        var written = emptyList<String>()
        for ((name, bmp) in payload) {
            val bytes = runCatching { encodeJpeg(bmp) }.getOrNull() ?: continue
            val enc = runCatching { encrypt(bytes) }.getOrNull() ?: continue
            val ok = runCatching { File(dir, name).writeBytes(enc) }.isSuccess
            if (ok) written = written + name
        }
        if (written.isEmpty()) {
            dir.deleteRecursively()
            return null
        }
        val entry = CertEntry(
            id = id,
            kind = kind,
            created = System.currentTimeMillis(),
            hasFront = FRONT in written,
            hasBack = BACK in written,
            hasA4 = A4 in written,
        )
        synchronized(lock) {
            val arr = readIndex()
            arr.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("kind", entry.kind.name)
                    put("created", entry.created)
                }
            )
            runCatching { indexFile.writeText(arr.toString()) }
        }
        return entry
    }

    fun loadFront(entry: CertEntry, maxDim: Int = 0): Bitmap? = load(entry, FRONT, maxDim)
    fun loadBack(entry: CertEntry, maxDim: Int = 0): Bitmap? = load(entry, BACK, maxDim)
    fun loadA4(entry: CertEntry, maxDim: Int = 0): Bitmap? = load(entry, A4, maxDim)

    /** 列表缩略图：优先正面，其次 A4。 */
    fun thumb(entry: CertEntry, maxDim: Int = 360): Bitmap? =
        loadFront(entry, maxDim) ?: loadA4(entry, maxDim)

    fun delete(entry: CertEntry): Boolean {
        File(root, entry.id).deleteRecursively()
        synchronized(lock) {
            val arr = readIndex()
            val next = JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optString("id") != entry.id) next.put(o)
            }
            runCatching { indexFile.writeText(next.toString()) }
        }
        return true
    }

    private fun readIndex(): JSONArray = runCatching {
        if (indexFile.exists()) JSONArray(indexFile.readText()) else JSONArray()
    }.getOrDefault(JSONArray())

    private fun load(entry: CertEntry, name: String, maxDim: Int): Bitmap? {
        val f = File(File(root, entry.id), name)
        if (!f.exists()) return null
        val plain = runCatching { decrypt(f.readBytes()) }.getOrNull() ?: return null
        return runCatching { decodeJpeg(plain, maxDim) }.getOrNull()
    }

    private fun encodeJpeg(bmp: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
        return out.toByteArray()
    }

    private fun decodeJpeg(bytes: ByteArray, maxDim: Int): Bitmap? {
        if (maxDim <= 0) return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxDim && bounds.outHeight / (sample * 2) >= maxDim) {
            sample *= 2
        }
        return BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        )
    }

    private fun encrypt(data: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        return cipher.iv + cipher.doFinal(data)
    }

    private fun decrypt(data: ByteArray): ByteArray {
        val iv = data.copyOfRange(0, IV_SIZE)
        val body = data.copyOfRange(IV_SIZE, data.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return cipher.doFinal(body)
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "hp_cert_cache_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_SIZE = 12
        private const val FRONT = "front.enc"
        private const val BACK = "back.enc"
        private const val A4 = "a4.enc"

        @Volatile
        private var instance: CertStore? = null

        fun get(context: Context): CertStore =
            instance ?: synchronized(this) {
                instance ?: CertStore(context.applicationContext).also { instance = it }
            }
    }
}
