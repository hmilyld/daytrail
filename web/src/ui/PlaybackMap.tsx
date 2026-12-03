import { useEffect, useMemo, useRef, useState } from "react";
import type { PlaybackPosition, Timeline } from "../domain/playback";
import { trailUpTo } from "../domain/playback";
import { pushFollowCenter } from "../domain/follow";
import { decimate } from "../domain/analytics";
import type { GeoPoint } from "../domain/types";
import {
  loadAmap,
  prefersDarkMap,
  type AmapConfig,
  type AmapMapInstance,
  type AmapMarker,
  type AmapPolyline,
} from "../map/amap";
import { boundsOf, niceScaleBar, parseHexColor, projectionFromBounds } from "./projection";
import { IconLayers, IconSliders } from "./icons";

type Status = "idle" | "loading" | "ready" | "error";

interface Props {
  readonly timeline: Timeline;
  readonly position: PlaybackPosition | null;
  readonly height?: number;
  readonly config: AmapConfig | null;
  readonly onOpenSettings: () => void;
  readonly caption: string;
  /** 跟随：地图中心锁在小人身上，像手机上的导航回放。 */
  readonly follow?: boolean;
}

/** 跟随模式下的固定放大倍数（相对"整段装进画布"的基准）。 */
const FOLLOW_SCALE = 14;

/**
 * 跟随的"死亡区"（屏幕像素）。
 *
 * 小人在这块方形区域里走动时镜头不动，走出去才推镜头。
 * 没有它，停留时的 GPS 漂移会被忠实放大成持续位移 —— 人没动，地图一直在飘。
 */
const DEAD_ZONE_PX = 76;

/** 背景折线的点数上限：再密也看不出来，却会按点数线性拖慢每一帧。 */
const BACKGROUND_MAX_POINTS = 6000;
/** 实色尾迹只画最后这么多采样点。 */
const TRAIL_MAX_POINTS = 4000;

/**
 * 回放地图：一个小点沿着轨迹走。
 *
 * 和普通轨迹图的两点区别：
 * - **视野固定**在整段时间的范围上，过程中绝不重新 fit；
 * - **尾迹**只画到当前时刻，断点处断开（缺失段不连直线）。
 *
 * 有高德 Key 就用底图（底图路径 + 尾迹 + 移动点三层覆盖物），
 * 没有就画在无底图画布上 —— 两种模式下小人走的是同一条时间轴。
 */
