"""生成一份和 App 备份同构的示例包，供 web 端开发、测试与演示使用。

产物：
  fixtures/sample-daytrail.db      —— 测试直接打开用（node:sqlite）
  fixtures/sample-backup.zip       —— 与 App 导出的备份同构，网页导入用

刻意贴近真实数据而不是"三行假数据"，因为 web 端要验证的是统计与画线：

- 70 天，覆盖工作日通勤 / 周末外出 / 出差 / 断网 / 没记录 几种节奏
- 采样间隔不均匀（省电档 10 分钟、驾车 3 分钟）
- 停留（家 / 公司 / 健身房 / 超市 / 客户现场），质心与半径都是真实算法能识别出来的量级
- 数据缺失日：缺口两侧都有点（时间 + 位移同时超阈值），画线必须断开
- 粗定位点（2000 m）：入库但不该参与画线
- 有整整两天没有任何数据（不是空轨迹，是没有记录）

坐标系：GCJ-02（与库内一致）。写 WGS-84 会让网页和手机差 500 米。
"""
from __future__ import annotations

import hashlib
import json
import math
import os
import random
import sqlite3
import zipfile
from datetime import date, datetime, timedelta, timezone

HERE = os.path.dirname(os.path.abspath(__file__))
OUT_DIR = os.path.abspath(os.path.join(HERE, "..", "fixtures"))
DB_NAME = "daytrail.db"
ZIP_NAME = "sample-backup.zip"

TZ = timezone(timedelta(hours=8))

# 夹具对应的 Room schema 版本。与 app/schemas/<version>.json 对齐：
# 改了 schema 就要同时改这里、SCHEMA/INDEXES、以及 manifest.dbVersion。
DB_VERSION = 9

# 这份夹具的「App 版本」，只用于展示，不参与闸门判断。
APP_VERSION_NAME = "0.13.0"
APP_VERSION_CODE = 24
FIRST_DAY = date(2026, 9, 22)
LAST_DAY = date(2026, 11, 30)

SCHEMA = [
    """CREATE TABLE IF NOT EXISTS track_day (
        `date_key` TEXT NOT NULL, `distance_m` REAL NOT NULL, `moving_ms` INTEGER NOT NULL,
        `stopped_ms` INTEGER NOT NULL, `point_count` INTEGER NOT NULL, `started_at` INTEGER,
        `ended_at` INTEGER, `trip_id` INTEGER, `parking_spans` TEXT NOT NULL DEFAULT '',
        PRIMARY KEY(`date_key`))""",
    """CREATE TABLE IF NOT EXISTS track_point (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `ts` INTEGER NOT NULL,
        `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `accuracy_m` REAL NOT NULL,
        `speed_mps` REAL, `bearing` REAL, `day_key` TEXT NOT NULL, `is_mock` INTEGER NOT NULL,
        `sync_state` INTEGER NOT NULL, `device_id` TEXT)""",
    """CREATE TABLE IF NOT EXISTS stay_segment (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `day_key` TEXT NOT NULL,
        `start_ts` INTEGER NOT NULL, `end_ts` INTEGER NOT NULL, `latitude` REAL NOT NULL,
        `longitude` REAL NOT NULL, `radius_m` REAL NOT NULL, `place_id` INTEGER,
        `label_source` TEXT NOT NULL)""",
    """CREATE TABLE IF NOT EXISTS day_gap (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `day_key` TEXT NOT NULL,
        `start_ts` INTEGER NOT NULL, `end_ts` INTEGER NOT NULL, `reason` TEXT NOT NULL)""",
    """CREATE TABLE IF NOT EXISTS place (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `latitude` REAL NOT NULL,
        `longitude` REAL NOT NULL, `radius_m` REAL NOT NULL, `label` TEXT,
        `label_source` TEXT NOT NULL, `first_seen_ms` INTEGER NOT NULL,
        `last_seen_ms` INTEGER NOT NULL, `suppressed` INTEGER NOT NULL,
        `place_role` TEXT NOT NULL,
        `province_code` TEXT, `province_name` TEXT, `city_code` TEXT, `city_name` TEXT,
        `county_code` TEXT, `county_name` TEXT)""",
    """CREATE TABLE IF NOT EXISTS route_override (
        `day_key` TEXT NOT NULL, `start_ts` INTEGER NOT NULL, `end_ts` INTEGER NOT NULL,
        `points` TEXT NOT NULL, `distance_m` REAL NOT NULL, `created_at` INTEGER NOT NULL,
        PRIMARY KEY(`day_key`))""",
    """CREATE TABLE IF NOT EXISTS diagnostic_event (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `ts` INTEGER NOT NULL,
        `category` TEXT NOT NULL, `detail` TEXT NOT NULL)""",
    """CREATE TABLE IF NOT EXISTS track_edit (
        `day_key` TEXT NOT NULL, `segments` TEXT NOT NULL, `cutoff_ts` INTEGER NOT NULL,
        `updated_at` INTEGER NOT NULL, PRIMARY KEY(`day_key`))""",
]

