import { GraduationCap, LogOut, Menu, X } from 'lucide-react'
import { Suspense, useEffect, useState } from 'react'
import { Link, Outlet, useLocation } from 'react-router-dom'
import { ErrorBoundary } from '@/components/ErrorBoundary'
import { OfflineBanner } from '@/components/OfflineBanner'
import { Button } from '@/components/ui/Button'
import { PageSkeleton } from '@/components/ui/States'
import { hasPortal } from '@/features/auth/access'
import { useAuth } from '@/features/auth/AuthProvider'
import { NotificationBell } from '@/features/notifications/NotificationBell'
import { cn } from '@/lib/cn'
import { Sidebar } from './Sidebar'

/**
 * The frame every authenticated screen sits in.
 *
 * <p>Sidebar is fixed from the large breakpoint up and a slide-over drawer
 * below it, so the product is usable on a phone from the start rather than
 * having responsiveness retrofitted at the end.
 */
export function AppShell() {
  const { user, signOut } = useAuth()
  const [drawerOpen, setDrawerOpen] = useState(false)
  const location = useLocation()

  // Close the drawer on navigation, otherwise it covers the page just opened.
  useEffect(() => {
    setDrawerOpen(false)
  }, [location.pathname])

  // Escape closes the drawer: expected of anything modal.
  useEffect(() => {
    if (!drawerOpen) return
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setDrawerOpen(false)
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [drawerOpen])

  return (
    <div className="min-h-dvh bg-ink-50">
      <OfflineBanner />

      {/* Keyboard users should not have to tab through the whole nav. */}
      <a
        href="#main-content"
        className="sr-only focus:not-sr-only focus:absolute focus:left-4 focus:top-4 focus:z-50 focus:rounded-md focus:bg-white focus:px-4 focus:py-2 focus:shadow-raised"
      >
        Skip to content
      </a>

      <header className="sticky top-0 z-30 flex h-14 items-center gap-3 border-b border-ink-200 bg-white px-4">
        <button
          type="button"
          onClick={() => setDrawerOpen((open) => !open)}
          className="-ml-1 rounded-md p-2 text-ink-600 hover:bg-ink-100 lg:hidden"
          aria-label={drawerOpen ? 'Close navigation' : 'Open navigation'}
          aria-expanded={drawerOpen}
        >
          {/* The open state shows a close affordance; both branches used to
              render the same icon, so the button never changed. */}
          {drawerOpen ? (
            <X className="size-5" aria-hidden="true" />
          ) : (
            <Menu className="size-5" aria-hidden="true" />
          )}
        </button>

        <div className="flex items-center gap-2.5">
          <div className="flex size-8 items-center justify-center rounded-lg bg-brand-600 text-white">
            <GraduationCap className="size-4" aria-hidden="true" />
          </div>
          <div className="min-w-0">
            <p className="truncate text-sm font-semibold text-ink-900">
              {user?.schoolName ?? 'School Management'}
            </p>
          </div>
        </div>

        <div className="ml-auto flex items-center gap-3">
          {/* A teacher whose child is at the school holds one account with
              both roles (D2); this is their way across. */}
          {hasPortal(user) && (
            <Link
              to="/portal"
              className="rounded-md px-2 py-1.5 text-sm font-medium text-brand-700 hover:bg-brand-50"
            >
              Portal
            </Link>
          )}
          <NotificationBell />

          <div className="hidden text-right sm:block">
            <p className="text-sm font-medium text-ink-900">{user?.fullName}</p>
            <p className="text-xs text-ink-500">{user?.roles.join(', ')}</p>
          </div>
          <Button
            variant="ghost"
            size="sm"
            onClick={() => void signOut()}
            leftIcon={<LogOut className="size-4" aria-hidden="true" />}
          >
            <span className="sr-only sm:not-sr-only">Sign out</span>
          </Button>
        </div>
      </header>

      <div className="flex">
        {/* Fixed sidebar from lg up */}
        <aside className="sticky top-14 hidden h-[calc(100dvh-3.5rem)] w-60 shrink-0 border-r border-ink-200 bg-white lg:block">
          <Sidebar />
        </aside>

        {/* Drawer below lg */}
        {drawerOpen && (
          <div className="fixed inset-0 z-40 lg:hidden">
            <div
              className="absolute inset-0 bg-ink-950/40"
              onClick={() => setDrawerOpen(false)}
              aria-hidden="true"
            />
            <div className="absolute left-0 top-0 h-full w-64 bg-white shadow-overlay">
              <div className="flex h-14 items-center justify-between border-b border-ink-200 px-4">
                <span className="text-sm font-semibold text-ink-900">Menu</span>
                <button
                  type="button"
                  onClick={() => setDrawerOpen(false)}
                  className="rounded-md p-2 text-ink-600 hover:bg-ink-100"
                  aria-label="Close navigation"
                >
                  <X className="size-5" />
                </button>
              </div>
              <Sidebar onNavigate={() => setDrawerOpen(false)} />
            </div>
          </div>
        )}

        <main id="main-content" className={cn('min-w-0 flex-1')}>
          {/* One boundary pair for every routed page. Keyed on the path so a
              failure on one screen does not persist onto the next, and placed
              inside the shell so the navigation survives to carry the user
              somewhere else. */}
          <ErrorBoundary key={location.pathname}>
            <Suspense fallback={<PageSkeleton />}>
              <Outlet />
            </Suspense>
          </ErrorBoundary>
        </main>
      </div>
    </div>
  )
}
