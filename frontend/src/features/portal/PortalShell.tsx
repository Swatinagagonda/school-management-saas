import { Bell, GraduationCap, Home, LogOut, Megaphone, UserRound, Users, type LucideIcon } from 'lucide-react'
import { Suspense } from 'react'
import { Link, NavLink, Outlet, useLocation } from 'react-router-dom'
import { ErrorBoundary } from '@/components/ErrorBoundary'
import { OfflineBanner } from '@/components/OfflineBanner'
import { Button } from '@/components/ui/Button'
import { PageSkeleton } from '@/components/ui/States'
import { isPortalOnly, PARENT_PERMISSION, STUDENT_PERMISSION } from '@/features/auth/access'
import { useAuth } from '@/features/auth/AuthProvider'
import { NotificationBell } from '@/features/notifications/NotificationBell'
import { cn } from '@/lib/cn'

interface PortalNavItem {
  label: string
  to: string
  icon: LucideIcon
  end?: boolean
}

/**
 * The frame for parents and students.
 *
 * Separate from the staff AppShell on purpose: a parent holds none of the
 * staff permissions, so the staff sidebar would be an empty column. The
 * portal is phone-first -- most families will only ever open it on a phone --
 * so below `sm` the navigation is a bottom tab bar within thumb reach, and
 * from `sm` up it is a row of tabs under the header.
 *
 * Which items appear follows the caller's permissions, which is a usability
 * choice; the server authorises every request regardless.
 */
export function PortalShell() {
  const { user, can, signOut } = useAuth()
  const location = useLocation()

  const items: PortalNavItem[] = [{ label: 'Home', to: '/portal', icon: Home, end: true }]
  if (can(PARENT_PERMISSION)) items.push({ label: 'Children', to: '/portal/children', icon: Users })
  if (can(STUDENT_PERMISSION)) items.push({ label: 'My records', to: '/portal/me', icon: UserRound })
  items.push({ label: 'Notices', to: '/portal/notices', icon: Megaphone })
  items.push({ label: 'Inbox', to: '/portal/notifications', icon: Bell })

  return (
    <div className="min-h-dvh bg-ink-50">
      <OfflineBanner />

      <a
        href="#portal-content"
        className="sr-only focus:not-sr-only focus:absolute focus:left-4 focus:top-4 focus:z-50 focus:rounded-md focus:bg-white focus:px-4 focus:py-2 focus:shadow-raised"
      >
        Skip to content
      </a>

      <header className="sticky top-0 z-30 border-b border-ink-200 bg-white">
        <div className="mx-auto flex h-14 max-w-5xl items-center gap-3 px-4 sm:px-6">
          <div className="flex min-w-0 items-center gap-2.5">
            <div className="flex size-8 shrink-0 items-center justify-center rounded-lg bg-brand-600 text-white">
              <GraduationCap className="size-4" aria-hidden="true" />
            </div>
            <div className="min-w-0">
              <p className="truncate text-sm font-semibold text-ink-900">
                {user?.schoolName ?? 'School portal'}
              </p>
              <p className="truncate text-xs text-ink-500">{user?.fullName}</p>
            </div>
          </div>

          <div className="ml-auto flex items-center gap-1 sm:gap-2">
            {!isPortalOnly(user) && (
              <Link
                to="/"
                className="rounded-md px-2 py-1.5 text-sm font-medium text-brand-700 hover:bg-brand-50"
              >
                Staff view
              </Link>
            )}
            <NotificationBell to="/portal/notifications" />
            <Link
              to="/change-password"
              state={{ from: location.pathname }}
              className="hidden rounded-md px-2 py-1.5 text-sm text-ink-600 hover:bg-ink-100 sm:block"
            >
              Password
            </Link>
            <Button
              variant="ghost"
              size="sm"
              onClick={() => void signOut()}
              leftIcon={<LogOut className="size-4" aria-hidden="true" />}
            >
              <span className="sr-only sm:not-sr-only">Sign out</span>
            </Button>
          </div>
        </div>

        {/* Tabs from sm up */}
        <nav aria-label="Portal" className="hidden border-t border-ink-100 sm:block">
          <ul className="mx-auto flex max-w-5xl gap-1 overflow-x-auto px-4 sm:px-6">
            {items.map((item) => (
              <li key={item.to}>
                <NavLink
                  to={item.to}
                  end={item.end}
                  className={({ isActive }) =>
                    cn(
                      'flex items-center gap-2 border-b-2 px-3 py-2.5 text-sm font-medium whitespace-nowrap',
                      isActive
                        ? 'border-brand-600 text-brand-700'
                        : 'border-transparent text-ink-600 hover:text-ink-900',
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
      <main id="portal-content" className="pb-20 sm:pb-0">
        <ErrorBoundary key={location.pathname}>
          <Suspense fallback={<PageSkeleton />}>
            <Outlet />
          </Suspense>
        </ErrorBoundary>
      </main>

      {/* Bottom tab bar below sm */}
      <nav
        aria-label="Portal"
        className="fixed inset-x-0 bottom-0 z-30 border-t border-ink-200 bg-white pb-[env(safe-area-inset-bottom)] sm:hidden"
      >
        <ul className="grid" style={{ gridTemplateColumns: `repeat(${items.length}, minmax(0, 1fr))` }}>
          {items.map((item) => (
            <li key={item.to}>
              <NavLink
                to={item.to}
                end={item.end}
                className={({ isActive }) =>
                  cn(
                    'flex flex-col items-center gap-0.5 py-2 text-[11px] font-medium',
                    isActive ? 'text-brand-700' : 'text-ink-500',
                  )
                }
              >
                <item.icon className="size-5" aria-hidden="true" />
                {item.label}
              </NavLink>
            </li>
          ))}
        </ul>
      </nav>
    </div>
  )
}
