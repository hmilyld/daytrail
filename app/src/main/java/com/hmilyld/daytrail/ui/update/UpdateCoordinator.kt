package com.hmilyld.daytrail.ui.update

import android.content.Context
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.data.update.UpdateCheckResult
import com.hmilyld.daytrail.data.update.UpdateChecker
import com.hmilyld.daytrail.data.update.UpdateFailure
import com.hmilyld.daytrail.data.update.UpdateFailureException
import com.hmilyld.daytrail.data.update.UpdateInstaller
import com.hmilyld.daytrail.ui.UiText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * 更新流程的唯一驱动者。
 *
 * 状态放在容器里而不是某个页面：自动检查发生在启动时（没有页面），
 * 而手动检查发生在设置页，两者必须共享同一个状态，否则会出现
 * 「启动时弹了弹窗，进设置页又看到在检查」这种两份进度。
 */
class UpdateCoordinator(
    private val context: Context,
    private val checker: UpdateChecker,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    /** 没有配置更新源时，入口仍然显示但点了只会解释原因。 */
    val configured: Boolean get() = checker.configured

    private var job: Job? = null

    /**
     * 启动时的静默检查。
     *
     * 只有「发现新版本」才会弹窗；已是最新、被跳过、网络失败都不打扰用户。
     */
    fun autoCheck() {
        if (!checker.configured) return
        if (_state.value !is UpdateUiState.Idle) return
        check(force = false)
    }

    fun check(force: Boolean = true) {
        if (!checker.configured) {
            _state.value = UpdateUiState.NotConfigured
            return
        }
        // 已经在检查或下载时忽略重复点击
        if (job?.isActive == true) return

        _state.value = UpdateUiState.Checking
        job =
            scope.launch {
                _state.value =
                    when (val result = checker.check(force)) {
                        // 自动检查在「已是最新」或「被跳过」时必须保持安静：
                        // 启动时弹一个「已是最新」的对话框属于打扰。
                        UpdateCheckResult.UpToDate,
                        UpdateCheckResult.Skipped,
                        ->
                            if (force) UpdateUiState.UpToDate else UpdateUiState.Idle

                        UpdateCheckResult.NotConfigured -> UpdateUiState.NotConfigured
                        is UpdateCheckResult.Available -> UpdateUiState.Available(result.info)
                        is UpdateCheckResult.Failed ->
                            // 自动检查失败同样静默，只有手动检查才提示原因
                            if (force) {
                                UpdateUiState.Failed(textFor(result.failure, result.httpCode))
                            } else {
                                UpdateUiState.Idle
                            }
                    }
            }
    }

    fun download() {
        val available = _state.value as? UpdateUiState.Available ?: return
        if (job?.isActive == true) return

        _state.value = UpdateUiState.Downloading(available.info, 0f)
        job =
            scope.launch {
                try {
                    // 只留本次要用的包，历史包先清掉
                    UpdateInstaller.clearCacheExcept(context, null)
                    val apk =
                        UpdateInstaller.download(context, available.info) { progress ->
                            if (progress >= 0f) {
                                _state.value = UpdateUiState.Downloading(available.info, progress)
                            }
                        }
                    val rejection = UpdateInstaller.verify(context, apk)
                    if (rejection != null) {
                        apk.delete()
                        _state.value = UpdateUiState.Failed(textForRejection(rejection))
                        return@launch
                    }
                    _state.value = UpdateUiState.Ready(available.info, apk)
                } catch (error: UpdateFailureException) {
                    _state.value = UpdateUiState.Failed(textFor(error.failure, error.httpCode))
                } catch (_: IOException) {
                    // 未分类的 IO 失败（缓存目录不可写等）：界面上给最接近的一句，
                    // 原始异常留给日志。
                    _state.value = UpdateUiState.Failed(UiText.Res(R.string.update_err_save))
                }
            }
    }

    /**
     * 拉起系统安装器。
     *
     * 没有「安装未知应用」授权时先跳授权页，并保持 [UpdateUiState.Ready]：
     * 用户授权回来还能直接再点一次安装，不用重新下载 39 MB。
     */
    fun install(): Boolean {
        val ready = _state.value as? UpdateUiState.Ready ?: return false
        if (!UpdateInstaller.canInstall(context)) {
            UpdateInstaller.openInstallPermissionSettings(context)
            return false
        }
        return UpdateInstaller.install(context, ready.apk)
    }

    /** 用户点「稍后」：记住这个版本，之后不再自动提示。 */
    fun postpone() {
        val info =
            when (val current = _state.value) {
                is UpdateUiState.Available -> current.info
                is UpdateUiState.Ready -> current.info
                is UpdateUiState.Downloading -> current.info
                else -> null
            }
        if (info != null) {
            scope.launch { checker.markSkipped(info.versionName) }
        }
        dismiss()
    }

    /** 关闭提示。下载中的安装包保留，下次继续用。 */
    fun dismiss() {
        job?.cancel()
        job = null
        _state.value = UpdateUiState.Idle
    }

    val installPermissionRequired: Boolean get() = !UpdateInstaller.canInstall(context)

    private fun textForRejection(rejection: UpdateInstaller.Rejection): UiText =
        UiText.Res(
            when (rejection) {
                UpdateInstaller.Rejection.UNREADABLE -> R.string.update_err_unreadable
                UpdateInstaller.Rejection.WRONG_PACKAGE -> R.string.update_err_package
                UpdateInstaller.Rejection.WRONG_SIGNER -> R.string.update_err_signer
            },
        )

    /** 失败类别 → 文案。措辞只在 `strings.xml` 里，这里只负责挑一句。 */
    private fun textFor(
        failure: UpdateFailure,
        httpCode: Int?,
    ): UiText =
        when (failure) {
            UpdateFailure.NETWORK -> UiText.Res(R.string.update_err_network)
            UpdateFailure.RATE_LIMITED -> UiText.Res(R.string.update_err_rate_limited)
            UpdateFailure.UNKNOWN -> UiText.Res(R.string.update_err_generic)
            UpdateFailure.NO_APK -> UiText.Res(R.string.update_err_no_apk)
            UpdateFailure.EMPTY -> UiText.Res(R.string.update_err_empty)
            UpdateFailure.SAVE -> UiText.Res(R.string.update_err_save)
            UpdateFailure.CHECKSUM -> UiText.Res(R.string.update_err_checksum)
            // 带返回码的两类：没有 code 时退回通用文案，不显示「HTTP null」。
            UpdateFailure.REJECTED ->
                httpCode?.let { UiText.Res(R.string.update_err_http, listOf(it)) }
                    ?: UiText.Res(R.string.update_err_generic)
            UpdateFailure.DOWNLOAD ->
                httpCode?.let { UiText.Res(R.string.update_err_download, listOf(it)) }
                    ?: UiText.Res(R.string.update_err_generic)
        }
}
