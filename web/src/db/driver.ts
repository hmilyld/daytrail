/**
 * SQL 执行器的最小接口。
 *
 * 为什么抽一层：真实实现在 Worker 里跑 sqlite3-wasm，而 Node 端的单测跑
 * `node:sqlite`。同一份 SQL 在两边都跑一遍，才能保证 web 的查询和
 * Android 端看到的是同一批行 —— 这是最容易悄悄错位的地方。
 */
export type SqlValue = string | number | bigint | null | Uint8Array;

export interface SqlDriver {
  all(sql: string, params?: readonly SqlValue[]): Record<string, unknown>[];
  one(sql: string, params?: readonly SqlValue[]): Record<string, unknown> | null;
}
