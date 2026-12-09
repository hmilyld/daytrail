package com.hmilyld.daytrail.data.backup

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.hmilyld.daytrail.data.prefs.AutoBackupConfig
import java.util.concurrent.TimeUnit

/**
 * 自动备份的周期排期。
 *
 * 唯一的任务名保证不会堆出多份周期作业；开关、频率、目录任一变化都走 [sync]。
 */
class AutoBackupScheduler(
    private val context: Context,
) {
    /**
     * 配置变化后同步排期。
     *
     * 用 `UPDATE`：改频率时替换参数，但不会让「刚开过」的作业立刻再跑一次。
     */
    fun sync(config: AutoBackupConfig) {
        val workManager = WorkManager.getInstance(context)
        if (!config.ready) {
            workManager.cancelUniqueWork(UNIQUE_NAME)
            return
        }
        workManager.enqueueUniquePeriodicWork(
            UNIQUE_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request(config.intervalDays),
        )
    }

    /**
     * 打开应用时自愈。
     *
     * OEM 的省电策略、系统更新都可能把作业清掉，而用户不会知道要重新打开开关。
     * 用 `KEEP`：不重置已经排好的时间，避免每次开应用都把周期往后推。
     */
    fun heal(config: AutoBackupConfig) {
        if (!config.ready) return
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request(config.intervalDays),
        )
    }

    fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME)
    }

    private fun request(intervalDays: Int): PeriodicWorkRequest {
        val constraints =
            Constraints
                .Builder()
                // 只加「存储不吃紧」。不加充电/低电量约束：用户可能整天不充电，
                // 加了等于永远不备份，与「防丢失」的目标正好相反。
                // 注意 StorageNotLow 只反映默认卷，目标在 SD 卡时不准确；
                // 那种情况由写入失败（NO_SPACE）兜底。
                .setRequiresStorageNotLow(true)
                .build()
        return PeriodicWorkRequestBuilder<AutoBackupWorker>(
            intervalDays.coerceIn(1, 14).toLong(),
            TimeUnit.DAYS,
        ).setConstraints(constraints)
            .build()
    }

    private companion object {
        const val UNIQUE_NAME = "daytrail-auto-backup"
    }
}
