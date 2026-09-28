import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { Skeleton } from '@/components/ui/States'
import { isPortalOnly } from './access'
import { useAuth } from './AuthProvider'

/** The one screen a user with a temporary password may use. */
export const CHANGE_PASSWORD_PATH = '/change-password'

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
    // Remember where they were going, so login can send them back.
    return <Navigate to="/login" replace state={{ from: location.pathname }} />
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