# 与 app/schemas/9.json 里的索引一一对应。夹具不带索引也能被 web 查，
# 但带上才是一份「和真备份同构」的样本。
INDEXES = [
    "CREATE INDEX IF NOT EXISTS index_track_point_day_key_ts ON track_point (day_key, ts)",
    "CREATE INDEX IF NOT EXISTS index_track_point_ts ON track_point (ts)",
    "CREATE INDEX IF NOT EXISTS index_stay_segment_day_key ON stay_segment (day_key)",
    "CREATE INDEX IF NOT EXISTS index_stay_segment_place_id ON stay_segment (place_id)",
    "CREATE INDEX IF NOT EXISTS index_day_gap_day_key ON day_gap (day_key)",
    "CREATE INDEX IF NOT EXISTS index_diagnostic_event_ts ON diagnostic_event (ts)",
]

TABLES = [
    "track_day",
    "track_point",
    "stay_segment",
    "day_gap",
    "place",
    "route_override",
    "diagnostic_event",
    "track_edit",
]

# 上海，GCJ-02。相对位置决定密度图的形状：家在公司西南，健身房在中间偏北。
HOME = (31.2304, 121.4737)
OFFICE = (31.2412, 121.4899)
GYM = (31.2360, 121.4810)
MARKET = (31.2262, 121.4808)
CUSTOMER = (31.2760, 121.5060)

PLACES = [
    (1, HOME, 120.0, "家", "manual"),
    (2, OFFICE, 260.0, "公司", "manual"),
    (3, GYM, 120.0, "健身房", "manual"),
    (4, MARKET, 120.0, "超市", "auto"),
    (5, CUSTOMER, 120.0, "客户现场", "auto"),
]


def haversine(a, b) -> float:
    radius = 6_371_008.8
    lat1, lon1 = math.radians(a[0]), math.radians(a[1])
    lat2, lon2 = math.radians(b[0]), math.radians(b[1])
    dlat, dlon = lat2 - lat1, lon2 - lon1
    h = math.sin(dlat / 2) ** 2 + math.cos(lat1) * math.cos(lat2) * math.sin(dlon / 2) ** 2
    return radius * 2 * math.atan2(math.sqrt(h), math.sqrt(1 - h))


def jitter(point, meters: float, rng: random.Random):
    dlat = rng.uniform(-meters, meters) / 111_320
    dlon = rng.uniform(-meters, meters) / (111_320 * math.cos(math.radians(point[0])))
    return (point[0] + dlat, point[1] + dlon)


def lerp(a, b, t: float):
    return (a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t)


def at(day: date, hour: int, minute: int) -> datetime:
    return datetime(day.year, day.month, day.day, hour, minute, tzinfo=TZ)


def ms(moment: datetime) -> int:
    return int(moment.timestamp() * 1000)


def stays_at(day: date, start: datetime, end: datetime, center, step: int, rng, accuracy=8.0):
    points = []
    cursor = start
    while cursor <= end:
        points.append((ms(cursor), jitter(center, 14, rng), accuracy))
        cursor += timedelta(minutes=step)
    return points


def move_between(day: date, start: datetime, end: datetime, origin, target, step: int, rng):
    total = (end - start).total_seconds()
    points = []
    cursor = start
    while cursor <= end:
        ratio = 0.0 if total <= 0 else (cursor - start).total_seconds() / total
        points.append((ms(cursor), jitter(lerp(origin, target, ratio), 22, rng), 6.0))
        cursor += timedelta(minutes=step)
    return points


