import { useQuery } from '@tanstack/react-query'
import {
  ArrowLeftRight,
  Award,
  Bell,
  Bus,
  BookOpenCheck,
  CalendarCheck2,
  CalendarOff,
  CalendarRange,
  ChevronDown,
  CreditCard,
  Home,
  KeyRound,
  LogOut,
  Megaphone,
  Receipt,
  UserRound,
  type LucideIcon,
  Sparkles,
  TrendingUp,
} from 'lucide-react'
import { Suspense, useMemo, useState } from 'react'
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom'
import { fetchPortalDashboard } from '@/api/endpoints/portal'
import { PersonPhoto } from '@/components/ui/PersonPhoto'
import { ErrorBoundary } from '@/components/ErrorBoundary'
import { OfflineBanner } from '@/components/OfflineBanner'
import { MyPhoto } from '@/components/ui/MyPhoto'
import { Menu, type MenuItem } from '@/components/ui/Menu'
import { PageSkeleton } from '@/components/ui/States'
import { FEES_PERMISSION, isPortalOnly, PARENT_PERMISSION, STUDENT_PERMISSION } from '@/features/auth/access'
import { useAiStatus } from '@/features/ai/useAiStatus'
import { useAuth } from '@/features/auth/AuthProvider'
import { SwitchAccountDialog } from '@/features/auth/SwitchAccountDialog'
import { NotificationBell } from '@/features/notifications/NotificationBell'
import { ThemeToggle } from '@/components/ui/ThemeToggle'
import { cn } from '@/lib/cn'
import { SchoolMark } from '@/components/layout/SchoolMark'
import { readLastChild, rememberChild } from './lastChild'
import { PortalChildContext, type PortalChild } from './portalChild'
import { DemoBar } from '@/components/layout/DemoBar'

interface PortalNavItem {
  label: string
  to: string
  icon: LucideIcon
  end?: boolean
}

/**
 * The frame for parents and students -- its own product, not the staff app.
 *
 * Separate from the staff AppShell on purpose: a parent holds none of the
 * staff permissions, and should never feel they have wandered into the
 * school office's software. So it says what it is ("Parent Portal",
 * "Student Portal") in a branded header, and offers only the handful of
 * places a family needs.
 *
 * Phone-first -- most families will only ever open it on a phone -- so below
 * `sm` the navigation is a bottom tab bar within thumb reach, and from `sm`
 * up it is a row of tabs under the header.
 *
 * Which items appear follows the caller's permissions, which is a usability
 * choice; the server authorises every request regardless.
 */
