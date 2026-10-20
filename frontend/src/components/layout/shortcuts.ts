import {
  Award,
  CalendarCheck2,
  ClipboardCheck,
  FileBarChart,
  HandCoins,
  Inbox,
  PenLine,
  Receipt,
  Send,
  UserCheck,
  UserPlus,
  type LucideIcon,
} from 'lucide-react'

/**
 * The jobs people come here to do.
 *
 * One list, three places: the icon buttons on the dashboard strip, the Quick
 * links grid below it, and the "+ New" menu in the top bar on every page.
 * Kept here rather than in the dashboard so the three can never drift into
 * offering different things.
 *
 * Each carries the permission that guards its screen, mirroring the
 * `@PreAuthorize` on the endpoints behind it. That is a convenience, not a
 * control: hiding a tile stops someone walking into a 403, it does not stop
 * them reaching the route, which the server refuses on its own.
 */
export interface Shortcut {
  /** In the grid and the menu. */
  label: string
  /** The icon button's tooltip and accessible name on the strip. */
  title: string
  to: string
  icon: LucideIcon
  permission?: string
  anyPermission?: string[]
  /**
   * Creates something new, so it belongs under "+ New". A register or a
   * report is a place to go, not a thing to make.
   */
  creates?: boolean
  /**
   * Appears in the dashboard's Quick links panel.
   *
   * Two are deliberately absent from it. Staff attendance has its own button
   * inside the staff ring a few hundred pixels away, and the daily collection
   * is a finance routine rather than something the whole office starts from
   * the home page. Both remain in "+ New" and in the menu -- this flag
   * narrows one panel, it never takes a job away.
   */
  quick?: boolean
}

export const SHORTCUTS: Shortcut[] = [
  { label: 'Mark attendance', title: 'Mark attendance', to: '/attendance/mark', icon: ClipboardCheck, permission: 'attendance:mark', creates: true, quick: true },
  { label: 'Collect fee', title: 'Collect a fee', to: '/fees', icon: Receipt, permission: 'fee:collect', creates: true, quick: true },
  { label: 'Admit student', title: 'Admit a student', to: '/students/new', icon: UserPlus, permission: 'student:create', creates: true, quick: true },
  { label: 'New enquiry', title: 'Record an admission enquiry', to: '/enquiries?new=1', icon: Inbox, permission: 'enquiry:manage', creates: true },
  { label: 'Enter marks', title: 'Enter marks', to: '/exams/marks', icon: PenLine, permission: 'marks:enter', creates: true, quick: true },
  { label: 'Staff attendance', title: 'Staff attendance', to: '/staff/attendance', icon: UserCheck, permission: 'staff_attendance:read' },
  { label: 'Post a notice', title: 'Post a notice', to: '/notices/manage', icon: Send, permission: 'notice:manage', creates: true, quick: true },
  { label: 'Daily collection', title: "Today's collection", to: '/fees/daily', icon: CalendarCheck2, permission: 'invoice:read' },
  { label: 'Reports', title: 'Reports', to: '/reports', icon: FileBarChart, anyPermission: ['report:academic', 'report:financial', 'staff_attendance:read'], quick: true },

  // Last on purpose. A principal enters nothing, so without these their
  // Quick links would be a single Reports tile; for anyone who can also
  // admit, collect and mark, the six above fill the panel first.
  { label: 'Approve loans', title: 'Staff loans awaiting approval', to: '/payroll/loans', icon: HandCoins, permission: 'loan:approve', quick: true },
  { label: 'Results', title: 'Published results', to: '/exams/results', icon: Award, permission: 'result:read', quick: true },
]

/** How many tiles the dashboard's Quick links panel shows. */
export const QUICK_LINK_LIMIT = 6

/** The shortcuts this person may actually use, in the order above. */
export function visibleShortcuts(can: (permission: string) => boolean): Shortcut[] {
  return SHORTCUTS.filter((shortcut) => {
    if (shortcut.permission) return can(shortcut.permission)
    if (shortcut.anyPermission) return shortcut.anyPermission.some(can)
    return true
  })
}
