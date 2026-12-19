package com.hmilyld.daytrail.data.backup

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 设置文件的线格式兼容。
 *
 * 「自我学习」开关在 0.8.0 退役，但 `learningEnabled` 这个键必须继续写：
 * 旧版本 App 把它当成必填字段，缺了会解析失败，`BackupManager` 于是把整份备份
 * 判成「设置文件无效」——数据库好好的，用户却恢复不了。这条测试是那个约束的守卫。
 */
class BackupSettingsTest {
    private val json = Json { ignoreUnknownKeys = true }

    private val sample =
        BackupSettings(
            samplingTier = "POWER_SAVER",
            learningEnabled = true,
            autoSleep = true,
            autoUpdateCheck = true,
            themeMode = "SYSTEM",
            lastBackupAt = 1_700_000_000_000L,
        )

    @Test
    fun `encoded settings keep the retired learning flag`() {
        val text = json.encodeToString(BackupSettings.serializer(), sample)

        assertTrue(
            "旧版本靠 learningEnabled 解析设置，删掉这个键会让整份备份被判无效：$text",
            "\"learningEnabled\"" in text,
        )
    }

    @Test
    fun `a backup written before the flag was retired still decodes`() {
        // 0.7.x 写出来的形状：用户曾经把它关掉，值就是 false。
        val text =
            """{"samplingTier":"BALANCED","learningEnabled":false,""" +
                """"autoSleep":false,"autoUpdateCheck":true,""" +
                """"themeMode":"DARK","lastBackupAt":1}"""

        val decoded = json.decodeFromString(BackupSettings.serializer(), text)

        assertEquals("BALANCED", decoded.samplingTier)
        assertFalse(decoded.autoSleep)
        assertNull("旧备份没有模式快照：保留本机自定义，只按 samplingTier 选内置", decoded.samplingProfilesJson)
        assertNull(decoded.samplingSelectedId)
    }

    @Test
    fun `a backup written before wifi parking existed defaults to enabled`() {
        val text =
            """{"samplingTier":"POWER_SAVER","learningEnabled":true,""" +
                """"autoSleep":true,"autoUpdateCheck":true,""" +
                """"themeMode":"SYSTEM","lastBackupAt":1}"""

        val decoded = json.decodeFromString(BackupSettings.serializer(), text)

        assertTrue("旧备份没有这个键时按「开」解析", decoded.parkOnWifi)
    }

    @Test
    fun `turning wifi parking off is written to the file`() {
        val text = json.encodeToString(BackupSettings.serializer(), sample.copy(parkOnWifi = false))

        assertTrue("关掉的选择要能跟着备份换机：$text", "\"parkOnWifi\":false" in text)
    }

    @Test
    fun `sampling profile snapshot and selection round trip as optional fields`() {
        val snapshot = """{"profiles":[{"id":"power_saver","drivingMs":60000}]}"""
        val withProfiles =
            sample.copy(
                samplingSelectedId = "custom-1",
                samplingProfilesJson = snapshot,
            )

        val text = json.encodeToString(BackupSettings.serializer(), withProfiles)
        val decoded = json.decodeFromString(BackupSettings.serializer(), text)

        assertEquals("custom-1", decoded.samplingSelectedId)
        assertEquals(snapshot, decoded.samplingProfilesJson)
        // 旧版的必填字段与退役字段都还在
        assertTrue("\"learningEnabled\"" in text)
        assertTrue("\"samplingTier\"" in text)
    }
}
