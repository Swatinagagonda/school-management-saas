import { lazy, Suspense, type ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { PageSkeleton, Skeleton } from '@/components/ui/States'
import { isPortalOnly } from './access'
import { useAuth } from './AuthProvider'

/** The one screen a user with a temporary password may use. */
export const CHANGE_PASSWORD_PATH = '/change-password'

/**
 * The public first page, shown at "/" to anyone not signed in.
 *
 * <p>Lazy, so the marketing page is not in the bundle every signed-in person
 * downloads to reach their dashboard.
 */
const LandingPage = lazy(() =>
  import('@/features/landing/LandingPage').then((m) => ({ default: m.LandingPage })),
)

/** Where a signed-out visitor to the portal is sent. Public; never guarded. */
export const PORTAL_LOGIN_PATH = '/portal/login'

interface ProtectedRouteProps {
  children: ReactNode
  /** Optional permission the user must hold to see this route. */
  requirePermission?: string
  /** Optional: the user must hold at least one of these. */
  anyPermission?: string[]
  /** Where to send a user who lacks the permission. Defaults to the home route. */
  fallback?: string
  /**
   * Staff screens: send a portal-only account (a parent or student) to the
   * portal instead of an empty staff menu.
   */
  staffArea?: boolean
}

/**
 * Guards a route behind authentication and, optionally, a permission.
 *
 * This is a USABILITY control, not a security control. It stops a user
 * navigating to a screen they cannot use, but anyone can edit client-side
 * JavaScript. Every endpoint the screen calls is independently authorised on
 * the server, which is what actually protects the data.
 *
 * A user still holding a password the school set is sent to change it first.
 * The server refuses them everything else with PASSWORD_CHANGE_REQUIRED
 * anyway (D4); this just takes them to the one screen that works instead of
 * a page of errors.
 */
export function ProtectedRoute({
  children,
  requirePermission,
  anyPermission,
  fallback = '/',
  staffArea = false,
}: ProtectedRouteProps) {
  const { user, isAuthenticated, isInitialising, can } = useAuth()
  const location = useLocation()

  // Session restore is still in flight. Redirecting now would bounce a
  // signed-in user to the login page on every refresh.
  if (isInitialising) {
    return (
      <div className="mx-auto max-w-3xl space-y-3 px-4 py-10" role="status" aria-label="Loading">
        <span className="sr-only">Loading</span>
        <Skeleton className="h-8 w-1/3" />
        <Skeleton className="h-4 w-1/2" />
        <Skeleton className="h-4 w-2/5" />
      </div>
    )
  }

  if (!isAuthenticated) {
    // "/" is the public first page, not a guarded screen. A visitor who has
    // never signed in gets the landing page rather than being bounced
    // straight to a login form that assumes they already have an account.
    // Every other path under the shell stays guarded.
    if (location.pathname === '/') {
      return (
        <Suspense fallback={<PageSkeleton />}>
          <LandingPage />
        </Suspense>
      )
    }

    // Remember where they were going, so login can send them back -- and send
    // them to the door they came in by. A parent whose session expires on a
    // portal page should not be asked to "sign in to your school workspace".
    //
    // A login page must never sit behind this guard. If one ever does, sending
    // it to itself spins the browser instead of showing anything, so the
    // portal door is used only when we are not already standing at it; /login
    // is public in the route table and is the end of the chain.
    const door =
      location.pathname.startsWith('/portal') && location.pathname !== PORTAL_LOGIN_PATH
        ? PORTAL_LOGIN_PATH
        : '/login'
    return <Navigate to={door} replace state={{ from: location.pathname }} />
  }

  if (user?.mustChangePassword && location.pathname !== CHANGE_PASSWORD_PATH) {
    return <Navigate to={CHANGE_PASSWORD_PATH} replace state={{ from: location.pathname }} />
  }

  if (staffArea && isPortalOnly(user)) {
    return <Navigate to="/portal" replace />
  }

  if (requirePermission && !can(requirePermission)) {
    return <Navigate to={fallback} replace />
  }

  if (anyPermission && !anyPermission.some((permission) => can(permission))) {
    return <Navigate to={fallback} replace />
  }

  return <>{children}</>
}
