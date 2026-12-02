import { useCallback, useEffect, useRef, useState } from "react";
import type { ChangeEvent, ComponentType, DragEvent } from "react";
import { DatabaseClient } from "./db/client";
import type { DayBundle } from "./db/repository";
import type { AnalyticsPayload, OpenResult } from "./db/protocol";
import { formatManifestTime, type BackupManifest } from "./lib/manifest";
import { sha256Hex } from "./lib/sha256";
import { BackupReadError, readBackup } from "./lib/zip";
import {
  hasReadPermission,
  KEY_DIR,
  KEY_FILE,
  loadHandle,
  newestZipIn,
  pickZipDirectory,
  pickZipFile,
  readFileHandle,
  requestReadPermission,
  saveHandle,
  supportsDirectoryPicker,
  supportsFilePicker,
  type PickedZip,
} from "./sources/handles";
import { presetRange, type Range, type RangePreset } from "./domain/analytics";
import { RangePicker } from "./ui/RangePicker";
import { MapSettingsDialog } from "./ui/MapSettingsDialog";
import {
  IconCalendar,
  IconCode,
  IconFolder,
  IconMap,
  IconOverview,
  IconPin,
  IconRoute,
  IconUpload,
} from "./ui/icons";
import { readAmapConfig, type AmapConfig } from "./map/amap";
import { TrajectoryView } from "./ui/views/TrajectoryView";
import { AtlasView } from "./ui/views/AtlasView";
import { CalendarView } from "./ui/views/CalendarView";
import { OverviewView } from "./ui/views/OverviewView";
import { PlacesView } from "./ui/views/PlacesView";
import { formatRangeLabel } from "./ui/labels";

type ViewId = "overview" | "atlas" | "trajectory" | "places" | "calendar";

const VIEWS: { id: ViewId; label: string; icon: ComponentType<{ size?: number }> }[] = [
  { id: "overview", label: "总览", icon: IconOverview },
  { id: "atlas", label: "地图", icon: IconMap },
  { id: "trajectory", label: "轨迹", icon: IconRoute },
  { id: "places", label: "地点", icon: IconPin },
  { id: "calendar", label: "日历", icon: IconCalendar },
];

interface SourceInfo {
  readonly name: string;
  readonly kind: "file" | "dir";
}

function toMessage(cause: unknown): string {
  if (cause instanceof BackupReadError) return cause.message;
  if (cause instanceof Error) return cause.message;
  return String(cause);
}

