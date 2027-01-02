package dev.encopod

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.media.AudioManager
import android.net.Network
import android.os.Build
import android.provider.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import kotlinx.coroutines.*

private const val AUTO="autoCheckUpdates"
private const val INSTALL="autoInstallUpdates"
private const val LAST="updateLastCheck"
private const val AVAILABLE="availableUpdate"
private const val HOLD="updateAwaitingApproval"
private const val SESSION="installSession"
private const val BUILD="installBuild"
private const val INTERACTIVE="installFromApp"
private const val ACCESS="requestedInstallation"
private const val WHEN="requestedInstallationAt"
internal const val DAY=86_400_000L

internal fun shouldInstallIdle(checks:Boolean,autoInstall:Boolean,allowed:Boolean,build:Int,held:Int) =
    checks && autoInstall && allowed && build>held

internal fun Context.allowsInstaller() = runCatching {
    packageManager.canRequestPackageInstalls()
}.getOrDefault(false)

internal fun Context.audioIdle() = runCatching {
    mediaManager.mode==AudioManager.MODE_NORMAL && !mediaManager.isMusicActive &&
        !BudsLink.dashboardVisible.value
}.getOrDefault(false)

internal fun updateDue(auto:Boolean,last:Long,now:Long) = auto && (last<=0 || now<last || now-last>=DAY)

