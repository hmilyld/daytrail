/**
 * 备份包元信息。与 Android 端 `data/backup/BackupManifest.kt` 一一对应。
 *
 * 这个文件是 web 端在**碰数据库之前**唯一的判断依据：
 * 版本不对、表不全、或者来自更新版本的 App，都应该在这里拦住，
 * 而不是把库打开、查出一堆空表再渲染一张空白图表。
 */

export const MANIFEST_FORMAT_VERSION = 1;

/**
 * web 端认识的 Room schema 版本。
 *
 * 只有一个值是有意的：表结构变更后 web 的 SQL 可能悄悄查错列，
 * 与其兼容猜测，不如明确拒绝并提示更新 web 端。
 *
 * 近期两次升级都不涉及查询能看到的列（v6 加 `place.place_role`、v7 只加索引），
 * 但闸门仍按「等于当前版本」放行：备份来自更新或更旧的 App 时，
 * 让用户重新导出或更新网页，比赌它能读懂更便宜。
 */
export const SUPPORTED_DB_VERSION = 7;

/** 少一张就说明备份不完整。顺序与 Android 端一致。 */
export const REQUIRED_TABLES = [
  "track_day",
  "track_point",
  "stay_segment",
  "day_gap",
  "place",
  "route_override",
  "diagnostic_event",
  "track_edit",
] as const;

export interface BackupManifest {
  readonly formatVersion: number;
  readonly appVersionName: string;
  readonly appVersionCode: number;
  readonly dbVersion: number;
  readonly applicationId: string;
  readonly createdAt: string;
  readonly tableRowCounts: Record<string, number>;
  readonly dbSha256: string;
}

export type ManifestGate =
  | { readonly ok: true; readonly manifest: BackupManifest }
  | { readonly ok: false; readonly message: string };

/** 解析并做结构校验。字段缺失或类型不对都直接抛，调用方统一转成"备份无效"。 */
export function parseManifest(text: string): BackupManifest {
  const raw: unknown = JSON.parse(text);
  if (typeof raw !== "object" || raw === null) throw new Error("manifest 不是对象");

  const value = raw as Record<string, unknown>;
  const manifest: BackupManifest = {
    formatVersion: requireNumber(value, "formatVersion"),
    appVersionName: optionalString(value, "appVersionName"),
    appVersionCode: optionalNumber(value, "appVersionCode"),
    dbVersion: requireNumber(value, "dbVersion"),
    applicationId: optionalString(value, "applicationId"),
    createdAt: optionalString(value, "createdAt"),
    tableRowCounts: normalizeCounts(value.tableRowCounts),
    dbSha256: optionalString(value, "dbSha256"),
  };
  return manifest;
}

/**
 * 版本闸门。
 *
 * 三条规则对应三种真实故障：备份来自未来的 App、备份太旧、备份被截断。
 * 每条都给可执行的下一步，不笼统说"备份无效"。
 */
export function gateManifest(manifest: BackupManifest): ManifestGate {
  if (manifest.formatVersion > MANIFEST_FORMAT_VERSION) {
    return {
      ok: false,
      message: `备份格式 v${manifest.formatVersion} 来自更新版本的 App，请更新网页后再打开。`,
    };
  }

  const missing = REQUIRED_TABLES.filter((table) => !(table in manifest.tableRowCounts));
  if (missing.length > 0) {
    return { ok: false, message: `备份不完整，缺少表：${missing.join("、")}。请重新导出。` };
  }

  if (manifest.dbVersion > SUPPORTED_DB_VERSION) {
    return {
      ok: false,
      message: `数据库版本 v${manifest.dbVersion} 比网页端支持的 v${SUPPORTED_DB_VERSION} 新，请更新网页。`,
    };
  }
  if (manifest.dbVersion < SUPPORTED_DB_VERSION) {
    return {
      ok: false,
      message: `数据库版本 v${manifest.dbVersion} 过旧。请用当前版本的 App 重新导出备份。`,
    };
  }

  return { ok: true, manifest };
}

/** 备份创建时间 → `2026-11-30 10:32`。解析不了就原样返回。 */
export function formatManifestTime(createdAt: string): string {
  const date = new Date(createdAt);
  if (Number.isNaN(date.getTime())) return createdAt;
  const pad = (value: number): string => String(value).padStart(2, "0");
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(
    date.getHours(),
  )}:${pad(date.getMinutes())}`;
}

function requireNumber(source: Record<string, unknown>, key: string): number {
  const value = source[key];
  if (typeof value !== "number" || !Number.isFinite(value)) throw new Error(`manifest.${key} 无效`);
  return value;
}

function optionalNumber(source: Record<string, unknown>, key: string): number {
  const value = source[key];
  return typeof value === "number" && Number.isFinite(value) ? value : 0;
}

/**
 * 只有决定"能不能读"的字段是必填的（格式版本、数据库版本、表清单）。
 * 描述性字段缺失不该让整份备份打不开 —— 那是把严格用错了地方。
 */
function optionalString(source: Record<string, unknown>, key: string): string {
  const value = source[key];
  return typeof value === "string" ? value : "";
}

function normalizeCounts(raw: unknown): Record<string, number> {
  if (typeof raw !== "object" || raw === null) throw new Error("manifest.tableRowCounts 无效");
  const counts: Record<string, number> = {};
  for (const [table, value] of Object.entries(raw as Record<string, unknown>)) {
    if (typeof value === "number" && Number.isFinite(value)) counts[table] = value;
  }
  return counts;
}
