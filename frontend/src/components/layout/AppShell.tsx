import { ArrowLeftRight, ChevronDown, KeyRound, LogOut, Menu as MenuIcon, UsersRound, X } from 'lucide-react'
import { Suspense, useEffect, useState } from 'react'
import { Link, Outlet, useLocation } from 'react-router-dom'
import { ErrorBoundary } from '@/components/ErrorBoundary'
import { OfflineBanner } from '@/components/OfflineBanner'
import { MyPhoto } from '@/components/ui/MyPhoto'
import { Menu, type MenuItem } from '@/components/ui/Menu'
import { PageSkeleton } from '@/components/ui/States'
import { hasPortal } from '@/features/auth/access'
import { useAuth } from '@/features/auth/AuthProvider'
import { SwitchAccountDialog } from '@/features/auth/SwitchAccountDialog'
import { BRAND_NAME } from '@/features/landing/brand'
import { NotificationBell } from '@/features/notifications/NotificationBell'
import { CampusScopeProvider } from '@/features/scope/CampusScope'
import { ThemeMenu } from '@/components/ui/ThemeMenu'
import { cn } from '@/lib/cn'
import { locate, roleLabel, visibleTabs } from './navigation'
import { SectionTabsContext } from './sectionTabsContext'
import { GlobalSearch } from './GlobalSearch'
import { HeaderCampusPicker, HeaderSessionPicker } from './HeaderScopePickers'
import { BottomBar } from './BottomBar'
import { NewMenu } from './NewMenu'
import { Sidebar } from './Sidebar'
import { TrialBadge } from './TrialBadge'
import { PlanBanner } from '@/features/subscription/PlanBanner'
import { DemoBar } from './DemoBar'
import { myStaffItems } from './myStaffItems'
import { fetchMyIdCard } from '@/api/endpoints/studentPdfs'
import { saveBlob } from '@/api/endpoints/reports'
import { useToast } from '@/components/ui/ToastProvider'
import { SchoolMark } from './SchoolMark'

const COLLAPSED_KEY = 'sm.sidebarCollapsed'

function readCollapsed(): boolean {
  try {
    return localStorage.getItem(COLLAPSED_KEY) === '1'
  } catch {
    return false
  }
}

/**
 * The frame every staff screen sits in.
 *
 * A full-height navigation rail on the left from the large breakpoint up
 * (collapsible to icons, remembered per browser), a slide-over drawer below
 * it, and a slim header across the workspace with search, the school year
 * and the account menu. The page's own title says where you are.
 */
