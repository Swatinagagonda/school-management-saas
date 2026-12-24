import {
  Award,
  Banknote,
  Bus,
  BellRing,
  BookOpen,
  BookOpenCheck,
  BriefcaseBusiness,
  FileQuestion,
  MapPinned,
  Radio,
  Building2,
  CalendarCheck2,
  CalendarClock,
  CalendarDays,
  ChartNoAxesColumn,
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
  History,
  IdCard,
  Inbox,
  IndianRupee,
  Layers,
  LifeBuoy,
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
  UserMinus,
  UserRound,
  Users,
  UsersRound,
  Wallet,
  type LucideIcon,
  AlarmClock,
  Building,
  Package,
  Settings2,
  Sparkles,
  UserCog,
} from 'lucide-react'

/**
 * One screen: a menu link of its own, or a tab inside a menu link.
 *
 * Every screen keeps its own address, name and permission. Grouping screens
 * as tabs behind one menu link (owner, 2026-10-31, "Step A: a shorter menu")
 * changes only where they are found, never what they do or who may open them.
 */
export interface NavPage {
  label: string
  to: string
  icon: LucideIcon
  /** Permission required to see this screen. Undefined means always visible. */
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
  /** Hidden from these roles even with the permission: the principal has no "My leave" (owner, 2026-12-07). */
  notForRoles?: string[]
  /**
   * Leave requests (owner, 2026-12-07, option b): the principal decides the school's leave, so a school admin sees
   * this only in a school with no principal (the server says so as decidesLeave). Class teachers keep it.
   */
  adminOnlyIfDecidingLeave?: boolean
  /**
   * Another label for a caller WITHOUT this permission (2026-11-19): a teacher has no staff:read, so
   * the Teacher timetable tab shows them their own week and reads "My timetable".
   */
  labelWithout?: { permission: string; label: string }
}

export interface NavItem extends NavPage {
  /** A live count shown beside the label: what is waiting on this reader there. */
  count?: 'pendingLeave'
  /**
   * Related screens shown as tabs at the top of each of them. The menu link
   * is visible when any tab is, and opens the first one the caller may see.
   * An item with tabs has no permission of its own: its tabs carry them.
   */
  tabs?: NavPage[]
  /** The tabs are steps to follow in order (owner, 2026-12-07): arrows between them and "Next" at the page's foot. */
  ordered?: boolean
}

export interface NavGroup {
  label: string
  /** Beside the group's heading in the sidebar, in the group's colour; a group of one wears it on its link. */
  icon: LucideIcon
  items: NavItem[]
}

