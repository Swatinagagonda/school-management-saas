import type { ReactNode } from 'react'
import { Navigate } from 'react-router-dom'
import { useAuth } from '@/features/auth/AuthProvider'

/**
 * The home page: a school's dashboard, or for the Super Admin -- who belongs
 * to no school and has no dashboard -- the list of schools (2026-11-07).
 */
export function SchoolOrPlatformHome({ children }: { children: ReactNode }) {
  const { user } = useAuth()
  if (user?.platformUser) return <Navigate to="/platform/schools" replace />
  return <>{children}</>
}
