import {
  Award,
  Banknote,
  BellRing,
  BookOpen,
  Building2,
  CalendarCheck2,
  CalendarClock,
  CalendarDays,
  CalendarOff,
  CalendarPlus,
  CalendarRange,
  ChartColumn,
  ClipboardCheck,
  Clock,
  CreditCard,
  FileBarChart,
  FileCheck2,
  FileText,
  Gauge,
  GraduationCap,
  HandCoins,
  IdCard,
  Inbox,
  IndianRupee,
  Layers,
  LayoutDashboard,
  Library,
  Megaphone,
  MessageSquareText,
  MessagesSquare,
  PenLine,
  Receipt,
  ReceiptText,
  Scale,
  ScanLine,
  School,
  Send,
  Settings,
  SlidersHorizontal,
  TriangleAlert,
  UserCheck,
  UserRound,
  Users,
  UsersRound,
  Wallet,
  type LucideIcon,
} from 'lucide-react'

export interface NavItem {
  label: string
  to: string
  icon: LucideIcon
  /** Permission required to see this item. Undefined means always visible. */
  permission?: string
  /**
   * Visible when the caller holds ANY of these.
   *
   * The report hub is reachable with either report permission, and an
   * accountant holding only the financial one would be hidden from a screen
   * that would have offered them three reports. Mirrors the hasAnyAuthority
   * on the endpoint behind it.
   */
  anyPermission?: string[]
  /**
   * Only for a login linked to a staff record. An office-only account (the
   * administrator made when the school registered) has no "own" leave.
   */
  staffMemberOnly?: boolean
  /** A live count shown beside the label: what is waiting on this reader there. */
  count?: 'pendingLeave'
}

export interface NavGroup {
  label: string
  /** Beside the group's heading in the sidebar, in the group's colour. Not used by any item. */
  icon: LucideIcon
  /**
   * true: folds even with one item, like the groups around it (Reports).
   * false: never folds (Overview: the home page should never sit behind an arrow).
   * Unset: folds when it has more than one item.
   */
  foldable?: boolean
  items: NavItem[]
}

/**
 * The staff navigation, filtered by the caller's permissions.
 *
 * Hiding an item is a USABILITY measure, not a security one: it stops
 * someone navigating to a screen they cannot use. The endpoints behind each
 * screen are independently authorised on the server, which is what actually
 * protects the data.
 *
 * The dashboard needs no permission: it composes only the panels the caller
 * can see, so every member of staff has a home page.
 */
