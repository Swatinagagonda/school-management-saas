import type { CSSProperties, ReactNode } from 'react'

/**
 * The home page's top picture (owner, 2026-11-07): an original isometric
 * campus on a round platform, drawn in code. Around it, the devices the app
 * runs on -- a tablet with the register, a phone with a message, a laptop
 * with a chart, a phone with a fee receipt -- notice bubbles, and small
 * school icons in circles, over a pale sunburst. The devices and bubbles
 * drift a little; anyone who turns motion off sees them still.
 */
export function CampusScene({ className }: { className?: string }) {
  return (
    <svg viewBox="0 0 560 560" className={className} role="img"
      aria-label="A school campus on a round platform, with a tablet, phones and a laptop showing the app around it">
      <defs>
        <radialGradient id="cs-sun" cx="50%" cy="45%" r="55%">
          <stop offset="0" stopColor="#fffbe8" />
          <stop offset="0.6" stopColor="#e6f6f4" />
          <stop offset="1" stopColor="#d7eef0" />
        </radialGradient>
        <linearGradient id="cs-rim" x1="0" x2="0" y1="0" y2="1">
          <stop offset="0" stopColor="#8fb3dc" />
          <stop offset="1" stopColor="#5e88c2" />
        </linearGradient>
        <clipPath id="cs-circle"><circle cx="280" cy="250" r="235" /></clipPath>
      </defs>

      {/* sunburst */}
      <circle cx="280" cy="250" r="235" fill="url(#cs-sun)" />
      <g clipPath="url(#cs-circle)" opacity="0.5">
        {Array.from({ length: 16 }, (_, i) => (
          <path key={i} d="M280 250 L268 -10 L292 -10 Z" fill="#ffffff" transform={`rotate(${i * 22.5} 280 250)`} />
        ))}
      </g>
      {([[120, 120, 10], [430, 150, 14], [470, 300, 9], [95, 300, 12], [210, 70, 8]] as const).map(([x, y, r]) => (
        <circle key={`${x}${y}`} cx={x} cy={y} r={r} fill="#ffffff" opacity="0.9" />
      ))}

      {/* small school icons in circles */}
      <IconBubble x={175} y={95} label="bus">
        <path d="M-14 -6 h22 a4 4 0 0 1 4 4 v10 h-26 z M-10 -3 h6 v5 h-6 z M-1 -3 h6 v5 h-6 z" fill="none" stroke="#2b3a67" strokeWidth="2" strokeLinejoin="round" />
        <circle cx="-8" cy="9" r="3" fill="none" stroke="#2b3a67" strokeWidth="2" /><circle cx="6" cy="9" r="3" fill="none" stroke="#2b3a67" strokeWidth="2" />
      </IconBubble>
      <IconBubble x={385} y={85} label="graduation cap">
        <path d="M-16 -2 L0 -10 L16 -2 L0 6 Z M-9 2 v7 q9 6 18 0 v-7 M16 -2 v10" fill="none" stroke="#2b3a67" strokeWidth="2" strokeLinejoin="round" />
      </IconBubble>
      <IconBubble x={495} y={225} label="book">
        <path d="M0 -8 q-8 -5 -16 -2 v18 q8 -3 16 2 q8 -5 16 -2 v-18 q-8 -3 -16 2 z M0 -8 v18" fill="none" stroke="#2b3a67" strokeWidth="2" strokeLinejoin="round" />
      </IconBubble>
      <IconBubble x={140} y={250} label="calendar">
        <rect x="-13" y="-10" width="26" height="22" rx="3" fill="none" stroke="#2b3a67" strokeWidth="2" />
        <path d="M-13 -3 h26 M-6 -14 v6 M6 -14 v6 M-6 4 l3 3 l6 -6" fill="none" stroke="#2b3a67" strokeWidth="2" strokeLinecap="round" />
      </IconBubble>

      {/* the round platform */}
      <ellipse cx="280" cy="398" rx="200" ry="100" fill="url(#cs-rim)" />
      <ellipse cx="280" cy="380" rx="200" ry="100" fill="#c9dcf2" />
      <ellipse cx="280" cy="380" rx="182" ry="90" fill="#dce8f6" stroke="#b7cbe6" strokeWidth="2" />
      {/* ring road */}
      <ellipse cx="280" cy="380" rx="158" ry="78" fill="none" stroke="#ffffff" strokeWidth="10" opacity="0.8" />
      {/* playground with a running track */}
      <ellipse cx="350" cy="410" rx="70" ry="34" fill="#a3d977" />
      <ellipse cx="350" cy="410" rx="56" ry="26" fill="none" stroke="#f3e2c3" strokeWidth="5" />
      <ellipse cx="350" cy="410" rx="40" ry="17" fill="#8fce62" />
      {/* main school building */}
      <Block x={210} y={360} w={70} d={38} h={70} top="#3563e9" left="#2348b8" right="#2f58d0" windows="#cfe0ff" />
      <path d="M210 290 L245 273 L280 290 L245 307 Z" fill="#f59e0b" />
      <path d="M245 266 L245 282" stroke="#64748b" strokeWidth="2" />
      <path d="M245 266 L259 270 L245 275 Z" fill="#ef4444" />
      {/* library and smaller blocks */}
      <Block x={150} y={380} w={46} d={30} h={44} top="#f97316" left="#c2560f" right="#e0660f" windows="#ffe1c2" />
      <Block x={290} y={350} w={40} d={26} h={52} top="#22c55e" left="#15803d" right="#16a34a" windows="#d4f7de" />
      <Block x={258} y={398} w={36} d={24} h={30} top="#8b5cf6" left="#6d28d9" right="#7c3aed" windows="#e7dcff" />
      {/* trees */}
      {([[140, 430], [175, 445], [420, 380], [440, 405], [225, 445]] as const).map(([x, y]) => (
        <g key={`t${x}${y}`}>
          <rect x={x - 1.5} y={y - 4} width="3" height="9" fill="#8b5e34" />
          <circle cx={x} cy={y - 10} r="9" fill="#3fa34d" />
          <circle cx={x - 3} cy={y - 13} r="5" fill="#57c463" />
        </g>
      ))}
      {/* children (small figures) and the school bus on the road */}
      {([[300, 445], [318, 452], [380, 440], [200, 420], [395, 360], [248, 452]] as const).map(([x, y]) => (
        <g key={`p${x}${y}`}><circle cx={x} cy={y - 9} r="3" fill="#2b4c8c" /><rect x={x - 2.5} y={y - 6} width="5" height="8" rx="2" fill="#2b4c8c" /></g>
      ))}
      <g>
        <path d="M104 382 L132 368 L146 375 L118 389 Z" fill="#fbbf24" />
        <path d="M104 382 L118 389 L118 398 L104 391 Z" fill="#f59e0b" />
        <path d="M118 389 L146 375 L146 384 L118 398 Z" fill="#fcd34d" />
        <circle cx="122" cy="398" r="2.5" fill="#1f2a44" /><circle cx="140" cy="389" r="2.5" fill="#1f2a44" />
      </g>

      {/* notice bubbles */}
      <Drift delay={-1}>
        <path d="M225 165 h70 a10 10 0 0 1 10 10 v26 a10 10 0 0 1 -10 10 h-46 l-14 14 l2 -14 h-12 a10 10 0 0 1 -10 -10 v-26 a10 10 0 0 1 10 -10 z" fill="#f59e0b" />
        <path d="M244 183 h44 M244 193 h30" stroke="#fff7e6" strokeWidth="4" strokeLinecap="round" />
      </Drift>
      <Drift delay={-3}>
        <path d="M318 140 h44 a8 8 0 0 1 8 8 v18 a8 8 0 0 1 -8 8 h-24 l-10 10 l2 -10 h-12 a8 8 0 0 1 -8 -8 v-18 a8 8 0 0 1 8 -8 z" fill="#fb923c" />
        <path d="M330 153 l6 6 l12 -12" stroke="#fff7e6" strokeWidth="4" fill="none" strokeLinecap="round" strokeLinejoin="round" />
      </Drift>

      {/* tablet: the day's register */}
      <Drift delay={-2}>
        <g transform="rotate(-14 110 150)">
          <rect x="40" y="105" width="140" height="92" rx="10" fill="#1f2433" />
          <rect x="50" y="113" width="120" height="76" rx="4" fill="#ffffff" />
          {[0, 1, 2, 3].map((i) => (
            <g key={i}>
              <rect x="58" y={121 + i * 17} width="58" height="7" rx="3" fill="#dbe4f5" />
              <circle cx="156" cy={124.5 + i * 17} r="5" fill={i === 2 ? '#f87171' : '#4ade80'} />
            </g>
          ))}
        </g>
      </Drift>

      {/* phone, top right: a message from school */}
      <Drift delay={-4}>
        <g transform="rotate(16 455 255)">
          <rect x="420" y="205" width="70" height="120" rx="12" fill="#3b2f5c" />
          <rect x="427" y="218" width="56" height="88" rx="4" fill="#ffffff" />
          <rect x="433" y="226" width="40" height="14" rx="6" fill="#e0e7ff" />
          <rect x="441" y="246" width="36" height="14" rx="6" fill="#c7d2fe" />
          <rect x="433" y="266" width="30" height="14" rx="6" fill="#e0e7ff" />
          <circle cx="455" cy="315" r="4" fill="#6b5b95" />
        </g>
      </Drift>

      {/* laptop, bottom right: a results chart */}
      <Drift delay={-5}>
        <g>
          <path d="M420 420 L520 380 L520 470 L420 510 Z" fill="#1f2433" />
          <path d="M428 424 L512 390 L512 462 L428 496 Z" fill="#dbe8ff" />
          <path d="M440 480 v-18 M456 474 v-28 M472 467 v-22 M488 461 v-36 M502 455 v-26" stroke="#3563e9" strokeWidth="7" strokeLinecap="round" />
          <path d="M400 512 L420 510 L520 470 L545 478 L440 522 Z" fill="#2b3142" />
        </g>
      </Drift>

      {/* phone, bottom left: a fee receipt */}
      <Drift delay={-6}>
        <g transform="translate(-22 -150) rotate(-16 76 481)">
          <rect x="40" y="420" width="72" height="122" rx="12" fill="#1f2433" />
          <rect x="47" y="433" width="58" height="90" rx="4" fill="#ffffff" />
          <text x="58" y="458" fontSize="16" fontWeight="700" fill="#16a34a">₹</text>
          <rect x="72" y="446" width="26" height="6" rx="3" fill="#dbe4f5" />
          <rect x="56" y="470" width="42" height="5" rx="2.5" fill="#e2e8f0" />
          <rect x="56" y="481" width="34" height="5" rx="2.5" fill="#e2e8f0" />
          <rect x="56" y="498" width="42" height="12" rx="6" fill="#22c55e" />
        </g>
      </Drift>
    </svg>
  )
}

