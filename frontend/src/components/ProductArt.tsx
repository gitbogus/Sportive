// 상품 이미지 — 외부 사진 대신 카테고리별 상품 일러스트를 SVG로 그린다 (기획서 1-6: 이미지 저작물 미사용).
//
// 상품마다 그림이 겹치지 않도록 카테고리 안 등록 순번 i(artIndex, 서버 계산)로 네 가지 요소를 정한다.
//   디자인 변형 i%3 · 포인트 색 i%7 · 배경색 i%5 · 배경 무늬 i%4
// 3·7·5·4 는 서로소이므로 중국인의 나머지 정리에 따라 한 카테고리 안에서 i = 0..419 는 조합이 모두 다르다.
// 또 순번 차이가 21 미만인 두 상품은 디자인 변형과 포인트 색이 둘 다 다르므로, 같은 카테고리 상품끼리 한눈에 구별된다.
// 카테고리가 다르면 품목 모양이 다르고, 모양이 같은 두 카테고리(운동화>농구화, 농구용품>농구화)는 신발 방향으로 구별한다.
// 제품 색은 상품의 실제 색상(첫 번째 옵션 색)을 쓴다.
import { useId, type ReactNode } from 'react';

export type ArtKind =
  | 'run' | 'high' | 'cleat' | 'train'
  | 'tee' | 'pants' | 'set' | 'jacket'
  | 'cap' | 'runcap' | 'bucket'
  | 'soccer' | 'shin' | 'socks'
  | 'basket' | 'knee'
  | 'bag' | 'bottle' | 'gloves';

/** 카테고리 ID(V1 마스터 데이터) → 품목 모양. 대분류만 있으면 대표 품목으로 그린다. */
const KIND_BY_CATEGORY: Record<number, ArtKind> = {
  1: 'run', 11: 'run', 12: 'high', 13: 'cleat', 14: 'train',
  2: 'tee', 21: 'tee', 22: 'pants', 23: 'set', 24: 'jacket',
  3: 'cap', 31: 'cap', 32: 'runcap', 33: 'bucket',
  4: 'soccer', 41: 'soccer', 42: 'shin', 43: 'socks',
  5: 'basket', 51: 'basket', 52: 'high', 53: 'knee',
  6: 'bag', 61: 'bag', 62: 'bottle', 63: 'gloves',
};

/** 옵션 색상명 → 제품 색 */
export const PRODUCT_COLORS: Record<string, string> = {
  블랙: '#1d1d1f',
  화이트: '#fafaf7',
  라임: '#c6f432',
  네이비: '#22304f',
  그레이: '#a3a7ae',
};
const DARK_COLORS = new Set(['#1d1d1f', '#22304f']);
const FALLBACK_COLORS = Object.values(PRODUCT_COLORS);

/** 포인트 색 — 제품 색(블랙·화이트·라임·네이비·그레이)과 겹치지 않는 색만 쓴다 */
// 색상환에서 고르게 떨어진 7색 (라임 계열은 제품 색과 겹쳐 뺐다)
const ACCENTS = ['#f0532d', '#f5b000', '#10b981', '#0ea5e9', '#3b5bdb', '#9b5cf6', '#ec4899'];
const BACKGROUNDS = ['#ecece8', '#e3f0c4', '#dbe5f5', '#f7e2d2', '#e8def6'];
const INK = '#16161a';
const MIRRORED_CATEGORIES = new Set([52]);

export interface ArtSpec {
  kind: ArtKind;
  main: string;
  variant: number;
  accent: string;
  background: string;
  pattern: number;
  mirrored: boolean;
}

/** artIndex 가 없으면(예전 응답) 상품 ID로 대신한다 */
export function artSpec(productId: number, categoryId: number, color?: string | null, artIndex?: number | null): ArtSpec {
  const i = Math.max(0, artIndex ?? productId - 1);
  return {
    kind: KIND_BY_CATEGORY[categoryId] ?? 'bag',
    main: (color && PRODUCT_COLORS[color]) || FALLBACK_COLORS[i % FALLBACK_COLORS.length],
    variant: i % 3,
    accent: ACCENTS[i % 7],
    background: BACKGROUNDS[i % 5],
    pattern: i % 4,
    mirrored: MIRRORED_CATEGORIES.has(categoryId),
  };
}

/** 같은 그림인지 비교할 때 쓰는 키 */
export const artKey = (s: ArtSpec) => [s.kind, s.main, s.variant, s.accent, s.background, s.pattern, s.mirrored].join('|');

interface Paint {
  m: string; // 제품 색
  a: string; // 포인트 색
  c: string; // 제품 색 위의 대비 색
  l: string; // 제품 색 위의 디테일 선
  v: number; // 디자인 변형
  letter: string; // 브랜드 이니셜
  uid: string;
}

