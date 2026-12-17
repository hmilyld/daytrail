import { useEffect, useRef, useState } from "react";
import type { GeoPoint } from "../domain/types";
import { loadAmap, prefersDarkMap, type AmapConfig, type AmapMapInstance } from "../map/amap";
import { NO_HISTORY, NO_STAYS, TraceMap, type MapStay } from "./TraceMap";
import { IconLayers, IconMinus, IconPlus, IconSliders } from "./icons";

interface Props {
  readonly segments: readonly GeoPoint[][];
  readonly stays?: readonly MapStay[];
  readonly history?: readonly GeoPoint[][];
  readonly height?: number;
  readonly config: AmapConfig | null;
  readonly caption: string;
  readonly onOpenSettings: () => void;
  /** 多天视图关掉起终点标记：几十天的"起点"叠在一起会被误读成一个地方。 */
  readonly showEndpoints?: boolean;
  /** 撑满父容器的高度（总览里要跟着卡片长）。 */
  readonly fill?: boolean;
}

type Status = "idle" | "loading" | "ready" | "error";

function readColor(name: string, fallback: string): string {
  const value = getComputedStyle(document.documentElement).getPropertyValue(name).trim();
  return value || fallback;
}

/**
 * 轨迹地图：有 Key 就用高德底图，没有就用无底图画布。
 *
 * 高德是唯一会对外发请求的地方，所以默认关闭 —— 用户填了 Key 才启用。
 * 加载失败（网络、Key 白名单、安全密钥）不阻塞页面：退回画布并把
 * 真实原因显示出来，不要让用户对着一张空白地图猜。
 */
