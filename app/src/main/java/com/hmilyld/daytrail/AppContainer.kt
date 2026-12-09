package com.hmilyld.daytrail

import android.content.Context
import com.hmilyld.daytrail.data.backup.AutoBackupCoordinator
import com.hmilyld.daytrail.data.backup.AutoBackupRunner
import com.hmilyld.daytrail.data.backup.AutoBackupScheduler
import com.hmilyld.daytrail.data.backup.AutoBackupTree
import com.hmilyld.daytrail.data.backup.BackupCoordinator
import com.hmilyld.daytrail.data.backup.BackupManager
import com.hmilyld.daytrail.data.backup.BackupRestore
import com.hmilyld.daytrail.data.db.DayTrailDatabase
import com.hmilyld.daytrail.data.diagnostics.DiagnosticLog
import com.hmilyld.daytrail.data.export.ExportManager
import com.hmilyld.daytrail.data.export.PlaceExportManager
import com.hmilyld.daytrail.data.geocode.PlaceAutoNamer
import com.hmilyld.daytrail.data.geocode.ReverseGeocodeClient
import com.hmilyld.daytrail.data.import.ImportManager
import com.hmilyld.daytrail.data.prefs.SettingsStore
import com.hmilyld.daytrail.data.push.BuiltinTemplates
import com.hmilyld.daytrail.data.push.PushChannelSender
import com.hmilyld.daytrail.data.push.PushCoordinator
import com.hmilyld.daytrail.data.push.PushDispatcher
import com.hmilyld.daytrail.data.push.PushStore
import com.hmilyld.daytrail.data.push.PushTemplate
import com.hmilyld.daytrail.data.repo.LocalTrackRepository
import com.hmilyld.daytrail.data.repo.NoOpSyncGateway
import com.hmilyld.daytrail.data.repo.PlaceRoleLabels
import com.hmilyld.daytrail.data.repo.SyncGateway
import com.hmilyld.daytrail.data.repo.TrackRepository
import com.hmilyld.daytrail.data.route.DrivingRouteClient
import com.hmilyld.daytrail.data.route.GrasproadClient
import com.hmilyld.daytrail.data.update.UpdateChecker
import com.hmilyld.daytrail.location.RecordingStateHolder
import com.hmilyld.daytrail.location.SystemLocationSource
import com.hmilyld.daytrail.ui.update.UpdateCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * 手动依赖注入容器。
 *
 * 不用 Hilt：本应用的依赖图很小，少一个注解处理器可以显著缩短构建时间，
 * 出错面也更窄。KSP 只服务 Room。
 *
 * 所有依赖都从这里暴露，ViewModel 通过 [com.hmilyld.daytrail.ui.appViewModelFactory] 获取。
 */