const S = { stroke: INK, strokeWidth: 2.5, strokeLinejoin: 'round', strokeLinecap: 'round' } as const;
const thin = { stroke: INK, strokeWidth: 1.5, strokeLinejoin: 'round' } as const;

const Shadow = ({ cx = 100, cy = 168, rx = 62 }: { cx?: number; cy?: number; rx?: number }) => (
  <ellipse cx={cx} cy={cy} rx={rx} ry={6} fill="rgba(0,0,0,0.11)" />
);

const Letter = ({ x, y, size, fill, ch }: { x: number; y: number; size: number; fill: string; ch: string }) => (
  <text x={x} y={y} fontSize={size} fontWeight={900} textAnchor="middle" dominantBaseline="central" fill={fill} fontFamily="Pretendard, system-ui, sans-serif">
    {ch}
  </text>
);

/** 채운 모양 위에 장식을 그리고 외곽선을 다시 그어 장식이 밖으로 튀어나와도 깔끔하게 보이게 한다 */
const Shape = ({ d, fill, children }: { d: string; fill: string; children?: ReactNode }) => (
  <>
    <path d={d} fill={fill} />
    {children}
    <path d={d} fill="none" {...S} />
  </>
);

// ───────── 신발 ─────────
type ShoeKind = 'run' | 'high' | 'cleat' | 'train';
const SHOE = {
  run: {
    upper: 'M36 132 C33 116 36 100 44 91 C50 84 60 82 68 84 C77 92 93 94 105 87 L112 84 C126 96 146 104 162 110 C174 115 178 123 176 132 Z',
    open: 'M68 84 C76 79 97 78 106 86 C94 93 77 92 68 84 Z',
    heel: 'M36 132 C33 116 36 100 44 91 C48 88 52 86 56 86 C54 102 56 118 62 132 Z',
    swoosh: 'M52 124 C78 121 110 109 138 106 C118 116 90 128 56 131 Z',
    lace: [112, 89, 10, 4.4],
    stripeTop: 98,
  },
  high: {
    upper: 'M40 132 C37 110 38 84 44 60 C55 55 70 55 80 59 C84 73 94 81 106 81 L114 79 C128 94 148 104 164 110 C176 115 180 123 178 132 Z',
    open: 'M44 60 C56 56 70 56 80 59 C72 65 54 66 44 60 Z',
    heel: 'M40 132 C37 110 38 84 44 60 C48 58 52 57 56 57 C54 84 56 110 62 132 Z',
    swoosh: 'M56 120 C82 116 112 104 140 102 C120 113 92 126 60 128 Z',
    lace: [108, 84, 9, 4.6],
    stripeTop: 92,
  },
  cleat: {
    upper: 'M36 134 C33 121 37 106 47 98 C56 93 66 94 74 97 C84 103 98 103 108 97 L114 95 C132 105 154 112 168 118 C178 122 180 129 178 134 Z',
    open: 'M74 97 C82 93 100 92 108 97 C98 102 84 102 74 97 Z',
    heel: 'M36 134 C33 121 37 106 47 98 C50 96 53 95 56 95 C54 108 56 122 62 134 Z',
    swoosh: 'M54 128 C80 125 110 115 140 112 C120 121 92 132 58 134 Z',
    lace: [116, 99, 9, 3.6],
    stripeTop: 106,
  },
} as const;