def build_day(day: date, rng: random.Random, kind: str):
    """返回 (points, stays, gaps)，stays 元素为 (start, end, center, radius, place_id, source)。"""
    points = []
    stays = []
    gaps = []

    if kind == "commute":
        points += stays_at(day, at(day, 7, 5), at(day, 7, 40), HOME, 8, rng)
        points += move_between(day, at(day, 7, 44), at(day, 8, 20), HOME, OFFICE, 3, rng)
        points += stays_at(day, at(day, 8, 26), at(day, 18, 5), OFFICE, 10, rng)
        stays.append((at(day, 8, 26), at(day, 18, 5), OFFICE, 58.0, 2, "manual"))
        points += move_between(day, at(day, 18, 10), at(day, 18, 48), OFFICE, HOME, 3, rng)
        points += stays_at(day, at(day, 18, 54), at(day, 21, 30), HOME, 9, rng)
        stays.append((at(day, 7, 5), at(day, 7, 40), HOME, 44.0, 1, "manual"))
        stays.append((at(day, 18, 54), at(day, 21, 30), HOME, 40.0, 1, "manual"))

        if day.weekday() in (1, 3):  # 周二、周四晚上去健身房
            points += move_between(day, at(day, 21, 34), at(day, 21, 52), HOME, GYM, 3, rng)
            points += stays_at(day, at(day, 21, 56), at(day, 22, 54), GYM, 8, rng)
            points += move_between(day, at(day, 22, 58), at(day, 23, 16), GYM, HOME, 3, rng)
            stays.append((at(day, 21, 56), at(day, 22, 54), GYM, 36.0, 3, "manual"))

    elif kind == "weekend":
        points += stays_at(day, at(day, 9, 0), at(day, 10, 40), HOME, 12, rng)
        points += move_between(day, at(day, 10, 44), at(day, 11, 6), HOME, MARKET, 3, rng)
        points += stays_at(day, at(day, 11, 10), at(day, 12, 20), MARKET, 8, rng)
        points += move_between(day, at(day, 12, 24), at(day, 12, 46), MARKET, HOME, 3, rng)
        points += stays_at(day, at(day, 12, 52), at(day, 20, 30), HOME, 12, rng)
        stays.append((at(day, 9, 0), at(day, 10, 40), HOME, 46.0, 1, "manual"))
        stays.append((at(day, 11, 10), at(day, 12, 20), MARKET, 38.0, 4, "auto"))
        stays.append((at(day, 12, 52), at(day, 20, 30), HOME, 44.0, 1, "manual"))

    elif kind == "trip":
        # 上午从公司出发，中途失去信号，下午出现在 5 km 外的客户现场
        points += move_between(day, at(day, 8, 0), at(day, 8, 36), HOME, OFFICE, 3, rng)
        points += stays_at(day, at(day, 8, 40), at(day, 11, 20), OFFICE, 9, rng)
        stays.append((at(day, 8, 40), at(day, 11, 20), OFFICE, 54.0, 2, "manual"))
        gaps.append((at(day, 11, 20), at(day, 14, 40)))
        points += stays_at(day, at(day, 14, 40), at(day, 16, 40), CUSTOMER, 8, rng)
        stays.append((at(day, 14, 40), at(day, 16, 40), CUSTOMER, 42.0, 5, "auto"))
        points += move_between(day, at(day, 16, 44), at(day, 17, 30), CUSTOMER, HOME, 3, rng)
        points += stays_at(day, at(day, 17, 36), at(day, 20, 10), HOME, 10, rng)
        stays.append((at(day, 17, 36), at(day, 20, 10), HOME, 40.0, 1, "manual"))

    elif kind == "lazy":
        # 整天在家，省电档采样稀疏；含一个 2 公里精度的"大致位置"点
        points += stays_at(day, at(day, 10, 0), at(day, 18, 0), HOME, 18, rng)
        points.append((ms(at(day, 19, 30)), jitter(HOME, 900, rng), 2000.0))
        stays.append((at(day, 10, 0), at(day, 18, 0), HOME, 52.0, 1, "manual"))

    return points, stays, gaps


def plan_days():
    """给每一天分配类型。用固定规则而不是纯随机：节奏要能看出规律。"""
    plan = {}
    cursor = FIRST_DAY
    while cursor <= LAST_DAY:
        weekday = cursor.weekday()
        plan[cursor] = "commute" if weekday < 5 else "weekend"
        cursor += timedelta(days=1)

    # 每两周一次出差（周三）
    cursor = FIRST_DAY + timedelta(days=2)
    while cursor <= LAST_DAY:
        plan[cursor] = "trip"
        cursor += timedelta(days=14)

    # 周日改成懒散在家
    for day in list(plan):
        if day.weekday() == 6:
            plan[day] = "lazy"

    # 整整两天没有任何数据（手机丢了/没记录），验证"不是空轨迹，是没有记录"
    plan[date(2026, 10, 13)] = "empty"
    plan[date(2026, 11, 3)] = "empty"

    return plan


def day_stats(points):
    distance = 0.0
    moving = 0
    stopped = 0
    for index in range(1, len(points)):
        prev_ts, prev_point, _ = points[index - 1]
        ts, point, _ = points[index]
        elapsed = ts - prev_ts
        if elapsed > 10 * 60_000:
            continue
        segment = haversine(prev_point, point)
        distance += segment
        speed = segment / (elapsed / 1000) if elapsed > 0 else 0.0
        if speed >= 0.5:
            moving += elapsed
        else:
            stopped += elapsed
    return distance, moving, stopped


