import { unzipSync } from "fflate";
import { gateManifest, parseManifest, type BackupManifest } from "./manifest";

export const ENTRY_MANIFEST = "manifest.json";
export const ENTRY_DATABASE = "daytrail.db";
export const ENTRY_SETTINGS = "settings.json";

const ALLOWED_ENTRIES = new Set([ENTRY_MANIFEST, ENTRY_DATABASE, ENTRY_SETTINGS]);

/**
 * 解压上限。
 *
 * 备份来自外部存储，按不可信输入处理：一个损坏的或恶意构造的 zip 可以在
 * 解压时把内存吃到几个 GB，标签页直接崩掉。Android 端的 `BackupArchive`
 * 有同样的限制，这里必须对齐。
 *
 * 判断用的是**解压后**的大小（`originalSize`），所以在解压每个条目之前就能拦住。
 */
export interface BackupLimits {
  readonly maxArchiveBytes: number;
  readonly maxEntryBytes: number;
  readonly maxTotalBytes: number;
}

export const DEFAULT_LIMITS: BackupLimits = {
  maxArchiveBytes: 512 * 1024 * 1024,
  maxEntryBytes: 512 * 1024 * 1024,
  maxTotalBytes: 768 * 1024 * 1024,
};

/** 备份包读不出来时抛这个，`message` 已经是可以直接显示给用户的中文。 */
export class BackupReadError extends Error {
  constructor(message: string) {
    super(message);
    this.name = "BackupReadError";
  }
}

class SizeLimitExceeded extends Error {
  constructor(readonly entry: string) {
    super(entry);
  }
}

export interface BackupContents {
  readonly manifest: BackupManifest;
  readonly database: Uint8Array;
  readonly settings: unknown;
}

function megabytes(bytes: number): string {
  return `${Math.round(bytes / (1024 * 1024))} MB`;
}

/**
 * 读一份 `daytrail-*.zip`。
 *
 * 顺序是刻意的：**先过体积与白名单，再解压，最后才碰数据库**。
 * 白名单同时防了 zip-slip（虽然这里不落盘）和夹带无关文件。
 */
export function readBackup(
  bytes: Uint8Array,
  limits: BackupLimits = DEFAULT_LIMITS,
): BackupContents {
  if (bytes.length > limits.maxArchiveBytes) {
    throw new BackupReadError(
      `备份文件超过 ${megabytes(limits.maxArchiveBytes)}，不是正常的手机构建。已停止读取。`,
    );
  }

  const unknown: string[] = [];
  let total = 0;
  let entries: Record<string, Uint8Array>;

  try {
    entries = unzipSync(bytes, {
      filter: (file) => {
        // fflate 会把目录也列出来（以 / 结尾），忽略它们
        if (file.name.endsWith("/")) return false;
        if (!ALLOWED_ENTRIES.has(file.name)) {
          unknown.push(file.name);
          return false;
        }
        if (file.originalSize > limits.maxEntryBytes) throw new SizeLimitExceeded(file.name);
        total += file.originalSize;
        if (total > limits.maxTotalBytes) throw new SizeLimitExceeded(file.name);
        return true;
      },
    });
  } catch (cause) {
    if (cause instanceof SizeLimitExceeded) {
      throw new BackupReadError(
        `备份里的 ${cause.entry} 解压后超过 ${megabytes(limits.maxEntryBytes)}，可能是损坏的文件。已停止读取。`,
      );
    }
    throw new BackupReadError("这不是一个有效的 zip 文件。");
  }

  if (unknown.length > 0) {
    throw new BackupReadError(`备份里有意外的条目：${unknown[0]}。为安全起见已停止读取。`);
  }

  const manifestBytes = entries[ENTRY_MANIFEST];
  if (!manifestBytes) throw new BackupReadError("备份里没有 manifest.json，可能不是 DayTrail 的备份。");

  let manifest: BackupManifest;
  try {
    manifest = parseManifest(new TextDecoder().decode(manifestBytes));
  } catch {
    throw new BackupReadError("manifest.json 解析失败，备份可能已损坏。");
  }

  const gate = gateManifest(manifest);
  if (!gate.ok) throw new BackupReadError(gate.message);

  const database = entries[ENTRY_DATABASE];
  if (!database || database.length === 0) {
    throw new BackupReadError("备份里没有数据库文件。");
  }

  let settings: unknown = null;
  const settingsBytes = entries[ENTRY_SETTINGS];
  if (settingsBytes) {
    try {
      settings = JSON.parse(new TextDecoder().decode(settingsBytes));
    } catch {
      settings = null;
    }
  }

  return { manifest, database, settings };
}