function Shoe({ p, kind }: { p: Paint; kind: ShoeKind }) {
  const g = SHOE[kind === 'train' ? 'run' : kind];
  const soleColor = kind === 'train' && p.v === 2 ? '#c99a62' : p.m === PRODUCT_COLORS['화이트'] ? '#e4e2da' : '#f6f5f0';
  const [lx, ly, dx, dy] = g.lace;
  return (
    <g transform="translate(-4 -10)">
      <Shadow cx={106} cy={158} rx={74} />
      {/* 밑창 */}
      {kind === 'cleat' ? (
        <>
          {[46, 64, 118, 138, 158].map((x) => (
            <rect key={x} x={x} y={139} width={9} height={11} rx={2} fill={INK} />
          ))}
          <path d="M32 134 H180 C183 134 183 141 178 142 H38 C33 142 30 137 32 134 Z" fill={p.v === 1 ? p.a : '#2b2b30'} {...S} />
        </>
      ) : kind === 'high' ? (
        <>
          <path d="M34 132 H180 V146 C180 150 177 152 172 152 H42 C37 152 34 149 34 145 Z" fill={soleColor} {...S} />
          {[50, 66, 82, 98, 114, 130, 146, 162].map((x) => (
            <path key={x} d={`M${x} 146 V151`} stroke="rgba(0,0,0,0.25)" strokeWidth={2} />
          ))}
        </>
      ) : (
        <>
          <path
            d={kind === 'train' ? 'M30 132 H180 Q183 132 183 136 V146 Q183 150 179 150 H33 Q30 150 30 146 Z' : 'M30 132 H178 C182 132 183 138 180 143 C177 148 170 150 162 150 H44 C36 150 30 146 29 140 C28 135 28 132 30 132 Z'}
            fill={soleColor}
            {...S}
          />
          <path d="M36 143 H174" stroke="rgba(0,0,0,0.18)" strokeWidth={2} />
        </>
      )}
      {/* 갑피 */}
      <Shape d={g.upper} fill={p.m}>
        {p.v === 0 && <path d={g.swoosh} fill={p.a} {...thin} />}
        {p.v === 1 &&
          [0, 1, 2].map((i) => {
            const x = 70 + i * 13;
            return <path key={i} d={`M${x} 130 L${x + 12} ${g.stripeTop} L${x + 19} ${g.stripeTop} L${x + 7} 130 Z`} fill={p.a} {...thin} />;
          })}
        {p.v === 2 && (
          <>
            <path d={g.heel} fill={p.a} {...thin} />
            <path d={kind === 'cleat' ? 'M156 113 C170 118 178 126 178 134 L152 134 C154 128 156 120 156 113 Z' : 'M152 107 C166 112 176 120 176 132 L150 132 C152 124 154 116 152 107 Z'} fill={p.a} {...thin} />
          </>
        )}
        {kind === 'high' && <path d="M46 70 C58 66 72 66 82 70" stroke={p.l} strokeWidth={2} fill="none" />}
        {kind !== 'cleat' && <path d="M148 108 C158 116 162 124 162 132" stroke={p.l} strokeWidth={2} fill="none" />}
      </Shape>
      <path d={g.open} fill="#2a2a2e" {...S} />
      {/* 끈 또는 벨크로 스트랩 */}
      {kind === 'train' ? (
        <path d="M100 90 L124 99 L117 132 L92 132 Z" fill={p.v === 1 ? p.m : p.a} {...S} />
      ) : (
        [0, 1, 2, 3].map((k) => {
          const x = lx + k * dx;
          const y = ly + k * dy;
          return <path key={k} d={`M${x - 3} ${y - 5} L${x + 3} ${y + 5}`} stroke={p.c} strokeWidth={3} strokeLinecap="round" />;
        })
      )}
      {kind === 'high' && p.v === 0 && <path d="M43 80 L80 72 L82 84 L44 92 Z" fill={p.c} {...thin} />}
    </g>
  );
}

// ───────── 의류 ─────────
const TEE = 'M70 44 L54 49 L28 72 L43 96 L58 86 V162 H142 V86 L157 96 L172 72 L146 49 L130 44 C124 55 112 60 100 60 C88 60 76 55 70 44 Z';

function Tee({ p }: { p: Paint }) {
  return (
    <>
      <Shape d={TEE} fill={p.m}>
        {p.v === 1 && <path d="M58 98 H142 V112 H58 Z" fill={p.a} />}
        {p.v === 2 && (
          <>
            <path d="M70 44 L54 49 L28 72 L43 96 L58 86 V80 L78 52 Z" fill={p.a} />
            <path d="M130 44 L146 49 L172 72 L157 96 L142 86 V80 L122 52 Z" fill={p.a} />
            <path d="M58 86 V80 L78 52 M142 86 V80 L122 52" fill="none" {...thin} />
          </>
        )}
        <path d="M58 154 H142" stroke={p.l} strokeWidth={2} />
      </Shape>
      <path d="M70 44 C76 57 88 63 100 63 C112 63 124 57 130 44" fill="none" stroke={p.v === 0 ? p.a : p.c} strokeWidth={5} strokeLinecap="round" />
      {p.v === 0 ? (
        <>
          <circle cx={120} cy={88} r={11} fill={p.a} {...thin} />
          <Letter x={120} y={88.5} size={12} fill={INK} ch={p.letter} />
        </>
      ) : (
        <Letter x={100} y={136} size={18} fill={p.c} ch={p.letter} />
      )}
    </>
  );
}

function Pants({ p, noShorts }: { p: Paint; noShorts?: boolean }) {
  const shorts = p.v === 2 && !noShorts;
  const legs = shorts ? 'M62 50 H138 L148 118 H106 L100 92 L94 118 H52 Z' : 'M62 50 H138 L146 166 H110 L100 84 L90 166 H54 Z';
  return (
    <g transform={shorts ? 'translate(0 18)' : undefined}>
      <Shape d={legs} fill={p.m}>
        {p.v === 0 && (
          <>
            <path d="M62 50 H68 L61 166 H55 Z" fill={p.a} />
            <path d="M132 50 H138 L145 166 H139 Z" fill={p.a} />
          </>
        )}
        {p.v === 1 && (
          <>
            <path d="M55 150 H91 L90 166 H54 Z" fill={p.a} />
            <path d="M109 150 H145 L146 166 H110 Z" fill={p.a} />
          </>
        )}
        {shorts && (
          <>
            <path d="M53 108 H95 L94 118 H52 Z" fill={p.a} />
            <path d="M105 108 H147 L148 118 H106 Z" fill={p.a} />
          </>
        )}
        <path d="M100 50 V80" stroke={p.l} strokeWidth={2} />
      </Shape>
      <path d="M62 36 H138 V50 H62 Z" fill={p.v === 1 ? p.a : p.m} {...S} />
      <path d="M96 50 L92 64 M104 50 L108 64" stroke={p.c} strokeWidth={2.5} strokeLinecap="round" />
    </g>
  );
}

