import {
  Award,
  BookOpenCheck,
  CalendarRange,
  ClipboardCheck,
  GraduationCap,
  Megaphone,
  Receipt,
  UsersRound,
  type LucideIcon,
} from 'lucide-react'
import { useState } from 'react'
import { cn } from '@/lib/cn'

/**
 * "Everything your school runs, in one place" (owner, 2026-11-07): an original,
 * code-drawn school with eight feature cards around it. Each card floats a
 * little, lifts when pointed at, and opens to say what that part of the app
 * really does -- only features that exist. Still for anyone who turns motion
 * off on their device. On a phone the cards become a row to swipe.
 */
interface Feature {
  key: string
  title: string
  icon: LucideIcon
  tone: string
  points: string[]
}

const HUB_FEATURES: Feature[] = [
  { key: 'students', title: 'Students', icon: GraduationCap, tone: 'bg-brand-600',
    points: ['Admission in three steps, with the admission form and receipt', 'Documents received, with a proof to print', 'ID cards for a whole section', 'Admit many at once from Excel'] },
  { key: 'attendance', title: 'Attendance', icon: ClipboardCheck, tone: 'bg-teal-600',
    points: ['Mark the day in a few taps: All present, then the absentees', 'Monthly attendance, downloadable as Excel', 'Staff check in with the QR code on their ID card'] },
  { key: 'exams', title: 'Exams & results', icon: Award, tone: 'bg-orange-600',
    points: ['Exams, papers and marks entry by subject teacher', 'Ranked results and the Result register', "Marksheets with the class teacher's remark"] },
  { key: 'fees', title: 'Fees & receipts', icon: Receipt, tone: 'bg-violet-600',
    points: ['Fee bills for a class in one go', 'Collect fees and print the receipt', 'Daily collection and who still owes'] },
  { key: 'staff', title: 'Staff & salary', icon: UsersRound, tone: 'bg-emerald-600',
    points: ['Add staff in four steps, with their documents', 'Salary slips worked out from attendance', 'Leave requests and approvals'] },
  { key: 'timetable', title: 'Timetable', icon: CalendarRange, tone: 'bg-sky-600',
    points: ['Class and teacher timetables', 'Your own period timings', 'Exam timetables and admit cards to print'] },
  { key: 'notices', title: 'Notices & homework', icon: Megaphone, tone: 'bg-rose-600',
    points: ['Notices to staff, parents or one class', 'Homework posted by the teacher', 'Saved as a draft until you publish'] },
  { key: 'portal', title: 'Parent portal', icon: BookOpenCheck, tone: 'bg-indigo-600',
    points: ['Attendance, homework and results for their own child', 'Fee bills and receipts', 'Notices from the school'] },
]

export function SchoolHub() {
  const [open, setOpen] = useState<string | null>(null)
  const left = HUB_FEATURES.slice(0, 4)
  const right = HUB_FEATURES.slice(4)
  const card = (f: Feature, i: number) => (
    <HubCard key={f.key} feature={f} delay={i} open={open === f.key} onToggle={() => setOpen(open === f.key ? null : f.key)} />
  )

  return (
    <section aria-labelledby="hub-title" className="relative overflow-hidden bg-linear-to-b from-white via-brand-50/40 to-white">
      <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 sm:py-20" data-reveal>
        <div className="mx-auto max-w-2xl text-center">
          <p className="text-sm font-semibold uppercase tracking-wider text-brand-700">All in one place</p>
          <h2 id="hub-title" className="mt-2 text-3xl font-bold tracking-tight text-ink-950 sm:text-4xl">Everything your school runs, together</h2>
          <p className="mt-3 text-ink-600">Tap a card to see what it does.</p>
        </div>

        {/* Laptop: the school in the middle, four cards each side. */}
        <div className="mt-12 hidden items-center gap-6 lg:grid lg:grid-cols-[1fr_1.25fr_1fr]">
          <ul className="space-y-4">{left.map((f, i) => card(f, i))}</ul>
          <SchoolDrawing className="mx-auto w-full max-w-md motion-safe:animate-float-slow" />
          <ul className="space-y-4">{right.map((f, i) => card(f, i + 4))}</ul>
        </div>

        {/* Phone and tablet: the school on top, the cards in a row to swipe. */}
        <div className="mt-10 lg:hidden">
          <SchoolDrawing className="mx-auto w-full max-w-xs" />
          <ul className="-mx-4 mt-6 flex snap-x snap-mandatory gap-3 overflow-x-auto px-4 pb-2" aria-label="Features">
            {HUB_FEATURES.map((f, i) => (
              <li key={f.key} className="w-64 shrink-0 snap-start">
                <HubCard feature={f} delay={i} open={open === f.key} onToggle={() => setOpen(open === f.key ? null : f.key)} still />
              </li>
            ))}
          </ul>
        </div>
      </div>
    </section>
  )
}

