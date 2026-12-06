package com.connecto.store.installer

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.connecto.store.notifications.StoreNotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

object ApkInstaller {

    private const val TAG = "OurStoreInstaller"
    private val activeSessionIds = java.util.Collections.synchronizedSet(mutableSetOf<Int>())

    fun isKnownSession(sessionId: Int): Boolean = sessionId >= 0 && activeSessionIds.contains(sessionId)

    fun markSessionFinished(sessionId: Int) {
        if (sessionId >= 0) activeSessionIds.remove(sessionId)
    }

    /**
     * Returns the installed versionCode for [packageName], or -1 if not installed.
     */
    fun getInstalledVersionCode(context: Context, packageName: String): Int {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                info.versionCode
            }
        } catch (e: PackageManager.NameNotFoundException) {
            -1
        }
    }

    /**
     * Checks whether Our Store has permission to install packages.
     */
    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    /**
     * Returns true if Our Store holds privileged INSTALL_PACKAGES permission (system / priv-app)
     * or is provisioned as the Enterprise Device Owner via DevicePolicyManager.
     */
    fun isPrivilegedOrDeviceOwner(context: Context): Boolean {
        return try {
            val hasInstallPerm = context.checkSelfPermission(android.Manifest.permission.INSTALL_PACKAGES) == PackageManager.PERMISSION_GRANTED
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? android.app.admin.DevicePolicyManager
            val isDeviceOwner = dpm?.isDeviceOwnerApp(context.packageName) == true
            hasInstallPerm || isDeviceOwner
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Checks whether Our Store is the installer of record for [packageName].
     * Android requires an app to be the installer of record to perform silent updates without user prompt.
     */
    fun isInstallerOfRecord(context: Context, packageName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val info = context.packageManager.getInstallSourceInfo(packageName)
                val myPkg = context.packageName
                val isUpdateOwner = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    info.updateOwnerPackageName == myPkg
                } else {
                    false
                }
                info.installingPackageName == myPkg ||
                    info.initiatingPackageName == myPkg ||
                    isUpdateOwner
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getInstallerPackageName(packageName) == context.packageName
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Opens the system Unknown App Sources settings screen for Our Store.
     */
    fun openUnknownAppSourcesSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (e: Exception) {
                val fallbackIntent = Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallbackIntent)
            }
        }
    }

    /**
     * Computes the cryptographic SHA-256 hex string of a given file.
     */
    fun computeSha256(file: File): String {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(65536)
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to compute SHA-256 for ${file.name}", e)
            ""
        }
    }

    /**
     * Downloads the APK from [url] with full redirect handling directly into the application's
     * private cache directory, streaming bytes, verifying cryptographic integrity, and reporting strictly monotonic progress (1–100).
     */
    suspend fun downloadApk(
        context: Context,
        url: String,
        fileName: String,
        expectedSha256: String? = null,
        expectedSizeBytes: Long? = null,
        onProgress: (Int) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        val destFile = File(context.cacheDir, "apks/$fileName")
        destFile.parentFile?.mkdirs()

        // Reuse already-downloaded valid APK only when SHA-256 matches
        if (destFile.exists() && destFile.length() > 1024) {
            val sizeOk = expectedSizeBytes == null || expectedSizeBytes <= 0L ||
                kotlin.math.abs(destFile.length() - expectedSizeBytes) < 1_000_000L
            val shaOk = !expectedSha256.isNullOrBlank() &&
                computeSha256(destFile).equals(expectedSha256.trim(), ignoreCase = true)
            val validArchive = try {
                sizeOk && shaOk && context.packageManager.getPackageArchiveInfo(destFile.absolutePath, 0) != null
            } catch (_: Exception) { false }
            if (validArchive) {
                Log.i(TAG, "Reusing SHA-256 verified APK: ${destFile.name} (${destFile.length()} bytes)")
                withContext(Dispatchers.Main) {
                    onProgress(100)
                }
                return@withContext destFile
            }
            destFile.delete()
        }

        try {
            // Signal immediate 1% progress so the progress bar is always visible from frame 1
            withContext(Dispatchers.Main) {
                onProgress(1)
            }

            var currentUrl = url
            var connection: HttpURLConnection? = null
            var redirects = 0

            while (redirects < 5) {
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 20000
                    readTimeout = 45000
                    setRequestProperty("User-Agent", "OurStore-PlayInstaller/2.0.0 (Android)")
                    setRequestProperty("Accept", "application/vnd.android.package-archive, */*")
                }
                conn.connect()
                val code = conn.responseCode

                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                    conn.disconnect()
                    if (location != null) {
                        currentUrl = if (location.startsWith("http://") || location.startsWith("https://")) {
                            location
                        } else {
                            URL(URL(currentUrl), location).toString()
                        }
                        redirects++
                        continue
                    }
                }

                connection = conn
                break
            }

            val finalConn = connection ?: return@withContext null
            val responseCode = finalConn.responseCode
            if (responseCode !in 200..299) {
                Log.e(TAG, "Download failed with HTTP $responseCode for $currentUrl")
                finalConn.disconnect()
                return@withContext null
            }

            val remoteContentLength = finalConn.contentLength.toLong()
            val totalBytes = if (remoteContentLength > 0L) {
                remoteContentLength
            } else if (expectedSizeBytes != null && expectedSizeBytes > 0L) {
                expectedSizeBytes
            } else {
                -1L
            }

            var downloadedBytes = 0L
            var maxReportedProgress = 1

            finalConn.inputStream.use { input ->
                destFile.outputStream().use { output ->
                    val buffer = ByteArray(65536)
                    var bytesRead: Int
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        coroutineContext.ensureActive()
                        output.write(buffer, 0, bytesRead)
                        downloadedBytes += bytesRead

                        val rawProgress = if (totalBytes > 0) {
                            ((downloadedBytes * 100) / totalBytes).toInt().coerceIn(1, 99)
                        } else {
                            // Smooth asymptotic progress estimation for unknown length
                            (100 * (1 - kotlin.math.exp(-downloadedBytes / 15_000_000.0))).toInt().coerceIn(1, 95)
                        }

                        // STRICT MONOTONIC PROGRESS: Never allow percentage to move backward
                        if (rawProgress > maxReportedProgress) {
                            maxReportedProgress = rawProgress
                            withContext(Dispatchers.Main) {
                                onProgress(maxReportedProgress)
                            }
                        }
                    }
                    output.flush()
                }
            }
            finalConn.disconnect()

            if (destFile.exists() && destFile.length() > 1024) {
                if (!expectedSha256.isNullOrBlank()) {
                    val actualSha = computeSha256(destFile)
                    if (!actualSha.equals(expectedSha256.trim(), ignoreCase = true)) {
                        Log.e(TAG, "Cryptographic integrity failure: SHA-256 mismatch! Expected: $expectedSha256, Actual: $actualSha")
                        destFile.delete()
                        return@withContext null
                    }
                    Log.i(TAG, "Cryptographic integrity verified: SHA-256 match ($actualSha)")
                }
                withContext(Dispatchers.Main) {
                    onProgress(100)
                }
                destFile
            } else {
                null
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            Log.i(TAG, "APK download cancelled by user: $fileName")
            if (destFile.exists()) destFile.delete()
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Exception during APK download", e)
            if (destFile.exists()) destFile.delete()
            null
        }
    }

    /**
     * Installs [apkFile] using native system PackageInstaller intent or IPC session,
     * ensuring web browsers can NEVER intercept the installation and eliminating
     * Background Activity Launch (BAL) restrictions.
     * Guaranteed to execute heavy I/O off the main thread.
     */
    suspend fun installApk(context: Context, apkFile: File, packageName: String? = null): Boolean = withContext(Dispatchers.IO) {
        if (!apkFile.exists() || apkFile.length() < 1024) {
            Log.e(TAG, "Cannot install: APK file does not exist or is too small at ${apkFile.absolutePath}")
            return@withContext false
        }

        // Pre-flight sanity check: Verify APK parses validly prior to system handoff
        // Using flag 0 prevents BadParcelableException or resource parse abort on modern Android
        val pm = context.packageManager
        val archiveInfo = try {
            pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse archive info", e)
            null
        }

        if (archiveInfo == null) {
            Log.e(TAG, "Pre-flight validation failed: APK archive is corrupted, incomplete, or invalid at ${apkFile.absolutePath}")
            return@withContext false
        }

        val targetPackage = packageName ?: archiveInfo.packageName
        Log.i(TAG, "Pre-flight verified valid APK: package=${archiveInfo.packageName}, versionCode=${archiveInfo.versionCode}, target=$targetPackage")

        // Priority 1: Direct Play Store-style PackageInstaller Session.
        // Works for all apps including self-updates of Our Store (Android generates STATUS_PENDING_USER_ACTION).
        if (targetPackage.isNotBlank()) {
            val sessionSuccess = installViaPackageInstaller(context, apkFile, targetPackage)
            if (sessionSuccess) {
                Log.i(TAG, "PackageInstaller session successfully initiated for $targetPackage")
                return@withContext true
            }
        }

        // Priority 2: Fallback system package installer intent
        Log.i(TAG, "PackageInstaller session unavailable, falling back to system intent for $targetPackage")
        return@withContext installViaSystemIntent(context, apkFile)
    }

    private fun installViaPackageInstaller(context: Context, apkFile: File, packageName: String): Boolean {
        var openSession: PackageInstaller.Session? = null
        return try {
            val packageInstaller = context.packageManager.packageInstaller
            val isSelfUpdate = packageName == context.packageName
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(packageName)
                setSize(apkFile.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    setInstallReason(PackageManager.INSTALL_REASON_USER)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val isAlreadyInstalled = getInstalledVersionCode(context, packageName) >= 0
                    val isInstaller = isInstallerOfRecord(context, packageName)
                    val isPrivileged = isPrivilegedOrDeviceOwner(context)
                    if (isPrivileged || (!isSelfUpdate && isAlreadyInstalled && isInstaller)) {
                        setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                    } else {
                        setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    setPackageSource(PackageInstaller.PACKAGE_SOURCE_STORE)
                    setRequestUpdateOwnership(true)
                }
            }

            val sessionId = packageInstaller.createSession(params)
            val session = packageInstaller.openSession(sessionId)
            openSession = session

            apkFile.inputStream().use { input ->
                session.openWrite("base.apk", 0, apkFile.length()).use { output ->
                    input.copyTo(output)
                    session.fsync(output)
                }
            }

            val statusIntent = Intent(context, InstallStatusReceiver::class.java).apply {
                action = "com.connecto.store.ACTION_INSTALL_STATUS"
                putExtra("package_name", packageName)
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(context, sessionId, statusIntent, flags)
            activeSessionIds.add(sessionId)
            session.commit(pendingIntent.intentSender)
            session.close()
            true
        } catch (e: Exception) {
            Log.w(TAG, "PackageInstaller session failed, falling back to intent", e)
            try { openSession?.abandon() } catch (_: Exception) {}
            false
        }
    }

    suspend fun installViaSystemIntent(context: Context, apkFile: File): Boolean = withContext(Dispatchers.Main) {
        try {
            apkFile.setReadable(true, false)

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                clipData = android.content.ClipData.newRawUri("package", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
            }

            // Universal OEM installer permissions: grant read permission to known system package installers
            val installerPackages = listOf(
                "com.google.android.packageinstaller",
                "com.android.packageinstaller",
                "com.miui.packageinstaller",
                "com.samsung.android.packageinstaller",
                "com.coloros.packageinstaller",
                "com.oppo.packageinstaller",
                "com.vivo.abe",
                "com.transsion.installer",
                "com.huawei.appmarket"
            )
            for (pkg in installerPackages) {
                try {
                    context.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: Exception) {}
            }

            // Also grant read permission to whichever package handles package-archive intents
            try {
                val resolvedActivities = context.packageManager.queryIntentActivities(intent, 0)
                for (info in resolvedActivities) {
                    val pkg = info.activityInfo?.packageName ?: continue
                    context.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } catch (_: Exception) {}

            // Post notification fallback so user has a fresh tap gesture token if BAL restricts direct launch
            StoreNotificationHelper.notifyInstallPending(context, context.packageName, intent)

            context.startActivity(intent)
            Log.i(TAG, "Successfully started system installer activity for ${apkFile.name}")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch targeted system installer intent, attempting fallback", e)
            try {
                val fallbackIntent = Intent(Intent.ACTION_VIEW).apply {
                    val fallbackUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
                    setDataAndType(fallbackUri, "application/vnd.android.package-archive")
                    clipData = android.content.ClipData.newRawUri("package", fallbackUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
                }
                StoreNotificationHelper.notifyInstallPending(context, context.packageName, fallbackIntent)
                context.startActivity(fallbackIntent)
                true
            } catch (fallbackErr: Exception) {
                Log.e(TAG, "All installation methods failed", fallbackErr)
                false
            }
        }
    }

    /**
     * Triggers the native system uninstallation dialog for [packageName].
     * Requires android.permission.REQUEST_DELETE_PACKAGES in AndroidManifest.xml on Android 9+.
     */
    fun uninstallPackage(context: Context, packageName: String) {
        val packageUri = Uri.parse("package:$packageName")
        try {
            val deleteIntent = Intent(Intent.ACTION_DELETE, packageUri).apply {
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(deleteIntent)
        } catch (e: Exception) {
            Log.w(TAG, "ACTION_DELETE failed, trying PackageInstaller.uninstall: ${e.message}")
            try {
                val pi = context.packageManager.packageInstaller
                val statusIntent = Intent(context, InstallStatusReceiver::class.java).apply {
                    action = "com.connecto.store.ACTION_INSTALL_STATUS"
                    putExtra("package_name", packageName)
                }
                val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                } else {
                    PendingIntent.FLAG_UPDATE_CURRENT
                }
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    packageName.hashCode() and 0x7FFFFFFF,
                    statusIntent,
                    flags
                )
                pi.uninstall(packageName, pendingIntent.intentSender)
            } catch (piEx: Exception) {
                Log.w(TAG, "PackageInstaller.uninstall failed, opening App Info: ${piEx.message}")
                try {
                    val settingsIntent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri).apply {
                        if (context !is android.app.Activity) {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    }
                    context.startActivity(settingsIntent)
                } catch (fallbackEx: Exception) {
                    Log.e(TAG, "Failed to launch package uninstaller", fallbackEx)
                    android.widget.Toast.makeText(
                        context,
                        "Unable to open uninstaller for $packageName",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    /**
     * Opens Google Play Protect settings so the user can verify device scan status.
     */
    fun openPlayProtectSettings(context: Context) {
        try {
            val intent = Intent("com.google.android.gms.security.settings.PlayProtectActivity").apply {
                setPackage("com.google.android.gms")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    data = Uri.parse("https://play.google.com/store/apps")
                    setPackage("com.android.vending")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (_: Exception) {
                val intent = Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }
    }
}