function Jacket({ p }: { p: Paint }) {
  const body = 'M74 46 L54 52 C42 58 36 70 34 86 L26 150 L46 153 L56 98 V162 H144 V98 L154 153 L174 150 L166 86 C164 70 158 58 146 52 L126 46 C118 52 82 52 74 46 Z';
  return (
    <>
      <path d="M72 48 C68 30 82 20 100 20 C118 20 132 30 128 48 Z" fill={p.v === 2 ? p.a : p.m} {...S} />
      <path d="M80 48 C80 36 90 30 100 30 C110 30 120 36 120 48 Z" fill="rgba(0,0,0,0.22)" />
      <Shape d={body} fill={p.m}>
        {p.v === 0 && <path d="M50 84 L100 104 L150 84 V98 L100 118 L50 98 Z" fill={p.a} />}
        {p.v === 1 && (
          <>
            <path d="M27 142 L47 145 L46 153 L26 150 Z" fill={p.a} />
            <path d="M153 145 L173 142 L174 150 L154 153 Z" fill={p.a} />
            <path d="M56 152 H144 V162 H56 Z" fill={p.a} />
          </>
        )}
        <path d="M64 132 L80 127 M136 132 L120 127" stroke={p.l} strokeWidth={2.5} strokeLinecap="round" />
        <path d="M56 98 V112 M144 98 V112" stroke={p.l} strokeWidth={2} />
      </Shape>
      <path d="M100 50 V162" stroke={INK} strokeWidth={2} />
      <rect x={97} y={60} width={6} height={11} rx={2} fill={p.c} {...thin} />
    </>
  );
}

// ───────── 모자 ─────────
function Cap({ p }: { p: Paint }) {
  const dome = 'M48 120 C48 80 72 56 100 56 C128 56 152 80 152 120 Z';
  return (
    <g transform="translate(0 6)">
      <Shadow cy={146} rx={58} />
      <Shape d={dome} fill={p.m}>
        {p.v === 2 && (
          <>
            <path d="M48 120 C48 92 58 72 74 62 C72 80 72 100 74 118 Z" fill={p.a} />
            <path d="M152 120 C152 92 142 72 126 62 C128 80 128 100 126 118 Z" fill={p.a} />
          </>
        )}
        <path d="M100 58 C86 74 76 96 74 118 M100 58 C114 74 124 96 126 118" fill="none" stroke={p.l} strokeWidth={2} />
      </Shape>
      {p.v === 0 ? (
        <>
          <circle cx={100} cy={93} r={13} fill={p.a} {...thin} />
          <Letter x={100} y={93.5} size={14} fill={INK} ch={p.letter} />
        </>
      ) : (
        <Letter x={100} y={95} size={18} fill={p.v === 2 ? p.c : p.a} ch={p.letter} />
      )}
      <path d="M42 120 C62 110 138 110 158 120 C152 142 48 142 42 120 Z" fill={p.v === 1 ? p.a : p.m} {...S} />
      <path d="M52 124 C70 132 130 132 148 124" fill="none" stroke={p.v === 1 ? 'rgba(0,0,0,0.25)' : p.l} strokeWidth={1.5} strokeDasharray="3 3" />
      <circle cx={100} cy={56} r={5} fill={p.m} {...thin} />
    </g>
  );
}

/** 러닝캡은 옆모습 — 낮은 크라운과 길고 납작한 챙 */
function RunCap({ p }: { p: Paint }) {
  const crown = 'M40 120 C40 86 62 66 94 66 C124 66 144 86 146 116 L146 120 Z';
  return (
    <g transform="translate(-14 6)">
      <Shadow cx={114} cy={140} rx={74} />
      <Shape d={crown} fill={p.m}>
        {p.v === 0 && <path d="M38 106 H148 V120 H38 Z" fill={p.a} />}
        {[0, 1, 2, 3, 4].map((i) => (
          <circle key={i} cx={64 + i * 14} cy={p.v === 0 ? 94 : 100} r={p.v === 2 ? 3 : 2} fill={p.v === 2 ? p.a : p.l} />
        ))}
        <path d="M94 68 C90 84 94 104 104 120" fill="none" stroke={p.l} strokeWidth={1.5} />
        <path d="M40 112 H54 V120 H40 Z" fill={p.c} />
      </Shape>
      {p.v !== 0 && <Letter x={120} y={98} size={13} fill={p.c} ch={p.letter} />}
      <path d="M138 112 C156 110 180 114 188 122 C182 128 156 128 136 124 Z" fill={p.v === 1 ? p.a : p.m} {...S} />
    </g>
  );
}

