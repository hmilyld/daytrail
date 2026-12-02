import initSqlite from "@sqlite.org/sqlite-wasm";
import type { Database, Sqlite3Static } from "@sqlite.org/sqlite-wasm";
import wasmUrl from "@sqlite.org/sqlite-wasm/sqlite3.wasm?url";
import type { SqlDriver, SqlValue } from "./driver";
import { dataBounds, listDays, listPlaces, loadDay, loadRange, readUserVersion } from "./repository";
import type { AnalyticsPayload, OpenResult, WorkerRequest, WorkerResponse } from "./protocol";
import { displaySegments, MAX_LINE_ACCURACY_METERS } from "../domain/display";
import {
  buildHeatCells,
  decimate,
  HEAT_CELL_METERS,
  hourBuckets,
  hourWeekdayMatrix,
  placeStats,
  totalsOf,
  weekdayBuckets,
  type DayTrack,
  type PlaceVisit,
  type Range,
} from "../domain/analytics";
import type { GeoPoint } from "../domain/types";
import type { PlaybackDay, PlaybackSample } from "../domain/playback";

/**
 * 数据库线程。
 *
 * 为什么在 Worker 里：导入一份 20–40 MB 的库、以及将来跨年聚合，
 * 放在主线程会让页面在点击后卡住几百毫秒到几秒。
 *
 * 为什么不落 OPFS：OPFS 的两种 VFS 都有额外代价（`opfs` 要 COOP/COEP 响应头，
 * `opfs-sahpool` 同一 origin 只能有一个标签页持有）。M1 只需要"读一份快照"，
 * 直接放进 wasm 内存文件系统最简单、也没有跨标签页锁。
 * 数据量涨到 100 MB 以上时再换成 OPFS，届时只需替换本文件。
 */

const DB_PATH = "/daytrail.db";

/**
 * Worker 全局作用域的最小接口。
 *
 * 不直接引用 `DedicatedWorkerGlobalScope`：那需要把 tsconfig 的 lib 换成 webworker，
 * 会和主线程用的 DOM lib 冲突。这里只用到两个方法，声明形状比换 lib 划算。
 */
interface WorkerScope {
  addEventListener(type: "message", listener: (event: MessageEvent<WorkerRequest>) => void): void;
  postMessage(message: WorkerResponse): void;
}

const workerScope = self as unknown as WorkerScope;

let sqlite3: Sqlite3Static | null = null;
let db: Database | null = null;

/** 初始化 wasm 运行时。wasm 文件按 URL 定位，打包后由 Vite 负责发到正确位置。 */
async function ensureRuntime(): Promise<Sqlite3Static> {
  if (sqlite3) return sqlite3;
  const init = initSqlite as unknown as (arg?: {
    locateFile?: (path: string) => string;
  }) => Promise<Sqlite3Static>;
  sqlite3 = await init({ locateFile: () => wasmUrl });
  return sqlite3;
}

function openFromBytes(bytes: Uint8Array): void {
  const runtime = sqlite3;
  if (!runtime) throw new Error("SQLite 运行时尚未初始化");

  // 先关掉旧句柄：create_file 会覆盖同名文件，开着句柄覆盖结果未定义。
  if (db) {
    db.close();
    db = null;
  }

  runtime.capi.sqlite3_js_posix_create_file(DB_PATH, bytes, bytes.length);
  db = new runtime.oo1.DB(DB_PATH, "r");
}

/** 把 sqlite3-wasm 适配成 repository 认识的执行器。 */function driver(): SqlDriver {
  const handle = db;
  if (!handle) throw new Error("还没有打开任何备份");

  return {
    all: (sql: string, params?: readonly SqlValue[]) =>
      handle.selectObjects(sql, params ? [...params] : undefined) as Record<string, unknown>[],
    one: (sql: string, params?: readonly SqlValue[]) => {
      const rows = handle.selectObjects(sql, params ? [...params] : undefined) as Record<
        string,
        unknown
      >[];
      return rows.length > 0 ? rows[0]! : null;
    },
  };
}

