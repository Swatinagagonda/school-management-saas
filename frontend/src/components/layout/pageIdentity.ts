import { Bell, CalendarOff, Home, Megaphone, UserRound, Users, type LucideIcon } from 'lucide-react'
import { locate } from './navigation'

/**
 * The colour of each menu group (owner decision, 2026-10-16): every page in
 * the group wears it in its header, so the office can tell at a glance which
 * part of the system they are in. Full class names, so Tailwind keeps them.
 */
export interface Tone {
  /** The header band: a soft wash and its border. */
  band: string
  /** The icon tile. */
  tile: string
  /** The small group name above the title. */
  eyebrow: string
  /** The group's icon in the dark sidebar. */
  glyph: string
}

const TONES = {
  blue: { band: 'from-brand-50 via-white to-white border-brand-100', tile: 'bg-brand-600 text-white shadow-brand-600/30', eyebrow: 'text-brand-700', glyph: 'text-brand-400' },
  violet: { band: 'from-violet-50 via-white to-white border-violet-100', tile: 'bg-violet-600 text-white shadow-violet-600/30', eyebrow: 'text-violet-700', glyph: 'text-violet-400' },
  teal: { band: 'from-teal-50 via-white to-white border-teal-100', tile: 'bg-teal-600 text-white shadow-teal-600/30', eyebrow: 'text-teal-700', glyph: 'text-teal-400' },
  green: { band: 'from-success-50 via-white to-white border-success-100', tile: 'bg-success-600 text-white shadow-success-600/30', eyebrow: 'text-success-700', glyph: 'text-success-500' },
  amber: { band: 'from-amber-50 via-white to-white border-amber-100', tile: 'bg-amber-500 text-white shadow-amber-500/30', eyebrow: 'text-amber-700', glyph: 'text-amber-400' },
  pink: { band: 'from-pink-50 via-white to-white border-pink-100', tile: 'bg-pink-600 text-white shadow-pink-600/30', eyebrow: 'text-pink-700', glyph: 'text-pink-400' },
  slate: { band: 'from-ink-100 via-white to-white border-ink-200', tile: 'bg-ink-700 text-white shadow-ink-700/30', eyebrow: 'text-ink-700', glyph: 'text-ink-300' },
} satisfies Record<string, Tone>

/** People violet, Academics blue, Timetable teal, Finance green, Reports amber, Communication pink, Administration slate. */
const GROUP_TONES: Record<string, Tone> = {
  Overview: TONES.blue,
  People: TONES.violet,
  Academics: TONES.blue,
  Timetable: TONES.teal,
  Finance: TONES.green,
  Reports: TONES.amber,
  Communication: TONES.pink,
  Administration: TONES.slate,
}

/** The parent and student portal: its own few pages, in the school's blue. */
const PORTAL_PAGES: { to: string; icon: LucideIcon; group: string }[] = [
  { to: '/portal/children', icon: Users, group: 'Children' },
  { to: '/portal/me', icon: UserRound, group: 'My records' },
  { to: '/portal/notices', icon: Megaphone, group: 'Notices' },
  { to: '/portal/notifications', icon: Bell, group: 'Inbox' },
  { to: '/portal/leave', icon: CalendarOff, group: 'Leave' },
  { to: '/portal', icon: Home, group: 'Home' },
]

export interface PageIdentity {
  icon: LucideIcon
  group: string
  tone: Tone
}

/** Which menu item a page belongs to: its icon, its group and the group's colour. */
export function pageIdentity(pathname: string): PageIdentity | null {
  if (pathname === '/portal' || pathname.startsWith('/portal/')) {
    const page = PORTAL_PAGES.find((p) => pathname === p.to || pathname.startsWith(p.to + '/'))
    return page ? { icon: page.icon, group: page.group, tone: TONES.blue } : null
  }
  const found = locate(pathname)
  return found ? { icon: found.item.icon, group: found.group, tone: GROUP_TONES[found.group] ?? TONES.blue } : null
}

/** The colour of a menu group, for the sidebar's group headings. */
export function groupTone(group: string): Tone {
  return GROUP_TONES[group] ?? TONES.blue
}
