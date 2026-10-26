import {
  Atom,
  BarChart3,
  BookOpen,
  Calculator,
  Clock,
  FlaskConical,
  Globe2,
  GraduationCap,
  MessageSquare,
  Microscope,
  Monitor,
  Music,
  Palette,
  Trophy,
  type LucideIcon,
} from 'lucide-react'

/**
 * The artwork of the public pages, all drawn here: a sheet of paper, the
 * subjects of a school joined in a network, hand-drawn books and a desk lamp,
 * and the brand's blue in the corners. Original vector art, so nothing to
 * license or download, and sharp at any size.
 *
 * <p>Only the landing page and the sign-in frame use it. Inside the app the
 * background stays plain so staff look at their work, not the wallpaper; every
 * piece carries {@code data-illustration} so a test can hold that line.
 *
 * <p>Purely decorative: every piece is hidden from assistive technology.
 *
 * <p>Its colours are {@code --efs-scene-*} settings that fall back to the
 * light artwork's own colours. Dark mode sets them (in index.css), so the
 * same drawings sit on a dark sheet instead of a bright one.
 */

/** The scene's colours: light by default, dark when dark mode sets them. */
const SCENE = {
  corner: 'var(--efs-scene-corner, var(--color-brand-700))',
  paper: 'var(--efs-scene-paper, #f4f5f8)',
  line: 'var(--efs-scene-line, #c7ccd6)',
  dot: 'var(--efs-scene-dot, #d5d9e1)',
  bubble: 'var(--efs-scene-bubble, #dfe3ea)',
  icon: 'var(--efs-scene-icon, #a8afbd)',
  ink: 'var(--efs-scene-ink, #334155)',
  pageLine: 'var(--efs-scene-page-line, #475569)',
  softLine: 'var(--efs-scene-soft-line, #64748b)',
  page: 'var(--efs-scene-page, #ffffff)',
  pageAlt: 'var(--efs-scene-page-alt, #f8fafc)',
}

/** A paper grain, as a tiny SVG noise filter, laid over the page colour. */
const PAPER_GRAIN =
  "url(\"data:image/svg+xml;utf8,<svg xmlns='http://www.w3.org/2000/svg' width='160' height='160'><filter id='n'><feTurbulence type='fractalNoise' baseFrequency='0.9' numOctaves='3' stitchTiles='stitch'/><feColorMatrix values='0 0 0 0 0.35  0 0 0 0 0.37  0 0 0 0 0.42  0 0 0 0.09 0'/></filter><rect width='100%' height='100%' filter='url(%23n)'/></svg>\")"

/** The subjects around the network: angle in degrees, ring, and icon. */
const NODES: { a: number; r: number; icon: LucideIcon }[] = [
  { a: -158, r: 420, icon: MessageSquare },
  { a: -140, r: 300, icon: Trophy },
  { a: -96, r: 400, icon: Monitor },
  { a: -62, r: 430, icon: BarChart3 },
  { a: -82, r: 170, icon: Clock },
  { a: -32, r: 300, icon: Calculator },
  { a: -8, r: 470, icon: Monitor },
  { a: 172, r: 170, icon: Globe2 },
  { a: 186, r: 430, icon: Music },
  { a: 14, r: 300, icon: Atom },
  { a: 30, r: 450, icon: Microscope },
  { a: 152, r: 300, icon: FlaskConical },
  { a: 58, r: 330, icon: BookOpen },
  { a: 120, r: 440, icon: Palette },
  { a: 92, r: 230, icon: GraduationCap },
]

const CX = 700
const CY = 420

function at(a: number, r: number) {
  const rad = (a * Math.PI) / 180
  return { x: CX + r * Math.cos(rad), y: CY + r * Math.sin(rad) }
}

