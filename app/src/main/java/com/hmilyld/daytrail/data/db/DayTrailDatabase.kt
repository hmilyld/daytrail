package com.hmilyld.daytrail.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.hmilyld.daytrail.data.db.dao.DayGapDao
import com.hmilyld.daytrail.data.db.dao.DiagnosticDao
import com.hmilyld.daytrail.data.db.dao.PlaceDao
import com.hmilyld.daytrail.data.db.dao.RouteOverrideDao
import com.hmilyld.daytrail.data.db.dao.StaySegmentDao
import com.hmilyld.daytrail.data.db.dao.TrackDayDao
import com.hmilyld.daytrail.data.db.dao.TrackEditDao
import com.hmilyld.daytrail.data.db.dao.TrackPointDao
import com.hmilyld.daytrail.data.db.entity.DayGapEntity
import com.hmilyld.daytrail.data.db.entity.DiagnosticEventEntity
import com.hmilyld.daytrail.data.db.entity.PlaceEntity
import com.hmilyld.daytrail.data.db.entity.RouteOverrideEntity
import com.hmilyld.daytrail.data.db.entity.StaySegmentEntity
import com.hmilyld.daytrail.data.db.entity.TrackDayEntity
import com.hmilyld.daytrail.data.db.entity.TrackEditEntity
import com.hmilyld.daytrail.data.db.entity.TrackPointEntity

/**
 * 本地数据库。
 *
 * 业务表全部是本机数据，不做加密（导出时会提示风险）。
 * `allowBackup=false` 已在 manifest 里关掉系统备份，避免轨迹被同步到云端。
 *
 * 版本号变更时必须提供 Migration，不允许 destructive fallback：
 * 轨迹是用户长期积累的数据，静默清空不可接受。
 *
 * 版本历史：
 * - v1：track_day / track_point / stay_segment / day_gap
 * - v2：新增 place（把多天的停留聚成「家」「公司」这类稳定地点）
 * - v3：新增 route_override（按需纠偏后的路线，派生数据）
 * - v4：新增 diagnostic_event（诊断日志，只记决策不记坐标）
 * - v5：新增 track_edit（手动微调的折线，只影响显示）
 * - v6：place 新增 place_role（家 / 公司 / 无，用户自己标，重算不动它）
 * - v7：给 track_point(ts) 与 stay_segment(place_id) 补索引，只加索引不动数据
 * - v8：place 新增省 / 市 / 县三对代码与名称（县级到访统计用，不涉及边界数据）
 * - v9：track_day 新增 parking_spans（WiFi 停放区间，作为停留证据；不写轨迹点）
 */
@Database(
    entities = [
        TrackDayEntity::class,
        TrackPointEntity::class,
        StaySegmentEntity::class,
        DayGapEntity::class,
        PlaceEntity::class,
        RouteOverrideEntity::class,
        DiagnosticEventEntity::class,
        TrackEditEntity::class,
    ],
    // 必须与 companion 里的 DB_VERSION 保持一致（KSP 不认类内 const 作为注解实参）。
    version = 9,
    exportSchema = true,
)
abstract class DayTrailDatabase : RoomDatabase() {
    abstract fun trackPointDao(): TrackPointDao

    abstract fun trackDayDao(): TrackDayDao

    abstract fun staySegmentDao(): StaySegmentDao

    abstract fun dayGapDao(): DayGapDao

    abstract fun placeDao(): PlaceDao

    abstract fun routeOverrideDao(): RouteOverrideDao

    abstract fun diagnosticDao(): DiagnosticDao

    abstract fun trackEditDao(): TrackEditDao

    /** 8 张表的行数。备份清单要用；传表名进来，避免 data.db 反向依赖 data.backup。 */
    internal fun rowCounts(tables: List<String>): Map<String, Long> {
        val db = openHelper.readableDatabase
        return tables.associateWith { table ->
            val cursor = db.query("SELECT COUNT(*) FROM `$table`")
            cursor.use { if (it.moveToFirst()) it.getLong(0) else 0L }
        }
    }

