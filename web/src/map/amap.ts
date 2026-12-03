/**
 * 高德地图 JS API 2.0 的加载与配置。
 *
 * **这是整个 web 端唯一会对外发起请求的地方。** 一旦启用，浏览器会去取
 * 高德的脚本和瓦片，视口位置也就交给了高德；所以它必须是可选的，
 * 默认关闭（无底图画布），由用户自己填 Key 打开。
 *
 * 坐标不用转换：高德底图就是 GCJ-02，和 Room 库内一致。
 */

const KEY_STORAGE = "daytrail.amap.key";
const SECURITY_STORAGE = "daytrail.amap.security";

export interface AmapConfig {
  readonly key: string;
  /** JS API 2.0 的安全密钥；Key 没配这个时可以不填。 */
  readonly securityCode: string;
}

export interface AmapMapInstance {
  add(overlays: unknown[]): void;
  remove(overlays: unknown[]): void;
  setFitView(overlays?: unknown[], immediately?: boolean, avoid?: number[]): void;
  setMapStyle(style: string): void;
  /** immediately 缺省为 false，会走过渡动画；跟随时必须传 true。 */
  setCenter(position: number[], immediately?: boolean): void;
  setZoom(zoom: number, immediately?: boolean): void;
  zoomIn(): void;
  zoomOut(): void;
  /** 经纬度 → 地图容器像素坐标（原点为容器左上角）。 */
  lngLatToContainer(position: number[]): { x: number; y: number };
  /** 地图容器像素坐标 → 经纬度。 */
  containerToLngLat(pixel: number[]): { lng: number; lat: number };
  on?(event: string, handler: () => void): void;
  destroy(): void;
}

export interface AmapPolyline {
  setPath(path: number[][]): void;
}

export interface AmapMarker {
  setPosition(position: number[]): void;
}

export interface AmapNamespace {
  Map: new (container: HTMLElement, options: Record<string, unknown>) => AmapMapInstance;
  Polyline: new (options: Record<string, unknown>) => AmapPolyline;
  Circle: new (options: Record<string, unknown>) => unknown;
  Marker: new (options: Record<string, unknown>) => AmapMarker;
}

type AmapWindow = Window & {
  AMap?: AmapNamespace;
  _AMapSecurityConfig?: { securityJsCode?: string };
};

export function readAmapConfig(): AmapConfig | null {
  try {
    const key = localStorage.getItem(KEY_STORAGE);
    if (!key) return null;
    return { key, securityCode: localStorage.getItem(SECURITY_STORAGE) ?? "" };
  } catch {
    return null;
  }
}

export function saveAmapConfig(config: AmapConfig): void {
  localStorage.setItem(KEY_STORAGE, config.key.trim());
  localStorage.setItem(SECURITY_STORAGE, config.securityCode.trim());
}

export function clearAmapConfig(): void {
  localStorage.removeItem(KEY_STORAGE);
  localStorage.removeItem(SECURITY_STORAGE);
}

let cache: { key: string; promise: Promise<AmapNamespace> } | null = null;
/** 当前 SDK 是用哪个 Key 加载的。Key 变了必须重新拉脚本，否则改动永远不生效。 */
let loadedKey: string | null = null;

/**
 * 加载脚本并把 `AMap` 命名空间交出来。
 *
 * 同一个 Key 只加载一次（切换视图/来回切日期都会调用它）。
 * 安全密钥必须在脚本执行前挂到 window 上，顺序错了会拿到"缺少安全密钥"的错误。
 *
 * **换 Key 时必须把旧 SDK 丢掉**：Key 是写进脚本 URL 的，SDK 加载后自己持有它。
 * 只换缓存不重载脚本的话，用户改完 Key 保存，地图仍然用旧 Key 请求瓦片 ——
 * 表现为"改了没反应，只有刷新页面才好"，而这正是错误提示里"修改 Key"按钮的用途。
 */
export function loadAmap(config: AmapConfig): Promise<AmapNamespace> {
  if (cache && cache.key === config.key) return cache.promise;

  const scope = window as AmapWindow;
  if (loadedKey !== null && loadedKey !== config.key) {
    document.querySelectorAll("script[data-daytrail-amap]").forEach((node) => node.remove());
    delete scope.AMap;
    cache = null;
  }

  const promise = new Promise<AmapNamespace>((resolve, reject) => {
    if (config.securityCode) {
      scope._AMapSecurityConfig = { securityJsCode: config.securityCode };
    }

    const existing = scope.AMap;
    if (existing) {
      loadedKey = config.key;
      resolve(existing);
      return;
    }

    document.querySelectorAll("script[data-daytrail-amap]").forEach((node) => node.remove());

    const script = document.createElement("script");
    script.src = `https://webapi.amap.com/maps?v=2.0&key=${encodeURIComponent(config.key)}`;
    script.async = true;
    script.dataset.daytrailAmap = "1";

    const timer = window.setTimeout(() => {
      reject(new Error("高德地图加载超时（15 秒）。检查网络，或 Key 的域名白名单。"));
    }, 15_000);

    script.onload = () => {
      window.clearTimeout(timer);
      const namespace = (window as AmapWindow).AMap;
      if (namespace) {
        loadedKey = config.key;
        resolve(namespace);
      } else {
        reject(new Error("高德脚本已加载，但没有拿到 AMap 对象。多半是 Key 或安全密钥不对。"));
      }
    };

    script.onerror = () => {
      window.clearTimeout(timer);
      reject(new Error("高德地图脚本加载失败。检查网络、Key 是否有效、域名是否在白名单里。"));
    };

    document.head.appendChild(script);
  });

  cache = { key: config.key, promise };
  // 失败不缓存，改完 Key 重试时还能重新加载
  promise.catch(() => {
    if (cache?.key === config.key) cache = null;
  });

  return promise;
}

export function prefersDarkMap(): boolean {
  return window.matchMedia?.("(prefers-color-scheme: dark)").matches ?? false;
}
