import { useCallback, useEffect, useRef } from "react";
import { HEAT_CELL_METERS, type HeatCell } from "../domain/analytics";
import type { GeoPoint } from "../domain/types";
import { buildProjection, niceScaleBar, parseHexColor, type Projection } from "./projection";
import { IconFit, IconMinus, IconPlus } from "./icons";

interface LabelledPlace {
  readonly point: GeoPoint;
  readonly label: string | null;
}

interface Props {
  readonly cells: readonly HeatCell[];
  readonly track?: readonly GeoPoint[][];
  readonly showTrack?: boolean;
  readonly height?: number;
  readonly caption: string;
  /** 标在地图上的地点（家/公司…），没有标注的话一团深浅根本认不出是哪儿。 */
  readonly places?: readonly LabelledPlace[];
  /** 是否可缩放/拖拽。总览里的小图关掉，避免和页面滚动打架。 */
  readonly interactive?: boolean;
  /** 圈出某个地点的归并半径（地点页用）。 */
  readonly highlight?: { readonly point: GeoPoint; readonly radiusMeters: number } | null;
  /** 撑满父容器的高度（总览里和右侧两张图对齐用）。 */
  readonly fill?: boolean;
}

interface View {
  scale: number;
  tx: number;
  ty: number;
}

const MIN_SCALE = 1;
const MAX_SCALE = 40;

/**
 * 密度画布。
 *
 * 三件事决定了它是不是"能看"：
 * 1. **能缩放**：不缩放的话，一条通勤走廊就是一坨方块，看不出家在哪、公司在哪；
 * 2. **有地名**：颜色只表达"待了多久"，没有标注就没有语义；
 * 3. **有比例尺**：放大之后必须知道一段像素是多少米。
 *
 * 用 canvas 是因为跨月之后格子数上千，SVG 每帧重建上千个节点会明显发涩。
 */
