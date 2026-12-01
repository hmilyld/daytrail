import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import type { AnalyticsPayload } from "../../db/protocol";
import { formatClock, formatDistance, dayKeyOf } from "../../domain/dayKeys";
import { buildTimeline, indexAt, positionAt, toKmh } from "../../domain/playback";
import type { AmapConfig } from "../../map/amap";
import { PlaybackMap } from "../PlaybackMap";
import { formatDayKeyShort, formatRangeLabel } from "../labels";
import { IconPause, IconPlay, IconFit, IconFastForward } from "../icons";

interface Props {
  readonly analytics: AnalyticsPayload;
  readonly amapConfig: AmapConfig | null;
  readonly onOpenSettings: () => void;
  /** 把时间范围收窄到某一天（跟随模式下跨多天时用）。 */
  readonly onFocusDay: (dayKey: string) => void;
}

/** 1× 播放整段所需的时间（秒）。倍速在此基础上叠加。 */
const BASE_DURATION_SECONDS = 120;
/** 跟随模式下的速率：1 秒 = 1 分钟轨迹，接近"看着它走"。 */
const FOLLOW_MS_PER_SECOND = 60_000;
/** 停在原地时的快进倍数（相对当前速度）。 */
const STILL_BOOST = 40;
const SPEEDS = [1, 2, 4, 8] as const;

/**
 * 轨迹回放：一个小点沿着时间轴在轨迹上移动。
 *
 * 布局是"地图优先"：地图占满整宽、控件全部收到下面一行。
 * 左右分栏会把地图挤窄，而地图正是这一页唯一要看的东西。
 *
 * "跟随"打开后地图中心锁在小人身上（固定放大倍数），
 * 和手机上的轨迹回放一样 —— 小人永远在中间，路在下面走。
 */
