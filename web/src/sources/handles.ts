/**
 * 备份来源：文件句柄的持久化与权限。
 *
 * 这是"不用每次拖文件"的核心：`FileSystemHandle` 可以存进 IndexedDB，
 * 下次打开页面先问一句 `queryPermission`，已经是 granted 就直接读，
 * 不再弹任何选择框。
 *
 * 浏览器支持情况（决定了降级路径）：
 * - Chrome / Edge 桌面：文件与目录句柄都支持
 * - Firefox / Safari / 手机浏览器：不支持 → 回退成普通 <input type="file">
 */

const DB_NAME = "daytrail-web";
const DB_VERSION = 1;
const STORE = "handles";

export const KEY_FILE = "backup-file";
export const KEY_DIR = "backup-dir";

type PermissionDescriptor = { mode: "read" | "readwrite" };

interface HandleWithPermission extends FileSystemHandle {
  queryPermission?: (descriptor: PermissionDescriptor) => Promise<PermissionState>;
  requestPermission?: (descriptor: PermissionDescriptor) => Promise<PermissionState>;
}

type PickerWindow = Window & {
  showOpenFilePicker?: (options?: {
    id?: string;
    multiple?: boolean;
    types?: { description?: string; accept: Record<string, string[]> }[];
  }) => Promise<FileSystemFileHandle[]>;
  showDirectoryPicker?: (options?: {
    id?: string;
    mode?: "read" | "readwrite";
  }) => Promise<FileSystemDirectoryHandle>;
};

const picker = (): PickerWindow => window as PickerWindow;

export function supportsFilePicker(): boolean {
  return typeof picker().showOpenFilePicker === "function";
}

export function supportsDirectoryPicker(): boolean {
  return typeof picker().showDirectoryPicker === "function";
}

// ── IndexedDB ────────────────────────────────────────────────────────────

function openDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const request = indexedDB.open(DB_NAME, DB_VERSION);
    request.onupgradeneeded = () => {
      const db = request.result;
      if (!db.objectStoreNames.contains(STORE)) db.createObjectStore(STORE);
    };
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error ?? new Error("无法打开本地存储"));
  });
}

export async function saveHandle(key: string, handle: FileSystemHandle): Promise<void> {
  const db = await openDb();
  await new Promise<void>((resolve, reject) => {
    const tx = db.transaction(STORE, "readwrite");
    tx.objectStore(STORE).put(handle, key);
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error ?? new Error("无法保存文件句柄"));
  });
  db.close();
}

export async function loadHandle(key: string): Promise<FileSystemHandle | null> {
  try {
    const db = await openDb();
    const value = await new Promise<unknown>((resolve, reject) => {
      const tx = db.transaction(STORE, "readonly");
      const request = tx.objectStore(STORE).get(key);
      request.onsuccess = () => resolve(request.result);
      request.onerror = () => reject(request.error ?? new Error("读取失败"));
    });
    db.close();
    return value && typeof value === "object" && "kind" in value
      ? (value as FileSystemHandle)
      : null;
  } catch {
    return null;
  }
}

export async function forgetHandle(key: string): Promise<void> {
  try {
    const db = await openDb();
    await new Promise<void>((resolve) => {
      const tx = db.transaction(STORE, "readwrite");
      tx.objectStore(STORE).delete(key);
      tx.oncomplete = () => resolve();
      tx.onerror = () => resolve();
    });
    db.close();
  } catch {
    // 清理失败不影响主流程
  }
}

// ── 权限 ────────────────────────────────────────────────────────────────

/** 已经授权时返回 true。不会弹窗。 */
export async function hasReadPermission(handle: FileSystemHandle): Promise<boolean> {
  const target = handle as HandleWithPermission;
  if (typeof target.queryPermission !== "function") return true;
  try {
    return (await target.queryPermission({ mode: "read" })) === "granted";
  } catch {
    return false;
  }
}

/** 需要在用户手势（点击）里调用，否则会被浏览器拒绝。 */
export async function requestReadPermission(handle: FileSystemHandle): Promise<boolean> {
  const target = handle as HandleWithPermission;
  if (typeof target.requestPermission !== "function") return true;
  try {
    return (await target.requestPermission({ mode: "read" })) === "granted";
  } catch {
    return false;
  }
}

// ── 选择器与读取 ────────────────────────────────────────────────────────

export async function pickZipFile(): Promise<FileSystemFileHandle | null> {
  const showOpenFilePicker = picker().showOpenFilePicker;
  if (typeof showOpenFilePicker !== "function") return null;
  try {
    const [handle] = await showOpenFilePicker({
      id: "daytrail-backup",
      multiple: false,
      types: [{ description: "DayTrail 备份", accept: { "application/zip": [".zip"] } }],
    });
    return handle ?? null;
  } catch {
    // 用户取消
    return null;
  }
}

export async function pickZipDirectory(): Promise<FileSystemDirectoryHandle | null> {
  const showDirectoryPicker = picker().showDirectoryPicker;
  if (typeof showDirectoryPicker !== "function") return null;
  try {
    return await showDirectoryPicker({ id: "daytrail-backup-dir", mode: "read" });
  } catch {
    return null;
  }
}

export interface PickedZip {
  readonly file: File;
  readonly name: string;
}

export async function readFileHandle(handle: FileSystemFileHandle): Promise<PickedZip> {
  const file = await handle.getFile();
  return { file, name: file.name || handle.name };
}

/**
 * 目录里最新的那个 zip。
 *
 * 为什么按 `lastModified` 而不是文件名：手机上每次备份的命名可能重复
 * （同一分钟点两次），文件名的字典序也不等于时间顺序。
 */
export async function newestZipIn(dir: FileSystemDirectoryHandle): Promise<PickedZip | null> {
  let best: PickedZip | null = null;
  try {
    for await (const [, entry] of dir.entries()) {
      if (entry.kind !== "file") continue;
      if (!entry.name.toLowerCase().endsWith(".zip")) continue;
      const file = await (entry as FileSystemFileHandle).getFile();
      if (!best || file.lastModified > best.file.lastModified) {
        best = { file, name: entry.name };
      }
    }
  } catch {
    return best;
  }
  return best;
}