function Bucket({ p }: { p: Paint }) {
  const crown = 'M66 106 C64 78 76 60 100 60 C124 60 136 78 134 106 Z';
  return (
    <>
      <Shadow cy={150} rx={70} />
      <path d="M64 100 H136 L168 132 C142 144 58 144 32 132 Z" fill={p.v === 2 ? p.a : p.m} {...S} />
      {p.v === 1 &&
        ['M44 131 C70 139 130 139 156 131', 'M54 123 C76 130 124 130 146 123', 'M62 115 C80 120 120 120 138 115'].map((d) => (
          <path key={d} d={d} fill="none" stroke={p.l} strokeWidth={1.5} strokeDasharray="3 3" />
        ))}
      <Shape d={crown} fill={p.m}>
        <path d="M60 92 H140 V106 H60 Z" fill={p.v === 0 ? p.a : p.c} />
        <path d="M80 66 C90 62 110 62 120 66" stroke={p.l} strokeWidth={2} fill="none" />
      </Shape>
      {p.v !== 0 && <Letter x={100} y={79} size={13} fill={p.c} ch={p.letter} />}
    </>
  );
}

// ───────── 공 ─────────
const pentagon = (cx: number, cy: number, r: number, rot: number) =>
  Array.from({ length: 5 }, (_, k) => {
    const t = ((rot + k * 72) * Math.PI) / 180;
    return `${(cx + r * Math.cos(t)).toFixed(1)},${(cy + r * Math.sin(t)).toFixed(1)}`;
  }).join(' ');

function SoccerBall({ p }: { p: Paint }) {
  const clip = `${p.uid}-ball`;
  const seam = p.m === PRODUCT_COLORS['블랙'] || p.m === PRODUCT_COLORS['네이비'] ? 'rgba(255,255,255,0.6)' : INK;
  return (
    <>
      <Shadow cy={166} rx={52} />
      <defs>
        <clipPath id={clip}>
          <circle cx={100} cy={100} r={60} />
        </clipPath>
      </defs>
      <circle cx={100} cy={100} r={60} fill={p.m} />
      <g clipPath={`url(#${clip})`}>
        {[0, 1, 2, 3, 4].map((k) => {
          const t = ((-90 + k * 72) * Math.PI) / 180;
          const t2 = ((-90 + 36 + k * 72) * Math.PI) / 180;
          return (
            <g key={k}>
              <path d={`M${100 + 18 * Math.cos(t)} ${100 + 18 * Math.sin(t)} L${100 + 38 * Math.cos(t)} ${100 + 38 * Math.sin(t)}`} stroke={seam} strokeWidth={1.5} />
              <polygon points={pentagon(100 + 58 * Math.cos(t2), 100 + 58 * Math.sin(t2), 18, -90 + 36 + k * 72 + 180)} fill={p.v === 2 ? p.a : p.c} stroke={seam} strokeWidth={1.5} />
            </g>
          );
        })}
        {p.v === 0 && <path d="M40 128 C80 112 120 150 162 124" fill="none" stroke={p.a} strokeWidth={7} />}
      </g>
      <polygon points={pentagon(100, 100, 18, -90)} fill={p.v === 1 ? p.a : p.c} stroke={seam} strokeWidth={1.5} />
      <circle cx={100} cy={100} r={60} fill="none" {...S} />
      <path d="M62 66 C70 54 84 46 100 44" fill="none" stroke="#fff" strokeOpacity={0.55} strokeWidth={4} strokeLinecap="round" />
    </>
  );
}

function Basketball({ p }: { p: Paint }) {
  const dark = DARK_COLORS.has(p.m);
  const seam = p.v === 0 ? p.a : dark ? 'rgba(255,255,255,0.75)' : INK;
  return (
    <>
      <Shadow cy={166} rx={52} />
      <circle cx={100} cy={100} r={60} fill={p.m} />
      {p.v === 2 &&
        Array.from({ length: 49 }, (_, i) => {
          const x = 52 + (i % 7) * 16;
          const y = 52 + Math.floor(i / 7) * 16;
          return (x - 100) ** 2 + (y - 100) ** 2 < 56 * 56 ? <circle key={i} cx={x} cy={y} r={1.6} fill={p.l} /> : null;
        })}
      {p.v === 1 && <path d="M47 72 A60 60 0 0 1 153 72 L144 80 A50 50 0 0 0 56 80 Z" fill={p.a} />}
      <path d="M100 40 V160 M40 100 H160 M62 54 C84 78 84 122 62 146 M138 54 C116 78 116 122 138 146" fill="none" stroke={seam} strokeWidth={p.v === 0 ? 3.5 : 2.5} />
      <circle cx={100} cy={100} r={60} fill="none" {...S} />
      <path d="M60 62 C68 52 80 46 92 44" fill="none" stroke="#fff" strokeOpacity={0.5} strokeWidth={4} strokeLinecap="round" />
    </>
  );
}

