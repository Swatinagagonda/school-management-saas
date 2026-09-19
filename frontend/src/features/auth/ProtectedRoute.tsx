import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { Skeleton } from '@/components/ui/States'
import { useAuth } from './AuthProvider'

interface ProtectedRouteProps {
  children: ReactNode
  /** Optional permission the user must hold to see this route. */
  requirePermission?: string
}

/**
 * Guards a route behind authentication and, optionally, a permission.
 *
 * This is a USABILITY control, not a security control. It stops a user
 * navigating to a screen they cannot use, but anyone can edit client-side
 * JavaScript. Every endpoint the screen calls is independently authorised on
 * the server, which is what actually protects the data.
 */
export function ProtectedRoute({ children, requirePermission }: ProtectedRouteProps) {
  const { isAuthenticated, isInitialising, can } = useAuth()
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

  if (requirePermission && !can(requirePermission)) {
    return <Navigate to="/" replace />
  }

  return <>{children}</>
}
