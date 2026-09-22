import {
  Award,
  BookOpen,
  Building2,
  CalendarDays,
  CalendarRange,
  Clock,
  ClipboardCheck,
  FileBarChart,
  FileCheck2,
  FileText,
  GraduationCap,
  Layers,
  LayoutDashboard,
  Megaphone,
  PenLine,
  Receipt,
  Send,
  Settings,
  TriangleAlert,
  Users,
  Wallet,
  type LucideIcon,
} from 'lucide-react'
import { NavLink } from 'react-router-dom'
import { cn } from '@/lib/cn'
import { useAuth } from '@/features/auth/AuthProvider'

interface NavItem {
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
  /** Renders greyed out with a badge; the module is not built yet. */
  upcoming?: boolean
}

interface NavGroup {
  label: string
  items: NavItem[]
}

/**
 * Navigation, filtered by the caller's permissions.
 *
 * <p>Hiding an item is a USABILITY measure, not a security one: it stops
 * someone navigating to a screen they cannot use. The endpoints behind each
 * screen are independently authorised on the server, which is what actually
 * protects the data.
 *
 * Items for modules that do not exist yet are shown as "Soon" rather than
 * omitted, so the product reads as a coherent whole rather than as a handful
 * of unrelated screens.
 */
const NAV_GROUPS: NavGroup[] = [
  {
    label: 'Overview',
    items: [{ label: 'Dashboard', to: '/', icon: LayoutDashboard, permission: 'dashboard:admin' }],
  },
  {
    label: 'People',
    items: [
      { label: 'Students', to: '/students', icon: GraduationCap, permission: 'student:read' },
      { label: 'Teachers & staff', to: '/staff', icon: Users, permission: 'staff:read' },
    ],
  },
  {
    label: 'Academics',
    items: [
      { label: 'Classes', to: '/academics/classes', icon: Layers, permission: 'academics:read' },
      { label: 'Subjects', to: '/academics/subjects', icon: BookOpen, permission: 'academics:read' },
      { label: 'Attendance', to: '/attendance', icon: ClipboardCheck, permission: 'attendance:read' },
      { label: 'Register', to: '/attendance/register', icon: CalendarDays, permission: 'attendance:read' },
      { label: 'Exams', to: '/exams', icon: FileCheck2, permission: 'result:read' },
      { label: 'Enter marks', to: '/exams/marks', icon: PenLine, permission: 'marks:enter' },
      { label: 'Results', to: '/exams/results', icon: Award, permission: 'result:read' },
    ],
  },
  {
    label: 'Timetable',
    items: [
      { label: 'Section timetable', to: '/timetable', icon: CalendarRange, permission: 'timetable:read' },
      { label: 'Teacher timetable', to: '/timetable/teacher', icon: Users, permission: 'timetable:read' },
      { label: 'Bell schedule', to: '/timetable/periods', icon: Clock, permission: 'timetable:manage' },
    ],
  },
  {
    label: 'Finance',
    items: [
      { label: 'Fee collection', to: '/fees', icon: Receipt, permission: 'fee:collect' },
      { label: 'Invoices', to: '/fees/invoices', icon: FileText, permission: 'invoice:read' },
      { label: 'Defaulters', to: '/fees/defaulters', icon: TriangleAlert, permission: 'report:financial' },
      { label: 'Overview', to: '/finance', icon: Wallet, permission: 'report:financial' },
    ],
  },
  {
    label: 'Reports',
    items: [
      {
        label: 'Report hub',
        to: '/reports',
        icon: FileBarChart,
        anyPermission: ['report:academic', 'report:financial'],
      },
    ],
  },
  {
    label: 'Communication',
    items: [
      { label: 'Notice board', to: '/notices', icon: Megaphone, permission: 'notice:read' },
      { label: 'Manage notices', to: '/notices/manage', icon: Send, permission: 'notice:manage' },
    ],
  },
  {
    label: 'Administration',
    items: [
      { label: 'School profile', to: '/settings/school', icon: Settings, permission: 'school:read' },
      { label: 'Campuses', to: '/settings/campuses', icon: Building2, permission: 'school:read' },
      { label: 'Academic sessions', to: '/settings/sessions', icon: CalendarRange, permission: 'academics:read' },
    ],
  },
]

export function Sidebar({ onNavigate }: { onNavigate?: () => void }) {
  const { can } = useAuth()

  const visibleGroups = NAV_GROUPS.map((group) => ({
    ...group,
    items: group.items.filter((item) => {
      if (item.anyPermission) {
        return item.anyPermission.some((permission) => can(permission))
      }
      return !item.permission || can(item.permission)
    }),
  })).filter((group) => group.items.length > 0)

  return (
    <nav className="flex h-full flex-col gap-6 overflow-y-auto px-3 py-4" aria-label="Main">
      {visibleGroups.map((group) => (
        <div key={group.label}>
          <p className="mb-1.5 px-3 text-xs font-semibold uppercase tracking-wide text-ink-400">
            {group.label}
          </p>
          <ul className="space-y-0.5">
            {group.items.map((item) => (
              <li key={item.to}>
                {item.upcoming ? (
                  <span
                    className="flex cursor-not-allowed items-center gap-2.5 rounded-md px-3 py-2 text-sm text-ink-400"
                    aria-disabled="true"
                  >
                    <item.icon className="size-4 shrink-0" aria-hidden="true" />
                    <span className="flex-1">{item.label}</span>
                    <span className="rounded-full bg-ink-100 px-1.5 py-0.5 text-[10px] font-medium text-ink-500">
                      Soon
                    </span>
                  </span>
                ) : (
                  <NavLink
                    to={item.to}
                    end={item.to === '/'}
                    onClick={onNavigate}
                    className={({ isActive }) =>
                      cn(
                        'flex items-center gap-2.5 rounded-md px-3 py-2 text-sm font-medium transition-colors',
                        isActive
                          ? 'bg-brand-50 text-brand-700'
                          : 'text-ink-600 hover:bg-ink-100 hover:text-ink-900',
                      )
                    }
                  >
                    <item.icon className="size-4 shrink-0" aria-hidden="true" />
                    {item.label}
                  </NavLink>
                )}
              </li>
            ))}
          </ul>
        </div>
      ))}
    </nav>
  )
}
