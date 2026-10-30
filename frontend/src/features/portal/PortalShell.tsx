import {
  ArrowLeftRight,
  Bell,
  ChevronDown,
  CalendarOff,
  Home,
  KeyRound,
  LogOut,
  Megaphone,
  UserRound,
  Users,
  type LucideIcon,
} from 'lucide-react'
import { Suspense, useState } from 'react'
import { Link, NavLink, Outlet, useLocation } from 'react-router-dom'
import { ErrorBoundary } from '@/components/ErrorBoundary'
import { OfflineBanner } from '@/components/OfflineBanner'
import { MyPhoto } from '@/components/ui/MyPhoto'
import { Menu, type MenuItem } from '@/components/ui/Menu'
import { PageSkeleton } from '@/components/ui/States'
import { isPortalOnly, PARENT_PERMISSION, STUDENT_PERMISSION } from '@/features/auth/access'
import { useAuth } from '@/features/auth/AuthProvider'
import { SwitchAccountDialog } from '@/features/auth/SwitchAccountDialog'
import { NotificationBell } from '@/features/notifications/NotificationBell'
import { ThemeToggle } from '@/components/ui/ThemeToggle'
import { cn } from '@/lib/cn'
import { SchoolMark } from '@/components/layout/SchoolMark'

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
  const [switching, setSwitching] = useState(false)
  const product = isParent ? 'Parent Portal' : 'Student Portal'

  const items: PortalNavItem[] = [{ label: 'Home', to: '/portal', icon: Home, end: true }]
  if (isParent) items.push({ label: 'Children', to: '/portal/children', icon: Users })
  // Parents ask for their children's leave; a student does not ask for their own.
  if (isParent) items.push({ label: 'Leave', to: '/portal/leave', icon: CalendarOff })
  if (can(STUDENT_PERMISSION)) items.push({ label: 'My records', to: '/portal/me', icon: UserRound })
  items.push({ label: 'Notices', to: '/portal/notices', icon: Megaphone })
  items.push({ label: 'Inbox', to: '/portal/notifications', icon: Bell })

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

        {/* Tabs from sm up */}
        <nav aria-label="Portal" className="hidden border-b border-ink-200/70 bg-white/90 backdrop-blur-md sm:block">
          <ul className="scroll-thin mx-auto flex max-w-6xl gap-1 overflow-x-auto px-4 py-2 sm:px-6 lg:px-8">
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
      </header>

      {/* Bottom padding keeps the last card clear of the phone tab bar. */}
      <main id="portal-content" className="pb-24 sm:pb-0">
        <ErrorBoundary key={location.pathname}>
          <Suspense fallback={<PageSkeleton />}>
            <Outlet />
          </Suspense>
        </ErrorBoundary>
      </main>

      {/* Bottom tab bar below sm */}
      <nav
        aria-label="Portal"
        className="fixed inset-x-0 bottom-0 z-30 border-t border-ink-200/80 bg-white/95 pb-[env(safe-area-inset-bottom)] shadow-[0_-4px_16px_-8px_rgb(15_23_42/0.12)] backdrop-blur-md sm:hidden"
      >
        <ul className="grid px-1" style={{ gridTemplateColumns: `repeat(${items.length}, minmax(0, 1fr))` }}>
          {items.map((item) => (
            <li key={item.to}>
              <NavLink
                to={item.to}
                end={item.end}
                className={({ isActive }) =>
                  cn(
                    'group flex flex-col items-center gap-1 py-2 text-[11px] font-medium transition-colors',
                    isActive ? 'text-brand-700' : 'text-ink-500',
                  )
                }
              >
                {({ isActive }) => (
                  <>
                    <span
                      className={cn(
                        'flex h-7 w-12 items-center justify-center rounded-full transition-colors',
                        isActive ? 'bg-brand-100' : 'group-hover:bg-ink-100',
                      )}
                    >
                      <item.icon className="size-5" aria-hidden="true" />
                    </span>
                    {item.label}
                  </>
                )}
              </NavLink>
            </li>
          ))}
        </ul>
      </nav>
      {switching && <SwitchAccountDialog onClose={() => setSwitching(false)} />}
    </div>
  )
}
