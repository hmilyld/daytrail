package com.hmilyld.daytrail.ui.screens.settings

import android.content.Context
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.data.import.ImportFailure

/**
 * [ImportFailure] → 本地化文案。
 *
 * 故意**不是** `@Composable`：调用点在 `rememberLauncherForActivityResult` 的协程里，
 * 那里拿不到 composition。所以按 `Context` 走 `getString`，而不是 `UiText.resolve()`——
 * `UiText` 是给「状态里要长期存一句话」的场景用的，这里只是一次性 Snackbar 提示。
 *
 * 数据层只回传类别与参数，措辞全部在这张表里；漏翻一条，`when` 编译不过。
 */
fun ImportFailure.localized(context: Context): String =
    when (this) {
        ImportFailure.EmptyFile -> context.getString(R.string.import_err_empty)

        is ImportFailure.TooLarge ->
            context.getString(R.string.import_err_too_large, maxMegabytes)

        ImportFailure.UnknownFormat -> context.getString(R.string.import_err_unknown_format)

        is ImportFailure.Unparsable -> context.getString(R.string.import_err_unparsable)

        is ImportFailure.TooManyPoints ->
            context.getString(R.string.import_err_too_many_points, maxPoints)

        is ImportFailure.NoUsableDays ->
            context.getString(R.string.import_err_no_usable_days, minPointsPerDay)

        is ImportFailure.NewerSchema ->
            context.getString(R.string.import_err_newer_schema, schema)

        ImportFailure.NoFeatures -> context.getString(R.string.import_err_no_features)

        ImportFailure.BrokenFeature -> context.getString(R.string.import_err_broken_feature)

        is ImportFailure.MissingTimes ->
            context.getString(R.string.import_err_missing_times, dateKey)

        is ImportFailure.Unreadable ->
            context.getString(R.string.import_err_unreadable, maxMegabytes)

        ImportFailure.CommitFailed -> context.getString(R.string.import_err_commit_failed)
    }
