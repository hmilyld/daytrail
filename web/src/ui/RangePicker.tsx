import type { Range, RangePreset } from "../domain/analytics";
import { RANGE_PRESETS } from "../domain/analytics";

interface Props {
  readonly preset: RangePreset;
  readonly custom: Range | null;
  readonly bounds: { readonly first: string | null; readonly last: string | null };
  readonly onPreset: (preset: RangePreset) => void;
  readonly onCustom: (range: Range | null) => void;
}

/**
 * 时间范围选择。
 *
 * 固定档位覆盖"最近一段时间"这个高频需求；自定义区间是给"上个月出差那几天"
 * 这种具体问题用的。两端都收敛在库内数据的首尾之间，避免选出没有数据的区间
 * 之后看到一屏空白。
 */
export function RangePicker({ preset, custom, bounds, onPreset, onCustom }: Props) {
  const first = bounds.first ?? "0000-01-01";
  const last = bounds.last ?? "9999-12-31";

  const setFrom = (value: string): void => {
    if (!value) return;
    const from = value < first ? first : value > last ? last : value;
    const to = from > (custom?.to ?? last) ? from : (custom?.to ?? last);
    onCustom({ from, to });
  };

  const setTo = (value: string): void => {
    if (!value) return;
    const to = value > last ? last : value < first ? first : value;
    const from = to < (custom?.from ?? first) ? to : (custom?.from ?? first);
    onCustom({ from, to });
  };

  return (
    <div className="range-picker">
      <div className="segmented" role="group" aria-label="时间范围">
        {RANGE_PRESETS.map((item) => (
          <button
            key={item.id}
            type="button"
            aria-pressed={custom === null && preset === item.id}
            onClick={() => {
              onCustom(null);
              onPreset(item.id);
            }}
          >
            {item.label}
          </button>
        ))}
        <button
          type="button"
          aria-pressed={custom !== null}
          onClick={() => onCustom(custom ?? { from: first, to: last })}
        >
          自定义
        </button>
      </div>

      {custom ? (
        <div className="range-custom">
          <input
            type="date"
            className="field"
            value={custom.from}
            min={first}
            max={custom.to}
            aria-label="开始日期"
            onChange={(event) => setFrom(event.target.value)}
          />
          <span aria-hidden="true">至</span>
          <input
            type="date"
            className="field"
            value={custom.to}
            min={custom.from}
            max={last}
            aria-label="结束日期"
            onChange={(event) => setTo(event.target.value)}
          />
        </div>
      ) : null}
    </div>
  );
}
