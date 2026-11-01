import type { LucideIcon } from 'lucide-react'
import { visibleGroups } from './navigation'

export interface Tab {
  label: string
  to: string
  icon: LucideIcon
  /** Lit on this page: a menu link the page sits under, or a whole menu group. */
  parent?: string
  group?: string
}

/** The pages a phone's bar can offer; each wears its menu icon. */
const CANDIDATES: Omit<Tab, 'icon'>[] = [
  { label: 'Fees', to: '/fees', group: 'Fees' },
  { label: 'Students', to: '/students', parent: 'Students' },
  { label: 'Attendance', to: '/attendance', parent: 'Attendance' },
  { label: 'Enquiries', to: '/enquiries', parent: 'Enquiries' },
  { label: 'Notices', to: '/notices', parent: 'Notices' },
]

/**
 * The three pages beside Home on a phone's bar, for what this person may open
 * (owner, Step E, 2026-11-01): Students, Attendance and Fees for the office;
 * the accountant's Fees first; Notices or Enquiries filling in for a role
 * without the others. Only pages the reader's menu already lists, with their
 * menu icons.
 */
export function bottomTabs(can: (permission: string) => boolean, staffMember = false): Tab[] {
  const pages = visibleGroups(can, staffMember).flatMap((g) => g.items.flatMap((item) => item.tabs ?? [item]))
  const page = (to: string) => pages.find((p) => p.to === to)
  const reachable = CANDIDATES.filter((c) => page(c.to)).map((c) => ({ ...c, icon: page(c.to)!.icon }))
  const has = (to: string) => reachable.some((c) => c.to === to)
  // Money is the accountant's day; registers are everyone else's.
  const moneyFirst = has('/fees') && !has('/attendance')
  const first = ['/students', '/attendance', '/fees']
  const fill = ['/notices', '/enquiries']
  const chosen = [...first, ...fill].filter(has).slice(0, 3)
  const order = moneyFirst
    ? ['/fees', '/students', '/attendance', '/enquiries', '/notices']
    : ['/students', '/attendance', '/fees', '/enquiries', '/notices']
  return order.filter((to) => chosen.includes(to)).map((to) => reachable.find((c) => c.to === to)!)
}
