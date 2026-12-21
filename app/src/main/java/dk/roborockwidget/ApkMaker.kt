package dk.roborockwidget

import android.content.Context
import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import java.io.*
import java.security.KeyFactory
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** Laver en færdig installationsfil (APK) med opsætningen indbygget, signeret med samme nøgle som appen. */
object ApkMaker {
    private class Counting(out: OutputStream) : FilterOutputStream(out) {
        var n = 0L
        override fun write(b: Int) { out.write(b); n++ }
        override fun write(b: ByteArray, off: Int, len: Int) { out.write(b, off, len); n += len }
    }

    private fun isOldSignature(name: String): Boolean {
        if (!name.startsWith("META-INF/")) return false
        val u = name.uppercase()
        return u == "META-INF/MANIFEST.MF" || u.endsWith(".SF") || u.endsWith(".RSA") || u.endsWith(".DSA") || u.endsWith(".EC")
    }

    /** Kopierer en zip-fil, fjerner gammel signatur og lægger preset.json ind. Lager-filer ligger 4-byte alignet. */
    fun repack(src: File, preset: ByteArray, out: File) {
        ZipFile(src).use { zf ->
            val cos = Counting(BufferedOutputStream(FileOutputStream(out)))
            val zos = ZipOutputStream(cos)
            zos.setLevel(6)
            fun put(name: String, bytes: ByteArray, stored: Boolean) {
                val ze = ZipEntry(name)
                if (stored) {
                    val crc = CRC32().also { it.update(bytes) }
                    ze.method = ZipEntry.STORED
                    ze.size = bytes.size.toLong(); ze.compressedSize = bytes.size.toLong(); ze.crc = crc.value
                    val base = cos.n + 30 + name.toByteArray(Charsets.UTF_8).size
                    val r = ((4 - (base % 4)) % 4).toInt()
                    if (r != 0) {
                        val len = r + 4
                        val ex = ByteArray(len)
                        ex[0] = 0x35; ex[1] = 0xD9.toByte()      // id (som zipalign)
                        ex[2] = (len - 4).toByte(); ex[3] = 0
                        ze.extra = ex
                    }
                } else ze.method = ZipEntry.DEFLATED
                zos.putNextEntry(ze)
                zos.write(bytes)
                zos.closeEntry()
            }
            for (e in zf.entries()) {
                if (e.isDirectory || isOldSignature(e.name) || e.name == "assets/preset.json") continue
                val bytes = zf.getInputStream(e).use { it.readBytes() }
                put(e.name, bytes, e.method == ZipEntry.STORED)
            }
            put("assets/preset.json", preset, false)
            zos.finish(); zos.close()
        }
    }

    /** Bygger og signerer. Kaster en fejl med forklaring, hvis noget går galt. */
    fun build(ctx: Context, presetJson: String, outFile: File) {
        val tmp = File(ctx.cacheDir, "uden-signatur.apk")
        repack(File(ctx.packageCodePath), presetJson.toByteArray(Charsets.UTF_8), tmp)
        val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(ctx.assets.open("signer.key").use { it.readBytes() }))
        val cert = CertificateFactory.getInstance("X.509").generateCertificate(ctx.assets.open("signer.crt").use { ByteArrayInputStream(it.readBytes()) }) as X509Certificate
        val sc = ApkSigner.SignerConfig.Builder("roborock", key, listOf(cert)).build()
        if (outFile.exists()) outFile.delete()
        ApkSigner.Builder(listOf(sc))
            .setInputApk(tmp).setOutputApk(outFile)
            .setMinSdkVersion(26)
            .setV1SigningEnabled(true).setV2SigningEnabled(true).setV3SigningEnabled(true)
            .build().sign()
        val res = ApkVerifier.Builder(outFile).setMinCheckedPlatformVersion(26).build().verify()
        tmp.delete()
        if (!res.isVerified) throw Exception("Filen blev ikke godkendt: " + res.errors.joinToString { it.toString() }.take(200))
    }
}
