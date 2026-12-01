import { useEffect, useRef, useState } from "react";
import { clearAmapConfig, saveAmapConfig, type AmapConfig } from "../map/amap";
import { IconLayers } from "./icons";

interface Props {
  readonly open: boolean;
  readonly config: AmapConfig | null;
  readonly onClose: () => void;
  readonly onChanged: (config: AmapConfig | null) => void;
}

/**
 * 高德底图的 Key 设置。
 *
 * Key 只存在这台电脑的 localStorage 里，不上传任何地方；页面本身也没有后端。
 * 这里必须把代价讲清楚：**启用之后，视口位置会随瓦片请求发给高德**，
 * 所以默认是关闭的，只有用户自己填 Key 才会打开。
 */
export function MapSettingsDialog({ open, config, onClose, onChanged }: Props) {
  const ref = useRef<HTMLDialogElement | null>(null);
  const [key, setKey] = useState("");
  const [security, setSecurity] = useState("");

  useEffect(() => {
    if (!open) return;
    setKey(config?.key ?? "");
    setSecurity(config?.securityCode ?? "");
  }, [open, config]);

  useEffect(() => {
    const dialog = ref.current;
    if (!dialog) return;
    if (open && !dialog.open) dialog.showModal();
    if (!open && dialog.open) dialog.close();
  }, [open]);

  const save = (): void => {
    const trimmed = key.trim();
    if (!trimmed) return;
    const next: AmapConfig = { key: trimmed, securityCode: security.trim() };
    saveAmapConfig(next);
    onChanged(next);
    onClose();
  };

  const disable = (): void => {
    clearAmapConfig();
    onChanged(null);
    onClose();
  };

  return (
    <dialog
      ref={ref}
      className="dialog"
      onClose={onClose}
      onClick={(event) => {
        if (event.target === ref.current) onClose();
      }}
    >
      <div className="dialog-body">
        <header className="dialog-head">
          <IconLayers size={20} />
          <div>
            <h2>高德底图</h2>
            <p>可选。不填也能用，轨迹会画在无底图画布上。</p>
          </div>
        </header>

        <div className="dialog-note">
          <b>启用后会发生什么</b>
          <p>
            浏览器会从 <code>webapi.amap.com</code> 取脚本和地图瓦片，
            <strong>你看的每个区域的坐标都会发给高德</strong>。
            轨迹数据本身仍然只在本机解析，但这个页面就不再是"零外部请求"了。
          </p>
          <p>
            需要的是高德开放平台的 <strong>Web 端（JS API）Key</strong>，
            不是 Android Key，也不是 Web 服务 Key。Key 上要配好域名白名单
            （本地开发填 <code>localhost</code>）。
          </p>
        </div>

        <label className="field-row">
          <span>JS API Key</span>
          <input
            type="text"
            className="field grow"
            value={key}
            placeholder="例如 1a2b3c4d5e6f7a8b9c0d1e2f3a4b5c6d"
            spellCheck={false}
            autoComplete="off"
            onChange={(event) => setKey(event.target.value)}
          />
        </label>

        <label className="field-row">
          <span>安全密钥</span>
          <input
            type="text"
            className="field grow"
            value={security}
            placeholder="2021 年之后申请的 Key 通常需要；没有就留空"
            spellCheck={false}
            autoComplete="off"
            onChange={(event) => setSecurity(event.target.value)}
          />
        </label>

        <div className="dialog-actions">
          {config ? (
            <button type="button" className="btn ghost danger" onClick={disable}>
              关闭高德底图
            </button>
          ) : null}
          <span className="topbar-spacer" />
          <button type="button" className="btn" onClick={onClose}>
            取消
          </button>
          <button type="button" className="btn primary" onClick={save} disabled={key.trim() === ""}>
            {config ? "保存" : "保存并启用"}
          </button>
        </div>
      </div>
    </dialog>
  );
}