// ───────── 보호대·양말 ─────────
function ShinGuard({ p }: { p: Paint }) {
  const d = 'M70 36 C86 30 114 30 130 36 C136 70 134 120 120 158 C110 166 90 166 80 158 C66 120 64 70 70 36 Z';
  return (
    <>
      <Shadow cy={170} rx={40} />
      <Shape d={d} fill={p.m}>
        {p.v === 0 && <path d="M95 33 C98 32 102 32 105 33 L104 163 C101 164 99 164 96 163 Z" fill={p.a} />}
        {p.v === 1 && <path d="M78 46 C90 41 110 41 122 46 C126 74 124 114 114 146 C107 152 93 152 86 146 C76 114 74 74 78 46 Z" fill="none" stroke={p.a} strokeWidth={5} />}
        {p.v === 2 &&
          [0, 1, 2, 3, 4].map((r) => (
            <g key={r}>
              <rect x={82} y={66 + r * 16} width={12} height={5} rx={2.5} fill={p.a} />
              <rect x={106} y={66 + r * 16} width={12} height={5} rx={2.5} fill={p.a} />
            </g>
          ))}
        <path d="M74 46 C88 41 112 41 126 46" stroke={p.l} strokeWidth={2} fill="none" />
      </Shape>
      <Letter x={100} y={p.v === 2 ? 52 : 62} size={14} fill={p.v === 0 ? INK : p.c} ch={p.letter} />
    </>
  );
}

function KneePad({ p }: { p: Paint }) {
  const d = 'M62 40 C76 36 124 36 138 40 C132 80 132 120 138 160 C124 164 76 164 62 160 C68 120 68 80 62 40 Z';
  return (
    <>
      <Shadow cy={170} rx={48} />
      <Shape d={d} fill={p.m}>
        {p.v === 1 && (
          <>
            <path d="M60 40 H140 V54 H60 Z" fill={p.a} />
            <path d="M60 146 H140 V162 H60 Z" fill={p.a} />
          </>
        )}
        <path d="M65 54 C78 50 122 50 135 54 M65 146 C78 150 122 150 135 146" fill="none" stroke={p.l} strokeWidth={2} />
      </Shape>
      <ellipse cx={100} cy={100} rx={28} ry={32} fill={p.v === 0 ? p.a : p.m} {...S} />
      <path d="M86 84 L100 76 L114 84 V100 L100 108 L86 100 Z M100 108 V124 M86 100 L76 106 M114 100 L124 106" fill="none" stroke={p.v === 0 ? 'rgba(0,0,0,0.35)' : p.l} strokeWidth={1.8} />
      {p.v === 2 && <ellipse cx={100} cy={100} rx={22} ry={26} fill="none" stroke={p.a} strokeWidth={4} />}
    </>
  );
}

const SOCK = 'M82 28 H126 V118 C126 130 134 136 150 140 C168 144 172 160 160 168 C150 175 118 172 96 164 C84 159 82 150 82 136 Z';

function Sock({ p, back }: { p: Paint; back?: boolean }) {
  return (
    <g transform={back ? 'translate(-24 6)' : undefined}>
      <Shape d={SOCK} fill={p.m}>
        {p.v === 0 && (
          <>
            <path d="M82 52 H126 V60 H82 Z" fill={p.a} />
            <path d="M82 66 H126 V74 H82 Z" fill={p.a} />
          </>
        )}
        {p.v === 1 && <path d="M82 28 H126 V44 H82 Z" fill={p.a} />}
        {p.v === 2 && (
          <>
            <path d="M82 126 V136 C82 150 84 159 96 164 C101 156 101 140 96 126 Z" fill={p.a} />
            <path d="M150 140 C168 144 172 160 160 168 C156 170 150 171 144 171 C150 160 151 148 150 140 Z" fill={p.a} />
          </>
        )}
        {[90, 98, 106, 114].map((x) => (
          <path key={x} d={`M${x} 30 V42`} stroke={p.v === 1 ? 'rgba(0,0,0,0.25)' : p.l} strokeWidth={1.5} />
        ))}
        <path d="M82 44 H126" stroke={INK} strokeWidth={1.5} />
        {back && <path d={SOCK} fill="rgba(0,0,0,0.14)" />}
      </Shape>
    </g>
  );
}