def main() -> None:
    os.makedirs(OUT_DIR, exist_ok=True)
    db_path = os.path.join(OUT_DIR, "sample-daytrail.db")
    if os.path.exists(db_path):
        os.remove(db_path)

    rng = random.Random(20261130)
    plan = plan_days()

    connection = sqlite3.connect(db_path)
    connection.execute(f"PRAGMA user_version = {DB_VERSION}")
    connection.execute(
        "CREATE TABLE IF NOT EXISTS room_master_table "
        "(id INTEGER PRIMARY KEY, identity_hash TEXT)"
    )
    connection.execute(
        "INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, ?)",
        ("0" * 64,),
    )
    for statement in SCHEMA:
        connection.execute(statement)
    for statement in INDEXES:
        connection.execute(statement)

    for place_id, point, radius, label, source in PLACES:
        connection.execute(
            "INSERT INTO place (id, latitude, longitude, radius_m, label, label_source, "
            "first_seen_ms, last_seen_ms, suppressed, place_role) "
            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0, 'NONE')",
            (
                place_id,
                point[0],
                point[1],
                radius,
                label,
                source,
                ms(at(FIRST_DAY, 0, 0)),
                ms(at(LAST_DAY, 23, 0)),
            ),
        )

    for day, kind in sorted(plan.items()):
        if kind == "empty":
            continue

        points, stays, gaps = build_day(day, rng, kind)
        points.sort(key=lambda item: item[0])
        day_key = day.isoformat()

        for ts, (latitude, longitude), accuracy in points:
            connection.execute(
                "INSERT INTO track_point (ts, latitude, longitude, accuracy_m, speed_mps, bearing, "
                "day_key, is_mock, sync_state, device_id) VALUES (?, ?, ?, ?, NULL, NULL, ?, 0, 0, NULL)",
                (ts, latitude, longitude, accuracy, day_key),
            )

        for start, end, center, radius, place_id, source in stays:
            connection.execute(
                "INSERT INTO stay_segment (day_key, start_ts, end_ts, latitude, longitude, radius_m, "
                "place_id, label_source) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                (day_key, ms(start), ms(end), center[0], center[1], radius, place_id, source),
            )

        for start, end in gaps:
            connection.execute(
                "INSERT INTO day_gap (day_key, start_ts, end_ts, reason) VALUES (?, ?, ?, 'no_data')",
                (day_key, ms(start), ms(end)),
            )

        distance, moving, stopped = day_stats(points)
        connection.execute(
            "INSERT INTO track_day (date_key, distance_m, moving_ms, stopped_ms, point_count, "
            "started_at, ended_at, trip_id) VALUES (?, ?, ?, ?, ?, ?, ?, NULL)",
            (day_key, distance, moving, stopped, len(points), points[0][0], points[-1][0]),
        )

    connection.commit()
    counts = {
        table: connection.execute(f"SELECT COUNT(*) FROM {table}").fetchone()[0] for table in TABLES
    }
    connection.close()

    with open(db_path, "rb") as handle:
        database_bytes = handle.read()

    manifest = {
        "formatVersion": 1,
        "appVersionName": APP_VERSION_NAME,
        "appVersionCode": APP_VERSION_CODE,
        "dbVersion": DB_VERSION,
        "applicationId": "com.hmilyld.daytrail",
        "createdAt": at(LAST_DAY, 23, 10).isoformat(),
        "tableRowCounts": counts,
        "dbSha256": hashlib.sha256(database_bytes).hexdigest(),
    }
    settings = {
        "samplingTier": "BALANCED",
        "learningEnabled": True,
        "autoSleep": True,
        "autoUpdateCheck": True,
        "themeMode": "SYSTEM",
        "lastBackupAt": ms(at(LAST_DAY, 23, 10)),
    }

    zip_path = os.path.join(OUT_DIR, ZIP_NAME)
    if os.path.exists(zip_path):
        os.remove(zip_path)
    with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED) as archive:
        archive.writestr("manifest.json", json.dumps(manifest, ensure_ascii=False, indent=2))
        archive.writestr(DB_NAME, database_bytes)
        archive.writestr("settings.json", json.dumps(settings, ensure_ascii=False, indent=2))

    print(f"db     {db_path} ({len(database_bytes) / 1024:.1f} KB)")
    print(f"zip    {zip_path} ({os.path.getsize(zip_path) / 1024:.1f} KB)")
    print(f"days   {counts['track_day']}（总日历天 {len(plan)}）")
    print(f"rows   {counts}")


if __name__ == "__main__":
    main()