export function PlaybackMap({
  timeline,
  position,
  height = 520,
  config,
  onOpenSettings,
  caption,
  follow = false,
}: Props) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const containerRef = useRef<HTMLDivElement | null>(null);
  const centerRef = useRef<{ x: number; y: number } | null>(null);
  const positionRef = useRef<PlaybackPosition | null>(null);
  const mapRef = useRef<AmapMapInstance | null>(null);
  const namespaceRef = useRef<Awaited<ReturnType<typeof loadAmap>> | null>(null);
  const baseRef = useRef<AmapPolyline[]>([]);
  const trailRef = useRef<AmapPolyline | null>(null);
  const cursorRef = useRef<AmapMarker | null>(null);
  const lastTrailAt = useRef(0);
  const wasFollowing = useRef(false);

  const [status, setStatus] = useState<Status>(config ? "loading" : "idle");
  const [message, setMessage] = useState<string | null>(null);

  // 跟随开关里要把镜头对到"当前"小人；用 ref 取最新值，
  // 避免把 position 放进 follow 的依赖里让 effect 每帧重跑。
  useEffect(() => {
    positionRef.current = position;
  }, [position]);

  const fullPath = useMemo(
    () => trailUpTo(timeline, timeline.samples.length - 1),
    [timeline],
  );

  /**
   * 每帧只重画这几件事：包围盒（整段算一次）、扫描过的背景折线（抽稀后）、
   * 末尾一截尾迹。一年的数据有上万点，每帧从头描一遍会直接把帧时间吃光。
   */
  const geometry = useMemo(() => {
    const points = fullPath.flat();
    const total = points.length;
    const budget = BACKGROUND_MAX_POINTS;
    const background =
      total <= budget
        ? fullPath
        : fullPath.map((part) =>
            decimate(part, Math.max(8, Math.round((part.length / total) * budget))),
          );
    return { bounds: boundsOf(points), background };
  }, [fullPath]);

  const trailIndex = position?.index ?? -1;
  const trail = useMemo(
    () =>
      trailIndex >= 0
        ? trailUpTo(timeline, trailIndex, Math.max(0, trailIndex - TRAIL_MAX_POINTS))
        : [],
    [timeline, trailIndex],
  );
  /**
   * 只有最后一段的尾巴画实色。
   *
   * 30 天累积下来同一段路会叠一百多遍，全程实色在跟随视角下就是一团线。
   * 近处亮、远处淡，才有"彗星尾巴"的读法 —— 手机回放也是这个处理。
   */
  const recentTrail = useMemo(() => {
    const lastPart = trail[trail.length - 1];
    if (!lastPart || lastPart.length < 2) return [];
    return [lastPart.slice(-260)];
  }, [trail]);

  // ── 高德：建图 ──────────────────────────────────────────────────────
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
        namespaceRef.current = namespace;
        mapRef.current = new namespace.Map(containerRef.current, {
          zoom: 13,
          center: [121.4737, 31.2304],
          zoomEnable: true,
          dragEnable: true,
          viewMode: "2D",
          // 跟随时每帧都 setCenter；开着平移动画会让每次定位互相叠加，镜头追不上小人。
          animateEnable: false,
          mapStyle: prefersDarkMap() ? "amap://styles/dark" : "amap://styles/normal",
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
      namespaceRef.current = null;
      baseRef.current = [];
      trailRef.current = null;
      cursorRef.current = null;
    };
  }, [config]);

  // ── 高德：底图路径（视野只在这里定一次） ────────────────────────────
  useEffect(() => {
    const map = mapRef.current;
    const namespace = namespaceRef.current;
    if (!map || !namespace || status !== "ready") return;

    map.remove(baseRef.current);
    const accent = readColor("--accent", "#2f6bff");

    baseRef.current = fullPath
      .filter((part) => part.length >= 2)
      .map(
        (part) =>
          new namespace.Polyline({
            path: part.map((point) => [point.longitude, point.latitude]),
            strokeColor: accent,
            strokeOpacity: 0.22,
            strokeWeight: 3,
            lineJoin: "round",
            lineCap: "round",
            bubble: false,
          }),
      );

    if (baseRef.current.length > 0) {
      map.add(baseRef.current);
      map.setFitView(baseRef.current, true, [56, 56, 56, 56]);
    }
  }, [fullPath, status]);

  // ── 高德：尾迹 + 小人（每帧更新，但尾迹限流） ──────────────────────
  useEffect(() => {
    const map = mapRef.current;
    const namespace = namespaceRef.current;
    if (!map || !namespace || status !== "ready" || !position) return;

    if (!cursorRef.current) {
      cursorRef.current = new namespace.Marker({
        position: [position.point.longitude, position.point.latitude],
        anchor: "center",
        zIndex: 300,
        content: `<div class="amap-cursor" style="--dot:${readColor("--accent", "#2f6bff")}"></div>`,
      });
      map.add([cursorRef.current]);
    } else {
      cursorRef.current.setPosition([position.point.longitude, position.point.latitude]);
    }

    if (follow) {
      const container = containerRef.current;
      if (container) {
        /**
         * 和画布同一套死区：指针在 76px 内镜头不动；走出后**只推超出部分**，
         * 让指针停在死区边缘，而不是拉回中心 —— 拉回中心在高速段就是
         * "指针往前漂、镜头猛拉回"的抖动。
         *
         * setCenter 默认带过渡动画（immediately=false），每帧调用会互相叠加，
         * 所以第二个参数必须传 true。
         */
        const pointer = map.lngLatToContainer([
          position.point.longitude,
          position.point.latitude,
        ]);
        const center = {
          x: container.clientWidth / 2,
          y: container.clientHeight / 2,
        };
        const next = pushFollowCenter(pointer, center, DEAD_ZONE_PX);
        if (next !== center) {
          const target = map.containerToLngLat([next.x, next.y]);
          map.setCenter([target.lng, target.lat], true);
        }
      }
    }

    const now = performance.now();
    if (now - lastTrailAt.current < 120) return;
    lastTrailAt.current = now;

    const flat = recentTrail[recentTrail.length - 1] ?? [];
    if (!trailRef.current && flat.length >= 2) {
      trailRef.current = new namespace.Polyline({
        path: flat.map((point) => [point.longitude, point.latitude]),
        strokeColor: readColor("--accent", "#2f6bff"),
        strokeOpacity: 0.95,
        strokeWeight: 6,
        lineJoin: "round",
        lineCap: "round",
        bubble: false,
      });
      map.add([trailRef.current]);
    } else if (trailRef.current && flat.length >= 2) {
      trailRef.current.setPath(flat.map((point) => [point.longitude, point.latitude]));
    }
  }, [position, recentTrail, status, follow]);

  // ── 高德：跟随开关只改一次镜头 ──────────────────────────────────────
  useEffect(() => {
    const map = mapRef.current;
    if (!map || status !== "ready") {
      wasFollowing.current = follow;
      return;
    }
    if (follow && !wasFollowing.current) {
      map.setZoom(16, true);
      /**
       * setZoom 围绕当前中心放大。打开跟随时地图通常还停在「整段装进画布」的
       * 低级别，如果不先把镜头对到小人，死区留下的 76px 偏移会被放大
       * 2^(16-当前级别) 倍，小人直接落到屏幕外（暂停时不会再自动纠正）。
       */
      const current = positionRef.current;
      if (current) {
        map.setCenter([current.point.longitude, current.point.latitude], true);
      }
    } else if (!follow && wasFollowing.current && baseRef.current.length > 0) {
      map.setFitView(baseRef.current, true, [56, 56, 56, 56]);
    }
    wasFollowing.current = follow;
  }, [follow, status]);

  // ── 无底图画布 ──────────────────────────────────────────────────────
  useEffect(() => {
    // 高德加载失败时要退回画布，所以这里不能只看 config
    if (config && status !== "error") return;
    const canvas = canvasRef.current;
    if (!canvas) return;

    let frame = 0;
    const draw = (): void => {
      const cssWidth = Math.max(canvas.clientWidth, 1);
      const dpr = Math.min(window.devicePixelRatio || 1, 2);

      // 只在尺寸真的变了才动 width/height：给 canvas 赋 width/height 会**清空并重建
      // 整个后备缓冲**，每帧做一次就是一直在闪 —— 播放时一帧都画不完。
      const targetWidth = Math.round(cssWidth * dpr);
      const targetHeight = Math.round(height * dpr);
      if (canvas.width !== targetWidth || canvas.height !== targetHeight) {
        canvas.width = targetWidth;
        canvas.height = targetHeight;
      }

      const context = canvas.getContext("2d");
      if (!context) return;
      context.setTransform(dpr, 0, 0, dpr, 0, 0);
      context.clearRect(0, 0, cssWidth, height);

      if (!geometry.bounds) return;
      const base = projectionFromBounds(geometry.bounds, {
        width: cssWidth,
        height,
        padding: 26,
      });

      // 跟随模式：把地图锁在小人身上，用固定的放大倍数，而不是每帧重新装下整段
      let scale = 1;
      let tx = 0;
      let ty = 0;
      if (follow && position) {
        const anchor = base.project(position.point);
        scale = FOLLOW_SCALE;
        // 死区 + 只推超出部分，见 domain/follow.ts。
        const center = pushFollowCenter(anchor, centerRef.current, DEAD_ZONE_PX / scale);
        centerRef.current = center;
        tx = cssWidth / 2 - center.x * scale;
        ty = height / 2 - center.y * scale;
      } else {
        centerRef.current = null;
      }
      const projection = {
        project: (point: GeoPoint) => {
          const projected = base.project(point);
          return { x: projected.x * scale + tx, y: projected.y * scale + ty };
        },
        metersPerPixel: base.metersPerPixel / scale,
      };

      const style = getComputedStyle(canvas);
      const accent = parseHexColor(style.getPropertyValue("--accent") || "#2f6bff");
      const accentRgb = `${accent[0]},${accent[1]},${accent[2]}`;

      const strokeParts = (parts: readonly GeoPoint[][], alpha: number, width: number): void => {
        context.strokeStyle = `rgba(${accentRgb},${alpha})`;
        context.lineWidth = width;
        context.lineJoin = "round";
        context.lineCap = "round";
        for (const part of parts) {
          if (part.length < 2) continue;
          context.beginPath();
          part.forEach((point, index) => {
            const projected = projection.project(point);
            if (index === 0) context.moveTo(projected.x, projected.y);
            else context.lineTo(projected.x, projected.y);
          });
          context.stroke();
        }
      };

      strokeParts(geometry.background, 0.12, 1.6);
      strokeParts(trail, 0.34, 2.2);
      strokeParts(recentTrail, 0.95, 3.4);

      if (position) {
        const { x, y } = projection.project(position.point);

        // 光晕
        const glow = context.createRadialGradient(x, y, 0, x, y, 26);
        glow.addColorStop(0, `rgba(${accentRgb},0.22)`);
        glow.addColorStop(1, `rgba(${accentRgb},0)`);
        context.fillStyle = glow;
        context.beginPath();
        context.arc(x, y, 26, 0, Math.PI * 2);
        context.fill();

        // 朝向箭头
        if (position.speedMps > 0.2) {
          const angle = (position.bearing * Math.PI) / 180;
          context.save();
          context.translate(x, y);
          context.rotate(angle);
          context.beginPath();
          context.moveTo(0, -13);
          context.lineTo(6, -4);
          context.lineTo(-6, -4);
          context.closePath();
          context.fillStyle = `rgb(${accentRgb})`;
          context.fill();
          context.restore();
        }

        // 小人本体
        context.beginPath();
        context.arc(x, y, 6, 0, Math.PI * 2);
        context.fillStyle = `rgb(${accentRgb})`;
        context.fill();
        context.lineWidth = 2.5;
        context.strokeStyle = style.getPropertyValue("--surface").trim() || "#fff";
        context.stroke();
      }

      const bar = niceScaleBar(projection.metersPerPixel);
      if (bar) {
        const x = 14;
        const y = height - 16;
        context.strokeStyle = `rgba(${accentRgb},0.55)`;
        context.lineWidth = 2;
        context.beginPath();
        context.moveTo(x, y);
        context.lineTo(x + bar.pixels, y);
        context.moveTo(x, y - 4);
        context.lineTo(x, y + 4);
        context.moveTo(x + bar.pixels, y - 4);
        context.lineTo(x + bar.pixels, y + 4);
        context.stroke();
        context.font = "10px ui-monospace, Menlo, Consolas, monospace";
        context.fillStyle = style.getPropertyValue("--muted").trim() || "#667085";
        context.fillText(`${bar.meters} 米`, x, y - 10);
      }
    };

    cancelAnimationFrame(frame);
    frame = requestAnimationFrame(draw);

    const observer = new ResizeObserver(() => {
      cancelAnimationFrame(frame);
      frame = requestAnimationFrame(draw);
    });
    observer.observe(canvas);

    return () => {
      observer.disconnect();
      cancelAnimationFrame(frame);
    };
  }, [config, status, geometry, trail, recentTrail, position, height, follow]);

  const failed = status === "error";

  return (
    <div
      className="trackmap"
      style={{ height }}
      data-cursor={
        position ? `${position.point.latitude.toFixed(6)},${position.point.longitude.toFixed(6)}` : undefined
      }
      data-progress={position ? String(position.index) : undefined}
    >
      {config ? (
        <div
          ref={containerRef}
          className="trackmap-amap"
          style={{
            height,
            opacity: status === "ready" ? 1 : 0,
            pointerEvents: status === "ready" ? "auto" : "none",
          }}
        />
      ) : null}

      {!config || failed ? (
        <canvas
          ref={canvasRef}
          className="playback-canvas"
          style={{ height }}
          role="img"
          aria-label={caption}
        />
      ) : null}

      {status === "loading" ? (
        <div className="map-overlay-chip">
          <i className="spinner" />
          正在加载高德底图…
        </div>
      ) : null}

      {failed ? (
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

function readColor(name: string, fallback: string): string {
  const value = getComputedStyle(document.documentElement).getPropertyValue(name).trim();
  return value || fallback;
}
