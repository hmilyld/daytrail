import type { DaySummary, Place } from "../domain/types";
import type { DayBundle } from "./repository";
import type { OpenResult, RequestPayload, WorkerRequest, WorkerResponse } from "./protocol";
import type { AnalyticsPayload } from "./protocol";

type Pending = {
  resolve: (value: unknown) => void;
  reject: (error: Error) => void;
};

/**
 * Worker 的 Promise 封装。
 *
 * 页面只依赖这个类，不直接碰 message：这样"换实现"（比如以后改成 OPFS
 * 或者改成分块查询）不会扩散到 UI。
 */
export class DatabaseClient {
  private readonly worker: Worker;
  private nextId = 1;
  private readonly pending = new Map<number, Pending>();

  constructor() {
    this.worker = new Worker(new URL("./worker.ts", import.meta.url), { type: "module" });
    this.worker.addEventListener("message", (event: MessageEvent<WorkerResponse>) => {
      this.settle(event.data);
    });
    this.worker.addEventListener("error", (event) => {
      this.failAll(new Error(event.message || "数据库线程异常退出"));
    });
  }

  /**
   * 打开一份备份。
   *
   * `bytes` 会被**转移**（transferable）到 Worker，调用后原数组失效。
   * 需要在主线程继续用这份字节（例如算 SHA-256）时，必须先算完。
   */
  open(bytes: Uint8Array): Promise<OpenResult> {
    const buffer = (
      bytes.byteOffset === 0 && bytes.byteLength === bytes.buffer.byteLength
        ? bytes.buffer
        : bytes.slice().buffer
    ) as ArrayBuffer;
    return this.send<OpenResult>({ type: "open", bytes: buffer }, [buffer]);
  }

  days(): Promise<DaySummary[]> {
    return this.send<DaySummary[]>({ type: "days" });
  }

  day(dayKey: string): Promise<DayBundle> {
    return this.send<DayBundle>({ type: "day", dayKey });
  }

  places(): Promise<Place[]> {
    return this.send<Place[]>({ type: "places" });
  }

  /** 一次取回整个范围的分析结果（汇总、热区、时段分布、地点排行、折线）。 */
  analytics(from: string, to: string): Promise<AnalyticsPayload> {
    return this.send<AnalyticsPayload>({ type: "analytics", from, to });
  }

  /**
   * 发一条请求并等对应 id 的响应。
   *
   * `T` 由调用方声明：协议只有四个成员，逐个写清返回类型比引入一套
   * 映射类型更好读；映射错了会立刻在调用处炸出来。
   */
  private send<T>(payload: RequestPayload, transfer: Transferable[] = []): Promise<T> {
    const id = this.nextId;
    this.nextId += 1;

    return new Promise<T>((resolve, reject) => {
      this.pending.set(id, {
        resolve: resolve as (value: unknown) => void,
        reject,
      });
      this.worker.postMessage({ ...payload, id } as WorkerRequest, transfer);
    });
  }

  private settle(response: WorkerResponse): void {
    const entry = this.pending.get(response.id);
    if (!entry) return;
    this.pending.delete(response.id);

    if (response.ok) {
      entry.resolve(response.data);
    } else {
      entry.reject(new Error(response.error));
    }
  }

  private failAll(error: Error): void {
    for (const entry of this.pending.values()) entry.reject(error);
    this.pending.clear();
  }
}