    companion object {
        /** 备份模块要知道库文件名与版本才能校验/替换，但这里不能改 schema。 */
        internal const val NAME = "daytrail.db"
        internal const val DB_VERSION = 9

        /** v1 → v2：只加一张表，不动已有数据。 */
        private val MIGRATION_1_2 =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `place` (" +
                            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "`latitude` REAL NOT NULL, " +
                            "`longitude` REAL NOT NULL, " +
                            "`radius_m` REAL NOT NULL, " +
                            "`label` TEXT, " +
                            "`label_source` TEXT NOT NULL, " +
                            "`first_seen_ms` INTEGER NOT NULL, " +
                            "`last_seen_ms` INTEGER NOT NULL, " +
                            "`suppressed` INTEGER NOT NULL)",
                    )
                }
            }

        /** v2 → v3：纠偏结果单独一张表，不动已有数据。 */
        private val MIGRATION_2_3 =
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `route_override` (" +
                            "`day_key` TEXT NOT NULL, " +
                            "`start_ts` INTEGER NOT NULL, " +
                            "`end_ts` INTEGER NOT NULL, " +
                            "`points` TEXT NOT NULL, " +
                            "`distance_m` REAL NOT NULL, " +
                            "`created_at` INTEGER NOT NULL, " +
                            "PRIMARY KEY(`day_key`))",
                    )
                }
            }

        /** v3 → v4：诊断日志表。 */
        private val MIGRATION_3_4 =
            object : Migration(3, 4) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `diagnostic_event` (" +
                            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "`ts` INTEGER NOT NULL, " +
                            "`category` TEXT NOT NULL, " +
                            "`detail` TEXT NOT NULL)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_diagnostic_event_ts` " +
                            "ON `diagnostic_event` (`ts`)",
                    )
                }
            }

        /** v4 → v5：手动微调的折线，单独一张表，不动已有数据。 */
        private val MIGRATION_4_5 =
            object : Migration(4, 5) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `track_edit` (" +
                            "`day_key` TEXT NOT NULL, " +
                            "`segments` TEXT NOT NULL, " +
                            "`cutoff_ts` INTEGER NOT NULL, " +
                            "`updated_at` INTEGER NOT NULL, " +
                            "PRIMARY KEY(`day_key`))",
                    )
                }
            }

        /**
         * v5 → v6：地点加一个「家 / 公司 / 无」的固定角色。只加列，不动已有数据。
         *
         * 注意这里的不一致：迁移给 `place_role` 带了 **DEFAULT 'NONE'**，
         * 而 `PlaceEntity.role` 没有 `@ColumnInfo(defaultValue = ...)`、
         * 导出的 6.json 里这一列也不带默认值。
         *
         * **Room 2.8.5 接受这种不一致**，不需要重建表来抹平：
         * `MigrationTest` 用 `runMigrationsAndValidate(validate = true)` 跑通（API 35），
         * 另有探针确认 `PRAGMA table_info` 里 `dflt_value` 确实是 `'NONE'`。
         * 曾据 `TableInfoKt.equalsCommon` 的字节码推断这里会抛
         * 「Migration didn't properly handle」，实测证伪了那个推断。
         *
         * 所以：**保持 ALTER 形式**。为了「列定义完全一致」去重建整张表，
         * 是在数据路径上承担一次没有收益的风险。
         */
        internal val MIGRATION_5_6: Migration =
            object : Migration(5, 6) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    // SQLite 的 ADD COLUMN 在 NOT NULL 时必须带默认值
                    db.execSQL(
                        "ALTER TABLE `place` ADD COLUMN `place_role` TEXT NOT NULL DEFAULT 'NONE'",
                    )
                }
            }

        /**
         * v6 → v7：补两个索引。**只加索引，不动表结构与数据**。
         *
         * - `track_point(ts)`：`lastPoint()` 按 ts 倒序取一条，十万行的库上不建索引就是全表扫
         * - `stay_segment(place_id)`：地点详情的到访列表、合并时的改判都按它查
         *
         * 索引名必须与 Room 按列推导的名字一致（`index_<表>_<列>`），
         * 否则 `onValidateSchema` 会报「找不到期望的索引」。
         */
        internal val MIGRATION_6_7: Migration =
            object : Migration(6, 7) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_track_point_ts` " +
                            "ON `track_point` (`ts`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_stay_segment_place_id` " +
                            "ON `stay_segment` (`place_id`)",
                    )
                }
            }

        /**
         * v7 → v8：地点加省 / 市 / 县三对代码与名称。
         *
         * **只加列，不动已有数据，也不新建表**：`BackupManifest.TABLES` 一个字都不用改，
         * 用户手里的旧备份不会被判成「表不完整」而拒收。
         *
         * 六列都可空：老地点在用户点「补全名称」之前没有归属，县列表要能容忍这一点。
         */
        internal val MIGRATION_7_8: Migration =
            object : Migration(7, 8) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    REGION_COLUMNS.forEach { column ->
                        db.execSQL("ALTER TABLE `place` ADD COLUMN `$column` TEXT")
                    }
                }
            }

        /**
         * v8 → v9：`track_day` 加一列 WiFi 停放区间。
         *
         * **只加列，不新建表**：`BackupManifest.TABLES` 一个字都不用改，旧备份仍可恢复。
         * 停放期间不采 `track_point`；没有这条证据，跨天停放不会生成停留与地点。
         */
        internal val MIGRATION_8_9: Migration =
            object : Migration(8, 9) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "ALTER TABLE `track_day` ADD COLUMN `parking_spans` TEXT NOT NULL DEFAULT ''",
                    )
                }
            }

        /** 地区列名。迁移与合并逻辑共用同一份清单，避免两边写歪。 */
        internal val REGION_COLUMNS =
            listOf(
                "province_code",
                "province_name",
                "city_code",
                "city_name",
                "county_code",
                "county_name",
            )

        /** 迁移清单。迁移测试要单独引用，因此不再写死在 [create] 里。 */
        internal val MIGRATIONS: Array<Migration> =
            arrayOf(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
            )

        fun create(context: Context): DayTrailDatabase =
            Room
                .databaseBuilder(context.applicationContext, DayTrailDatabase::class.java, NAME)
                .addMigrations(*MIGRATIONS)
                .build()
    }
}