/** An item made of tabs: the first tab's address until the caller's own tabs are known. */
function tabbed(label: string, icon: LucideIcon, tabs: NavPage[]): NavItem {
  return { label, icon, to: tabs[0]!.to, tabs }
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
 *
 * Every screen of the menu before Step A is here, with the same name,
 * address and permission -- as a link or as a tab (navigation.test.ts
 * checks it, screen by screen).
 */
// The menu's order (owner, 2026-12-24): Home, Students, Academics, Fees, Staff, Transport, ID cards, Messages, Reports,
// then Admin role management, AI, Settings and Help (last).
export const NAV_GROUPS: NavGroup[] = [
  {
    label: 'Home',
    icon: Gauge,
    items: [
      { label: 'Dashboard', to: '/', icon: LayoutDashboard },
      // Staff leave for whoever decides it; student leave for class teachers (and the principal while one is away).
      { label: 'Leave requests', to: '/leave/requests', icon: CalendarOff, anyPermission: ['leave:approve', 'attendance:mark'], count: 'pendingLeave', adminOnlyIfDecidingLeave: true },
      { label: 'My leave', to: '/leave/mine', icon: CalendarPlus, permission: 'leave:request', staffMemberOnly: true, notForRoles: ['PRINCIPAL'] },
      // A bus driver's own trips (owner, 2026-12-24, step T2).
      { label: 'My trips', to: '/drive', icon: Bus, permission: 'transport:drive' },
    ],
  },
  {
    label: 'Students',
    icon: GraduationCap,
    items: [
      // Past students (owner, 2026-11-06; first called Former students) is a tab beside the list, so the menu stays short.
      tabbed('Students', GraduationCap, [
        { label: 'Students', to: '/students', icon: GraduationCap, permission: 'student:read' },
        { label: 'Past students', to: '/students/former', icon: UserMinus, permission: 'student:read' },
      ]),
      { label: 'Enquiries', to: '/enquiries', icon: Inbox, permission: 'enquiry:read' },
      tabbed('Attendance', ClipboardCheck, [
        { label: 'Attendance', to: '/attendance', icon: ClipboardCheck, permission: 'attendance:read' },
        { label: 'Monthly attendance', to: '/attendance/register', icon: CalendarDays, permission: 'attendance:read' },
      ]),
      // Student certificates (owner, 2026-12-13, V81): issue awards, and the issue history with reprint.
      tabbed('Certificates', Award, [
        { label: 'Issue', to: '/certificates', icon: Award, permission: 'certificate:issue' },
        { label: 'History', to: '/certificates/history', icon: History, permission: 'certificate:read' },
      ]),
    ],
  },
  {
    label: 'Academics',
    icon: Library,
    items: [
      tabbed('Classes & subjects', Layers, [
        { label: 'Classes', to: '/academics/classes', icon: Layers, permission: 'academics:read' },
        { label: 'Subjects', to: '/academics/subjects', icon: BookOpen, permission: 'academics:read' },
      ]),
      tabbed('Timetable', CalendarClock, [
        { label: 'Class timetable', to: '/timetable', icon: CalendarRange, permission: 'timetable:read' },
        { label: 'Teacher timetable', to: '/timetable/teacher', icon: UserRound, permission: 'timetable:read',
          labelWithout: { permission: 'staff:read', label: 'My timetable' } },
        { label: 'Period timings', to: '/timetable/periods', icon: Clock, permission: 'timetable:manage' },
      ]),
      tabbed('Exams', FileCheck2, [
        { label: 'Exams', to: '/exams', icon: FileCheck2, permission: 'result:read' },
        { label: 'Enter marks', to: '/exams/marks', icon: PenLine, permission: 'marks:enter' },
        { label: 'Results', to: '/exams/results', icon: Award, permission: 'result:read' },
        { label: 'Grading scale', to: '/exams/grading', icon: Scale, permission: 'result:read' },
      ]),
      // Student performance (owner, 2026-12-16), moved beside Exams (owner, 2026-12-24): marks and attendance over the year.
      { label: 'Student performance', to: '/performance', icon: ChartNoAxesColumn, permission: 'performance:read' },
      // Homework (owner, 2026-11-06): teachers only (posting, and their class as class teacher); not the admin or principal.
      { label: 'Homework', to: '/homework', icon: BookOpenCheck, anyPermission: ['homework:read', 'homework:post'] },
    ],
  },
  {
    label: 'Fees',
    icon: IndianRupee,
    items: [
      { label: 'Fee collection', to: '/fees', icon: Receipt, permission: 'fee:collect' },
      tabbed('Fee records', FileText, [
        { label: 'Fee bills', to: '/fees/invoices', icon: FileText, permission: 'invoice:read' },
        { label: 'Receipts', to: '/fees/receipts', icon: ReceiptText, permission: 'invoice:read' },
        { label: 'Daily collection', to: '/fees/daily', icon: CalendarCheck2, permission: 'invoice:read' },
        { label: 'Fees overdue', to: '/fees/defaulters', icon: TriangleAlert, permission: 'report:financial' },
      ]),
      { label: 'Fee setup', to: '/fees/setup', icon: SlidersHorizontal, permission: 'invoice:read' },
    ],
  },
  {
    label: 'Staff',
    icon: UsersRound,
    items: [
      { label: 'Teachers & staff', to: '/staff', icon: Users, permission: 'staff:read' },
      tabbed('Staff attendance', UserCheck, [
        { label: 'Staff attendance', to: '/staff/attendance', icon: UserCheck, permission: 'staff_attendance:read' },
        // Owner, 2026-11-06: the month at a glance, like the students' Monthly attendance.
        { label: 'Monthly attendance', to: '/staff/attendance/monthly', icon: CalendarDays, permission: 'staff_attendance:read' },
        { label: 'Scan attendance', to: '/scan', icon: ScanLine, permission: 'staff_attendance:mark' },
      ]),
      // Staff loans were removed on 2026-11-07 (owner), so salary is a link of its own.
      { label: 'Staff salary', to: '/payroll', icon: Banknote, permission: 'payroll:read' },
      // Staff hiring (owner, 2026-12-15): candidates, interview rounds, then letters and joining.
      // The question bank (owner, 2026-12-16, V87) is a tab beside the candidates.
      tabbed('Hiring', BriefcaseBusiness, [
        { label: 'Candidates', to: '/hiring', icon: BriefcaseBusiness, permission: 'hiring:manage' },
        { label: 'Question bank', to: '/hiring/questions', icon: FileQuestion, permission: 'hiring:manage' },
      ]),
    ],
  },
  {
    // Bus tracking (owner, 2026-12-24, step T1): buses, routes with their stops on the map, and children's stops.
    label: 'Transport',
    icon: Bus,
    items: [
      tabbed('Transport', Bus, [
        // Step T5 (owner, 2026-12-24): the live view first, then the trips of the last 90 days.
        { label: 'Live', to: '/transport/live', icon: Radio, permission: 'transport:manage' },
        { label: 'Trips', to: '/transport/trips', icon: History, permission: 'transport:manage' },
        { label: 'Buses', to: '/transport', icon: Bus, permission: 'transport:manage' },
        { label: 'Routes', to: '/transport/routes', icon: MapPinned, permission: 'transport:manage' },
        { label: "Children's stops", to: '/transport/students', icon: Users, permission: 'transport:manage' },
      ]),
    ],
  },
  {
    // ID cards, a line of their own in the menu (owner, 2026-11-30), not folded inside Students: printing for
    // whoever prints a section's cards, the design for the school admin. The design was a Settings tab before.
    label: 'ID card management',
    icon: IdCard,
    items: [
      tabbed('ID card management', IdCard, [
        { label: 'Print', to: '/id-cards', icon: IdCard, permission: 'id_card:bulk' },
        { label: 'Choose design', to: '/id-cards/design', icon: IdCard, permission: 'id_card:design' },
        { label: 'School pictures', to: '/id-cards/pictures', icon: IdCard, permission: 'id_card:design' },
      ]),
    ],
  },
  {
    label: 'Messages',
    icon: MessagesSquare,
    items: [
      tabbed('Notices', Megaphone, [
        { label: 'Notice board', to: '/notices', icon: Megaphone, permission: 'notice:read' },
        { label: 'Manage notices', to: '/notices/manage', icon: Send, permission: 'notice:manage' },
      ]),
      { label: 'Parent messages', to: '/messages', icon: MessageSquareText, permission: 'messaging:manage' },
    ],
  },
  {
    label: 'Reports',
    icon: ChartColumn,
    items: [
      tabbed('Reports', FileBarChart, [
        { label: 'All reports', to: '/reports', icon: FileBarChart, anyPermission: ['report:academic', 'report:financial', 'staff_attendance:read'] },
        { label: 'Income & expenses', to: '/finance', icon: Wallet, permission: 'report:financial' },
      ]),
    ],
  },
  // No "Administration" heading and no drop-down (owner, 2026-12-11): Admin role management, AI and Settings are each
  // a plain link, like Reports and Help (a group of one shows no heading).
  {
    // Admin access (owner, 2026-11-30), renamed "Admin role management" (owner, 2026-12-07): the principal chooses
    // which features each school admin may use.
    label: 'Admin role management',
    icon: UserCog,
    items: [{ label: 'Admin role management', to: '/admin-access', icon: UserCog, permission: 'role:manage' }],
  },
  {
    // AI for three portals (owner, 2026-11-28): its own link, not a Settings tab.
    label: 'AI',
    icon: Sparkles,
    items: [{ label: 'AI', to: '/ai', icon: Sparkles, permission: 'ai:configure' }],
  },
  {
    label: 'Settings',
    icon: Settings,
    items: [
      { ...tabbed('Settings', Settings, [
        { label: 'School profile', to: '/settings/school', icon: School, permission: 'school:read' },
        { label: 'Campuses', to: '/settings/campuses', icon: Building2, permission: 'school:read' },
        { label: 'Documents', to: '/settings/documents', icon: FileCheck2, permission: 'school:configure' },
        // academics:manage, not academics:read: a principal needs the read
        // permission to monitor, and it would otherwise put this settings page
        // in their menu. Nobody who cannot change a session needs the screen.
        { label: 'Academic sessions', to: '/settings/sessions', icon: CalendarRange, permission: 'academics:manage' },
        { label: 'Parent alerts', to: '/settings/parent-alerts', icon: BellRing, permission: 'messaging:manage' },
        { label: 'Online payments', to: '/settings/online-payments', icon: CreditCard, permission: 'payment_gateway:manage' },
      ]), ordered: true },
    ],
  },
  {
    // The app's own guide, for everyone (owner, 2026-11-07), last in the menu, after Settings (owner, 2026-11-28).
    label: 'Help',
    icon: LifeBuoy,
    items: [{ label: 'Help', to: '/help', icon: LifeBuoy }],
  },
]

/** Whether this caller may see this screen. */
function allowed(page: NavPage, can: (permission: string) => boolean, staffMember: boolean, roles: string[],
  decidesLeave: boolean): boolean {
  const adminOnly = roles.includes('SCHOOL_ADMIN') && !roles.includes('PRINCIPAL')
  return (!page.staffMemberOnly || staffMember) &&
    !(page.notForRoles ?? []).some((role) => roles.includes(role)) &&
    !(page.adminOnlyIfDecidingLeave && adminOnly && !decidesLeave) &&
    (page.anyPermission ? page.anyPermission.some((p) => can(p)) : !page.permission || can(page.permission))
}

/** The tabs of an item this caller may see; empty for an item without tabs. */
export function visibleTabs(item: NavItem, can: (permission: string) => boolean, staffMember = false,
  roles: string[] = [], decidesLeave = true): NavPage[] {
  return (item.tabs ?? [])
    .filter((tab) => allowed(tab, can, staffMember, roles, decidesLeave))
    .map((tab) => (tab.labelWithout && !can(tab.labelWithout.permission) ? { ...tab, label: tab.labelWithout.label } : tab))
}

/**
 * The groups and items this caller may see. An item made of tabs is shown
 * when any of its tabs is, opens the first of those, and carries only those.
 */
/**
 * The Super Admin's menu (owner, 2026-11-07), shown instead of the school menu
 * to an account that belongs to no school. Every page behind it checks
 * platform:manage on the server.
 */
export const PLATFORM_GROUPS: NavGroup[] = [
  {
    label: 'Super Admin',
    icon: Building,
    items: [
      { label: 'Schools', to: '/platform/schools', icon: Building, permission: 'platform:manage' },
      { label: 'Ending soon', to: '/platform/ending-soon', icon: AlarmClock, permission: 'platform:manage' },
      { label: 'Payments', to: '/platform/payments', icon: IndianRupee, permission: 'platform:manage' },
      { label: 'Plans', to: '/platform/plans', icon: Package, permission: 'platform:manage' },
      { label: 'Demo school', to: '/platform/demo', icon: Building, permission: 'platform:manage' },
      { label: 'Platform settings', to: '/platform/settings', icon: Settings2, permission: 'platform:manage' },
    ],
  },
]

export function visibleGroups(can: (permission: string) => boolean, staffMember = false, roles: string[] = [],
  decidesLeave = true): NavGroup[] {
  return NAV_GROUPS.map((group) => ({
    ...group,
    items: group.items.flatMap((item): NavItem[] => {
      if (!item.tabs) return allowed(item, can, staffMember, roles, decidesLeave) ? [item] : []
      const tabs = visibleTabs(item, can, staffMember, roles, decidesLeave)
      return tabs.length === 0 ? [] : [{ ...item, to: tabs[0]!.to, tabs }]
    }),
  })).filter((group) => group.items.length > 0)
}

/**
 * Where a path belongs: its group, the screen itself (a link, or a tab), and
 * the menu link it sits under -- for the header's "Fees / Invoices", the
 * page's icon and colour, the lit menu link, and the tabs above the page.
 * Longest match wins, so /attendance/register is Register, not Attendance.
 */
export function locate(pathname: string): { group: string; item: NavPage; parent: NavItem } | null {
  let best: { group: string; item: NavPage; parent: NavItem } | null = null
  // The Super Admin's pages too, so their group opens and their link lights up (2026-11-07).
  for (const group of [...NAV_GROUPS, ...PLATFORM_GROUPS]) {
    for (const parent of group.items) {
      for (const page of parent.tabs ?? [parent]) {
        const hit = page.to === '/' ? pathname === '/' : pathname === page.to || pathname.startsWith(page.to + '/')
        if (hit && (!best || page.to.length > best.item.to.length)) best = { group: group.label, item: page, parent }
      }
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
