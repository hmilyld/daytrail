package com.hmilyld.daytrail.data.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.hmilyld.daytrail.DayTrailApplication

/**
 * 周期任务。只负责把进程叫醒，判断与写入全在 [AutoBackupRunner]。
 *
 * 永远返回 `success()`：失败时 `retry()` 会在电量紧张时反复撞同一个错误，
 * 而周期任务下一轮本来就会再来（失败时间与原因已写进设置，界面能看到）。
 */
class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container =
            (applicationContext as? DayTrailApplication)?.container
                // 测试或异常进程里拿不到容器时安静退出，让下一轮再试。
                ?: return Result.success()
        container.autoBackupRunner.run(AutoBackupTrigger.WORKER)
        return Result.success()
    }
}
