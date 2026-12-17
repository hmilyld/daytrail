/**
 * 路石（cairn）标志与「行迹 DayTrail」字标：与 site/src/components/Logo.astro 同源。
 * 三块叠放的软陶石头颜色与站点、App 启动图标一致；深色页脚使用夜间版本。
 */
const STONES = {
  light: { base: "#264E40", middle: "#B4482B", top: "#8C5E1B" },
  dark: { base: "#A6CBB5", middle: "#FFB59D", top: "#E9B96A" },
} as const;

interface MarkProps {
  readonly variant?: "light" | "dark";
  readonly size?: number;
}

export function CairnMark({ variant = "light", size = 27 }: MarkProps) {
  const palette = STONES[variant];
  return (
    <svg
      viewBox="0 0 32 32"
      width={size}
      height={size}
      aria-hidden="true"
      focusable="false"
    >
      <ellipse cx="16" cy="23.6" rx="11" ry="5.2" fill={palette.base} />
      <ellipse cx="15" cy="16.1" rx="7.4" ry="4.2" fill={palette.middle} />
      <ellipse cx="16.5" cy="9.9" rx="4.2" ry="2.7" fill={palette.top} />
    </svg>
  );
}

interface BrandProps {
  readonly variant?: "light" | "dark";
  readonly size?: number;
  /** 顶栏在品牌后面加一个次要说明（如「轨迹分析」） */
  readonly subtitle?: string;
}

export function Brand({ variant = "light", size = 27, subtitle }: BrandProps) {
  const dark = variant === "dark";
  return (
    <span className={`brand-lockup${dark ? " dark" : ""}`}>
      <CairnMark variant={variant} size={size} />
      <span className="brand-word">
        行迹<span className="brand-mono">DayTrail</span>
      </span>
      {subtitle ? <span className="brand-sub">{subtitle}</span> : null}
    </span>
  );
}