class AppContainer(
    private val appContext: Context,
) {
    val settingsStore: SettingsStore = SettingsStore(appContext)

    /** 应用外壳（导航栏）显示状态。地图全屏时由地图页写入。 */
    val chrome: ChromeState = ChromeState()

    /** 记录状态只存在内存里，进程重启即归零，与实际服务状态保持一致。 */
    val recordingState: RecordingStateHolder = RecordingStateHolder()

    /** 备份模块需要一致性快照与行数；仍然 lazy，启动期替换数据库不受影响。 */
    internal val database: DayTrailDatabase by lazy { DayTrailDatabase.create(appContext) }

    /** 逆地理编码：坐标 → 粗略地名。复用纠偏那个 Web 服务 Key。 */
    val reverseGeocodeClient: ReverseGeocodeClient by lazy { ReverseGeocodeClient() }

    /** 新建地点时顺手补名字（fire-and-forget，失败保持未命名）。 */
    private val placeAutoNamer: PlaceAutoNamer by lazy {
        PlaceAutoNamer(reverseGeocodeClient, database.placeDao())
    }

    /** 云端接缝 ①：上层只依赖接口。 */
    val trackRepository: TrackRepository by lazy {
        LocalTrackRepository(
            database,
            autoNamer = placeAutoNamer,
            roleLabels = placeRoleLabels,
        )
    }

    /** 地点角色的默认名。文案在 strings.xml，数据层不写界面中文。 */
    private val placeRoleLabels: PlaceRoleLabels by lazy {
        PlaceRoleLabels(
            home = appContext.getString(R.string.place_role_home),
            work = appContext.getString(R.string.place_role_work),
        )
    }

    /** 完整备份 / 恢复。与导出不同：它是整个数据库的无损快照。 */
    val backupManager: BackupManager by lazy {
        BackupManager(appContext, database, settingsStore, recordingState)
    }

    /** 自动备份的目标文件夹（SAF）。 */
    private val autoBackupTree: AutoBackupTree by lazy { AutoBackupTree(appContext) }

    /** 自动备份编排。判断与写入都在这里，Worker 与界面共用同一份语义。 */
    val autoBackupRunner: AutoBackupRunner by lazy {
        AutoBackupRunner(
            context = appContext,
            manager = backupManager,
            settingsStore = settingsStore,
            tree = autoBackupTree,
            log = diagnosticLog,
        )
    }

    /** 自动备份的周期排期。开关与频率变化后要调用 sync。 */
    val autoBackupScheduler: AutoBackupScheduler by lazy { AutoBackupScheduler(appContext) }

    /**
     * 启动期数据库替换的结果，供设置页提示一次。
     * 由 [DayTrailApplication] 在创建容器后写入，读取后置空。
     */
    @Volatile
    internal var restoreOutcome: BackupRestore.ApplyResult? = null

    /** 云端接缝 ②：当前为空实现，二期替换即可。 */
    val syncGateway: SyncGateway = NoOpSyncGateway()

    /** 轨迹纠偏客户端。只在用户点「补全路线」时发请求。 */
    val grasproadClient: GrasproadClient by lazy { GrasproadClient() }

    /** 驾车路径规划。推送里的距离与预计到达用它，避免直线距离偏短。 */
    val drivingRouteClient: DrivingRouteClient by lazy { DrivingRouteClient() }

    /** 诊断日志。只记决策，不记坐标。 */
    val diagnosticLog: DiagnosticLog by lazy { DiagnosticLog(database.diagnosticDao()) }

    /** 数据导出。用 SAF 让用户选择保存位置，不需要存储权限。 */
    val exportManager: ExportManager by lazy { ExportManager(appContext, trackRepository) }

    /** 地点分享文本与地点导出（GPX / GeoJSON），与轨迹导出共用 SAF 模式。 */
    val placeExportManager: PlaceExportManager by lazy {
        PlaceExportManager(appContext, trackRepository)
    }

    /**
     * 数据导入。
     *
     * 与导出对称：SAF 只拿到用户显式选中的那个文件，不扫描外部存储。
     */
    val importManager: ImportManager by lazy { ImportManager(appContext, trackRepository) }

    // ---- 在线更新 ----

    /** 应用级作用域：更新检查与下载不能绑在某个页面的生命周期上。 */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** 读取 Release 的 update.json（静态资产，不消耗 API 配额）。 */
    val updateChecker: UpdateChecker by lazy { UpdateChecker(settingsStore) }

    /** 更新流程的状态与动作，设置页与启动检查共用同一个实例。 */
    val updateCoordinator: UpdateCoordinator by lazy {
        UpdateCoordinator(appContext, updateChecker, appScope)
    }

    /** 备份 / 恢复动作。用应用级 scope，旋转屏幕不会取消正在进行的备份。 */
    val backupCoordinator: BackupCoordinator by lazy {
        BackupCoordinator(appContext, backupManager, appScope)
    }

    /**
     * 「立即执行一次」。
     *
     * 同样用应用级 scope：手动备份可能跑几十秒，离开设置页不该把它取消掉。
     */
    val autoBackupCoordinator: AutoBackupCoordinator by lazy {
        AutoBackupCoordinator(autoBackupRunner, appScope)
    }

    // ---- 消息推送 ----

    /**
     * 推送配置。
     *
     * 放 DataStore 而不是 Room：备份模块是把 `daytrail.db` 整个文件拷进 zip 的，
     * 配置里含 Bark device key / ntfy token，进库就等于跟着备份出门。
     */
    val pushStore: PushStore by lazy { PushStore(appContext) }

    private val pushDispatcher: PushDispatcher by lazy { PushDispatcher(PushChannelSender()) }

    /**
     * 内置的三条快捷消息文案。
     *
     * 文案在 `strings.xml` 里，取它需要 `Context`，所以由容器算好交给 ViewModel——
     * ViewModel 保持无 Context（与项目里其他 ViewModel 一致）。
     */
    val builtinPushTemplates: List<PushTemplate> by lazy { BuiltinTemplates.defaults(appContext) }

    /** 只服务「主动发一条」的即时定位请求，与记录服务互不干扰。 */
    private val pushLocationSource: SystemLocationSource by lazy {
        SystemLocationSource(
            appContext,
        )
    }

    /**
     * 手动推送的编排器。
     *
     * 用应用级 scope：发送不能绑在页面生命周期上，旋转屏幕不该把请求丢掉。
     */
    val pushCoordinator: PushCoordinator by lazy {
        PushCoordinator(
            context = appContext,
            store = pushStore,
            dispatcher = pushDispatcher,
            location = pushLocationSource,
            recordingState = recordingState,
            repository = trackRepository,
            geocoder = reverseGeocodeClient,
            routeClient = drivingRouteClient,
            log = diagnosticLog,
            scope = appScope,
        )
    }
}
