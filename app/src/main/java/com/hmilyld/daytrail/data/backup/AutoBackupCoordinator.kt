package com.hmilyld.daytrail.data.backup

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 「立即执行一次」的入口。
 *
 * 用应用级 scope，而不是页面里的 `rememberCoroutineScope`：备份要读整个数据库，
 * 大库可能跑几十秒；返回上一页或旋转屏幕会销毁 composition、取消页面作用域上的协程，
 * 备份会被中途杀掉，用户却以为已经备份过。这与 [BackupCoordinator] 用应用级 scope
 * 是同一个理由。
 *
 * 界面只订阅 [running] 与 [event]：进度与结果都不依赖页面是否还在。
 */
class AutoBackupCoordinator(
    private val runner: AutoBackupRunner,
    private val scope: CoroutineScope,
) {
    val running: StateFlow<Boolean> = runner.running

    private val _event = MutableStateFlow<AutoBackupEvent?>(null)

    /** 一次性结果，展示后调用 [consumeEvent] 清掉。 */
    val event: StateFlow<AutoBackupEvent?> = _event.asStateFlow()

    private var nextId = 0L

    fun runNow() {
        scope.launch {
            val outcome = runner.run(AutoBackupTrigger.MANUAL, ignoreSchedule = true)
            _event.value = AutoBackupEvent(id = nextId++, outcome = outcome)
        }
    }

    fun consumeEvent() {
        _event.value = null
    }
}
