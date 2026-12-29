package com.example.laketownturf.service

import android.app.Activity
import android.app.ActivityManager
import android.app.Service
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.PersistableBundle
import android.os.SystemClock
import android.util.Log
import com.example.laketownturf.MainActivity
import com.example.laketownturf.data.api.ApiClient
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.*

private const val TAG = "CheckoutTask"
private const val WATCH_ID = 0x4C5454
private fun Context.scheduler() = getSystemService(JobScheduler::class.java)
private fun Context.pendingOrder() = scheduler().getPendingJob(WATCH_ID)?.extras?.getString("order")

// Started only while the activity is visible, immediately before opening Cashfree.
class CheckoutTaskService : Service() {
    companion object {
        private var active: String? = null

        fun watch(activity: Activity, order: String) {
            val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
            active = order
            val extras = PersistableBundle().apply {
                putString("order", order)
                putString("uid", uid)
                putInt("task", activity.taskId)
                putLong("since", SystemClock.elapsedRealtime())
            }
            // If Android kills the process without onTaskRemoved, check our task locally.
            // No network requests are made while it remains in Recents.
            runCatching {
                val job = JobInfo.Builder(WATCH_ID, ComponentName(activity, CheckoutRemovalJob::class.java))
                    .setExtras(extras)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setMinimumLatency(30_000)
                    .setBackoffCriteria(15_000, JobInfo.BACKOFF_POLICY_LINEAR)
                    .build()
                check(activity.scheduler().schedule(job) == JobScheduler.RESULT_SUCCESS)
            }.onFailure { Log.w(TAG, "Backup job unavailable") }
            runCatching {
                activity.startService(Intent(activity, CheckoutTaskService::class.java)
                    .putExtra("order", order).putExtra("uid", uid))
            }.onFailure { Log.w(TAG, "Removal service unavailable") }
        }

        fun finish(context: Context, order: String) {
            if (active == order) {
                active = null
                context.stopService(Intent(context, CheckoutTaskService::class.java))
            }
            runCatching {
                if (context.pendingOrder() == order) context.scheduler().cancel(WATCH_ID)
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var expiry: Job? = null
    private var orderId: String? = null
    private var owner: String? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        orderId = intent?.getStringExtra("order")
        owner = intent?.getStringExtra("uid")
        expiry?.cancel()
        expiry = scope.launch {
            delay(CHECKOUT_WINDOW_MS)
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (rootIntent?.component?.className != MainActivity::class.java.name) return
        val order = orderId ?: return
        val uid = owner ?: return
        if (active != order) return
        orderId = null
        scope.launch {
            try {
                ApiClient.abandonCheckout(order, uid)
                finish(this@CheckoutTaskService, order)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                // Keep the scheduled check for an interrupted network request.
                if (active == order) stopSelf()
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}

class CheckoutRemovalJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val data = params.extras
        val order = data.getString("order") ?: return false
        val uid = data.getString("uid") ?: return false
        work = CoroutineScope(Dispatchers.Main).launch {
            val present = runCatching {
                @Suppress("DEPRECATION")
                getSystemService(ActivityManager::class.java).appTasks.any {
                    it.taskInfo.persistentId == data.getInt("task")
                }
            }.getOrNull()
            val action = removalAction(SystemClock.elapsedRealtime() - data.getLong("since"),
                uid == FirebaseAuth.getInstance().currentUser?.uid, present)
            val retry = when (action) {
                RemovalAction.STOP -> false
                RemovalAction.RECHECK -> true
                RemovalAction.RELEASE -> try {
                    if (pendingOrder() == order) ApiClient.abandonCheckout(order, uid)
                    false
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    true
                }
            }
            jobFinished(params, retry)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }
}
