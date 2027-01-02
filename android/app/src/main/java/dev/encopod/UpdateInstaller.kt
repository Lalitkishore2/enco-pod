package dev.encopod

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Network
import android.os.Build
import kotlinx.coroutines.*
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

private const val MAX_APK_BYTES = 32 * 1024 * 1024
private const val RELEASE_SITE = "https://lalitkishore2.github.io/enco-pod/"

internal data class AppRelease(val build:Int, val file:String, val sha256:String) {
    val url get() = RELEASE_SITE+file
}

// Only accept a single versioned filename. Neither the host nor a redirect comes from metadata.
internal fun newerRelease(line:String, installed:Int): AppRelease? {
    val match = Regex("""([a-fA-F0-9]{64})  (Enco-Pod-[0-9]{1,4}\.[0-9]{1,4}\.[0-9]{1,4}(?:-beta)?-([1-9][0-9]{0,8})\.apk)""")
        .matchEntire(line.trimEnd('\n','\r')) ?: throw IllegalArgumentException("Unexpected release record")
    val code=match.groupValues[3].toInt()
    return if (code>installed) AppRelease(code,match.groupValues[2],match.groupValues[1].lowercase()) else null
}

internal data class UpdateIdentity(val id:String,val build:Long,val signers:Set<String>) {
    fun accepts(candidate:UpdateIdentity,expected:Int) = candidate.id==id && candidate.build>build &&
        candidate.build==expected.toLong() && signers.isNotEmpty() && candidate.signers==signers
}

private fun PackageInfo.identity() = UpdateIdentity(packageName,longVersionCode,
    signingInfo?.apkContentsSigners.orEmpty().mapTo(mutableSetOf()) { it.toCharsString() })

@Suppress("DEPRECATION")
private fun Context.verifyIdentity(file:File,release:AppRelease) {
    val flags=PackageManager.GET_SIGNING_CERTIFICATES
    val own=packageManager.getPackageInfo(packageName,flags).identity()
    val candidate=requireNotNull(packageManager.getPackageArchiveInfo(file.path,flags)).identity()
    require(own.accepts(candidate,release.build))
}

private fun <T> fetch(network:Network?,url:URL,read:(InputStream,Long)->T):T {
    val conn=(network?.openConnection(url) ?: url.openConnection()) as HttpsURLConnection
    try {
        conn.connectTimeout=8000
        conn.readTimeout=15000
        conn.instanceFollowRedirects=false
        conn.useCaches=false
        conn.setRequestProperty("User-Agent","EncoPod-Updates")
        conn.setRequestProperty("Accept-Encoding","identity")
        check(conn.responseCode==200)
        return conn.inputStream.use { read(it,conn.contentLengthLong) }
    } finally { conn.disconnect() }
}

internal fun releaseRecord(network:Network?): String =
    fetch(network,URL(RELEASE_SITE+"SHA256SUMS.txt")) { input,_ ->
        val reader=input.bufferedReader(Charsets.US_ASCII)
        buildString {
            while (true) {
                val ch=reader.read()
                if (ch<0) break
                require(length<160)
                append(ch.toChar())
            }
        }
    }

internal fun copyVerified(input:InputStream,output:OutputStream,release:AppRelease,limit:Int=MAX_APK_BYTES,
                          progress:(Int)->Unit={}) {
    val hash=MessageDigest.getInstance("SHA-256")
    val bytes=ByteArray(32768)
    var total=0
    while (true) {
        val n=input.read(bytes)
        if (n<0) break
        total+=n
        require(total<=limit)
        progress(total)
        hash.update(bytes,0,n)
        output.write(bytes,0,n)
    }
    val actual=hash.digest().joinToString("") { "%02x".format(it) }
    require(total>0 && actual==release.sha256)
}

// Stage only the running app's own signed upgrade. Keep the file private and dispose of
// the temporary copy even on a timeout, a failed verification or a cancelled job.
internal suspend fun Context.prepareUpgrade(release:AppRelease,network:Network?,
                                           progress:(Int)->Unit):Int {
    val task=currentCoroutineContext()
    val file=File.createTempFile("enco-update-", ".apk",cacheDir)
    val installer=packageManager.packageInstaller
    try {
        fetch(network,URL(release.url)) { input,size ->
            require(size<=MAX_APK_BYTES)
            file.outputStream().use { output ->
                var last=-1
                copyVerified(input,output,release) { received ->
                    task.ensureActive()
                    val percent=if (size>0) (received*100L/size).toInt().coerceAtMost(100) else 0
                    if (percent!=last) { last=percent; progress(percent) }
                }
            }
            require(size<0 || file.length()==size)
        }
        task.ensureActive()
        verifyIdentity(file,release)
        val params=PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(packageName)
            setSize(file.length())
            if (Build.VERSION.SDK_INT>=31 && network!=null)
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            if (Build.VERSION.SDK_INT>=33) setPackageSource(PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE)
        }
        val id=installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("base.apk",0,file.length()).use { output ->
                    file.inputStream().use { it.copyTo(output) }
                    session.fsync(output)
                }
            }
            return id
        } catch (error:Throwable) {
            runCatching { installer.abandonSession(id) }
            throw error
        }
    } finally { file.delete() }
}

internal fun Context.commitUpgrade(id:Int) {
    val callback=Intent(this,UpdateStatusReceiver::class.java).setAction("$packageName.UPDATE_STATUS")
    // Android fills the result extras. Only this explicit, non-exported receiver can get them.
    val flags=if (Build.VERSION.SDK_INT>=31) PendingIntent.FLAG_MUTABLE else 0
    val status=PendingIntent.getBroadcast(this,id,callback,flags)
    packageManager.packageInstaller.openSession(id).use { it.commit(status.intentSender) }
}

class UpdateStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context:Context,intent:Intent) {
        (context.applicationContext as EncoApp).directUpdates?.onInstallStatus(intent)
    }
}
