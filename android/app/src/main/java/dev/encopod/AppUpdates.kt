package dev.encopod

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.core.content.edit
import androidx.core.net.toUri
import kotlinx.coroutines.*
import java.net.URL
import javax.net.ssl.HttpsURLConnection

private const val RELEASE_SITE = "https://lalitkishore2.github.io/enco-pod/"
private const val DAY = 86_400_000L
private const val AUTO = "autoCheckUpdates"
private const val LAST = "updateLastCheck"
private const val AVAILABLE = "availableUpdate"

internal data class AppRelease(val build:Int, val file:String) {
    val url get() = RELEASE_SITE+file
}

// Only accept the single versioned APK in the site's checksum file. Never follow a supplied URL.
internal fun newerRelease(line:String, installed:Int): AppRelease? {
    val match = Regex("""[a-fA-F0-9]{64}  (Enco-Pod-[0-9]{1,4}\.[0-9]{1,4}\.[0-9]{1,4}(?:-beta)?-([1-9][0-9]{0,8})\.apk)""")
        .matchEntire(line.trimEnd('\n','\r')) ?: throw IllegalArgumentException("Unexpected release record")
    val code=match.groupValues[2].toInt()
    return if (code>installed) AppRelease(code,match.groupValues[1]) else null
}

internal fun updateDue(auto:Boolean,last:Long,now:Long) = auto && (last<=0 || now<last || now-last>=DAY)

private fun releaseRecord(): String {
    val connection=URL(RELEASE_SITE+"SHA256SUMS.txt").openConnection() as HttpsURLConnection
    try {
        connection.connectTimeout=6000
        connection.readTimeout=6000
        connection.instanceFollowRedirects=false
        connection.useCaches=false
        connection.setRequestProperty("User-Agent","EncoPod-Updates")
        check(connection.responseCode==200)
        return connection.inputStream.bufferedReader(Charsets.US_ASCII).use { input ->
            buildString {
                while (true) {
                    val ch=input.read()
                    if (ch<0) break
                    require(length<160)
                    append(ch.toChar())
                }
            }
        }
    } finally { connection.disconnect() }
}

internal class AppUpdates(private val app:Context, private val scope:CoroutineScope) {
    private val prefs=app.prefs
    private var automatic by mutableStateOf(prefs.getBoolean(AUTO,true))
    private var checking by mutableStateOf(false)
    private var message by mutableStateOf("")
    private var downloaded by mutableStateOf(false)
    private var task:Job?=null
    var available by mutableStateOf(if (automatic) runCatching {
        newerRelease(prefs.getString(AVAILABLE,null).orEmpty(), BuildConfig.VERSION_CODE)
    }.getOrNull() else null)
        private set

    fun checkNow(manual:Boolean=false) {
        if (checking || (!manual && !updateDue(automatic,prefs.getLong(LAST,0),System.currentTimeMillis()))) return
        checking=true
        message=""
        task=scope.launch {
            try {
                val record=withContext(Dispatchers.IO) { releaseRecord() }
                val next=newerRelease(record,BuildConfig.VERSION_CODE)
                if (next!=available) downloaded=false
                available=next
                prefs.edit {
                    putLong(LAST,System.currentTimeMillis())
                    if (automatic && next!=null) putString(AVAILABLE,record) else remove(AVAILABLE)
                }
                if (next==null) message="You’re up to date."
            } catch (e:CancellationException) { throw e }
            catch (_:Exception) { message="Couldn’t check for updates. Check your connection and try again." }
            finally { if (isActive) checking=false }
        }
    }

    private fun setAuto(on:Boolean) {
        automatic=on
        prefs.edit { putBoolean(AUTO,on); if (!on) remove(AVAILABLE) }
        if (on) checkNow(manual=true)
        else {
            task?.cancel()
            checking=false
            available=null
            message=""
        }
    }

    private fun download(context:Context, release:AppRelease) {
        if (Build.VERSION.SDK_INT>=29 && runCatching {
            val manager=app.getSystemService(DownloadManager::class.java)
            val request=DownloadManager.Request(release.url.toUri())
                .setTitle(release.file)
                .setMimeType("application/vnd.android.package-archive")
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,release.file)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            manager.enqueue(request)>0
        }.getOrDefault(false)) {
            downloaded=true
            message="Download requested. When it finishes, open ${release.file} and choose Update."
        } else if (!context.open(Intent(Intent.ACTION_VIEW,release.url.toUri()))) {
            message="Couldn’t open the download. Try the Enco Pod website."
        }
    }

    @Composable fun Settings(context:Context) {
        Section("App updates")
        Panel {
            Toggle("Check automatically",automatic,::setAuto)
            Note("Check GitHub Pages once a day when you open Enco Pod. You choose when to download and install.")
            val next=available
            if (next!=null) Action("Download build ${next.build}",true) { download(context,next) }
            if (downloaded) Action("Open downloads") {
                if (!context.open(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))) message="Open your Downloads folder to install."
            }
            if (message.isNotEmpty()) Note(message)
            TextButton(onClick={checkNow(manual=true)},enabled=!checking) {
                Text(if (checking) "Checking for updates…" else "Check now")
            }
        }
    }
}
