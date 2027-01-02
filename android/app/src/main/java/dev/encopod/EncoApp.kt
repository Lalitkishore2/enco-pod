package dev.encopod

import android.app.Application
import androidx.core.content.edit

internal const val LAST_FAILURE = "lastFailure"
internal const val PAUSE_RECONNECT = "pauseAfterCrash"

open class EncoApp : Application() {
    internal open val directUpdates:AppUpdates? get()=null

    override fun onCreate() {
        super.onCreate()
        PlayerSessionReceiver.listen(this,false)
        val system = Thread.getDefaultUncaughtExceptionHandler() ?: return
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                if (error !is OutOfMemoryError) {
                    prefs.edit(commit = true) {
                        putString(LAST_FAILURE, "Build " + BuildConfig.VERSION_CODE + " · " + failureNote(error))
                        if (selected != null) putBoolean(PAUSE_RECONNECT, true)
                    }
                }
            } catch (_: Throwable) {
                // The system crash handler must always run, even if storage failed.
            } finally {
                system.uncaughtException(thread, error)
            }
        }
    }
}