export function HeatCanvas({
  cells,
  track = [],
  showTrack = false,
  height = 360,
  caption,
  places = [],
  interactive = true,
  highlight = null,
  fill = false,
}: Props) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const viewRef = useRef<View>({ scale: 1, tx: 0, ty: 0 });
  const drawRef = useRef<() => void>(() => undefined);
  const frameRef = useRef(0);

  const schedule = useCallback(() => {
    cancelAnimationFrame(frameRef.current);
    frameRef.current = requestAnimationFrame(() => drawRef.current());
  }, []);

  const zoomBy = useCallback(
    (factor: number) => {
      const canvas = canvasRef.current;
      if (!canvas) return;
      const view = viewRef.current;
      const cx = canvas.clientWidth / 2;
      const cy = (canvas.clientHeight || height) / 2;
      const next = Math.min(Math.max(view.scale * factor, MIN_SCALE), MAX_SCALE);
      const ratio = next / view.scale;
      viewRef.current = {
        scale: next,
        tx: cx - (cx - view.tx) * ratio,
        ty: cy - (cy - view.ty) * ratio,
      };
      schedule();
    },
    [height, schedule],
  );

  const reset = useCallback(() => {
    viewRef.current = { scale: 1, tx: 0, ty: 0 };
    schedule();
  }, [schedule]);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;

    const draw = (): void => {
      const cssWidth = Math.max(canvas.clientWidth, 1);
      // 撑满模式下高度由父容器决定，不能再用传入的像素值
      const cssHeight = Math.max(canvas.clientHeight || height, 1);
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      canvas.width = Math.round(cssWidth * dpr);
      canvas.height = Math.round(cssHeight * dpr);

      const context = canvas.getContext("2d");
      if (!context) return;
      context.setTransform(dpr, 0, 0, dpr, 0, 0);
      context.clearRect(0, 0, cssWidth, cssHeight);

      const bounds: GeoPoint[] = [...cells];
      for (const part of track) bounds.push(...part);
      for (const place of places) bounds.push(place.point);

      const base: Projection | null = buildProjection(bounds, {
        width: cssWidth,
        height: cssHeight,
        padding: 22,
      });
      if (!base) return;

      const { scale, tx, ty } = viewRef.current;
      const project = (point: GeoPoint): { x: number; y: number } => {
        const projected = base.project(point);
        return { x: projected.x * scale + tx, y: projected.y * scale + ty };
      };

      const style = getComputedStyle(canvas);
      const accent = parseHexColor(style.getPropertyValue("--accent") || "#2f6bff");
      const accentRgb = `${accent[0]},${accent[1]},${accent[2]}`;

      if (cells.length > 0) {
        const maxCount = cells[0]!.count;
        const logMax = Math.log1p(maxCount);
        const size = Math.max(3, Math.min((HEAT_CELL_METERS / base.metersPerPixel) * scale, 64));
        // 半径略大于格子间距，让相邻格子叠成连续的一条带；
        // 方块或"刚好相切"的圆在低密度时看起来是一串断点，完全不像"热"。
        const radius = size * 1.3;

        for (let index = cells.length - 1; index >= 0; index -= 1) {
          const cell = cells[index]!;
          const { x, y } = project(cell);
          if (x < -size || y < -size || x > cssWidth + size || y > cssHeight + size) continue;
          const intensity = Math.log1p(cell.count) / logMax;
          const alpha = 0.09 + 0.5 * intensity;
          context.fillStyle = `rgba(${accentRgb},${alpha.toFixed(3)})`;
          context.beginPath();
          context.arc(x, y, radius, 0, Math.PI * 2);
          context.fill();
        }
      }

      if (showTrack && track.length > 0) {
        context.strokeStyle = `rgba(${accentRgb},0.45)`;
        context.lineWidth = 1;
        context.lineJoin = "round";
        context.lineCap = "round";
        for (const part of track) {
          if (part.length < 2) continue;
          context.beginPath();
          part.forEach((point, index) => {
            const { x, y } = project(point);
            if (index === 0) context.moveTo(x, y);
            else context.lineTo(x, y);
          });
          context.stroke();
        }
      }

      if (places.length > 0) {
        context.font = "11px -apple-system, 'Segoe UI', 'PingFang SC', sans-serif";
        context.textBaseline = "middle";
        const textColor = style.getPropertyValue("--text").trim() || "#101828";
        const halo = style.getPropertyValue("--surface").trim() || "#ffffff";

        for (const place of places) {
          const { x, y } = project(place.point);
          if (x < -40 || y < -20 || x > cssWidth + 40 || y > cssHeight + 20) continue;

          context.beginPath();
          context.arc(x, y, 3.5, 0, Math.PI * 2);
          context.fillStyle = accentRgb ? `rgba(${accentRgb},0.95)` : "#2f6bff";
          context.fill();
          context.lineWidth = 1.5;
          context.strokeStyle = halo;
          context.stroke();

          if (place.label) {
            context.lineWidth = 3;
            context.strokeStyle = halo;
            context.strokeText(place.label, x + 7, y);
            context.fillStyle = textColor;
            context.fillText(place.label, x + 7, y);
          }
        }
      }

      if (highlight) {
        const { x, y } = project(highlight.point);
        const radius = Math.max(7, Math.min((highlight.radiusMeters / base.metersPerPixel) * scale, 120));
        context.setLineDash([4, 4]);
        context.lineWidth = 1.5;
        context.strokeStyle = `rgba(${accentRgb},0.85)`;
        context.beginPath();
        context.arc(x, y, radius, 0, Math.PI * 2);
        context.stroke();
        context.setLineDash([]);
      }

      // 比例尺：放大之后必须能读出"这一段是多少米"
      const metersPerCssPixel = base.metersPerPixel / scale;
      const bar = niceScaleBar(metersPerCssPixel);
      if (bar) {
        const x = 14;
        const y = cssHeight - 16;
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

    drawRef.current = draw;
    schedule();

    const observer = new ResizeObserver(schedule);
    observer.observe(canvas);

    // ── 交互：滚轮缩放、拖动平移、双击复位 ────────────────────────────
    const onWheel = (event: WheelEvent): void => {
      event.preventDefault();
      const rect = canvas.getBoundingClientRect();
      const cx = event.clientX - rect.left;
      const cy = event.clientY - rect.top;
      const view = viewRef.current;
      const factor = Math.exp(-event.deltaY * 0.0015);
      const next = Math.min(Math.max(view.scale * factor, MIN_SCALE), MAX_SCALE);
      const ratio = next / view.scale;
      viewRef.current = {
        scale: next,
        tx: cx - (cx - view.tx) * ratio,
        ty: cy - (cy - view.ty) * ratio,
      };
      schedule();
    };

    let dragging = false;
    let originX = 0;
    let originY = 0;
    let startTx = 0;
    let startTy = 0;

    const onPointerDown = (event: PointerEvent): void => {
      if (event.button !== 0) return;
      dragging = true;
      originX = event.clientX;
      originY = event.clientY;
      startTx = viewRef.current.tx;
      startTy = viewRef.current.ty;
      canvas.setPointerCapture(event.pointerId);
      canvas.style.cursor = "grabbing";
    };

    const onPointerMove = (event: PointerEvent): void => {
      if (!dragging) return;
      viewRef.current = {
        ...viewRef.current,
        tx: startTx + (event.clientX - originX),
        ty: startTy + (event.clientY - originY),
      };
      schedule();
    };

    const onPointerUp = (event: PointerEvent): void => {
      dragging = false;
      if (canvas.hasPointerCapture(event.pointerId)) canvas.releasePointerCapture(event.pointerId);
      canvas.style.cursor = "grab";
    };

    const onDoubleClick = (): void => {
      viewRef.current = { scale: 1, tx: 0, ty: 0 };
      schedule();
    };

    if (interactive) {
      canvas.addEventListener("wheel", onWheel, { passive: false });
      canvas.addEventListener("pointerdown", onPointerDown);
      canvas.addEventListener("pointermove", onPointerMove);
      canvas.addEventListener("pointerup", onPointerUp);
      canvas.addEventListener("pointercancel", onPointerUp);
      canvas.addEventListener("dblclick", onDoubleClick);
      canvas.style.cursor = "grab";
    }

    return () => {
      observer.disconnect();
      cancelAnimationFrame(frameRef.current);
      if (interactive) {
        canvas.removeEventListener("wheel", onWheel);
        canvas.removeEventListener("pointerdown", onPointerDown);
        canvas.removeEventListener("pointermove", onPointerMove);
        canvas.removeEventListener("pointerup", onPointerUp);
        canvas.removeEventListener("pointercancel", onPointerUp);
        canvas.removeEventListener("dblclick", onDoubleClick);
      }
    };
  }, [cells, track, showTrack, height, places, schedule, interactive, highlight]);

  // 换数据（换区间）时回到全图，否则会停在上一个区间的缩放位置
  useEffect(() => {
    viewRef.current = { scale: 1, tx: 0, ty: 0 };
    schedule();
  }, [cells, schedule]);

  return (
    <div className={`heatwrap${fill ? " heatwrap-fill" : ""}`}>
      <canvas
        ref={canvasRef}
        className="heatcanvas"
        style={fill ? { height: "100%" } : { height }}
        role="img"
        aria-label={caption}
      />

      <div className="canvas-tools">
        {interactive ? (
          <>
            <button type="button" className="icon-btn" onClick={() => zoomBy(1.6)} title="放大" aria-label="放大">
              <IconPlus size={14} />
            </button>
            <button type="button" className="icon-btn" onClick={() => zoomBy(1 / 1.6)} title="缩小" aria-label="缩小">
              <IconMinus size={14} />
            </button>
            <button type="button" className="icon-btn" onClick={reset} title="回到全图" aria-label="回到全图">
              <IconFit size={14} />
            </button>
          </>
        ) : null}
      </div>
    </div>
  );
}

/** 比例尺已经在 projection 里统一实现，两处图表共用同一套整数刻度。 */