export function PortalShell() {
  const { user, can, signOut } = useAuth()
  const location = useLocation()
  const isParent = can(PARENT_PERMISSION)
  const isStudent = !isParent && can(STUDENT_PERMISSION)
  const studyHelper = Boolean(useAiStatus(isStudent).data?.studentHelperOn) && isStudent
  const [switching, setSwitching] = useState(false)
  const product = isParent ? 'Parent Portal' : 'Student Portal'

  // Whose records: the student's own, or the child a parent chose (owner, 2026-11-06). The chosen child
  // follows the address when it names one, else the one chosen last, else the first.
  const navigate = useNavigate()
  const dashboard = useQuery({ queryKey: ['portal', 'dashboard'], queryFn: fetchPortalDashboard })
  const cards = useMemo(() => dashboard.data?.children ?? [], [dashboard.data])
  const fromAddress = /^\/portal\/children\/([^/]+)/.exec(location.pathname)?.[1]
  const [picked, setPicked] = useState(() => readLastChild(user?.id))
  const chosen = isParent
    ? (cards.find((c) => c.id === fromAddress) ?? cards.find((c) => c.id === picked) ?? cards[0] ?? null)
    : (cards[0] ?? null)
  const root = !chosen ? null : isParent ? `/portal/children/${chosen.id}` : '/portal/me'
  const child: PortalChild = {
    cards,
    chosen,
    root,
    student: !isParent,
    choose: (id) => {
      setPicked(id)
      rememberChild(user?.id, id)
      // On one child's page, the same page for the other child.
      const rest = /^\/portal\/children\/[^/]+(\/.*)?$/.exec(location.pathname)
      if (rest) navigate(`/portal/children/${id}${rest[1] ?? ''}`)
    },
  }

  // One row (owner, 2026-11-06): Home, the chosen child's pages, then the school's Notices and My alerts.
  // Every page and old address is kept; "My records" and "Children" are no longer a level of their own.
  const items: PortalNavItem[] = [{ label: 'Home', to: '/portal', icon: Home, end: true }]
  if (root) {
    items.push(
      { label: 'Attendance', to: `${root}/attendance`, icon: CalendarCheck2 },
      { label: 'Results', to: `${root}/results`, icon: Award },
      { label: 'Progress', to: `${root}/progress`, icon: TrendingUp },
      { label: 'Timetable', to: `${root}/timetable`, icon: CalendarRange },
      { label: 'Homework', to: `${root}/homework`, icon: BookOpenCheck },
      { label: 'Profile', to: root, icon: UserRound, end: true },
    )
    // Parents ask for their child's leave and see the fees; a student does neither.
    if (isParent) items.push({ label: 'Leave', to: `${root}/leave`, icon: CalendarOff })
    // The child's bus (owner, 2026-12-24, step T3): parents only; students don't carry phones to school.
    if (isParent) items.push({ label: 'Bus', to: `${root}/bus`, icon: Bus })
    if (isParent && can(FEES_PERMISSION)) {
      items.push({ label: 'Fees', to: `${root}/invoices`, icon: Receipt }, { label: 'Payments', to: `${root}/payments`, icon: CreditCard })
    }
  }
  // The study helper, for a student only, when the school has switched it on (owner, 2026-11-28).
  if (studyHelper) items.push({ label: 'Study helper', to: '/portal/study-helper', icon: Sparkles })
  items.push({ label: 'Notices', to: '/portal/notices', icon: Megaphone })
  // Personal alerts (owner, 2026-11-06: was Inbox); the bell opens the same page.
  items.push({ label: 'My alerts', to: '/portal/notifications', icon: Bell })

  // A login with no email signs in with a code sent to its phone: it has no password to change.
  const byPhone = Boolean(user && !user.email)
  const accountItems: MenuItem[] = [
    ...(!byPhone
      ? [{ kind: 'link' as const, label: 'Change password', to: '/change-password', icon: <KeyRound className="size-4" /> }]
      : []),
    ...(!isPortalOnly(user)
      ? [{ kind: 'link' as const, label: 'Switch to staff view', to: '/', icon: <ArrowLeftRight className="size-4" /> }]
      : []),
    { kind: 'button', label: 'Switch account', onSelect: () => setSwitching(true), icon: <UserRound className="size-4" /> },
    { kind: 'separator' },
    { kind: 'button', label: 'Sign out', onSelect: () => void signOut(), icon: <LogOut className="size-4" />, tone: 'danger' },
  ]

  return (
    <div className="min-h-dvh bg-canvas">
      <OfflineBanner />

      <a
        href="#portal-content"
        className="sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-4 focus:z-[70] focus:rounded-lg focus:bg-white focus:px-4 focus:py-2 focus:text-sm focus:font-medium focus:shadow-overlay"
      >
        Skip to content
      </a>

      <header className="sticky top-0 z-30 shadow-[0_1px_0_0_rgb(15_23_42/0.06)]">
        {/* Brand bar: which product this is, and whose account. */}
        <div data-fixed-colors className="bg-linear-to-r from-navy-950 via-navy-900 to-brand-900 text-white">
          <div className="mx-auto flex h-16 max-w-6xl items-center gap-3 px-4 sm:px-6 lg:px-8">
            <Link to="/portal" className="flex min-w-0 items-center gap-3 rounded-lg" aria-label={`${product} home`}>
              <SchoolMark />
              <span className="min-w-0">
                <span className="block truncate text-sm font-semibold leading-5">{product}</span>
                <span className="block truncate text-xs leading-4 text-white/60">{user?.schoolName}</span>
              </span>
            </Link>

            <div className="ml-auto flex items-center gap-1 sm:gap-2">
              {!isPortalOnly(user) && (
                <Link
                  to="/"
                  className="hidden items-center gap-1.5 rounded-lg px-3 py-2 text-sm font-medium text-white/80 transition-colors hover:bg-white/10 hover:text-white sm:inline-flex"
                >
                  <ArrowLeftRight className="size-4" aria-hidden="true" />
                  Staff view
                </Link>
              )}
              <ThemeToggle tone="onDark" />
              <div className="[&_a]:text-white/75 [&_a:hover]:bg-white/10 [&_a:hover]:text-white [&_a>span]:ring-navy-900">
                <NotificationBell to="/portal/notifications" />
              </div>
              <Menu
                label="Account"
                triggerClassName="flex items-center gap-2 rounded-lg py-1 pl-1 pr-1 text-white transition-colors hover:bg-white/10 sm:pr-2 focus-visible:outline-white"
                trigger={
                  <>
                    <MyPhoto name={user?.fullName ?? '?'} size="sm" tone="light" />
                    <span className="hidden max-w-36 truncate text-sm font-medium md:block">{user?.fullName}</span>
                    <ChevronDown className="hidden size-4 text-white/60 md:block" aria-hidden="true" />
                  </>
                }
                header={
                  <div className="flex items-center gap-3">
                    <MyPhoto name={user?.fullName ?? '?'} />
                    <div className="min-w-0">
                      <p className="truncate text-sm font-semibold text-ink-900">{user?.fullName}</p>
                      <p className="truncate text-xs text-ink-500">{byPhone ? 'Signs in with a code sent to your phone' : user?.email}</p>
                      <p className="mt-0.5 text-xs font-medium text-brand-700">{product}</p>
                    </div>
                  </div>
                }
                items={accountItems}
              />
            </div>
          </div>
        </div>

        <div className="border-b border-ink-200/70 bg-white/90 backdrop-blur-md">
        {/* Whose records: the child's name and class, with chips to switch child. */}
        {chosen && (
          <div className="mx-auto flex max-w-6xl flex-wrap items-center gap-x-4 gap-y-2 px-4 pt-2.5 sm:px-6 lg:px-8">
            <div className="flex min-w-0 items-center gap-2.5">
              <PersonPhoto name={chosen.fullName} photoUrl={chosen.photoUrl} size="sm" />
              <p className="min-w-0 truncate text-sm">
                <span className="font-semibold text-ink-900">{chosen.fullName}</span>
                <span className="text-ink-500">
                  {' · '}
                  {[chosen.className, chosen.sectionName].filter(Boolean).join(' - ') || 'Not placed in a class'}
                </span>
              </p>
            </div>
            {isParent && cards.length > 1 && (
              <div role="tablist" aria-label="Choose a child" className="flex flex-wrap gap-1.5">
                {cards.map((c) => (
                  <button
                    key={c.id}
                    type="button"
                    role="tab"
                    aria-selected={c.id === chosen.id}
                    onClick={() => child.choose(c.id)}
                    className={cn(
                      'min-h-8 rounded-full border px-3 text-xs font-medium transition-colors',
                      c.id === chosen.id
                        ? 'border-brand-300 bg-brand-50 text-brand-800'
                        : 'border-ink-200 bg-white text-ink-700 hover:border-ink-300',
                    )}
                  >
                    {c.fullName.split(' ')[0]}
                  </button>
                ))}
              </div>
            )}
          </div>
        )}

        {/* On a phone one row that scrolls sideways. From a tablet up the tabs wrap onto a second line
            when they do not fit (2026-11-13): eleven tabs ran past a laptop's edge, My alerts cut off. */}
        <nav aria-label="Portal">
          <ul data-testid="portal-tabs" className="scroll-thin mx-auto flex max-w-6xl gap-1 overflow-x-auto px-4 py-2 sm:flex-wrap sm:overflow-x-visible sm:px-6 lg:px-8">
            {items.map((item) => (
              <li key={item.to}>
                <NavLink
                  to={item.to}
                  end={item.end}
                  className={({ isActive }) =>
                    cn(
                      'flex items-center gap-2 whitespace-nowrap rounded-lg px-3.5 py-2 text-sm font-medium transition-colors',
                      isActive
                        ? 'bg-brand-50 text-brand-700 ring-1 ring-brand-100'
                        : 'text-ink-600 hover:bg-ink-100 hover:text-ink-900',
                    )
                  }
                >
                  <item.icon className="size-4" aria-hidden="true" />
                  {item.label}
                </NavLink>
              </li>
            ))}
          </ul>
        </nav>
        </div>
      </header>

      <DemoBar />
      <main id="portal-content">
        <PortalChildContext.Provider value={child}>
          <ErrorBoundary key={location.pathname}>
            <Suspense fallback={<PageSkeleton />}>
              <Outlet />
            </Suspense>
          </ErrorBoundary>
        </PortalChildContext.Provider>
      </main>

      {switching && <SwitchAccountDialog onClose={() => setSwitching(false)} />}
    </div>
  )
}