async function handleRequest(request: WorkerRequest): Promise<unknown> {
  await ensureRuntime();

  switch (request.type) {
    case "open": {
      openFromBytes(new Uint8Array(request.bytes));
      const current = driver();
      const userVersion = readUserVersion(current);
      const dayRow = current.one("SELECT COUNT(*) AS n FROM track_day");
      const placeRow = current.one("SELECT COUNT(*) AS n FROM place WHERE suppressed = 0");
      const bounds = dataBounds(current);
      const result: OpenResult = {
        userVersion,
        dayCount: Number(dayRow?.["n"] ?? 0),
        placeCount: Number(placeRow?.["n"] ?? 0),
        firstDay: bounds.first,
        lastDay: bounds.last,
      };
      return result;
    }
    case "days":
      return listDays(driver());
    case "day":
      return loadDay(driver(), request.dayKey);
    case "places":
      return listPlaces(driver());
    case "analytics": {
      const current = driver();
      const range: Range = { from: request.from, to: request.to };
      const bundle = loadRange(current, range);
      const places = listPlaces(current);

      const distanceByDay = new Map(bundle.days.map((day) => [day.dateKey, day.distanceMeters]));
      const tracks: DayTrack[] = [];
      const playback: PlaybackDay[] = [];
      const density: GeoPoint[] = [];

      for (const [dayKey, points] of bundle.pointsByDay) {
        if (points.length === 0) continue;
        const stays = bundle.staysByDay.get(dayKey) ?? [];

        // 画线走 app 同一条管线；单日顶点太多时抽稀，只影响观感
        const segments = displaySegments(points, stays)
          .filter((part) => part.length >= 2)
          .map((part) => decimate(part, 260));

        tracks.push({
          dayKey,
          segments,
          stays: stays.map((stay) => ({ point: stay.point, radiusMeters: stay.radiusMeters })),
          distanceMeters: distanceByDay.get(dayKey) ?? 0,
        });

        // 热区另用一份：精度筛过、但不做停留吸附。
        // 吸附会把一段 9 小时的停留压成一个点，"待了多久"就丢了。
        const precise = points.filter((sample) => sample.accuracyMeters <= MAX_LINE_ACCURACY_METERS);
        const usable = precise.length >= 2 ? precise : points;

        for (const sample of usable) density.push(sample.point);

        // 回放：精度筛 + **停留吸附**。
        //
        // 不吸附的话，人在家/公司时原始点仍在原地漂（实测 40–80 米），
        // 回放跟随的镜头就会被这些漂移带着一直晃 —— 看起来就是"地图乱飘"。
        // 吸附只改坐标、保留时间戳，所以播放节奏不受影响，和人在地图上看到的
        // 那条线也一致（单日地图同样是按停留锚点吸附的）。
        const samples: PlaybackSample[] = usable.map((sample) => {
          const stay = stays.find(
            (candidate) =>
              sample.timestampMs >= candidate.startMs && sample.timestampMs <= candidate.endMs,
          );
          const point = stay ? stay.point : sample.point;
          return [sample.timestampMs, point.latitude, point.longitude];
        });
        if (samples.length >= 2) playback.push({ dayKey, samples });
      }

      const flat = [...bundle.pointsByDay.values()].flat();

      const visits: PlaceVisit[] = [];
      for (const [dayKey, stays] of bundle.staysByDay) {
        for (const stay of stays) {
          if (stay.placeId === null) continue;
          visits.push({
            placeId: stay.placeId,
            dayKey,
            startMs: stay.startMs,
            endMs: stay.endMs,
          });
        }
      }
      visits.sort((left, right) => right.startMs - left.startMs);

      const payload: AnalyticsPayload = {
        range,
        bounds: dataBounds(current),
        days: bundle.days,
        totals: totalsOf(bundle.days, bundle.gaps, range),
        heat: buildHeatCells(decimate(density, 60_000), HEAT_CELL_METERS),
        hours: hourBuckets(flat),
        weekdays: weekdayBuckets(flat),
        matrix: hourWeekdayMatrix(flat),
        places: placeStats([...bundle.staysByDay.values()].flat(), places),
        visits,
        tracks,
        playback,
      };
      return payload;
    }
    // 兜底：类型上不应该出现，真出现了要报错而不是静默返回 undefined
    default: {
      const exhaustive: never = request;
      throw new Error(`未知请求：${JSON.stringify(exhaustive)}`);
    }
  }
}

self.addEventListener("message", (event: MessageEvent<WorkerRequest>) => {
  const request = event.data;
  void handleRequest(request)
    .then((data) => {
      const response: WorkerResponse = { id: request.id, ok: true, data };
      workerScope.postMessage(response);
    })
    .catch((error: unknown) => {
      const response: WorkerResponse = {
        id: request.id,
        ok: false,
        error: error instanceof Error ? error.message : String(error),
      };
      workerScope.postMessage(response);
    });
});