export function TrajectoryView({ analytics, amapConfig, onOpenSettings, onFocusDay }: Props) {
  const [hourFrom, setHourFrom] = useState(0);
  const [hourTo, setHourTo] = useState(24);
  const [speed, setSpeed] = useState<(typeof SPEEDS)[number]>(4);
  const [playing, setPlaying] = useState(false);
  const [follow, setFollow] = useState(false);
  const [skipStills, setSkipStills] = useState(true);
  const [playheadMs, setPlayheadMs] = useState(0);

  const timeline = useMemo(
    () => buildTimeline(analytics.playback, hourFrom, hourTo),
    [analytics.playback, hourFrom, hourTo],
  );

  const hasData = timeline.samples.length >= 2;

  /**
   * 1× 的含义取决于是否跟随。
   *
   * - 浏览（不跟随）：整段 2 分钟播完。30 天也能一眼扫过。
   * - 跟随：1 秒 = 1 分钟轨迹。跟随是"看着它走"，用浏览速度的话
   *   每秒推进 6 小时，小人一天一跳、地图跟着一天一跳 —— 就是"乱跑"。
   */
  const msPerSecond = useMemo(() => {
    if (follow) return FOLLOW_MS_PER_SECOND;
    const span = Math.max(timeline.endMs - timeline.startMs, 60_000);
    return span / BASE_DURATION_SECONDS;
  }, [follow, timeline.startMs, timeline.endMs]);

  const spanHours = Math.max((timeline.endMs - timeline.startMs) / 3_600_000, 0);

  /**
   * 移动时间与静止时间的占比。
   *
   * 一天 13 小时里往往有 11 小时人在公司或家里 —— 不快进的话，
   * "看一天"就是盯着一个不动的点看十分钟。所以静止段按 STILL_BOOST 倍速过。
   */
  const movingMs = useMemo(() => {
    let moving = 0;
    let stationary = 0;
    for (let index = 1; index < timeline.samples.length; index += 1) {
      const elapsed = timeline.samples[index]![0] - timeline.samples[index - 1]![0];
      if (timeline.deadAir[index - 1]) stationary += elapsed;
      else moving += elapsed;
    }
    return { moving, stationary };
  }, [timeline]);

  /** 当前速度下整段要播多久（含快进）。让"时间体验"可预期。 */
  const totalSeconds =
    (movingMs.moving + movingMs.stationary / (skipStills ? STILL_BOOST : 1)) /
    (speed * msPerSecond);

  // 换区间、换时段后回到起点
  useEffect(() => {
    setPlayheadMs(timeline.startMs);
    setPlaying(false);
  }, [timeline]);

  const rafRef = useRef(0);
  useEffect(() => {
    if (!playing || !hasData) return;
    let last = 0;

    const step = (now: number): void => {
      // 第一帧只用来对齐时间基准：rAF 的时间戳可能早于 effect 里取的 now，
      // 直接相减会得到负的 delta，播放头会往回跳（并被 range 钳在下限）。
      if (last === 0) {
        last = now;
        rafRef.current = requestAnimationFrame(step);
        return;
      }
      const delta = Math.max(now - last, 0);
      last = now;
      setPlayheadMs((previous) => {
        const index = indexAt(timeline.samples, previous);
        // 停在原地的段直接快进：否则一天里大半时间都在"看着一个不动的点"
        const boost = skipStills && timeline.deadAir[index] ? STILL_BOOST : 1;
        return Math.min(
          // delta 是毫秒，msPerSecond 是"每真实秒推进多少虚拟毫秒"，所以先除以 1000
          Math.max(previous + (delta / 1000) * speed * msPerSecond * boost, timeline.startMs),
          timeline.endMs,
        );
      });
      rafRef.current = requestAnimationFrame(step);
    };

    rafRef.current = requestAnimationFrame(step);
    return () => cancelAnimationFrame(rafRef.current);
  }, [playing, speed, timeline, hasData, msPerSecond, skipStills]);

  useEffect(() => {
    if (playing && playheadMs >= timeline.endMs) setPlaying(false);
  }, [playing, playheadMs, timeline.endMs]);

  const seek = useCallback(
    (deltaMs: number) => {
      setPlaying(false);
      setPlayheadMs((previous) =>
        Math.min(Math.max(previous + deltaMs, timeline.startMs), timeline.endMs),
      );
    },
    [timeline.startMs, timeline.endMs],
  );

  const toggleFollow = useCallback(() => {
    const next = !follow;
    setFollow(next);
    // 跟随是"看着它走"，从浏览速度切过来时先退回 1×，否则一秒就是好几天
    if (next) setSpeed(1);
  }, [follow]);

  useEffect(() => {
    const onKey = (event: KeyboardEvent): void => {
      const target = event.target as HTMLElement | null;
      if (
        target &&
        (target.tagName === "INPUT" || target.tagName === "SELECT" || target.isContentEditable)
      ) {
        return;
      }
      if (event.code === "Space") {
        event.preventDefault();
        setPlaying((value) => !value);
      } else if (event.key === "ArrowLeft") {
        seek(-5 * 60_000);
      } else if (event.key === "ArrowRight") {
        seek(5 * 60_000);
      } else if (event.key.toLowerCase() === "f") {
        toggleFollow();
      }
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [seek, toggleFollow]);

  const position = useMemo(
    () => (hasData ? positionAt(timeline, playheadMs) : null),
    [timeline, playheadMs, hasData],
  );

  const progress =
    timeline.endMs > timeline.startMs
      ? (playheadMs - timeline.startMs) / (timeline.endMs - timeline.startMs)
      : 0;

  const dayOf = dayKeyOf(playheadMs);

  const caption = position
    ? `${formatDayKeyShort(dayOf)} ${formatClock(playheadMs)} 的位置，已经走过 ${formatDistance(
        position.distanceMeters,
      )}。`
    : "这段时间没有可回放的轨迹。";

  return (
    <div className="view view-playback">
      <header className="view-head">
        <h1>轨迹</h1>
        <p className="view-sub">
          {formatRangeLabel(analytics.range)} · {timeline.samples.length} 个定位点
        </p>
      </header>

      {hasData ? (
        <PlaybackMap
          timeline={timeline}
          position={position}
          height={620}
          follow={follow}
          config={amapConfig}
          onOpenSettings={onOpenSettings}
          caption={caption}
        />
      ) : (
        <section className="panel">
          <div className="placeholder">
            <h2>这个时段没有可回放的定位点</h2>
            <p>
              当前时间范围与「每天时段」过滤之后，没有剩下两个以上的定位点。
              把时段放宽（比如改回 00:00–24:00），或者换一个更长的区间。
            </p>
          </div>
        </section>
      )}

      <div className="playback-toolbar">
        <div className="playback-clock">
          <strong>{formatClock(playheadMs)}</strong>
          <div className="playback-clock-meta">
            <span>{formatDayKeyShort(dayOf)}</span>
            {position?.inGap ? (
              <em>数据缺失，已跳到下一段</em>
            ) : skipStills && position && timeline.deadAir[position.index] ? (
              <em className="boost">快进中</em>
            ) : (
              <em className="boost">&nbsp;</em>
            )}
          </div>
        </div>

        <div className="playback-figures">
          <span>
            <i>速度</i>
            <b>{position && position.speedMps > 0.15 ? `${toKmh(position.speedMps).toFixed(1)} km/h` : "静止"}</b>
          </span>
          <span>
            <i>已走</i>
            <b>{position ? formatDistance(position.distanceMeters) : "—"}</b>
          </span>
          <span>
            <i>进度</i>
            <b>{Math.round(progress * 100)}%</b>
          </span>
        </div>

        <span className="topbar-spacer" />

        <button
          type="button"
          className="btn primary play-btn"
          disabled={!hasData}
          onClick={() => {
            if (playheadMs >= timeline.endMs) setPlayheadMs(timeline.startMs);
            setPlaying((value) => !value);
          }}
          aria-label={playing ? "暂停" : "播放"}
        >
          {playing ? <IconPause size={17} /> : <IconPlay size={17} />}
          {playing ? "暂停" : playheadMs >= timeline.endMs ? "重播" : "播放"}
        </button>

        <div className="segmented" role="group" aria-label="播放倍速">
          {SPEEDS.map((item) => (
            <button
              key={item}
              type="button"
              aria-pressed={speed === item}
              onClick={() => setSpeed(item)}
            >
              {item}×
            </button>
          ))}
        </div>

        <button
          type="button"
          className="btn"
          aria-pressed={skipStills}
          onClick={() => setSkipStills((value) => !value)}
          title="停留时自动快进（一天里大半时间人是停着的）"
        >
          <IconFastForward size={15} />
          快进停留
        </button>

        <button
          type="button"
          className="btn"
          aria-pressed={follow}
          onClick={toggleFollow}
          title="跟随：地图中心锁在小人身上（F）"
        >
          <IconFit size={15} />
          跟随
        </button>

        <div className="window-group">
          <span>时段</span>
          <select
            className="field"
            value={hourFrom}
            aria-label="起始小时"
            onChange={(event) => setHourFrom(Number(event.target.value))}
          >
            {Array.from({ length: 24 }, (_, hour) => (
              <option key={hour} value={hour}>
                {String(hour).padStart(2, "0")}:00
              </option>
            ))}
          </select>
          <span>–</span>
          <select
            className="field"
            value={hourTo}
            aria-label="结束小时"
            onChange={(event) => setHourTo(Number(event.target.value))}
          >
            {Array.from({ length: 25 }, (_, hour) => (
              <option key={hour} value={hour}>
                {String(hour).padStart(2, "0")}:00
              </option>
            ))}
          </select>
        </div>
      </div>

      <input
        className="scrub"
        type="range"
        min={timeline.startMs}
        max={timeline.endMs}
        step={1000}
        value={playheadMs}
        aria-label="拖动到任意时刻"
        disabled={!hasData}
        onChange={(event) => {
          setPlaying(false);
          setPlayheadMs(Number(event.target.value));
        }}
      />
      <div className="scrub-ticks">
        <span>{formatDayKeyShort(dayKeyOf(timeline.startMs))}</span>
        <span>
          {(follow ? "跟随：1 秒走 1 分钟" : "浏览：整段约 2 分钟") +
            ` · 当前 ${speed}× 约 ${formatPlaybackDuration(totalSeconds)}`}{" "}
          {skipStills ? "（停留已快进）" : ""} · 空格播放 · ← → 前后 5 分钟 · F 跟随
        </span>
        <span>{formatDayKeyShort(dayKeyOf(timeline.endMs))}</span>
      </div>

      {follow && spanHours > 36 ? (
        <div className="notice">
          <b>跟随</b>
          <span>
            这个区间跨了 {Math.round(spanHours / 24)} 天，每天之间是断开的，跟随时镜头会在每天之间移动。
            想看清连续移动，建议把范围缩到一天。
          </span>
          <button type="button" className="btn" onClick={() => onFocusDay(dayOf)}>
            只看 {formatDayKeyShort(dayOf)}
          </button>
        </div>
      ) : null}
    </div>
  );
}

/** 播放时长：`45 秒` / `13 分钟` / `12.5 小时`。 */
function formatPlaybackDuration(seconds: number): string {
  if (!Number.isFinite(seconds) || seconds <= 0) return "—";
  if (seconds < 60) return `${Math.round(seconds)} 秒`;
  const minutes = seconds / 60;
  if (minutes < 60) return `${Math.round(minutes)} 分钟`;
  return `${(minutes / 60).toFixed(1)} 小时`;
}