/** The page itself: paper, its grain, and the blue showing at two corners. */
export function PaperBackdrop({ shape = 'h-[118%] w-[150%] rotate-[22deg] max-md:w-[320%]' }: {
  /**
   * The oval's size and tilt: a wide, short band needs a flatter one, or the blue swallows it.
   * A phone is tall and narrow, so by default the oval widens there and the blue stays in the corners.
   */
  shape?: string
}) {
  return (
    <div aria-hidden="true" data-illustration="" className="pointer-events-none absolute inset-0 -z-10 overflow-hidden" style={{ background: SCENE.corner }}>
      {/* A tilted oval of paper leaves the brand blue at the top right and bottom left. */}
      <div className={`absolute left-1/2 top-1/2 -translate-x-1/2 -translate-y-1/2 rounded-[50%] ${shape}`} style={{ background: SCENE.paper }}>
        <div className="absolute inset-0 rounded-[50%]" style={{ backgroundImage: PAPER_GRAIN }} />
      </div>
    </div>
  )
}

/** The subjects of a school, as grey bubbles on rings, joined by thin lines. */
export function SubjectNetwork({ className = '' }: { className?: string }) {
  return (
    <svg
      aria-hidden="true"
      data-illustration=""
      viewBox="0 0 1400 840"
      preserveAspectRatio="xMidYMid slice"
      className={`pointer-events-none absolute inset-0 -z-10 size-full ${className}`}
    >
      <g fill="none" strokeWidth="1.5" style={{ stroke: SCENE.line }}>
        {[170, 300, 430, 560].map((r) => (
          <circle key={r} cx={CX} cy={CY} r={r} opacity={r === 560 ? 0.6 : 0.85} />
        ))}
      </g>
      {NODES.map((node, i) => {
        const p = at(node.a, node.r)
        const inner = at(node.a + (i % 2 ? 9 : -9), node.r - 110)
        const Icon = node.icon
        return (
          <g key={i}>
            <line x1={p.x} y1={p.y} x2={inner.x} y2={inner.y} strokeWidth="1.5" style={{ stroke: SCENE.line }} />
            <circle cx={inner.x} cy={inner.y} r="9" style={{ fill: SCENE.dot }} />
            <circle cx={p.x} cy={p.y} r="40" style={{ fill: SCENE.bubble }} />
            <Icon x={p.x - 20} y={p.y - 20} size={40} strokeWidth={1.75} style={{ stroke: SCENE.icon }} />
          </g>
        )
      })}
    </svg>
  )
}

/** One closed book on its side: cover, spine band and the lines of its pages. */
function Book({ x, y, w, h, tilt = 0, cover = SCENE.page, band }: {
  x: number; y: number; w: number; h: number; tilt?: number; cover?: string; band?: string
}) {
  const pages = Math.max(2, Math.floor(h / 6))
  return (
    <g transform={`rotate(${tilt} ${x + w / 2} ${y + h / 2})`}>
      <rect x={x} y={y} width={w} height={h} rx="5" strokeWidth="2.2" style={{ fill: cover, stroke: SCENE.ink }} />
      {/* The pages, seen from the side. */}
      <rect x={x + w - 26} y={y + 4} width="22" height={h - 8} rx="3" strokeWidth="1.6" style={{ fill: SCENE.page, stroke: SCENE.ink }} />
      {Array.from({ length: pages }, (_, i) => (
        <line key={i} x1={x + w - 24} x2={x + w - 6} y1={y + 6 + ((h - 12) / pages) * (i + 0.5)} y2={y + 6 + ((h - 12) / pages) * (i + 0.5)}
          strokeWidth="0.9" style={{ stroke: SCENE.pageLine }} />
      ))}
      {band && <rect x={x + 18} y={y + 3} width="14" height={h - 6} fill={band} opacity="0.9" />}
      <line x1={x + 6} x2={x + w - 34} y1={y + h - 5} y2={y + h - 5} strokeWidth="1.2" opacity="0.6" style={{ stroke: SCENE.ink }} />
    </g>
  )
}

