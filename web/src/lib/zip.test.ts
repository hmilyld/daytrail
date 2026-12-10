import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { zipSync } from "fflate";
import { describe, expect, it } from "vitest";
import { SUPPORTED_DB_VERSION, gateManifest, parseManifest, type BackupManifest } from "./manifest";
import { BackupReadError, readBackup } from "./zip";

const FIXTURE_ZIP = fileURLToPath(new URL("../../fixtures/sample-backup.zip", import.meta.url));

const MANIFEST: BackupManifest = {
  formatVersion: 1,
  appVersionName: "0.4.0",
  appVersionCode: 40,
  dbVersion: SUPPORTED_DB_VERSION,
  applicationId: "com.hmlyld.daytrail",
  createdAt: "2026-11-30T09:15:00+08:00",
  tableRowCounts: {
    track_day: 3,
    track_point: 189,
    stay_segment: 7,
    day_gap: 1,
    place: 3,
    route_override: 0,
    diagnostic_event: 0,
    track_edit: 0,
  },
  dbSha256: "0".repeat(64),
};

describe("gateManifest", () => {
  it("版本匹配且表齐全时放行", () => {
    expect(gateManifest(MANIFEST).ok).toBe(true);
  });

  it("拒绝更新版本的备份格式", () => {
    const result = gateManifest({ ...MANIFEST, formatVersion: 2 });
    expect(result.ok).toBe(false);
    expect(!result.ok && result.message).toContain("更新版本的 App");
  });

  it("拒绝更新版本的数据库", () => {
    const newer = SUPPORTED_DB_VERSION + 1;
    const result = gateManifest({ ...MANIFEST, dbVersion: newer });
    expect(result.ok).toBe(false);
    expect(!result.ok && result.message).toContain(`v${newer}`);
  });

  it("拒绝过旧的数据库，并说明下一步", () => {
    const result = gateManifest({ ...MANIFEST, dbVersion: SUPPORTED_DB_VERSION - 1 });
    expect(result.ok).toBe(false);
    expect(!result.ok && result.message).toContain("重新导出");
  });

  it("指出缺了哪张表", () => {
    const counts = { ...MANIFEST.tableRowCounts };
    delete (counts as Record<string, number>)["day_gap"];
    const result = gateManifest({ ...MANIFEST, tableRowCounts: counts });
    expect(result.ok).toBe(false);
    expect(!result.ok && result.message).toContain("day_gap");
  });
});

describe("parseManifest", () => {
  it("解析示例 manifest", () => {
    const parsed = parseManifest(JSON.stringify(MANIFEST));
    expect(parsed.dbVersion).toBe(SUPPORTED_DB_VERSION);
    expect(parsed.tableRowCounts["track_point"]).toBe(189);
  });

  it("字段缺失直接失败", () => {
    expect(() => parseManifest(JSON.stringify({ formatVersion: 1 }))).toThrow();
  });

  it("非 JSON 直接失败", () => {
    expect(() => parseManifest("nope")).toThrow();
  });
});

describe("readBackup", () => {
  it("读出示例备份", () => {
    const bytes = new Uint8Array(readFileSync(FIXTURE_ZIP));
    const contents = readBackup(bytes);
    expect(contents.manifest.dbVersion).toBe(SUPPORTED_DB_VERSION);
    expect(contents.database.length).toBeGreaterThan(1024);
    // zip 里解出来的库必须以 SQLite 的魔数开头
    expect(new TextDecoder().decode(contents.database.slice(0, 15))).toBe("SQLite format 3");
    expect(contents.settings).not.toBeNull();
  });

  it("不是 zip 时给中文提示", () => {
    expect(() => readBackup(new Uint8Array([1, 2, 3]))).toThrow(BackupReadError);
    try {
      readBackup(new Uint8Array([1, 2, 3]));
    } catch (error) {
      expect((error as Error).message).toContain("有效的 zip");
    }
  });

  it("压缩包本身超过上限就拒绝，不解压", () => {
    const bytes = new Uint8Array(readFileSync(FIXTURE_ZIP));
    expect(() =>
      readBackup(bytes, {
        maxArchiveBytes: 1024,
        maxEntryBytes: 1 << 20,
        maxTotalBytes: 2 << 20,
      }),
    ).toThrow(/超过 \d+ MB/);
  });

  it("解压后超过单条上限就拒绝（防解压炸弹）", () => {
    const bytes = new Uint8Array(readFileSync(FIXTURE_ZIP));
    expect(() =>
      readBackup(bytes, {
        maxArchiveBytes: 64 << 20,
        maxEntryBytes: 1024,
        maxTotalBytes: 64 << 20,
      }),
    ).toThrow(BackupReadError);
  });

  it("白名单之外的条目会被拒绝", () => {
    const payload = zipSync({
      "manifest.json": new TextEncoder().encode("{}"),
      "evil.txt": new Uint8Array([1, 2, 3]),
    });
    try {
      readBackup(payload);
      throw new Error("应当抛错");
    } catch (error) {
      expect((error as Error).message).toContain("意外的条目");
    }
  });
});
