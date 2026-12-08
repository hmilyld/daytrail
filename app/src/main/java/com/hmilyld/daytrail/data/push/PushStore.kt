package com.hmilyld.daytrail.data.push

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.pushDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "daytrail_push")

/**
 * 推送配置的唯一读写入口。
 *
 * 为什么整份配置放 DataStore 而不是 Room：
 * 备份模块是把 `daytrail.db` **整个文件**拷进 zip 的。推送配置里含
 * Bark device key、ntfy token，一旦进库，用户导出一次备份就把它带出去了。
 * 放在 DataStore 里天然不进备份（换机后需要重新配置，这是正确行为）。
 *
 * 没有建表也就不需要 DB 迁移，`BackupManifest.TABLES` 一个字都不用动
 * （往那个清单里加表会让用户手里所有旧备份被判为不完整）。
 */
class PushStore(
    private val context: Context,
) {
    val config: Flow<PushConfig> =
        context.pushDataStore.data
            .map { prefs -> decode(prefs[KEY_CONFIG]) }
            .distinctUntilChanged()

    suspend fun current(): PushConfig = config.first()

    /** 读改写。DataStore 的 `edit` 是原子的，不会和界面上的并发修改互相覆盖。 */
    suspend fun update(transform: (PushConfig) -> PushConfig) {
        context.pushDataStore.edit { prefs ->
            prefs[KEY_CONFIG] = encode(transform(decode(prefs[KEY_CONFIG])))
        }
    }

    /** 记一条发送结果。只留最近 [MAX_RECENT] 条，避免无限增长。 */
    suspend fun appendRecord(record: PushRecord) {
        update { config ->
            config.copy(recent = (listOf(record) + config.recent).take(MAX_RECENT))
        }
    }

    private fun decode(raw: String?): PushConfig {
        if (raw.isNullOrBlank()) return PushConfig()
        // 解析失败退回默认值，而不是抛异常把设置页整个打不开：
        // 一份坏掉的配置不该让用户连「重新配置」的入口都进不去。
        return runCatching { json.decodeFromString<PushConfig>(raw) }.getOrElse { PushConfig() }
    }

    private fun encode(config: PushConfig): String = json.encodeToString(config)

    companion object {
        const val MAX_RECENT = 20

        private val KEY_CONFIG = stringPreferencesKey("config")

        private val json =
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
            }
    }
}
