package dev.encopod

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.Network
import kotlinx.coroutines.Job

import kotlinx.coroutines.MainScope

private const val DAILY=21201
private const val NEXT_IDLE=21202

class DirectEncoApp : EncoApp() {
    override val directUpdates by lazy { AppUpdates(this,MainScope(),::scheduleUpdates) }
}

private fun Context.scheduleUpdates(enabled:Boolean,updateReady:Boolean):Boolean {
    return runCatching {
        val scheduler=getSystemService(JobScheduler::class.java)
        fun ensure(id:Int,needed:Boolean) {
            val pending=scheduler.getPendingJob(id)
            if (!needed) {
                if (pending!=null) scheduler.cancel(id)
            } else if (pending==null) {
                val request=JobInfo.Builder(id,ComponentName(this,IdleUpdateJob::class.java))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                    .setRequiresDeviceIdle(true)
                    .setPersisted(true)
                if (id==DAILY) request.setPeriodic(DAY)
                check(scheduler.schedule(request.build())==JobScheduler.RESULT_SUCCESS)
            }
        }
        ensure(DAILY,enabled)
        // A foreground check may already have found a new build. Use the next idle window.
        ensure(NEXT_IDLE,enabled && updateReady)
        true
    }.getOrDefault(false)
}

class IdleUpdateJob : JobService() {
    private val tasks=mutableMapOf<Int,Job>()

    override fun onStartJob(params:JobParameters):Boolean {
        val updates=(application as EncoApp).directUpdates ?: return false
        val network:Network=params.network ?: return false
        val job=updates.startIdle(network) { retry ->
            tasks.remove(params.jobId)
            jobFinished(params,retry)
        } ?: return false
        tasks[params.jobId]=job
        return true
    }

    override fun onStopJob(params:JobParameters):Boolean {
        tasks.remove(params.jobId)?.cancel()
        return true
    }
}
