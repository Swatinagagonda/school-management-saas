/**
 * Three original illustrations for the homepage, drawn in code in the site's
 * palette: flat, friendly, no text and no detailed faces, a few KB each.
 *
 * SWAP ME: media.ts says which one goes where, with its alt text. To use a
 * photo instead, give that entry an image `src` and media.ts's renderer uses
 * an <img>; nothing on the page changes.
 *
 * Motion: groups with class `efs-float` drift slowly and `efs-pulse` breathes
 * (index.css). Both stop under prefers-reduced-motion.
 */

const C = {
  navy: '#0f1e3d',
  navySoft: '#1e3a6e',
  blue: '#2563eb',
  blueSoft: '#bfdbfe',
  sky: '#e0f2fe',
  teal: '#0d9488',
  tealSoft: '#99f6e4',
  orange: '#f97316',
  orangeSoft: '#fed7aa',
  purple: '#7c3aed',
  purpleSoft: '#ddd6fe',
  cream: '#fff7ed',
  paper: '#ffffff',
  skin: '#c98b62',
  skinDark: '#8d5a3c',
  hair: '#2b1d16',
  wood: '#d9a066',
  woodDark: '#a86b3c',
  board: '#1f5f4c',
}

interface Props {
  title: string
  className?: string
}

/** A school building behind a classroom: a teacher at her desk, with cards floating up. */
export function HeroIllustration({ title, className }: Props) {
  return (
    <svg viewBox="0 0 560 420" role="img" className={className} data-illustration="hero">
      <title>{title}</title>
      <defs>
        <linearGradient id="efs-hero-bg" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stopColor={C.sky} />
          <stop offset="1" stopColor="#ccfbf1" />
        </linearGradient>
      </defs>
      <rect width="560" height="420" rx="36" fill="url(#efs-hero-bg)" />
      <circle cx="470" cy="70" r="34" fill={C.orangeSoft} />
      {/* The school building at the back. */}
      <g>
        <rect x="40" y="120" width="200" height="150" rx="8" fill={C.paper} />
        <path d="M30 128 140 62 250 128Z" fill={C.blue} />
        <rect x="128" y="34" width="4" height="34" fill={C.navySoft} />
        <path d="M132 36h26l-6 8 6 8h-26Z" fill={C.orange} />
        <circle cx="140" cy="100" r="11" fill={C.paper} />
        {[60, 100, 160, 200].map((x) => (
          <rect key={x} x={x} y="146" width="26" height="30" rx="4" fill={C.blueSoft} />
        ))}
        {[60, 200].map((x) => (
          <rect key={x} x={x} y="196" width="26" height="30" rx="4" fill={C.blueSoft} />
        ))}
        <rect x="118" y="206" width="44" height="64" rx="6" fill={C.teal} />
      </g>
      {/* The classroom in front. */}
      <rect x="190" y="150" width="330" height="230" rx="18" fill={C.cream} />
      <rect x="216" y="172" width="180" height="96" rx="8" fill={C.board} />
      <path d="M236 200h70M236 220h110M236 240h52" stroke={C.tealSoft} strokeWidth="5" strokeLinecap="round" opacity="0.8" />
      <rect x="216" y="268" width="180" height="6" rx="3" fill={C.woodDark} />
      {/* The teacher, seated behind her desk. */}
      <g>
        <rect x="402" y="236" width="70" height="66" rx="28" fill={C.purple} />
        <circle cx="437" cy="214" r="22" fill={C.skin} />
        <path d="M415 212c0-17 10-26 22-26s22 9 22 26c-6-8-14-12-22-12s-16 4-22 12Z" fill={C.hair} />
        <rect x="396" y="276" width="34" height="12" rx="6" fill={C.skin} transform="rotate(-12 413 282)" />
      </g>
      <rect x="350" y="292" width="160" height="18" rx="6" fill={C.wood} />
      <rect x="362" y="310" width="12" height="54" rx="4" fill={C.woodDark} />
      <rect x="486" y="310" width="12" height="54" rx="4" fill={C.woodDark} />
      <rect x="372" y="272" width="44" height="20" rx="3" fill={C.blue} />
      <rect x="378" y="266" width="44" height="8" rx="2" fill={C.orange} />
      <rect x="440" y="276" width="40" height="16" rx="3" fill={C.paper} />
      {/* A plant, and the floor. */}
      <rect x="214" y="330" width="30" height="34" rx="6" fill={C.orange} />
      <path d="M229 330c-14-10-16-26-6-34 6 10 8 22 6 34Zm0 0c12-12 26-12 30-4-10 6-20 6-30 4Z" fill={C.teal} />
      <rect x="190" y="362" width="330" height="18" rx="9" fill={C.wood} opacity="0.5" />
      {/* Cards floating up: a register ticked, a paid fee, a result. */}
      <g className="efs-float">
        <rect x="70" y="292" width="120" height="78" rx="14" fill={C.paper} stroke={C.blueSoft} strokeWidth="2" />
        {[312, 332, 352].map((y, i) => (
          <g key={y}>
            <circle cx="92" cy={y} r="7" fill={i === 2 ? C.orange : C.teal} />
            <rect x="106" y={y - 4} width={i === 1 ? 56 : 66} height="8" rx="4" fill={C.blueSoft} />
          </g>
        ))}
      </g>
      <g className="efs-float efs-float-delay">
        <rect x="300" y="40" width="112" height="84" rx="14" fill={C.paper} stroke={C.tealSoft} strokeWidth="2" />
        <circle cx="336" cy="82" r="22" fill="none" stroke={C.sky} strokeWidth="8" />
        <circle cx="336" cy="82" r="22" fill="none" stroke={C.teal} strokeWidth="8" strokeDasharray="115 138" strokeLinecap="round" transform="rotate(-90 336 82)" />
        <rect x="366" y="68" width="34" height="8" rx="4" fill={C.tealSoft} />
        <rect x="366" y="86" width="24" height="8" rx="4" fill={C.blueSoft} />
      </g>
      <g className="efs-pulse">
        <circle cx="520" cy="168" r="22" fill={C.orange} />
        <path d="m510 168 7 7 14-14" fill="none" stroke={C.paper} strokeWidth="5" strokeLinecap="round" strokeLinejoin="round" />
      </g>
    </svg>
  )
}

