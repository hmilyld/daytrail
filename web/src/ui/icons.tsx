import type { SVGProps } from "react";

/**
 * 图标：24 格、1.6px 描边、圆头圆角，跟文字同色（currentColor）。
 *
 * 自己画而不是引入图标库：整个站点不允许外部请求，而一个图标库为了 8 个图标
 * 多打 30KB JS 不划算。线条风格向系统图标（SF Symbols / Fluent）靠。
 */
function Svg({ children, size = 18, ...rest }: SVGProps<SVGSVGElement> & { size?: number }) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth={1.6}
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      focusable="false"
      {...rest}
    >
      {children}
    </svg>
  );
}

type Props = { size?: number };

export function IconOverview({ size }: Props) {
  return (
    <Svg size={size}>
      <rect x="3" y="3" width="7" height="9" rx="1.6" />
      <rect x="14" y="3" width="7" height="5" rx="1.6" />
      <rect x="14" y="12" width="7" height="9" rx="1.6" />
      <rect x="3" y="16" width="7" height="5" rx="1.6" />
    </Svg>
  );
}

export function IconMap({ size }: Props) {
  return (
    <Svg size={size}>
      <path d="M9 4 3.4 6.6v13.2L9 17.2l6 2.6 5.6-2.6V4L15 6.6 9 4Z" />
      <path d="M9 4v13.2M15 6.6v13.2" />
    </Svg>
  );
}

export function IconRoute({ size }: Props) {
  return (
    <Svg size={size}>
      <path d="M7 18.5C13.5 18.5 9.5 5.5 17 5.5" strokeDasharray="3 3" />
      <circle cx="6" cy="18.5" r="2.1" />
      <circle cx="18" cy="5.5" r="2.1" />
    </Svg>
  );
}

export function IconPin({ size }: Props) {
  return (
    <Svg size={size}>
      <path d="M12 21s7-5.4 7-11a7 7 0 1 0-14 0c0 5.6 7 11 7 11Z" />
      <circle cx="12" cy="9.8" r="2.4" />
    </Svg>
  );
}

export function IconCalendar({ size }: Props) {
  return (
    <Svg size={size}>
      <rect x="3.5" y="5" width="17" height="15.5" rx="2.6" />
      <path d="M8 3v4M16 3v4M3.5 10h17" />
    </Svg>
  );
}

export function IconUpload({ size }: Props) {
  return (
    <Svg size={size}>
      <path d="M12 15.5V4m0 0L7.5 8.5M12 4l4.5 4.5" />
      <path d="M4 16v2.4A1.6 1.6 0 0 0 5.6 20h12.8a1.6 1.6 0 0 0 1.6-1.6V16" />
    </Svg>
  );
}

export function IconFolder({ size }: Props) {
  return (
    <Svg size={size}>
      <path d="M3.5 7.4a2 2 0 0 1 2-2h3.1l2 2.2h7.9a2 2 0 0 1 2 2v8.4a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2V7.4Z" />
    </Svg>
  );
}

export function IconPlay({ size }: Props) {
  return (
    <Svg size={size}>
      <path d="M8.5 5.6v12.8L19 12 8.5 5.6Z" fill="currentColor" stroke="none" />
    </Svg>
  );
}

export function IconPause({ size }: Props) {
  return (
    <Svg size={size}>
      <rect x="7" y="5" width="3.6" height="14" rx="1.3" fill="currentColor" stroke="none" />
      <rect x="13.4" y="5" width="3.6" height="14" rx="1.3" fill="currentColor" stroke="none" />
    </Svg>
  );
}

export function IconLayers({ size }: Props) {
  return (
    <Svg size={size}>
      <path d="m12 3.2 8.8 4.9-8.8 4.9-8.8-4.9 8.8-4.9Z" />
      <path d="m3.2 12.6 8.8 4.9 8.8-4.9" />
      <path d="m3.2 16.9 8.8 4.9 8.8-4.9" />
    </Svg>
  );
}

export function IconSliders({ size }: Props) {
  return (
    <Svg size={size}>
      <path d="M4 7.5h9M17.5 7.5H20M4 16.5h4M12.5 16.5H20" />
      <circle cx="15" cy="7.5" r="2.2" />
      <circle cx="10" cy="16.5" r="2.2" />
    </Svg>
  );
}

export function IconChevronLeft({ size }: Props) {
  return (
    <Svg size={size}>
      <path d="m14.5 6-6 6 6 6" />
    </Svg>
  );
}

export function IconChevronRight({ size }: Props) {
  return (
    <Svg size={size}>
      <path d="m9.5 6 6 6-6 6" />
    </Svg>
  );
}

export function IconPlus({ size }: Props) {
  return (
    <Svg size={size}>
      <path d="M12 5v14M5 12h14" />
    </Svg>
  );
}

export function IconMinus({ size }: Props) {
  return (
    <Svg size={size}>
      <path d="M5 12h14" />
    </Svg>
  );
}

export function IconFit({ size }: Props) {
  return (
    <Svg size={size}>
      <path d="M4 9V5.5A1.5 1.5 0 0 1 5.5 4H9M15 4h3.5A1.5 1.5 0 0 1 20 5.5V9M20 15v3.5a1.5 1.5 0 0 1-1.5 1.5H15M9 20H5.5A1.5 1.5 0 0 1 4 18.5V15" />
    </Svg>
  );
}

export function IconFastForward({ size }: Props) {
  return (
    <Svg size={size}>
      <path d="M4 6.4v11.2L13 12 4 6.4Z" fill="currentColor" stroke="none" />
      <path d="M13.5 6.4v11.2L22 12l-8.5-5.6Z" fill="currentColor" stroke="none" />
    </Svg>
  );
}

/** 代码括号：用来标"源码仓库"这类外链，比硬画 GitHub 商标稳妥。 */
export function IconCode({ size }: Props) {
  return (
    <Svg size={size}>
      <path d="m9 8-4 4 4 4M15 8l4 4-4 4" />
    </Svg>
  );
}

/** 产品介绍站：经纬线地球，和 GitHub 的代码括号区分。 */
export function IconSite({ size }: Props) {
  return (
    <Svg size={size}>
      <circle cx="12" cy="12" r="8.6" />
      <path d="M3.4 12h17.2M12 3.4c2.6 2.4 4 5.3 4 8.6s-1.4 6.2-4 8.6c-2.6-2.4-4-5.3-4-8.6s1.4-6.2 4-8.6Z" />
    </Svg>
  );
}

/** 外链标记：右上开口的方框与箭头。 */
export function IconExternal({ size }: Props) {
  return (
    <Svg size={size}>
      <path d="M14 4h6v6M20 4l-8.5 8.5" />
      <path d="M19 14.2v4.2a1.6 1.6 0 0 1-1.6 1.6H5.6A1.6 1.6 0 0 1 4 18.4V6.6A1.6 1.6 0 0 1 5.6 5h4.2" />
    </Svg>
  );
}
