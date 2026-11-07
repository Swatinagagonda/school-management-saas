import type { PortalKey } from './portals'

/**
 * Small original drawings, one per portal (owner, 2026-11-07), drawn in code:
 * the principal's desk, a classroom board, a family at home, a student's
 * books. Used on the main page's portal cards and on each sign-in page.
 */
export function RoleArt({ role, className }: { role: PortalKey; className?: string }) {
  const Drawing = DRAWINGS[role]
  return <Drawing className={className} />
}

const DRAWINGS: Record<PortalKey, (props: { className?: string }) => React.JSX.Element> = {
  principal: PrincipalDesk,
  staff: ClassroomBoard,
  parent: FamilyHome,
  student: StudentBooks,
}

function PrincipalDesk({ className }: { className?: string }) {
  return (
    <svg viewBox="0 0 200 150" className={className} aria-hidden="true">
      <path d="M100 60 L180 100 L100 140 L20 100 Z" fill="#e3e9f8" />
      {/* desk */}
      <path d="M50 92 L110 62 L160 87 L100 117 Z" fill="#9a6b3f" />
      <path d="M50 92 L100 117 L100 124 L50 99 Z" fill="#7d5532" />
      <path d="M100 117 L160 87 L160 94 L100 124 Z" fill="#6a472a" />
      {/* screen with a chart */}
      <path d="M86 70 L120 53 L120 78 L86 95 Z" fill="#1f2a44" />
      <path d="M89 88 L95 82 L101 85 L109 74 L116 70" stroke="#4ade80" strokeWidth="2" fill="none" />
      <path d="M86 95 L120 78 L124 80 L90 97 Z" fill="#334155" />
      {/* papers and cup */}
      <path d="M126 88 L142 80 L150 84 L134 92 Z" fill="#fff" />
      <path d="M128 89 L140 83" stroke="#94a3b8" strokeWidth="1" />
      <ellipse cx="70" cy="93" rx="5" ry="2.5" fill="#f97316" />
      <rect x="65" y="86" width="10" height="7" fill="#fb923c" />
      {/* plant */}
      <rect x="150" y="70" width="8" height="10" fill="#e2e8f0" />
      <path d="M154 70 C146 60 150 54 154 62 C158 54 162 60 154 70" fill="#22c55e" />
    </svg>
  )
}

function ClassroomBoard({ className }: { className?: string }) {
  return (
    <svg viewBox="0 0 200 150" className={className} aria-hidden="true">
      <path d="M100 70 L180 108 L100 146 L20 108 Z" fill="#e3e9f8" />
      {/* board */}
      <path d="M40 30 L130 10 L130 70 L40 90 Z" fill="#14532d" stroke="#8b5e34" strokeWidth="4" />
      <path d="M52 44 L80 38 M52 54 L96 45 M52 64 L88 56" stroke="#e2e8f0" strokeWidth="2" strokeLinecap="round" />
      <path d="M100 40 L112 37 L106 50 Z" fill="none" stroke="#fde047" strokeWidth="2" />
      {/* teacher */}
      <circle cx="150" cy="60" r="8" fill="#f2c39b" />
      <path d="M140 72 Q150 66 160 72 L162 100 L138 100 Z" fill="#3563e9" />
      <path d="M140 76 L124 62" stroke="#3563e9" strokeWidth="5" strokeLinecap="round" />
      <path d="M124 62 L116 56" stroke="#8b5e34" strokeWidth="2" />
      {/* desks */}
      <path d="M60 112 L84 100 L100 108 L76 120 Z" fill="#9a6b3f" />
      <path d="M104 122 L128 110 L144 118 L120 130 Z" fill="#9a6b3f" />
    </svg>
  )
}

function FamilyHome({ className }: { className?: string }) {
  return (
    <svg viewBox="0 0 200 150" className={className} aria-hidden="true">
      <path d="M100 70 L180 108 L100 146 L20 108 Z" fill="#e3e9f8" />
      {/* house */}
      <path d="M40 70 L80 50 L80 100 L40 120 Z" fill="#fef3c7" />
      <path d="M80 50 L120 70 L120 120 L80 100 Z" fill="#fde68a" />
      <path d="M36 72 L80 30 L124 72 L80 52 Z" fill="#ef4444" />
      <path d="M92 86 L104 92 L104 112 L92 106 Z" fill="#92400e" />
      <path d="M50 82 L62 76 L62 88 L50 94 Z" fill="#60a5fa" />
      {/* parent and child with a phone */}
      <circle cx="146" cy="74" r="7" fill="#c68b59" />
      <path d="M137 85 Q146 79 155 85 L157 112 L135 112 Z" fill="#7c3aed" />
      <rect x="152" y="88" width="9" height="14" rx="2" fill="#1f2a44" />
      <rect x="153.5" y="90" width="6" height="9" fill="#93c5fd" />
      <circle cx="168" cy="90" r="5" fill="#c68b59" />
      <path d="M162 98 Q168 94 174 98 L175 114 L161 114 Z" fill="#f97316" />
    </svg>
  )
}

function StudentBooks({ className }: { className?: string }) {
  return (
    <svg viewBox="0 0 200 150" className={className} aria-hidden="true">
      <path d="M100 70 L180 108 L100 146 L20 108 Z" fill="#e3e9f8" />
      {/* books */}
      <path d="M50 104 L100 80 L130 95 L80 119 Z" fill="#3563e9" />
      <path d="M50 104 L80 119 L80 126 L50 111 Z" fill="#2a4fc0" />
      <path d="M54 94 L104 70 L132 84 L82 108 Z" fill="#10b981" />
      <path d="M54 94 L82 108 L82 114 L54 100 Z" fill="#059669" />
      <path d="M58 84 L106 61 L132 74 L84 97 Z" fill="#f59e0b" />
      <path d="M58 84 L84 97 L84 103 L58 90 Z" fill="#d97706" />
      {/* backpack */}
      <path d="M140 70 Q156 60 170 70 L170 112 L140 112 Z" fill="#ef4444" />
      <rect x="146" y="88" width="18" height="14" rx="3" fill="#dc2626" />
      <path d="M148 70 Q155 58 162 70" stroke="#991b1b" strokeWidth="3" fill="none" />
      {/* pencil */}
      <path d="M100 124 L136 106" stroke="#facc15" strokeWidth="5" strokeLinecap="round" />
      <path d="M136 106 L142 103" stroke="#1f2a44" strokeWidth="3" strokeLinecap="round" />
    </svg>
  )
}
