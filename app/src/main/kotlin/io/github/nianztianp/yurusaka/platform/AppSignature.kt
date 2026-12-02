package io.github.nianztianp.yurusaka.platform

import android.content.Context
import android.content.pm.PackageManager
import java.security.MessageDigest

/**
 * SHA-1 of the app's signing certificate as upper-case hex without colons: the value of the
 * `X-Android-Cert` header that Google APIs check against an Android-restricted key (design §10.5).
 */
object AppSignature {
    /** 40 upper-case hex characters, no delimiters: the form Google documents for `X-Android-Cert`. */
    internal fun sha1Hex(certificate: ByteArray): String =
        MessageDigest.getInstance("SHA-1").digest(certificate).joinToString("") { "%02X".format(it) }

    @Volatile
    private var cached: String? = null

    fun certSha1(context: Context): String? {
        cached?.let { return it }
        return try {
            val info = context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
            )
            val signing = info.signingInfo ?: return null
            // The history is ordered oldest first: after a key rotation the last entry is the certificate the APK is
            // signed with now, which is the one a restricted key is registered for.
            val cert = (if (signing.hasMultipleSigners()) signing.apkContentsSigners else signing.signingCertificateHistory)
                ?.lastOrNull() ?: return null
            sha1Hex(cert.toByteArray()).also { cached = it }
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }
}