export function TrackMap({
  segments,
  stays = NO_STAYS,
  history = NO_HISTORY,
  height = 440,
  config,
  caption,
  onOpenSettings,
  showEndpoints = true,
  fill = false,
}: Props) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<AmapMapInstance | null>(null);
  const overlaysRef = useRef<unknown[]>([]);

  const [status, setStatus] = useState<Status>(config ? "loading" : "idle");
  const [message, setMessage] = useState<string | null>(null);

  // ── 建图 ────────────────────────────────────────────────────────────
  useEffect(() => {
    if (!config) {
      setStatus("idle");
      return;
    }

    let cancelled = false;
    setStatus("loading");
    setMessage(null);

    loadAmap(config)
      .then((namespace) => {
        if (cancelled || !containerRef.current) return;
        const map = new namespace.Map(containerRef.current, {
          zoom: 13,
          center: [121.4737, 31.2304],
          zoomEnable: true,
          dragEnable: true,
          jogEnable: true,
          viewMode: "2D",
          mapStyle: prefersDarkMap() ? "amap://styles/dark" : "amap://styles/normal",
        });
        mapRef.current = map;

        // 底图刚建好时可能还没完成尺寸计算，此时 setFitView 会被丢掉。
        // "complete" 之后再 fit 一次，保证打开就是轨迹范围，而不是世界地图。
        map.on?.("complete", () => {
          if (overlaysRef.current.length > 0) {
            map.setFitView(overlaysRef.current, true, [56, 56, 56, 56]);
          }
        });

        setStatus("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setStatus("error");
        setMessage(cause instanceof Error ? cause.message : String(cause));
      });

    return () => {
      cancelled = true;
      mapRef.current?.destroy();
      mapRef.current = null;
      overlaysRef.current = [];
    };
  }, [config]);

  // ── 换数据时重画覆盖物 ──────────────────────────────────────────────
  useEffect(() => {
    const map = mapRef.current;
    if (!map || !config || status !== "ready") return;

    let cancelled = false;
    void loadAmap(config).then((namespace) => {
      if (cancelled || mapRef.current !== map) return;

      map.remove(overlaysRef.current);
      const overlays: unknown[] = [];

      const accent = readColor("--accent", "#264e40");
      const startColor = readColor("--start", "#b4482b");
      const amber = readColor("--amber", "#8c5e1b");

      for (const part of history) {
        if (part.length < 2) continue;
        overlays.push(
          new namespace.Polyline({
            path: part.map((point) => [point.longitude, point.latitude]),
            strokeColor: accent,
            strokeOpacity: 0.16,
            strokeWeight: 2,
            lineJoin: "round",
            lineCap: "round",
            bubble: false,
          }),
        );
      }

      for (const part of segments) {
        if (part.length < 2) continue;
        overlays.push(
          new namespace.Polyline({
            path: part.map((point) => [point.longitude, point.latitude]),
            strokeColor: accent,
            // 多天视图靠叠加出深度：单条不透明只会看到"一条线"
            strokeOpacity: segments.length > 6 ? 0.42 : 0.92,
            strokeWeight: 5,
            lineJoin: "round",
            lineCap: "round",
            bubble: false,
          }),
        );
      }

      for (const stay of stays) {
        overlays.push(
          new namespace.Circle({
            center: [stay.point.longitude, stay.point.latitude],
            radius: Math.max(stay.radiusMeters, 30),
            strokeColor: amber,
            strokeOpacity: 0.7,
            strokeWeight: 1.5,
            fillColor: amber,
            fillOpacity: 0.12,
            bubble: false,
          }),
        );
      }

      const first = segments[0]?.[0];
      const lastPart = segments[segments.length - 1];
      const last = lastPart ? lastPart[lastPart.length - 1] : undefined;

      if (showEndpoints && first) {
        overlays.push(
          new namespace.Marker({
            position: [first.longitude, first.latitude],
            anchor: "center",
            content: `<div class="amap-dot amap-dot--start" style="--dot:${startColor}"></div>`,
          }),
        );
      }
      if (showEndpoints && last) {
        overlays.push(
          new namespace.Marker({
            position: [last.longitude, last.latitude],
            anchor: "center",
            content: `<div class="amap-dot amap-dot--end" style="--dot:${accent}"></div>`,
          }),
        );
      }

      if (overlays.length > 0) {
        map.add(overlays);
        // 有背景轨迹时把整套都装进视野，播放时画面就不会每天大幅缩放
        map.setFitView(overlays, true, [56, 56, 56, 56]);
      }
      overlaysRef.current = overlays;
    });

    return () => {
      cancelled = true;
    };
  }, [segments, stays, history, config, status, showEndpoints]);

  return (
    <div className="trackmap" style={fill ? { height: "100%" } : { height }}>
      {/*
        容器必须**一直有布局尺寸**：在 display:none 里初始化 AMap 会拿到 0×0，
        地图就永远停在"整个地球"的缩放级别，setFitView 也救不回来。
        所以未就绪时只把透明度降为 0，用画布盖在上面。
      */}
      <div
        ref={containerRef}
        className="trackmap-amap"
        style={{
          height: fill ? "100%" : height,
          opacity: status === "ready" ? 1 : 0,
          pointerEvents: status === "ready" ? "auto" : "none",
        }}
      />

      {status !== "ready" ? (
        <div className="trackmap-fallback">
          <TraceMap
            segments={segments}
            stays={stays}
            history={history}
            description={caption}
            showEndpoints={showEndpoints}
          />
        </div>
      ) : null}

      {status === "loading" ? (
        <div className="map-overlay-chip">
          <i className="spinner" />
          正在加载高德底图…
        </div>
      ) : null}

      {status === "error" ? (
        <div className="map-error">
          <div>
            <b>高德底图没有加载成功</b>
            <p>{message}</p>
          </div>
          <button type="button" className="btn" onClick={onOpenSettings}>
            修改 Key
          </button>
        </div>
      ) : null}

      <div className="map-tools">
        {status === "ready" ? (
          <>
            <button
              type="button"
              className="icon-btn"
              title="放大"
              aria-label="放大"
              onClick={() => mapRef.current?.zoomIn()}
            >
              <IconPlus size={15} />
            </button>
            <button
              type="button"
              className="icon-btn"
              title="缩小"
              aria-label="缩小"
              onClick={() => mapRef.current?.zoomOut()}
            >
              <IconMinus size={15} />
            </button>
          </>
        ) : null}
        <button
          type="button"
          className="icon-btn"
          title={config ? "地图设置" : "启用高德底图"}
          onClick={onOpenSettings}
        >
          {config ? <IconSliders size={15} /> : <IconLayers size={15} />}
        </button>
      </div>

      {/* 底图对读屏不可用：这一句是它的文字版兜底 */}
      {status === "ready" ? <p className="sr-only">{caption}</p> : null}
    </div>
  );
}
