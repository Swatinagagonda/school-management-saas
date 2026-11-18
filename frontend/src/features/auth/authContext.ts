import { createContext, useContext } from 'react'
import type { AuthenticatedUser, LoginResponse } from '@/api/types'

/**
 * The sign-in context, kept apart from AuthProvider.tsx so that file exports
 * only components and hooks (fast refresh). AuthProvider fills it.
 */
export interface AuthContextValue {
  user: AuthenticatedUser | null
  /** True until the initial session restore finishes. */
  isInitialising: boolean
  isAuthenticated: boolean
  /** {@code platform}: the Super Admin's sign-in page, which only platform accounts pass. */
  signIn: (email: string, password: string, platform?: boolean) => Promise<void>
  /** Starts a session someone has already signed in to another way: a code sent to their phone. */
  acceptSession: (session: LoginResponse) => void
  signOut: () => Promise<void>
  /** Permission check. Mirrors, but never replaces, the backend check. */
  can: (permission: string) => boolean
  hasRole: (role: string) => boolean
  /** Reads the signed-in user again, after a change to them or their school (a new logo). */
  refreshUser: () => Promise<void>
}

export const AuthContext = createContext<AuthContextValue | null>(null)

/** The sign-in, or null outside an AuthProvider (a printout rendered on its own). Never throws. */
export function useOptionalAuth(): AuthContextValue | null {
  return useContext(AuthContext)
}
