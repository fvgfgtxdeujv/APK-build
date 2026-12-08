package qeruiop.dsh.token

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context

/**
 * 后台定期清理任务：删除令牌库中已过期（超过 1 小时）的记录。
 * 纯本地操作，不访问网络（令牌过期后本就失效，无需调接口）。
 *
 * 由 [CleanupScheduler] 按设置里的间隔调度；JobScheduler 保证设备重启后仍保留（setPersisted）。
 */
class CleanupJobService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        TokenStore.pruneExpired(this)
        jobFinished(params, false)
        return false
    }

    override fun onStopJob(params: JobParameters): Boolean = false
}

/**
 * 按“设置 → 令牌库自动清理”的间隔（天）调度或取消清理任务。
 * days <= 0 表示关闭自动清理。
 */
object CleanupScheduler {
    private const val JOB_ID = 1001
    private const val DAY_MS = 24L * 60L * 60L * 1000L

    fun reschedule(context: Context) {
        val scheduler =
            context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        scheduler.cancel(JOB_ID)

        val days = CredentialStore(context).cleanupIntervalDays
        if (days <= 0) return

        val interval = days.toLong() * DAY_MS
        val info = JobInfo.Builder(
            JOB_ID,
            ComponentName(context.applicationContext, CleanupJobService::class.java)
        )
            .setPeriodic(interval)
            .setPersisted(true)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_NONE)
            .build()
        scheduler.schedule(info)
    }
}