// ───────── 기타 용품 ─────────
function Bag({ p }: { p: Paint }) {
  const body = 'M50 80 H150 C168 80 178 94 178 116 C178 138 168 152 150 152 H50 C32 152 22 138 22 116 C22 94 32 80 50 80 Z';
  return (
    <>
      <Shadow cy={160} rx={76} />
      <path d="M78 82 C78 52 122 52 122 82" fill="none" stroke={INK} strokeWidth={10} strokeLinecap="round" />
      <path d="M78 82 C78 52 122 52 122 82" fill="none" stroke={p.v === 0 ? p.a : p.m} strokeWidth={5} strokeLinecap="round" />
      <Shape d={body} fill={p.m}>
        {p.v === 0 && (
          <>
            <path d="M50 80 C32 80 22 94 22 116 C22 138 32 152 50 152 C58 140 60 92 50 80 Z" fill={p.a} />
            <path d="M150 80 C168 80 178 94 178 116 C178 138 168 152 150 152 C142 140 140 92 150 80 Z" fill={p.a} />
          </>
        )}
        {p.v === 1 && <path d="M24 132 H176 C172 144 163 152 150 152 H50 C37 152 28 144 24 132 Z" fill={p.a} />}
        {p.v === 2 && <rect x={70} y={106} width={60} height={34} rx={8} fill={p.a} {...thin} />}
        <path d="M50 80 C58 92 58 140 50 152 M150 80 C142 92 142 140 150 152" fill="none" stroke={p.l} strokeWidth={2} />
      </Shape>
      <path d="M50 90 C80 86 120 86 150 90" fill="none" stroke={INK} strokeWidth={1.5} strokeDasharray="4 3" />
      <rect x={146} y={86} width={6} height={10} rx={2} fill={p.c} {...thin} />
      <Letter x={100} y={p.v === 2 ? 123 : 116} size={18} fill={p.v === 2 ? INK : p.c} ch={p.letter} />
    </>
  );
}

function Bottle({ p }: { p: Paint }) {
  return (
    <>
      <Shadow cy={170} rx={40} />
      <path d="M92 28 C92 14 108 14 108 28" fill="none" stroke={INK} strokeWidth={4} />
      <rect x={84} y={42} width={32} height={16} fill={p.m} {...S} />
      <rect x={78} y={24} width={44} height={22} rx={6} fill={p.v === 0 ? p.a : '#2a2a2e'} {...S} />
      <rect x={70} y={56} width={60} height={110} rx={16} fill={p.m} />
      {p.v === 1 && <rect x={70} y={92} width={60} height={34} fill={p.a} />}
      {p.v === 2 && (
        <>
          <path d="M70 148 H130 V150 C130 159 123 166 114 166 H86 C77 166 70 159 70 150 Z" fill={p.a} />
          {[124, 132, 140].map((y) => (
            <path key={y} d={`M72 ${y} H128`} stroke={p.l} strokeWidth={2} />
          ))}
        </>
      )}
      {p.v !== 1 && <path d="M70 92 H130 M70 126 H130" stroke={p.l} strokeWidth={1.5} />}
      <rect x={70} y={56} width={60} height={110} rx={16} fill="none" {...S} />
      <Letter x={100} y={109} size={18} fill={p.v === 1 ? INK : p.c} ch={p.letter} />
      <path d="M80 70 V84 M80 134 V150" stroke="#fff" strokeOpacity={0.5} strokeWidth={5} strokeLinecap="round" />
    </>
  );
}

const GLOVE =
  'M66 164 V108 C58 102 50 92 46 82 C44 74 52 70 58 76 L70 90 V50 C70 42 82 42 82 50 V84 H84 V40 C84 32 96 32 96 40 V84 H98 V44 C98 36 110 36 110 44 V86 H112 V56 C112 48 124 48 124 56 V122 C124 140 120 152 118 164 Z';

function Glove({ p, transform, back }: { p: Paint; transform: string; back?: boolean }) {
  return (
    <g transform={transform}>
      <Shape d={GLOVE} fill={p.m}>
        {p.v === 0 && <path d="M66 144 H121 L118 164 H66 Z" fill={p.a} />}
        {p.v === 1 &&
          [
            [71, 86],
            [85, 86],
            [99, 88],
            [113, 90],
          ].map(([x, y]) => <rect key={x} x={x} y={y} width={10} height={10} rx={3} fill={p.a} />)}
        {p.v === 2 &&
          [70, 84, 98, 112].map((x, i) => (
            <path key={x} d={`M${x} ${[58, 48, 52, 64][i]} V${[50, 40, 44, 56][i]} C${x} ${[42, 32, 36, 48][i]} ${x + 12} ${[42, 32, 36, 48][i]} ${x + 12} ${[50, 40, 44, 56][i]} V${[58, 48, 52, 64][i]} Z`} fill={p.a} />
          ))}
        <path d="M66 144 H121" stroke={p.v === 0 ? INK : p.l} strokeWidth={1.5} />
        {back && <path d={GLOVE} fill="rgba(0,0,0,0.14)" />}
      </Shape>
    </g>
  );
}

function Gloves({ p }: { p: Paint }) {
  return (
    <>
      <Shadow cy={170} rx={70} />
      <Glove p={p} transform="translate(221 0) scale(-1 1)" back />
      <Glove p={p} transform="translate(-21 0)" />
      <Letter x={73} y={124} size={14} fill={p.v === 0 ? p.c : p.a} ch={p.letter} />
    </>
  );
}

