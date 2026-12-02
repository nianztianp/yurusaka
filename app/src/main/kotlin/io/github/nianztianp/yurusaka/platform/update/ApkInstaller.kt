package io.github.nianztianp.yurusaka.platform.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** What [ApkInstaller.inspect] reads from a downloaded APK. */
data class ApkInfo(val packageName: String, val versionCode: Long)

/** Hands a downloaded APK to the system installer. An interface so the update logic can be tested without Android. */
interface ApkInstaller {
    /** Where the update APK is downloaded to. */
    fun targetFile(): File

    /** Package name and version code of [apk], or null when it is not a readable APK. */
    fun inspect(apk: File): ApkInfo?

    /** True when the user has allowed this app to install apps (「この提供元のアプリを許可」). */
    fun canInstall(): Boolean

    /** Streams [apk] into an install session and commits it; the outcome arrives on [InstallResults]. */
    fun install(apk: File)
}

/** Install outcomes reported by [InstallResultReceiver]: only the ones the user has to hear about. */
object InstallResults {
    private val _failures = MutableSharedFlow<InstallFailure>(extraBufferCapacity = 4)
    val failures: SharedFlow<InstallFailure> = _failures.asSharedFlow()

    internal fun report(failure: InstallFailure) {
        _failures.tryEmit(failure)
    }
}

enum class InstallFailure { CANCELLED, INCOMPATIBLE, STORAGE, OTHER }

@Singleton
class AndroidApkInstaller @Inject constructor(
    @ApplicationContext private val context: Context,
) : ApkInstaller {

    override fun targetFile(): File = File(File(context.cacheDir, "update"), "yurusaka.apk")

    @Suppress("DEPRECATION")
    override fun inspect(apk: File): ApkInfo? {
        val info = context.packageManager.getPackageArchiveInfo(apk.path, 0) ?: return null
        return ApkInfo(info.packageName, info.longVersionCode)
    }

    override fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    override fun install(apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            // When this app installed itself before, Android may then update it without asking again.
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("yurusaka.apk", 0, apk.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            // Explicit intent, mutable: the system adds the status extras to it.
            val result = Intent(context, InstallResultReceiver::class.java)
            val pending = PendingIntent.getBroadcast(context, sessionId, result, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            session.commit(pending.intentSender)
        }
    }
}

/**
 * Receives the install session's status. The system asks for the user's confirmation through
 * [PackageInstaller.STATUS_PENDING_USER_ACTION]; the confirmation screen is started from here. A successful
 * update replaces and stops the app, so there is nothing to do for success.
 */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) ?: return
                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_FAILURE_ABORTED -> InstallResults.report(InstallFailure.CANCELLED)
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE, PackageInstaller.STATUS_FAILURE_CONFLICT ->
                InstallResults.report(InstallFailure.INCOMPATIBLE)
            PackageInstaller.STATUS_FAILURE_STORAGE -> InstallResults.report(InstallFailure.STORAGE)
            else -> InstallResults.report(InstallFailure.OTHER)
        }
    }
}