export function App() {
  const dbRef = useRef<DatabaseClient | null>(null);
  const getDb = useCallback((): DatabaseClient => {
    if (!dbRef.current) dbRef.current = new DatabaseClient();
    return dbRef.current;
  }, []);

  const [manifest, setManifest] = useState<BackupManifest | null>(null);
  const [opened, setOpened] = useState<OpenResult | null>(null);
  const [source, setSource] = useState<SourceInfo | null>(null);
  const [view, setView] = useState<ViewId>("overview");
  const [preset, setPreset] = useState<RangePreset>("30d");
  const [customRange, setCustomRange] = useState<Range | null>(null);

  const [analytics, setAnalytics] = useState<AnalyticsPayload | null>(null);
  const [analyticsBusy, setAnalyticsBusy] = useState(false);
  const [selectedDay, setSelectedDay] = useState<string | null>(null);
  const [bundle, setBundle] = useState<DayBundle | null>(null);

  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [warning, setWarning] = useState<string | null>(null);
  const [dragging, setDragging] = useState(false);
  const [dataVersion, setDataVersion] = useState(0);
  const [pendingHandle, setPendingHandle] = useState<FileSystemHandle | null>(null);
  const [amapConfig, setAmapConfig] = useState<AmapConfig | null>(() => readAmapConfig());
  const [settingsOpen, setSettingsOpen] = useState(false);

  const fileInputRef = useRef<HTMLInputElement>(null);

  // ── 导入 ────────────────────────────────────────────────────────────

  const ingest = useCallback(
    async (picked: PickedZip, info: SourceInfo) => {
      setBusy("正在解包…");
      setError(null);
      setWarning(null);

      try {
        const bytes = new Uint8Array(await picked.file.arrayBuffer());
        const contents = readBackup(bytes);

        setBusy("正在校验…");
        // 先算哈希：open() 会把字节转移给 Worker，之后原数组就失效了
        const digest = await sha256Hex(contents.database);
        const mismatch = Boolean(
          contents.manifest.dbSha256 && digest && digest !== contents.manifest.dbSha256,
        );

        setBusy("正在加载数据库…");
        const result = await getDb().open(contents.database);

        if (result.userVersion !== contents.manifest.dbVersion) {
          throw new Error(
            `数据库版本（v${result.userVersion}）与 manifest 记录（v${contents.manifest.dbVersion}）不一致。`,
          );
        }

        setManifest(contents.manifest);
        setOpened(result);
        setSource(info);
        setSelectedDay(result.lastDay);
        setBundle(null);
        setAnalytics(null);
        setDataVersion((value) => value + 1);
        setPendingHandle(null);
        setWarning(mismatch ? "数据库的 SHA-256 与 manifest 记录不一致，文件可能在传输中损坏。" : null);
      } catch (cause) {
        setError(toMessage(cause));
      } finally {
        setBusy(null);
      }
    },
    [getDb],
  );

  // ── 开屏自动恢复上次的备份 ──────────────────────────────────────────

  const autoTried = useRef(false);
  useEffect(() => {
    if (autoTried.current) return;
    autoTried.current = true;

    void (async () => {
      const savedFile = await loadHandle(KEY_FILE);
      if (savedFile && savedFile.kind === "file") {
        if (await hasReadPermission(savedFile)) {
          const picked = await readFileHandle(savedFile as FileSystemFileHandle);
          await ingest(picked, { name: picked.name, kind: "file" });
          return;
        }
        setPendingHandle(savedFile);
        return;
      }

      const savedDir = await loadHandle(KEY_DIR);
      if (savedDir && savedDir.kind === "directory") {
        if (await hasReadPermission(savedDir)) {
          const newest = await newestZipIn(savedDir as FileSystemDirectoryHandle);
          if (newest) {
            await ingest(newest, { name: newest.name, kind: "dir" });
            return;
          }
        }
        setPendingHandle(savedDir);
      }
    })();
  }, [ingest]);

  // ── 开发环境示例数据 ────────────────────────────────────────────────

  const demoTried = useRef(false);
  useEffect(() => {
    if (!import.meta.env.DEV) return;
    if (demoTried.current) return;
    if (!new URLSearchParams(window.location.search).has("demo")) return;
    demoTried.current = true;

    void (async () => {
      try {
        const demo = new URLSearchParams(window.location.search).get("demo");
        const file = demo === "empty" ? "empty-backup.zip" : "sample-backup.zip";
        const response = await fetch(`/__demo/${file}`);
        if (!response.ok) return;
        const blob = await response.blob();
        const uploaded = new File([blob], file, { type: "application/zip" });
        await ingest({ file: uploaded, name: file }, { name: file, kind: "file" });
      } catch (cause) {
        setError(`示例数据加载失败：${toMessage(cause)}`);
      }
    })();
  }, [ingest]);

  // ── 分析数据 ────────────────────────────────────────────────────────

  const lastDay = opened?.lastDay ?? null;
  useEffect(() => {
    if (!lastDay) return;
    // 「全部」必须收敛到库里真实的首日，否则 KPI 里的「有记录 68 / 740000 天」
    // 会变成一个荒谬的分母，日历也会允许翻到没有数据的年份。
    const range =
      customRange ??
      (preset === "all" && opened?.firstDay
        ? { from: opened.firstDay, to: lastDay }
        : presetRange(preset, lastDay));
    let cancelled = false;

    setAnalyticsBusy(true);
    getDb()
      .analytics(range.from, range.to)
      .then((payload) => {
        if (!cancelled) setAnalytics(payload);
      })
      .catch((cause: unknown) => {
        if (!cancelled) setError(toMessage(cause));
      })
      .finally(() => {
        if (!cancelled) setAnalyticsBusy(false);
      });

    return () => {
      cancelled = true;
    };
  }, [lastDay, preset, customRange, dataVersion, getDb]);

  // ── 单日详情 ────────────────────────────────────────────────────────

  useEffect(() => {
    if (!selectedDay) {
      setBundle(null);
      return;
    }
    let cancelled = false;
    getDb()
      .day(selectedDay)
      .then((value) => {
        if (!cancelled) setBundle(value);
      })
      .catch((cause: unknown) => {
        if (!cancelled) setError(toMessage(cause));
      });
    return () => {
      cancelled = true;
    };
  }, [selectedDay, dataVersion, getDb]);

  // ── 各种打开方式 ────────────────────────────────────────────────────

  const openZip = useCallback(async () => {
    if (!supportsFilePicker()) {
      fileInputRef.current?.click();
      return;
    }
    const handle = await pickZipFile();
    if (!handle) return;
    await saveHandle(KEY_FILE, handle).catch(() => undefined);
    await ingest(await readFileHandle(handle), { name: handle.name, kind: "file" });
  }, [ingest]);

  const openDirectory = useCallback(async () => {
    const dir = await pickZipDirectory();
    if (!dir) return;
    const newest = await newestZipIn(dir);
    if (!newest) {
      setError("这个文件夹里没有 .zip 备份。请先确认 App 的备份导出到了这个目录。");
      return;
    }
    await saveHandle(KEY_DIR, dir).catch(() => undefined);
    await ingest(newest, { name: newest.name, kind: "dir" });
  }, [ingest]);

  const openPending = useCallback(async () => {
    const handle = pendingHandle;
    if (!handle) return;
    if (!(await requestReadPermission(handle))) {
      setError("没有获得读取权限。可以改用手动选择文件。");
      return;
    }
    if (handle.kind === "file") {
      const picked = await readFileHandle(handle as FileSystemFileHandle);
      await ingest(picked, { name: picked.name, kind: "file" });
      return;
    }
    const newest = await newestZipIn(handle as FileSystemDirectoryHandle);
    if (!newest) {
      setError("上次的文件夹里已经没有 .zip 备份了。");
      return;
    }
    await ingest(newest, { name: newest.name, kind: "dir" });
  }, [pendingHandle, ingest]);

  const onInputChange = useCallback(
    async (event: ChangeEvent<HTMLInputElement>) => {
      const file = event.target.files?.[0];
      event.target.value = "";
      if (!file) return;
      await ingest({ file, name: file.name }, { name: file.name, kind: "file" });
    },
    [ingest],
  );

  const onDrop = useCallback(
    async (event: DragEvent<HTMLDivElement>) => {
      event.preventDefault();
      setDragging(false);
      const file = event.dataTransfer.files?.[0];
      if (!file) {
        setError("拖进来的不是一个文件。请把 daytrail 备份的 .zip 文件拖过来。");
        return;
      }
      if (!file.name.toLowerCase().endsWith(".zip")) {
        setError(`"${file.name}" 不是 .zip 备份。`);
        return;
      }
      await ingest({ file, name: file.name }, { name: file.name, kind: "file" });
    },
    [ingest],
  );

  const hasData = manifest !== null && opened !== null;
  const sourceMeta = manifest
    ? `数据截至 ${formatManifestTime(manifest.createdAt)}`
    : null;

  return (
    <div
      className={`app${dragging ? " dragging" : ""}`}
      onDragOver={(event) => {
        event.preventDefault();
        setDragging(true);
      }}
      onDragLeave={(event) => {
        if (event.currentTarget === event.target) setDragging(false);
      }}
      onDrop={onDrop}
    >
      <header className="topbar">
        <div className="brand">
          <strong>DayTrail</strong>
          <span>轨迹分析</span>
        </div>

        {hasData ? (
          <span className="source">
            <i className={`dot${warning ? " warn" : ""}`} />
            <span className="source-name" title={source?.name}>
              {source?.name}
            </span>
            <span>{sourceMeta}</span>
          </span>
        ) : null}

        {/*
          进度提示放在**留白之前**：它一旦插在时间切换器和按钮之间，
          每次切换区间都会把这两个控件挤动一次，看起来就是"闪一下"。
        */}
        {busy || analyticsBusy ? (
          <span className="source">
            <i className="spinner" />
            {busy ?? "正在统计…"}
          </span>
        ) : null}

        <span className="topbar-spacer" />

        {hasData ? (
          <RangePicker
            preset={preset}
            custom={customRange}
            bounds={{ first: opened.firstDay, last: opened.lastDay }}
            onPreset={setPreset}
            onCustom={setCustomRange}
          />
        ) : null}

        <button type="button" className="btn primary" onClick={() => void openZip()} disabled={busy !== null}>
          <IconUpload size={16} />
          选择备份
        </button>
        {supportsDirectoryPicker() ? (
          <button type="button" className="btn" onClick={() => void openDirectory()} disabled={busy !== null}>
            <IconFolder size={16} />
            选择文件夹
          </button>
        ) : null}
      </header>

      {error ? (
        <div className="notice-wrap">
          <div className="notice error">
            <b>打不开</b>
            <span>{error}</span>
          </div>
        </div>
      ) : null}

      {warning ? (
        <div className="notice-wrap">
          <div className="notice">
            <b>注意</b>
            <span>{warning}</span>
          </div>
        </div>
      ) : null}

      {hasData && analytics ? (
        <div className="body">
          <nav className="rail" aria-label="视图">
            {VIEWS.map((item) => {
              const Icon = item.icon;
              return (
                <button
                  key={item.id}
                  type="button"
                  className="rail-item"
                  aria-current={view === item.id ? "page" : undefined}
                  onClick={() => setView(item.id)}
                >
                  <Icon size={18} />
                  {item.label}
                </button>
              );
            })}
            <p className="rail-note">{formatRangeLabel(analytics.range)}</p>
          </nav>

          <main className="content">
            {view === "overview" ? (
              <OverviewView
                analytics={analytics}
                onOpenAtlas={() => setView("atlas")}
                onOpenPlaces={() => setView("places")}
                amapConfig={amapConfig}
                onOpenSettings={() => setSettingsOpen(true)}
              />
            ) : null}

            {view === "atlas" ? (
              <AtlasView
                analytics={analytics}
                amapConfig={amapConfig}
                onOpenSettings={() => setSettingsOpen(true)}
              />
            ) : null}

            {view === "trajectory" ? (
              <TrajectoryView
                analytics={analytics}
                amapConfig={amapConfig}
                onOpenSettings={() => setSettingsOpen(true)}
                onFocusDay={(dayKey) => {
                  setPreset("7d");
                  setCustomRange({ from: dayKey, to: dayKey });
                }}
              />
            ) : null}

            {view === "places" ? <PlacesView analytics={analytics} /> : null}

            {view === "calendar" ? (
              <CalendarView
                analytics={analytics}
                selectedDay={selectedDay}
                bundle={bundle}
                onSelectDay={setSelectedDay}
                amapConfig={amapConfig}
                onOpenSettings={() => setSettingsOpen(true)}
              />
            ) : null}
          </main>
        </div>
      ) : hasData && opened.dayCount === 0 ? (
        <main className="content content-empty">
          <div className="panel">
            <div className="placeholder">
              <h2>这份备份里还没有轨迹</h2>
              <p>
                导入成功了，但数据库里没有任何一天的数据（可能是刚装好就导出，或者还没开始记录）。
                先在手机上记录一段，再重新导出备份。
              </p>
            </div>
          </div>
        </main>
      ) : hasData ? (
        <main className="content content-empty">
          <div className="panel">
            <div className="placeholder">
              <i className="spinner" />
              <p>正在统计这一天…</p>
            </div>
          </div>
        </main>
      ) : (
        <main className="content content-empty">
          <div className="panel">
            <div className="placeholder">
              <h2>把备份拖进来</h2>
              <p>
                手机上：设置 → 备份 → 导出，得到一个 <code>daytrail-*.zip</code>。
                把文件拖到这个页面，或者点「选择备份」。
              </p>
              <p>
                解析全部在这台电脑的浏览器里完成。页面没有后台上传，也没有第三方脚本、字体或地图瓦片。
              </p>
              <div className="actions">
                <button type="button" className="btn primary" onClick={() => void openZip()}>
                  选择备份
                </button>
                {pendingHandle ? (
                  <button type="button" className="btn" onClick={() => void openPending()}>
                    打开上次的备份
                  </button>
                ) : null}
                {supportsDirectoryPicker() ? (
                  <button type="button" className="btn" onClick={() => void openDirectory()}>
                    选择文件夹（自动取最新的备份）
                  </button>
                ) : null}
              </div>
              {!supportsFilePicker() ? (
                <p className="hint" style={{ marginTop: 10 }}>
                  当前浏览器不支持记住文件句柄，每次打开都要重新选一次文件。
                  Chrome / Edge 桌面版可以只选一次。
                </p>
              ) : null}
            </div>
          </div>
        </main>
      )}

      <footer className="site-footer">
        <span>© {new Date().getFullYear()} hmilyld · 轨迹数据只存在你的设备上</span>
        <a
          className="site-footer-link"
          href="https://github.com/hmilyld/daytrail"
          target="_blank"
          rel="noopener noreferrer"
        >
          <IconCode size={14} />
          GitHub 源码
        </a>
      </footer>

      <input
        ref={fileInputRef}
        type="file"
        accept=".zip,application/zip"
        hidden
        onChange={(event) => void onInputChange(event)}
      />

      <MapSettingsDialog
        open={settingsOpen}
        config={amapConfig}
        onClose={() => setSettingsOpen(false)}
        onChanged={(next) =>
          setAmapConfig((current) => {
            // 内容没变就别换引用：config 变了会销毁并重建地图实例
            if (current && next && current.key === next.key && current.securityCode === next.securityCode) {
              return current;
            }
            return next;
          })
        }
      />
    </div>
  );
}
