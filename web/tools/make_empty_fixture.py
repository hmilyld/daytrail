"""生成一份"零记录"的备份，用来验证导入后的空状态。

场景：刚装好 App 就导出了一份备份 —— manifest 完整、schema 正确，但 `track_day`
一行都没有。这种备份以前会让网页永久停在"正在统计这一天…"。
"""
from __future__ import annotations

import hashlib
import json
import os
import sqlite3
import zipfile

from make_fixture import APP_VERSION_CODE, APP_VERSION_NAME, DB_VERSION, INDEXES, OUT_DIR, SCHEMA, TABLES, TZ, at, ms
from datetime import date

EMPTY_DB = "empty-daytrail.db"
EMPTY_ZIP = "empty-backup.zip"


def main() -> None:
    os.makedirs(OUT_DIR, exist_ok=True)
    db_path = os.path.join(OUT_DIR, EMPTY_DB)
    if os.path.exists(db_path):
        os.remove(db_path)

    connection = sqlite3.connect(db_path)
    connection.execute(f"PRAGMA user_version = {DB_VERSION}")
    connection.execute(
        "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)"
    )
    connection.execute(
        "INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, ?)",
        ("0" * 64,),
    )
    for statement in SCHEMA:
        connection.execute(statement)
    for statement in INDEXES:
        connection.execute(statement)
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
        "createdAt": at(date(2026, 11, 30), 9, 0).isoformat(),
        "tableRowCounts": counts,
        "dbSha256": hashlib.sha256(database_bytes).hexdigest(),
    }

    zip_path = os.path.join(OUT_DIR, EMPTY_ZIP)
    if os.path.exists(zip_path):
        os.remove(zip_path)
    with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED) as archive:
        archive.writestr("manifest.json", json.dumps(manifest, ensure_ascii=False, indent=2))
        archive.writestr("daytrail.db", database_bytes)
        archive.writestr(
            "settings.json",
            json.dumps({"samplingTier": "BALANCED", "lastBackupAt": ms(at(date(2026, 11, 30), 9, 0))}),
        )

    print(f"zip    {zip_path} ({os.path.getsize(zip_path) / 1024:.1f} KB)")
    print(f"rows   {counts}")


if __name__ == "__main__":
    main()