export const NAV_GROUPS: NavGroup[] = [
  {
    label: 'Overview',
    icon: Gauge,
    foldable: false,
    items: [
      { label: 'Dashboard', to: '/', icon: LayoutDashboard },
      { label: 'My leave', to: '/leave/mine', icon: CalendarPlus, permission: 'leave:request', staffMemberOnly: true },
    ],
  },
  {
    label: 'People',
    icon: UsersRound,
    items: [
      { label: 'Students', to: '/students', icon: GraduationCap, permission: 'student:read' },
      { label: 'Enquiries', to: '/enquiries', icon: Inbox, permission: 'enquiry:read' },
      { label: 'Teachers & staff', to: '/staff', icon: Users, permission: 'staff:read' },
      { label: 'Scan attendance', to: '/scan', icon: ScanLine, permission: 'staff_attendance:mark' },
      { label: 'Staff attendance', to: '/staff/attendance', icon: UserCheck, permission: 'staff_attendance:read' },
      // Staff leave for whoever decides it; student leave for class teachers (and the principal while one is away).
      { label: 'Leave requests', to: '/leave/requests', icon: CalendarOff, anyPermission: ['leave:approve', 'attendance:mark'], count: 'pendingLeave' },
    ],
  },
  {
    label: 'Academics',
    icon: Library,
    items: [
      { label: 'Classes', to: '/academics/classes', icon: Layers, permission: 'academics:read' },
      { label: 'Subjects', to: '/academics/subjects', icon: BookOpen, permission: 'academics:read' },
      { label: 'Attendance', to: '/attendance', icon: ClipboardCheck, permission: 'attendance:read' },
      { label: 'Register', to: '/attendance/register', icon: CalendarDays, permission: 'attendance:read' },
      { label: 'Exams', to: '/exams', icon: FileCheck2, permission: 'result:read' },
      { label: 'Enter marks', to: '/exams/marks', icon: PenLine, permission: 'marks:enter' },
      { label: 'Results', to: '/exams/results', icon: Award, permission: 'result:read' },
      { label: 'Grading scale', to: '/exams/grading', icon: Scale, permission: 'result:read' },
    ],
  },
  {
    label: 'Timetable',
    icon: CalendarClock,
    items: [
      { label: 'Section timetable', to: '/timetable', icon: CalendarRange, permission: 'timetable:read' },
      { label: 'Teacher timetable', to: '/timetable/teacher', icon: UserRound, permission: 'timetable:read' },
      { label: 'Period timings', to: '/timetable/periods', icon: Clock, permission: 'timetable:manage' },
    ],
  },
  {
    label: 'Finance',
    icon: IndianRupee,
    items: [
      { label: 'Fee collection', to: '/fees', icon: Receipt, permission: 'fee:collect' },
      { label: 'Invoices', to: '/fees/invoices', icon: FileText, permission: 'invoice:read' },
      { label: 'Receipts', to: '/fees/receipts', icon: ReceiptText, permission: 'invoice:read' },
      { label: 'Daily collection', to: '/fees/daily', icon: CalendarCheck2, permission: 'invoice:read' },
      { label: 'Staff salary', to: '/payroll', icon: Banknote, permission: 'payroll:read' },
      { label: 'Staff loans', to: '/payroll/loans', icon: HandCoins, permission: 'payroll:read' },
      { label: 'Fee setup', to: '/fees/setup', icon: SlidersHorizontal, permission: 'invoice:read' },
      { label: 'Defaulters', to: '/fees/defaulters', icon: TriangleAlert, permission: 'report:financial' },
      { label: 'Finance overview', to: '/finance', icon: Wallet, permission: 'report:financial' },
    ],
  },
  {
    label: 'Reports',
    icon: ChartColumn,
    foldable: true,
    items: [
      {
        label: 'Report hub',
        to: '/reports',
        icon: FileBarChart,
        anyPermission: ['report:academic', 'report:financial', 'staff_attendance:read'],
      },
    ],
  },
  {
    label: 'Communication',
    icon: MessagesSquare,
    items: [
      { label: 'Notice board', to: '/notices', icon: Megaphone, permission: 'notice:read' },
      { label: 'Manage notices', to: '/notices/manage', icon: Send, permission: 'notice:manage' },
      { label: 'Parent messages', to: '/messages', icon: MessageSquareText, permission: 'messaging:manage' },
    ],
  },
  {
    label: 'Administration',
    icon: Settings,
    items: [
      { label: 'School profile', to: '/settings/school', icon: School, permission: 'school:read' },
      { label: 'Campuses', to: '/settings/campuses', icon: Building2, permission: 'school:read' },
      { label: 'ID card design', to: '/settings/id-card-design', icon: IdCard, permission: 'school:configure' },
      // academics:manage, not academics:read: a principal needs the read
      // permission to monitor, and it would otherwise put this settings page
      // in their menu. Nobody who cannot change a session needs the screen.
      { label: 'Academic sessions', to: '/settings/sessions', icon: CalendarRange, permission: 'academics:manage' },
      { label: 'Parent alerts', to: '/settings/parent-alerts', icon: BellRing, permission: 'messaging:manage' },
      { label: 'Online payments', to: '/settings/online-payments', icon: CreditCard, permission: 'payment_gateway:manage' },
    ],
  },
]

/** The groups and items this caller may see. */
export function visibleGroups(can: (permission: string) => boolean, staffMember = false): NavGroup[] {
  return NAV_GROUPS.map((group) => ({
    ...group,
    items: group.items.filter((item) =>
      (!item.staffMemberOnly || staffMember) &&
      (item.anyPermission ? item.anyPermission.some((p) => can(p)) : !item.permission || can(item.permission)),
    ),
  })).filter((group) => group.items.length > 0)
}

/**
 * The nav entry a path belongs to, for the header's "Finance / Invoices".
 * Longest match wins, so /attendance/register is Register, not Attendance.
 */
export function locate(pathname: string): { group: string; item: NavItem } | null {
  let best: { group: string; item: NavItem } | null = null
  for (const group of NAV_GROUPS) {
    for (const item of group.items) {
      const hit = item.to === '/' ? pathname === '/' : pathname === item.to || pathname.startsWith(item.to + '/')
      if (hit && (!best || item.to.length > best.item.to.length)) best = { group: group.label, item }
    }
  }
  return best
}

/** "SCHOOL_ADMIN" -> "School admin". */
export function roleLabel(roles: string[] | undefined): string {
  if (!roles || roles.length === 0) return ''
  return roles
    .map((role) => role.charAt(0) + role.slice(1).toLowerCase().replaceAll('_', ' '))
    .join(' · ')
}