/** A parent at home, looking at a phone that shows results and a paid fee. */
export function ParentIllustration({ title, className }: Props) {
  return (
    <svg viewBox="0 0 420 340" role="img" className={className} data-illustration="parent">
      <title>{title}</title>
      <rect width="420" height="340" rx="32" fill={C.purpleSoft} opacity="0.55" />
      <circle cx="330" cy="70" r="46" fill={C.orangeSoft} />
      {/* A sofa. */}
      <rect x="40" y="210" width="230" height="80" rx="24" fill={C.blue} />
      <rect x="54" y="180" width="200" height="56" rx="20" fill={C.blueSoft} />
      {/* The parent. */}
      <g>
        <rect x="104" y="130" width="96" height="104" rx="40" fill={C.teal} />
        <circle cx="152" cy="104" r="30" fill={C.skin} />
        <path d="M120 102c0-24 14-36 32-36s32 12 32 36c-4-14-16-20-32-20s-28 6-32 20Z" fill={C.hair} />
        <path d="M180 92c10 4 16 18 14 34" stroke={C.hair} strokeWidth="10" strokeLinecap="round" fill="none" />
        <rect x="150" y="168" width="76" height="20" rx="10" fill={C.skin} transform="rotate(-24 188 178)" />
      </g>
      {/* The phone, held up, with results and a paid fee on it. */}
      <g className="efs-float">
        <rect x="222" y="96" width="92" height="166" rx="16" fill={C.navy} />
        <rect x="230" y="108" width="76" height="142" rx="10" fill={C.paper} />
        <rect x="240" y="120" width="56" height="10" rx="5" fill={C.purpleSoft} />
        {[40, 58, 30, 50].map((h, i) => (
          <rect key={i} x={244 + i * 14} y={196 - h} width="10" height={h} rx="3" fill={i === 1 ? C.purple : C.blue} />
        ))}
        <rect x="240" y="210" width="56" height="28" rx="8" fill="#dcfce7" />
        <circle cx="254" cy="224" r="7" fill={C.teal} />
        <rect x="266" y="220" width="24" height="8" rx="4" fill={C.tealSoft} />
      </g>
      <g className="efs-pulse">
        <circle cx="340" cy="250" r="20" fill={C.orange} />
        <path d="m331 250 6 6 12-12" fill="none" stroke={C.paper} strokeWidth="4.5" strokeLinecap="round" strokeLinejoin="round" />
      </g>
      <rect x="40" y="296" width="340" height="12" rx="6" fill={C.navySoft} opacity="0.15" />
    </svg>
  )
}