export function AppShell() {
  const { user, signOut, can } = useAuth()
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [switching, setSwitching] = useState(false)
  const [collapsed, setCollapsed] = useState(readCollapsed)
  const location = useLocation()
  const here = locate(location.pathname)
  const section = here?.parent.tabs
    ? { label: here.parent.label, ordered: here.parent.ordered, tabs: visibleTabs(here.parent, can, user?.staffMember === true, user?.roles ?? [], user?.decidesLeave !== false) }
    : null

  // Close the drawer on navigation, otherwise it covers the page just opened.
  useEffect(() => {
    setDrawerOpen(false)
  }, [location.pathname])

  // Escape closes the drawer, and the page behind it does not scroll.
  useEffect(() => {
    if (!drawerOpen) return
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setDrawerOpen(false)
    }
    const previous = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    window.addEventListener('keydown', onKeyDown)
    return () => {
      document.body.style.overflow = previous
      window.removeEventListener('keydown', onKeyDown)
    }
  }, [drawerOpen])

  function toggleCollapsed() {
    setCollapsed((value) => {
      try {
        localStorage.setItem(COLLAPSED_KEY, value ? '0' : '1')
      } catch {
        // Not remembered; the toggle still works for this visit.
      }
      return !value
    })
  }

  const toast = useToast()
  // My ID card: the PDF straight to the device; a plain message if it cannot be made (no photo, left).
  async function downloadMyIdCard() {
    try {
      const file = await fetchMyIdCard()
      saveBlob(file.blob, file.fileName)
    } catch {
      toast.error('Your ID card could not be made just now. The office can print it for you.')
    }
  }

  const accountItems: MenuItem[] = [
    { kind: 'link', label: 'Change password', to: '/change-password', icon: <KeyRound className="size-4" /> },
    ...myStaffItems(user, () => void downloadMyIdCard()),
    ...(hasPortal(user)
      ? [{ kind: 'link' as const, label: 'Open Parent Portal', to: '/portal', icon: <UsersRound className="size-4" /> }]
      : []),
    { kind: 'button', label: 'Switch account', onSelect: () => setSwitching(true), icon: <ArrowLeftRight className="size-4" /> },
    // The theme is the sun/moon menu beside the bell (owner, 2026-11-01), not here.
    { kind: 'separator' },
    { kind: 'button', label: 'Sign out', onSelect: () => void signOut(), icon: <LogOut className="size-4" />, tone: 'danger' },
  ]

  return (
    <CampusScopeProvider>
    <div className="min-h-dvh bg-canvas">
      <OfflineBanner />

      {/* Keyboard users should not have to tab through the whole nav. */}
      <a
        href="#main-content"
        className="sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-4 focus:z-[70] focus:rounded-lg focus:bg-white focus:px-4 focus:py-2 focus:text-sm focus:font-medium focus:shadow-overlay"
      >
        Skip to content
      </a>

      {/* Desktop rail */}
      <aside
        className={cn(
          'fixed inset-y-0 left-0 z-30 hidden transition-[width] duration-200 lg:block',
          collapsed ? 'w-[4.5rem]' : 'w-64',
        )}
      >
        <Sidebar collapsed={collapsed} onToggleCollapsed={toggleCollapsed} />
      </aside>

      {/* Drawer below lg */}
      {drawerOpen && (
        <div className="fixed inset-0 z-50 lg:hidden" role="dialog" aria-modal="true" aria-label="Navigation">
          <div
            data-fixed-colors
            className="absolute inset-0 bg-ink-950/50 backdrop-blur-[2px] animate-fade-in"
            onClick={() => setDrawerOpen(false)}
            aria-hidden="true"
          />
          <div className="absolute inset-y-0 left-0 w-72 max-w-[85vw] shadow-overlay animate-slide-in-left">
            <Sidebar onNavigate={() => setDrawerOpen(false)} />
            <button
              type="button"
              onClick={() => setDrawerOpen(false)}
              className="absolute right-3 top-3.5 rounded-lg p-2 text-white/60 hover:bg-white/10 hover:text-white"
              aria-label="Close navigation"
            >
              <X className="size-5" aria-hidden="true" />
            </button>
          </div>
        </div>
      )}

      <div className={cn('flex min-h-dvh flex-col transition-[padding] duration-200', collapsed ? 'lg:pl-[4.5rem]' : 'lg:pl-64')}>
        <header className="sticky top-0 z-20 flex h-16 shrink-0 items-center gap-3 border-b border-ink-200/70 bg-white/85 px-4 backdrop-blur-md sm:px-6 lg:px-8">
          <button
            type="button"
            onClick={() => setDrawerOpen(true)}
            className="-ml-1.5 flex size-10 items-center justify-center rounded-lg text-ink-600 hover:bg-ink-100 lg:hidden"
            aria-label="Open navigation"
            aria-expanded={drawerOpen}
          >
            <MenuIcon className="size-5" aria-hidden="true" />
          </button>

          {/* Phones and tablets: the school's mark, since the rail is hidden. Not its name: the bar had no
              room for it below a laptop and cut it to a letter or nothing, and the search box slid over
              the mark (Step E). The Menu drawer, and a laptop's sidebar, carry the full name. */}
          <Link to="/" className="flex shrink-0 items-center lg:hidden" aria-label="Dashboard" title={user?.schoolName ?? BRAND_NAME}>
            <SchoolMark size="sm" />
          </Link>

          <div className="ml-auto flex items-center gap-1 sm:gap-2">
            {(can('student:read') || can('staff:read')) && <GlobalSearch />}
            {/* A Super Admin belongs to no school: no campus, year, trial or alerts of its own (2026-11-07). */}
            {!user?.platformUser && <HeaderCampusPicker />}
            {!user?.platformUser && <HeaderSessionPicker />}
            {/* Beside the session, where the rest of "which school, which
                year" already lives. */}
            {!user?.platformUser && <TrialBadge />}
            {/* The Portal is in the account menu (Step B). The theme: a sun/moon button opening Light,
                Dark and Match device (owner, 2026-11-01). From tablet width up: a phone's bar is full,
                and its menu drawer has the same button. */}
            <span className="hidden sm:contents"><ThemeMenu /></span>
            {!user?.platformUser && <NotificationBell />}

            {/* Starting a job should never require going home first. */}
            {!user?.platformUser && <NewMenu />}

            <span className="mx-1 hidden h-6 w-px bg-ink-200 sm:block" aria-hidden="true" />

            <Menu
              label="Account"
              triggerClassName="flex items-center gap-2.5 rounded-lg py-1 pl-1 pr-1 transition-colors hover:bg-ink-100 sm:pr-2"
              trigger={
                <>
                  <MyPhoto name={user?.fullName ?? '?'} size="sm" />
                  <span className="hidden min-w-0 text-left md:block">
                    <span className="block max-w-40 truncate text-sm font-medium leading-5 text-ink-900">
                      {user?.fullName}
                    </span>
                    <span className="block max-w-40 truncate text-xs leading-4 text-ink-600">{roleLabel(user?.roles)}</span>
                  </span>
                  <ChevronDown className="hidden size-4 text-ink-400 md:block" aria-hidden="true" />
                </>
              }
              header={
                <div className="flex items-center gap-3">
                  <MyPhoto name={user?.fullName ?? '?'} />
                  <div className="min-w-0">
                    <p className="truncate text-sm font-semibold text-ink-900">{user?.fullName}</p>
                    <p className="truncate text-xs text-ink-500">{user?.email}</p>
                    <p className="mt-0.5 truncate text-xs font-medium text-brand-700">{roleLabel(user?.roles)}</p>
                  </div>
                </div>
              }
              items={accountItems}
            />
          </div>
        </header>

        {/* The plan ended: read-only for everyone, or the grace days for whoever runs the school (2026-11-07). */}
        {!user?.platformUser && <PlanBanner />}
        <DemoBar />

        {/* On a phone, room at the bottom so the tab bar never covers the end of a page. */}
        <main id="main-content" className="min-w-0 flex-1 pb-[calc(4.5rem+env(safe-area-inset-bottom))] sm:pb-0">
          {/* One boundary pair for every routed page. Keyed on the path so a
              failure on one screen does not persist onto the next, and placed
              inside the shell so the navigation survives to carry the user
              somewhere else. */}
          <ErrorBoundary key={location.pathname}>
            <Suspense fallback={<PageSkeleton />}>
              <SectionTabsContext.Provider value={section}>
                <Outlet />
              </SectionTabsContext.Provider>
            </Suspense>
          </ErrorBoundary>
        </main>
      </div>
      {/* Phones: Home, the reader's three everyday pages, and Menu. */}
      <BottomBar menuOpen={drawerOpen} onOpenMenu={() => setDrawerOpen(true)} />
      {switching && <SwitchAccountDialog onClose={() => setSwitching(false)} />}
    </div>
    </CampusScopeProvider>
  )
}