// Shared by the visible screen and Android's idle job. All state transitions run on main.
internal class AppUpdates(private val app:Context,private val scope:CoroutineScope,
                          private val scheduleJobs:(Boolean,Boolean)->Boolean={ _,_ -> false }) {
    private val prefs=app.prefs
    private var automatic by mutableStateOf(prefs.getBoolean(AUTO,true))
    private var idle by mutableStateOf(prefs.getBoolean(INSTALL,false))
    private var held by mutableIntStateOf(prefs.getInt(HOLD,0))
    private var message by mutableStateOf("")
    private var accessNote by mutableStateOf("")
    private var progress by mutableStateOf("")
    private var checking by mutableStateOf(false)
    private var task:Job?=null
    private var screen:Context?=null
    private var record=prefs.getString(AVAILABLE,null).orEmpty()
    var available by mutableStateOf(if (automatic) parse(record) else null)
        private set

    private fun parse(line:String)=runCatching { newerRelease(line,BuildConfig.VERSION_CODE) }.getOrNull()

    // The direct APK never needs to install a different application. Dismiss stale sessions
    // left behind if Android stopped the process mid-transfer.
    init {
        if (BuildConfig.BUILD_TYPE=="release") {
            val saved=prefs.getInt(SESSION,-1)
            val installer=app.packageManager.packageInstaller
            val sessions=runCatching { installer.mySessions }.getOrDefault(emptyList())
            for (session in sessions) {
                if (session.sessionId==saved && session.isSealed &&
                    prefs.getInt(BUILD,0)>BuildConfig.VERSION_CODE) progress="Waiting for Android…"
                else runCatching { installer.abandonSession(session.sessionId) }
            }
            if (progress.isEmpty()) clearSession()
        }
    }

    private fun clearSession() {
        prefs.edit { remove(SESSION); remove(BUILD); remove(INTERACTIVE) }
        progress=""
    }

    private fun cancelUpdate() {
        val id=prefs.getInt(SESSION,-1)
        val build=available?.build ?: prefs.getInt(BUILD,0)
        if (id>=0) {
            if (runCatching { app.packageManager.packageInstaller.abandonSession(id) }.isFailure) {
                message="Android is already finishing the update."
                return
            }
            clearSession()
        } else task?.cancel()
        hold(build)
        message="Update cancelled."
    }

    private fun hold(build:Int) {
        held=build
        prefs.edit { putInt(HOLD,held) }
    }

    private fun schedule() {
        val enabled=automatic && idle && app.allowsInstaller()
        val ready=(available?.build ?: 0)>held
        if (Build.VERSION.SDK_INT>=31 && !scheduleJobs(enabled,ready) && enabled) {
            accessNote="Android couldn’t schedule background updates. You can still update here."
        }
    }

    fun resume(context:Context,ready:Boolean) {
        screen=context
        val allowed=app.allowsInstaller()
        val request=prefs.getString(ACCESS,null)
        if (request!=null) {
            val age=System.currentTimeMillis()-prefs.getLong(WHEN,0)
            prefs.edit { remove(ACCESS); remove(WHEN) }
            if (age in 0..300_000L && allowed) {
                accessNote=""
                if (request==INSTALL) enableIdle(true)
                else parse(request)?.let { upgrade -> record=request; available=upgrade; install(upgrade) }
            } else accessNote="Install access is off. You can keep using Enco Pod."
        }
        if (idle && !allowed) {
            enableIdle(false)
            accessNote="Android no longer allows installs from Enco Pod. Automatic installation is off."
        }
        if (ready) {
            schedule()
            checkNow()
        }
    }

    fun pause(context:Context) { if (screen===context) screen=null }

    private fun requestAccess(context:Context,request:String) {
        accessNote=""
        prefs.edit { putString(ACCESS,request); putLong(WHEN,System.currentTimeMillis()) }
        val intent=Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,("package:"+app.packageName).toUri())
        if (!context.open(intent)) {
            prefs.edit { remove(ACCESS); remove(WHEN) }
            accessNote="Install access is unavailable on this phone. Check your device policy."
        }
    }

    private fun enableIdle(on:Boolean) {
        idle=on
        prefs.edit { putBoolean(INSTALL,on) }
        schedule()
    }

    private fun setAuto(on:Boolean) {
        automatic=on
        prefs.edit { putBoolean(AUTO,on); if (!on) remove(AVAILABLE) }
        accessNote=""
        if (on) checkNow(manual=true)
        else {
            enableIdle(false)
            task?.cancel()
            checking=false
            message=""
            available=null
            record=""
        }
    }

    private suspend fun refresh(network:Network?):AppRelease? {
        val line=withContext(Dispatchers.IO) { releaseRecord(network) }
        val next=newerRelease(line,BuildConfig.VERSION_CODE)
        record=line
        available=next
        prefs.edit {
            putLong(LAST,System.currentTimeMillis())
            if (automatic && next!=null) putString(AVAILABLE,line) else remove(AVAILABLE)
        }
        return next
    }

    fun checkNow(manual:Boolean=false) {
        if (task?.isActive==true || progress.isNotEmpty() ||
            (!manual && !updateDue(automatic,prefs.getLong(LAST,0),System.currentTimeMillis()))) return
        checking=true
        message=""
        task=scope.launch {
            try {
                if (refresh(null)==null) message="You’re up to date."
                schedule()
            } catch (e:CancellationException) { throw e }
            catch (_:Exception) { message="Couldn’t check for updates. Check your connection and try again." }
            finally { checking=false }
        }
    }

    private fun idleAllowed(next:AppRelease)=shouldInstallIdle(automatic,idle,app.allowsInstaller(),next.build,held)
    private fun quiet()=screen==null && app.audioIdle()

    fun startIdle(network:Network,finish:(Boolean)->Unit):Job? {
        if (task?.isActive==true || progress.isNotEmpty() || !automatic || !idle ||
            !app.allowsInstaller() || !quiet()) return null
        return scope.launch {
            var retry=false
            try {
                val next=if (updateDue(true,prefs.getLong(LAST,0),System.currentTimeMillis())) refresh(network)
                    else available
                if (next!=null && idleAllowed(next) && quiet()) stage(next,network)
            } catch (e:CancellationException) { throw e }
            catch (_:Exception) { retry=true }
            finally { if (isActive) finish(retry) }
        }.also { task=it }
    }

    private fun install(next:AppRelease) {
        if (task?.isActive==true || progress.isNotEmpty()) return
        task=scope.launch { stage(next,null) }
    }

    private suspend fun stage(next:AppRelease,network:Network?) {
        var session=-1
        var committed=false
        progress="Downloading build "+next.build+"…"
        message=""
        val current=currentCoroutineContext()
        try {
            withContext(Dispatchers.IO) {
                session=app.prepareUpgrade(next,network) { percent ->
                    if (current.isActive) progress=if (percent>=100) "Verifying update…"
                        else "Downloading build "+next.build+" · "+percent+"%"
                }
            }
            current.ensureActive()
            if (network!=null && (!idleAllowed(next) || !quiet())) return
            check(app.allowsInstaller())
            prefs.edit(commit=true) {
                putInt(SESSION,session)
                putInt(BUILD,next.build)
                putBoolean(INTERACTIVE,network==null)
            }
            progress="Waiting for Android…"
            app.commitUpgrade(session)
            committed=true
        } catch (e:CancellationException) { throw e }
        catch (_:IllegalArgumentException) {
            hold(next.build)
            message="This file didn’t pass verification. Check again for a new release."
        } catch (_:Exception) {
            message="Couldn’t prepare the update. Check your connection, free space and install access."
        } finally {
            if (!committed) {
                if (session>=0) runCatching { app.packageManager.packageInstaller.abandonSession(session) }
                clearSession()
            }
        }
    }

    fun onInstallStatus(intent:Intent) {
        val id=intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID,-1)
        if (intent.action!=app.packageName+".UPDATE_STATUS" || id<0 || id!=prefs.getInt(SESSION,-1)) return
        val build=prefs.getInt(BUILD,0)
        val status=intent.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE)
        if (status==PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirm=IntentCompat.getParcelableExtra(intent,Intent.EXTRA_INTENT,Intent::class.java)
            if (prefs.getBoolean(INTERACTIVE,false) && confirm!=null && screen?.open(confirm)==true) return
            // Never launch an approval dialog from the background. Offer a foreground retry.
            runCatching { app.packageManager.packageInstaller.abandonSession(id) }
        }
        clearSession()
        if (status==PackageInstaller.STATUS_SUCCESS) {
            available=null
            prefs.edit { remove(AVAILABLE) }
            message="Update installed."
        } else {
            hold(build)
            message=when(status) {
                PackageInstaller.STATUS_FAILURE_ABORTED -> "Update cancelled."
                PackageInstaller.STATUS_FAILURE_STORAGE -> "Free up space before trying again."
                PackageInstaller.STATUS_FAILURE_BLOCKED -> "Android blocked this update. Check your device policy."
                else -> "Android couldn’t finish this update. Try again here."
            }
        }
    }

    @Composable fun Preferences(context:Context) {
        Toggle("Check automatically",automatic,::setAuto)
        if (automatic && Build.VERSION.SDK_INT>=31) {
            Toggle("Auto-update",idle) { on ->
                accessNote=""
                if (on && !app.allowsInstaller()) requestAccess(context,INSTALL) else enableIdle(on)
            }
            Note(if (idle) "Enco Pod updates itself when your phone is idle on an unmetered network. Android may ask you to confirm."
                else "Checks GitHub Pages daily on open. For automatic installs when idle on an unmetered network, allow Enco Pod as an install source.")
        } else if (automatic) Note("Check GitHub Pages daily when you open Enco Pod. Android asks you to confirm each update.")
        else Note("Use Check now in Setup to look for updates.")
        if (accessNote.isNotEmpty()) Note(accessNote)
    }

    @Composable fun Banner(open:()->Unit) {
        val next=available ?: return
        if (progress.isNotEmpty()) Note(progress)
        else Action(when {
            next.build<=held -> "Build ${next.build} needs your review"
            idle -> "Build ${next.build} queued · Update now"
            else -> "Enco Pod build ${next.build} available · See updates"
        }) {
            if (next.build>held && idle && app.allowsInstaller()) install(next)
            open()
        }
    }

    @Composable fun Settings(context:Context) {
        Section("App updates")
        Panel {
            Preferences(context)
            val next=available
            if (progress.isNotEmpty()) {
                LinearProgressIndicator()
                Note(progress)
                TextButton(onClick=::cancelUpdate) { Text("Cancel update") }
            } else if (next!=null && !checking) {
                if (next.build<=held) Note("Automatic installation paused for this build.")
                if (!app.allowsInstaller()) Note("To install directly, Android will ask you to allow updates from Enco Pod.")
                else Note("Android may close the app to install this update.")
                Action("Update to build ${next.build}",true) {
                    if (app.allowsInstaller()) install(next) else requestAccess(context,record)
                }
            }
            if (message.isNotEmpty()) Note(message)
            TextButton(onClick={checkNow(manual=true)},enabled=!checking && progress.isEmpty()) {
                Text(if (checking) "Checking for updates…" else "Check now")
            }
        }
    }
}