/** A gentle drift, a little out of step from piece to piece. */
function Drift({ delay, children }: { delay: number; children: ReactNode }) {
  const style: CSSProperties = { animationDelay: `${delay}s`, transformBox: 'fill-box', transformOrigin: 'center' }
  return <g className="motion-safe:animate-float" style={style}>{children}</g>
}

function IconBubble({ x, y, label, children }: { x: number; y: number; label: string; children: ReactNode }) {
  return (
    <g transform={`translate(${x} ${y})`} aria-label={label}>
      <circle r="30" fill="#ffffff" />
      {children}
    </g>
  )
}

/** One isometric building: top, left and right faces, with rows of windows. */
function Block({ x, y, w, d, h, top, left, right, windows }: {
  x: number; y: number; w: number; d: number; h: number; top: string; left: string; right: string; windows: string
}) {
  const hw = w / 2
  const hd = d / 2
  // Ground corners: front (x, y), left (x - hw, y - hw/2), right (x + hd, y - hd/2), back.
  const front = [x, y]
  const leftC = [x - hw, y - hw / 2]
  const rightC = [x + hd, y - hd / 2]
  const back = [x - hw + hd, y - hw / 2 - hd / 2]
  const up = (p: number[]) => [p[0]!, p[1]! - h]
  const pts = (...ps: number[][]) => ps.map((p) => p.join(',')).join(' ')
  const rows = Math.max(1, Math.floor(h / 16))
  return (
    <g>
      <polygon points={pts(leftC, front, up(front), up(leftC))} fill={left} />
      <polygon points={pts(front, rightC, up(rightC), up(front))} fill={right} />
      <polygon points={pts(up(leftC), up(front), up(rightC), up(back))} fill={top} />
      {Array.from({ length: rows }, (_, r) => (
        <g key={r}>
          {[0.25, 0.6].map((t) => {
            const wx = leftC[0]! + (front[0]! - leftC[0]!) * t
            const wy = leftC[1]! + (front[1]! - leftC[1]!) * t - 10 - r * 16
            return <polygon key={t} points={pts([wx, wy], [wx + 7, wy + 3.5], [wx + 7, wy - 4.5], [wx, wy - 8])} fill={windows} opacity="0.85" />
          })}
          {[0.35].map((t) => {
            const wx = front[0]! + (rightC[0]! - front[0]!) * t
            const wy = front[1]! + (rightC[1]! - front[1]!) * t - 10 - r * 16
            return <polygon key={t} points={pts([wx, wy], [wx + 6, wy - 3], [wx + 6, wy - 11], [wx, wy - 8])} fill={windows} opacity="0.7" />
          })}
        </g>
      ))}
    </g>
  )
}