/** The office: a clerk at a computer, a receipt coming off the printer, a calendar on the wall. */
export function OfficeIllustration({ title, className }: Props) {
  return (
    <svg viewBox="0 0 420 340" role="img" className={className} data-illustration="office">
      <title>{title}</title>
      <rect width="420" height="340" rx="32" fill={C.tealSoft} opacity="0.45" />
      {/* A calendar on the wall, one day marked. */}
      <g>
        <rect x="270" y="34" width="112" height="100" rx="12" fill={C.paper} />
        <rect x="270" y="34" width="112" height="24" rx="12" fill={C.orange} />
        <rect x="270" y="46" width="112" height="12" fill={C.orange} />
        {[0, 1, 2, 3].map((r) =>
          [0, 1, 2, 3, 4].map((c) => (
            <rect key={`${r}${c}`} x={282 + c * 19} y={68 + r * 15} width="12" height="9" rx="2"
              fill={r === 2 && c === 3 ? C.purple : C.sky} />
          )),
        )}
      </g>
      {/* The desk and the computer. */}
      <rect x="30" y="236" width="360" height="20" rx="8" fill={C.wood} />
      <rect x="50" y="256" width="14" height="60" rx="4" fill={C.woodDark} />
      <rect x="356" y="256" width="14" height="60" rx="4" fill={C.woodDark} />
      <rect x="150" y="130" width="140" height="92" rx="10" fill={C.navy} />
      <rect x="160" y="140" width="120" height="70" rx="6" fill={C.sky} />
      <rect x="170" y="150" width="50" height="8" rx="4" fill={C.blue} />
      <rect x="170" y="166" width="100" height="8" rx="4" fill={C.blueSoft} />
      <rect x="170" y="182" width="76" height="8" rx="4" fill={C.blueSoft} />
      <rect x="210" y="222" width="20" height="14" fill={C.navySoft} />
      {/* The clerk. */}
      <g>
        <rect x="64" y="150" width="84" height="88" rx="34" fill={C.blue} />
        <circle cx="106" cy="126" r="26" fill={C.skinDark} />
        <path d="M80 124c0-20 12-30 26-30s26 10 26 30c-6-10-16-14-26-14s-20 4-26 14Z" fill={C.hair} />
        <rect x="130" y="196" width="40" height="14" rx="7" fill={C.skinDark} />
      </g>
      {/* The printer, and the receipt it has printed. */}
      <rect x="304" y="196" width="72" height="40" rx="8" fill={C.navySoft} />
      <g className="efs-float">
        <path d="M314 196V136h52v60" fill={C.paper} />
        <path d="m314 136 6-6 7 6 7-6 6 6 7-6 6 6 7-6 6 6" fill="none" stroke={C.paper} strokeWidth="4" />
        <rect x="322" y="148" width="36" height="6" rx="3" fill={C.tealSoft} />
        <rect x="322" y="162" width="28" height="6" rx="3" fill={C.blueSoft} />
        <rect x="322" y="176" width="20" height="6" rx="3" fill={C.orangeSoft} />
      </g>
      <g className="efs-pulse">
        <circle cx="70" cy="70" r="22" fill={C.teal} />
        <path d="m60 70 7 7 14-14" fill="none" stroke={C.paper} strokeWidth="5" strokeLinecap="round" strokeLinejoin="round" />
      </g>
    </svg>
  )
}