function Item({ kind, p }: { kind: ArtKind; p: Paint }) {
  switch (kind) {
    case 'run':
    case 'high':
    case 'cleat':
    case 'train':
      return <Shoe p={p} kind={kind} />;
    case 'tee':
      return (
        <>
          <Shadow cy={172} rx={60} />
          <Tee p={p} />
        </>
      );
    case 'pants':
      return (
        <>
          <Shadow cy={172} rx={52} />
          <Pants p={p} />
        </>
      );
    case 'set':
      return (
        <>
          <Shadow cy={162} rx={76} />
          <g transform="translate(6 22) scale(0.62)">
            <Tee p={p} />
          </g>
          <g transform="translate(84 46) scale(0.66)">
            <Pants p={p} noShorts />
          </g>
        </>
      );
    case 'jacket':
      return (
        <>
          <Shadow cy={172} rx={70} />
          <Jacket p={p} />
        </>
      );
    case 'cap':
      return <Cap p={p} />;
    case 'runcap':
      return <RunCap p={p} />;
    case 'bucket':
      return <Bucket p={p} />;
    case 'soccer':
      return <SoccerBall p={p} />;
    case 'shin':
      return <ShinGuard p={p} />;
    case 'socks':
      return (
        <>
          <Shadow cy={176} rx={58} />
          <Sock p={p} back />
          <Sock p={p} />
        </>
      );
    case 'basket':
      return <Basketball p={p} />;
    case 'knee':
      return <KneePad p={p} />;
    case 'bag':
      return <Bag p={p} />;
    case 'bottle':
      return <Bottle p={p} />;
    case 'gloves':
      return <Gloves p={p} />;
  }
}

function Backdrop({ s }: { s: ArtSpec }) {
  return (
    <>
      <rect width={200} height={200} fill={s.background} />
      {s.pattern === 0 && <circle cx={168} cy={30} r={70} fill="#fff" fillOpacity={0.55} />}
      {s.pattern === 1 &&
        Array.from({ length: 19 }, (_, i) => <path key={i} d={`M${i * 22 - 200} 0 L${i * 22} 200`} stroke="#000" strokeOpacity={0.06} strokeWidth={8} />)}
      {s.pattern === 2 &&
        Array.from({ length: 100 }, (_, i) => <circle key={i} cx={10 + (i % 10) * 20} cy={10 + Math.floor(i / 10) * 20} r={2} fill="#000" fillOpacity={0.12} />)}
      {s.pattern === 3 && <circle cx={22} cy={192} r={96} fill="none" stroke={s.accent} strokeOpacity={0.22} strokeWidth={16} />}
      <rect x={14} y={14} width={20} height={4} fill={s.accent} />
    </>
  );
}

/** 상세 화면 썸네일용 보기 — 0 정면, 1 반대쪽(신발) 또는 오른쪽 기울임, 2 확대, 3 왼쪽 기울임 */
const SHOES: ArtKind[] = ['run', 'high', 'cleat', 'train'];
const MIRROR = 'translate(200 0) scale(-1 1)';
const viewTransform = (view: number, s: ArtSpec) => {
  const shoe = SHOES.includes(s.kind);
  const turned = shoe && s.mirrored !== (view === 1); // 신발: 기본 방향과 반대쪽 보기
  const base = [undefined, shoe ? undefined : 'translate(100 100) rotate(10) scale(0.86) translate(-100 -100)', 'translate(-70 -70) scale(1.7)', 'translate(100 100) rotate(-12) scale(0.86) translate(-100 -100)'][view];
  return [turned ? MIRROR : undefined, base].filter(Boolean).join(' ') || undefined;
};

export interface ProductArtProps {
  productId: number;
  categoryId: number;
  color?: string | null;
  artIndex?: number | null;
  brand?: string;
  view?: number;
}

export function ProductArt({ productId, categoryId, color, artIndex, brand, view = 0 }: ProductArtProps) {
  const uid = useId().replace(/[^a-zA-Z0-9_-]/g, '');
  const s = artSpec(productId, categoryId, color, artIndex);
  const dark = DARK_COLORS.has(s.main);
  const p: Paint = {
    m: s.main,
    a: s.accent,
    c: dark ? '#f5f5f0' : INK,
    l: dark ? 'rgba(255,255,255,0.5)' : 'rgba(0,0,0,0.25)',
    v: s.variant,
    letter: (brand ?? 'S').charAt(0).toUpperCase(),
    uid,
  };
  return (
    <svg viewBox="0 0 200 200" width="100%" height="100%" aria-hidden="true" focusable="false" data-art={artKey(s)}>
      <Backdrop s={s} />
      <g transform={viewTransform(view, s)}>
        <Item kind={s.kind} p={p} />
      </g>
    </svg>
  );
}