/** A tall, slightly untidy stack of books, drawn as if by hand. */
export function BookStack({ className = '' }: { className?: string }) {
  return (
    <svg aria-hidden="true" data-illustration="" viewBox="0 0 280 420" className={`pointer-events-none ${className}`}>
      <Book x={10} y={20} w={190} h={52} tilt={-3} />
      <Book x={0} y={74} w={250} h={58} tilt={1.5} band="#c7d2fe" />
      <Book x={18} y={134} w={200} h={46} tilt={-2} />
      <Book x={4} y={182} w={240} h={56} tilt={2} cover={SCENE.pageAlt} band="#99f6e4" />
      <Book x={22} y={240} w={210} h={44} tilt={-1.5} />
      <Book x={0} y={286} w={262} h={60} tilt={1} band="#fde68a" />
      <Book x={12} y={348} w={236} h={56} tilt={-1} />
    </svg>
  )
}

/** An open book resting on a smaller pile: the right-hand corner of the page. */
export function OpenBooks({ className = '' }: { className?: string }) {
  return (
    <svg aria-hidden="true" data-illustration="" viewBox="0 0 320 300" className={`pointer-events-none ${className}`}>
      <Book x={40} y={196} w={250} h={44} tilt={-2} band="#c7d2fe" />
      <Book x={58} y={242} w={230} h={50} tilt={1.5} />
      {/* The open book: two curved pages meeting at the spine. */}
      <g strokeWidth="2.2" strokeLinejoin="round" style={{ stroke: SCENE.ink }}>
        <path d="M30 150 Q100 120 165 158 L165 196 Q100 162 24 188 Z" style={{ fill: SCENE.page }} />
        <path d="M300 140 Q230 118 165 158 L165 196 Q232 160 306 178 Z" style={{ fill: SCENE.page }} />
        <path d="M165 158 L165 196" />
      </g>
      <g strokeWidth="1" style={{ stroke: SCENE.softLine }}>
        {[0, 1, 2, 3, 4].map((i) => (
          <g key={i}>
            <path d={`M44 ${158 + i * 6} Q100 ${134 + i * 6} 152 ${160 + i * 6}`} fill="none" />
            <path d={`M178 ${160 + i * 6} Q232 ${132 + i * 6} 290 ${150 + i * 6}`} fill="none" />
          </g>
        ))}
      </g>
      {/* A pencil laid across it. */}
      <g transform="rotate(-18 210 120)">
        <rect x="150" y="112" width="110" height="12" rx="2" fill="#fcd34d" strokeWidth="1.8" style={{ stroke: SCENE.ink }} />
        <path d="M260 112 L278 118 L260 124 Z" fill="#fde68a" strokeWidth="1.8" style={{ stroke: SCENE.ink }} strokeLinejoin="round" />
        <rect x="140" y="112" width="12" height="12" rx="2" fill="#fda4af" strokeWidth="1.8" style={{ stroke: SCENE.ink }} />
      </g>
    </svg>
  )
}

/** A green desk lamp on its cord, its bulb lit. */
export function DeskLamp({ className = '' }: { className?: string }) {
  return (
    <svg aria-hidden="true" data-illustration="" viewBox="0 0 120 220" className={`pointer-events-none ${className}`}>
      <line x1="60" y1="0" x2="60" y2="96" strokeWidth="2" style={{ stroke: SCENE.ink }} />
      {/* The glow, then the shade over the bulb. */}
      <circle cx="60" cy="170" r="44" fill="#fde047" opacity="0.25" />
      <path d="M38 132 Q60 88 82 132 Z" fill="#86efac" strokeWidth="2.2" strokeLinejoin="round" style={{ stroke: SCENE.ink }} />
      <path d="M22 160 Q60 108 98 160 Z" fill="#6ee7b7" strokeWidth="2.2" strokeLinejoin="round" style={{ stroke: SCENE.ink }} />
      <ellipse cx="60" cy="160" rx="38" ry="7" fill="#4ade80" strokeWidth="2" style={{ stroke: SCENE.ink }} />
      <circle cx="60" cy="170" r="12" fill="#fde047" strokeWidth="2" style={{ stroke: SCENE.ink }} />
      <path d="M55 168 L60 174 L65 166" fill="none" stroke="#b45309" strokeWidth="1.6" strokeLinecap="round" />
    </svg>
  )
}
