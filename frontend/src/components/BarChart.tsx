// 단일 계열 막대 차트 (일별 매출 등) — 얇은 막대, 기준선에 붙은 4px 둥근 끝, 막대 간 간격,
// 옅은 격자, 막대별 호버 툴팁. 단일 계열이라 범례 없이 제목이 계열을 설명한다.
import { useState } from 'react';

export interface BarDatum {
  key: string;
  label: string;
  value: number;
}

const niceMax = (v: number) => {
  if (v <= 0) return 1;
  const p = 10 ** Math.floor(Math.log10(v));
  const n = v / p;
  return (n <= 1 ? 1 : n <= 2 ? 2 : n <= 5 ? 5 : 10) * p;
};

const compact = (n: number) => (n >= 1e8 ? `${+(n / 1e8).toFixed(1)}억` : n >= 1e4 ? `${+(n / 1e4).toFixed(0)}만` : n.toLocaleString());

export function BarChart({ data, format, height = 220, ariaLabel, testId }: { data: BarDatum[]; format: (n: number) => string; height?: number; ariaLabel: string; testId?: string }) {
  const [hover, setHover] = useState<number | null>(null);
  const W = 720;
  const H = height;
  const pad = { top: 16, right: 8, bottom: 26, left: 52 };
  const innerW = W - pad.left - pad.right;
  const innerH = H - pad.top - pad.bottom;
  const max = niceMax(Math.max(0, ...data.map((d) => d.value)));
  const step = innerW / Math.max(1, data.length);
  const barW = Math.max(2, Math.min(18, step - 2));
  const y = (v: number) => pad.top + innerH - (v / max) * innerH;
  const ticks = [0, 0.25, 0.5, 0.75, 1].map((t) => t * max);
  const labelEvery = Math.ceil(data.length / 8);
  const h = hover != null ? data[hover] : null;

  return (
    <div style={{ position: 'relative' }} data-testid={testId}>
      <svg className="chart" viewBox={`0 0 ${W} ${H}`} role="img" aria-label={ariaLabel} onMouseLeave={() => setHover(null)}>
        {ticks.map((t) => (
          <g key={t}>
            <line x1={pad.left} x2={W - pad.right} y1={y(t)} y2={y(t)} stroke={t === 0 ? '#bdbdbd' : '#ececec'} strokeWidth={1} />
            <text x={pad.left - 8} y={y(t)} dy="0.32em" textAnchor="end" fontSize={11} fill="#6b6b6b">
              {compact(t)}
            </text>
          </g>
        ))}
        {data.map((d, i) => {
          const x = pad.left + i * step + (step - barW) / 2;
          const top = y(d.value);
          const bh = pad.top + innerH - top;
          const r = Math.min(4, barW / 2, bh);
          // 위쪽 모서리만 둥글게, 아래는 기준선에 붙인다
          const path = bh <= 0 ? '' : `M${x},${top + bh} V${top + r} Q${x},${top} ${x + r},${top} H${x + barW - r} Q${x + barW},${top} ${x + barW},${top + r} V${top + bh} Z`;
          return (
            <g key={d.key}>
              {path && <path d={path} fill={hover === i ? '#111111' : hover == null ? '#111111' : '#9a9a9a'} />}
              {i % labelEvery === 0 && (
                <text x={x + barW / 2} y={H - 8} textAnchor="middle" fontSize={11} fill="#6b6b6b">
                  {d.label}
                </text>
              )}
              {/* 막대보다 넓은 호버 영역 */}
              <rect x={pad.left + i * step} y={pad.top} width={step} height={innerH} fill="transparent" onMouseEnter={() => setHover(i)} onFocus={() => setHover(i)} tabIndex={-1}>
                <title>{`${d.key} · ${format(d.value)}`}</title>
              </rect>
            </g>
          );
        })}
      </svg>
      {h && hover != null && (
        <div
          role="tooltip"
          style={{
            position: 'absolute',
            top: 0,
            left: `${((pad.left + hover * step + step / 2) / W) * 100}%`,
            transform: `translateX(${hover > data.length * 0.7 ? '-100%' : '-50%'})`,
            background: '#111111',
            color: '#ffffff',
            fontSize: 12,
            padding: '6px 10px',
            borderRadius: 6,
            pointerEvents: 'none',
            whiteSpace: 'nowrap',
            borderLeft: '3px solid #C6F432',
          }}
        >
          <div style={{ color: '#bbb' }}>{h.key}</div>
          <strong>{format(h.value)}</strong>
        </div>
      )}
    </div>
  );
}
