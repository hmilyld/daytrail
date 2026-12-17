import { useEffect, useRef } from "react";
import { Brand } from "./Brand";
import { IconCode, IconExternal, IconSite } from "./icons";
import { GITHUB_URL, SITE_URL } from "./links";

const LINKS = [
  { href: SITE_URL, label: "产品介绍", icon: IconSite },
  { href: GITHUB_URL, label: "GitHub 源码", icon: IconCode },
] as const;

/** 松墨夜页脚：与 site 的页脚同一套字标、链接与静态声明。 */
export function SiteFooter() {
  const footerRef = useRef<HTMLElement | null>(null);
  const year = new Date().getFullYear();

  // 地点页按实际页脚高度锁视口；字体回退或缩放导致行高变化时也能跟随。
  useEffect(() => {
    const footer = footerRef.current;
    if (!footer) return;
    const root = document.documentElement;
    const update = (): void => {
      root.style.setProperty("--footer-h", `${Math.ceil(footer.getBoundingClientRect().height)}px`);
    };
    update();
    if (typeof ResizeObserver === "undefined") return;
    const observer = new ResizeObserver(update);
    observer.observe(footer);
    return () => observer.disconnect();
  }, []);

  return (
    <footer className="site-footer" ref={footerRef}>
      <div className="site-footer-inner">
        <div className="site-footer-top">
          <div>
            <Brand variant="dark" size={25} />
            <p className="site-footer-tagline">把路记下来，只记给自己。</p>
          </div>
          <nav className="site-footer-links" aria-label="项目链接">
            {LINKS.map((link) => {
              const Icon = link.icon;
              return (
                <a
                  key={link.href}
                  href={link.href}
                  target="_blank"
                  rel="noopener noreferrer"
                  aria-label={`${link.label}（在新窗口打开）`}
                >
                  <Icon size={15} />
                  <span>{link.label}</span>
                  <IconExternal size={12} />
                </a>
              );
            })}
          </nav>
        </div>
        <div className="site-footer-base">
          <span>© {year} hmilyld · 轨迹数据只存在你的设备上</span>
          <span>解析只在你的浏览器里完成：没有 Cookie、统计脚本或外部字体请求</span>
        </div>
      </div>
    </footer>
  );
}