function HubCard({ feature, delay, open, onToggle, still = false }: {
  feature: Feature
  delay: number
  open: boolean
  onToggle: () => void
  still?: boolean
}) {
  const panel = `hub-${feature.key}`
  const body = (
    <div className={cn(
      'rounded-2xl border border-ink-100 bg-white p-4 shadow-sm transition-all duration-200',
      'motion-safe:hover:-translate-y-1 hover:shadow-lg',
      open && 'border-brand-200 shadow-lg',
    )}>
      <button type="button" aria-expanded={open} aria-controls={panel} onClick={onToggle}
        className="flex w-full items-center gap-3 text-left">
        <span className={cn('flex size-10 shrink-0 items-center justify-center rounded-xl text-white', feature.tone)}>
          <feature.icon className="size-5" aria-hidden="true" />
        </span>
        <span className="flex-1 font-semibold text-ink-950">{feature.title}</span>
        <span aria-hidden="true" className={cn('text-lg leading-none text-ink-400 transition-transform', open && 'rotate-45')}>+</span>
      </button>
      <ul id={panel} hidden={!open} className="mt-3 space-y-1.5 border-t border-ink-100 pt-3 text-sm text-ink-700">
        {feature.points.map((p) => (
          <li key={p} className="flex gap-2"><span aria-hidden="true" className="mt-2 size-1.5 shrink-0 rounded-full bg-brand-500" />{p}</li>
        ))}
      </ul>
    </div>
  )
  if (still) return body
  // A gentle float, each card a little out of step with the next.
  return (
    <li className="motion-safe:animate-float" style={{ animationDelay: `${-delay * 0.75}s` }}>
      {body}
    </li>
  )
}

/** An original isometric school, drawn in code: no image file. */
export function SchoolDrawing({ className }: { className?: string }) {
  return (
    <svg viewBox="0 0 420 330" className={className} role="img" aria-label="A school building with trees and a school bus">
      <defs>
        <linearGradient id="hub-ground" x1="0" x2="1" y1="0" y2="1">
          <stop offset="0" stopColor="#e9eefb" />
          <stop offset="1" stopColor="#dbe4f7" />
        </linearGradient>
      </defs>
      {/* ground plate */}
      <path d="M210 120 L400 215 L210 310 L20 215 Z" fill="url(#hub-ground)" stroke="#c7d3ee" />
      <path d="M20 215 L210 310 L210 322 L20 227 Z" fill="#c9d5ef" />
      <path d="M400 215 L210 310 L210 322 L400 227 Z" fill="#b8c7e8" />
      {/* lawn */}
      <path d="M210 150 L355 222 L210 294 L65 222 Z" fill="#8fd17a" />
      {/* path to the door */}
      <path d="M205 236 L232 249 L190 270 L163 257 Z" fill="#eef1f6" />
      {/* school: left wall, right wall, roof */}
      <path d="M120 150 L210 195 L210 260 L120 215 Z" fill="#f6f7fb" stroke="#d5dbe8" />
      <path d="M210 195 L300 150 L300 215 L210 260 Z" fill="#e7ebf3" stroke="#d5dbe8" />
      <path d="M120 150 L210 105 L300 150 L210 195 Z" fill="#3563e9" />
      <path d="M120 150 L210 195 L210 201 L120 156 Z" fill="#2a4fc0" />
      <path d="M210 195 L300 150 L300 156 L210 201 Z" fill="#1f3f9e" />
      {/* clock gable */}
      <path d="M185 143 L210 118 L235 143 L210 156 Z" fill="#f6f7fb" stroke="#d5dbe8" />
      <circle cx="210" cy="140" r="8" fill="#fff" stroke="#3563e9" strokeWidth="2" />
      <path d="M210 135 L210 140 L214 142" stroke="#1f2a44" strokeWidth="1.5" fill="none" strokeLinecap="round" />
      {/* flag */}
      <path d="M210 118 L210 88" stroke="#64748b" strokeWidth="2" />
      <path d="M210 88 L232 94 L210 101 Z" fill="#3563e9" />
      {/* windows, left */}
      {[0, 1, 2].map((i) => (
        <path key={`l${i}`} d={`M${134 + i * 24} ${168 + i * 12} l14 7 l0 16 l-14 -7 Z`} fill="#3f6fe0" opacity="0.85" />
      ))}
      {/* windows, right */}
      {[0, 1, 2].map((i) => (
        <path key={`r${i}`} d={`M${232 + i * 22} ${200 - i * 11} l14 -7 l0 16 l-14 7 Z`} fill="#3f6fe0" opacity="0.75" />
      ))}
      {/* door and sign */}
      <path d="M200 228 L214 235 L214 252 L200 245 Z" fill="#2a4fc0" />
      <path d="M176 205 L238 236 L238 226 L176 195 Z" fill="#3563e9" />
      <text x="0" y="0" fontSize="9" fontWeight="700" fill="#fff" transform="matrix(0.9 0.45 0 1 184 207)">SCHOOL</text>
      {/* trees */}
      {([[95, 210], [112, 232], [312, 200], [330, 222], [150, 258]] as const).map(([x, y]) => (
        <g key={`${x}-${y}`}>
          <rect x={x - 1.5} y={y} width="3" height="10" fill="#8b5e34" />
          <path d={`M${x} ${y - 22} L${x + 11} ${y + 2} L${x - 11} ${y + 2} Z`} fill="#3f9b4c" />
          <path d={`M${x} ${y - 30} L${x + 8} ${y - 10} L${x - 8} ${y - 10} Z`} fill="#4fb35c" />
        </g>
      ))}
      {/* bench */}
      <path d="M248 262 l22 11 l0 3 l-22 -11 Z" fill="#9a6b3f" />
      {/* school bus */}
      <g>
        <path d="M290 238 L340 213 L360 223 L310 248 Z" fill="#fbbf24" />
        <path d="M290 238 L310 248 L310 266 L290 256 Z" fill="#f59e0b" />
        <path d="M310 248 L360 223 L360 241 L310 266 Z" fill="#fcd34d" />
        {[0, 1, 2, 3].map((i) => (
          <path key={`b${i}`} d={`M${316 + i * 10} ${245 - i * 5} l7 -3.5 l0 6 l-7 3.5 Z`} fill="#1f2a44" opacity="0.7" />
        ))}
        <circle cx="318" cy="265" r="4" fill="#1f2a44" />
        <circle cx="348" cy="250" r="4" fill="#1f2a44" />
      </g>
    </svg>
  )
}
