package com.hmilyld.daytrail.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 数据库迁移测试。
 *
 * 存在的理由很具体：`MIGRATION_5_6` 曾经用
 * `ALTER TABLE place ADD COLUMN place_role TEXT NOT NULL DEFAULT 'NONE'`，
 * 而 `PlaceEntity.role` 没有 `@ColumnInfo(defaultValue = ...)`。
 * Room 校验表结构时会把两边的默认值比一次，于是**从 v5 升级上来的用户
 * 第一次打开数据库就会抛 `IllegalStateException`**；
 * 全新安装直接执行 `CREATE TABLE`，天然绕过迁移，所以开发机上永远复现不了。
 *
 * 这类「DDL 与实体不一致」只有 `MigrationTestHelper` 能抓住——
 * 它跑完迁移后按导出的 schema json 反向校验一遍，`validate = true` 就是判定点。
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper =
        MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            DayTrailDatabase::class.java,
        )

    @Test
    fun migrate5To6KeepsPlaceRowsAndFillsRole() {
        helper.createDatabase(TEST_DB, 5).use { db ->
            db.execSQL(
                "INSERT INTO `place` (`latitude`, `longitude`, `radius_m`, `label`," +
                    " `label_source`, `first_seen_ms`, `last_seen_ms`, `suppressed`) " +
                    "VALUES (31.2304, 121.4737, 120.0, '家', 'manual', 1, 2, 0)",
            )
        }

        helper.runMigrationsAndValidate(TEST_DB, 6, true, *DayTrailDatabase.MIGRATIONS).use { db ->
            db.query("SELECT `label`, `place_role` FROM `place`").use { cursor ->
                assertTrue("重建表后地点行不能丢", cursor.moveToFirst())
                assertEquals("家", cursor.getString(0))
                assertEquals("NONE", cursor.getString(1))
            }
        }
    }

    private companion object {
        /** 每个用例独立一个库文件，避免规则之间互相污染。 */
        const val TEST_DB = "migration-test"
    }
}
