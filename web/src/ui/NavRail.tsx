import type { ComponentType } from "react";
import {
  IconCalendar,
  IconCode,
  IconExternal,
  IconMap,
  IconOverview,
  IconPin,
  IconRoute,
  IconSite,
} from "./icons";
import { GITHUB_URL, SITE_URL } from "./links";

export type ViewId = "overview" | "atlas" | "trajectory" | "places" | "calendar";

const VIEWS: { id: ViewId; label: string; icon: ComponentType<{ size?: number }> }[] = [
  { id: "overview", label: "总览", icon: IconOverview },
  { id: "atlas", label: "地图", icon: IconMap },
  { id: "trajectory", label: "轨迹", icon: IconRoute },
  { id: "places", label: "地点", icon: IconPin },
  { id: "calendar", label: "日历", icon: IconCalendar },
];

const PROJECT_LINKS = [
  { href: SITE_URL, label: "产品介绍", icon: IconSite },
  { href: GITHUB_URL, label: "GitHub 源码", icon: IconCode },
] as const;

interface Props {
  readonly view: ViewId;
  readonly rangeLabel: string;
  readonly onSelect: (view: ViewId) => void;
}

/**
 * 左侧菜单：视图导航 + 时间范围说明 + 项目外链（产品介绍站 / GitHub 源码）。
 * 外链用 <a> 而不是 <button>，并在新窗口打开，不改变当前正在看的数据。
 */
export function NavRail({ view, rangeLabel, onSelect }: Props) {
  return (
    <nav className="rail" aria-label="视图与项目">
      <p className="rail-kicker">视图</p>
      <div className="rail-group" role="group" aria-label="视图">
        {VIEWS.map((item) => {
          const Icon = item.icon;
          return (
            <button
              key={item.id}
              type="button"
              className="rail-item"
              aria-current={view === item.id ? "page" : undefined}
              onClick={() => onSelect(item.id)}
            >
              <Icon size={18} />
              {item.label}
            </button>
          );
        })}
      </div>

      <p className="rail-note">{rangeLabel}</p>

      <p className="rail-kicker">项目</p>
      <div className="rail-group">
        {PROJECT_LINKS.map((link) => {
          const Icon = link.icon;
          return (
            <a
              key={link.href}
              className="rail-link"
              href={link.href}
              target="_blank"
              rel="noopener noreferrer"
              aria-label={`${link.label}（在新窗口打开）`}
            >
              <Icon size={18} />
              <span>{link.label}</span>
              <span className="rail-external" aria-hidden="true">
                <IconExternal size={13} />
              </span>
            </a>
          );
        })}
      </div>
    </nav>
  );
}
