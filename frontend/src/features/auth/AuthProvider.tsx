import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react'
import { setSessionExpiredHandler } from '@/api/client'
import * as authApi from '@/api/endpoints/auth'
import { tokenStore } from '@/api/tokenStore'
import type { AuthenticatedUser, LoginResponse } from '@/api/types'
import { rememberAccount } from './recentAccounts'
import { setMoneyCurrency } from '@/features/finance/money'
import { forgetExamChoices } from '@/lib/examChoice'

interface AuthContextValue {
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

const AuthContext = createContext<AuthContextValue | null>(null)

/**
 * The page-load refresh, shared by every run of the restore effect.
 *
 * Refresh tokens rotate: exchanging one retires it. React runs effects twice
 * in development, so two restores used to send the same token at once; when
 * the second reached the server after the first had rotated it, it was
 * refused and the person was signed out of a perfectly good session. Both
 * runs now wait on the one exchange.
 */
let restoreInFlight: { refreshToken: string; session: Promise<LoginResponse> } | null = null

function restoreSession(refreshToken: string): Promise<LoginResponse> {
  if (restoreInFlight?.refreshToken !== refreshToken) {
    restoreInFlight = { refreshToken, session: authApi.refresh(refreshToken) }
  }
  return restoreInFlight.session
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthenticatedUser | null>(null)
  const [isInitialising, setIsInitialising] = useState(true)

  /**
   * Restores the session on page load.
   *
   * The access token lives in memory, so a reload always loses it. If a
   * refresh token survived, it is exchanged for a fresh pair; otherwise the
   * user is simply signed out. The server is the authority here -- we never
   * trust a cached user object from storage.
   */
  useEffect(() => {
    let cancelled = false

    async function restore() {
      const refreshToken = tokenStore.getRefreshToken()
      if (!refreshToken) {
        if (!cancelled) setIsInitialising(false)
        return
      }

      try {
        const session = await restoreSession(refreshToken)
        tokenStore.set(session.accessToken, session.refreshToken)
        if (!cancelled) setUser(session.user)
      } catch {
        tokenStore.clear()
        if (!cancelled) setUser(null)
      } finally {
        if (!cancelled) setIsInitialising(false)
      }
    }

    void restore()
    return () => {
      cancelled = true
    }
  }, [])

  // Money is formatted in the school's own currency. Set during render, not
  // in an effect, so the very first screen after sign-in already shows it.
  setMoneyCurrency(user?.schoolCurrency)

  // The Axios interceptor cannot reach React state, so it calls this when a
  // refresh fails and the session is unrecoverable.
  useEffect(() => {
    setSessionExpiredHandler(() => setUser(null))
  }, [])

  const acceptSession = useCallback((session: LoginResponse) => {
    tokenStore.set(session.accessToken, session.refreshToken)
    // For "Switch account": the name, role and email only, on this device.
    rememberAccount(session.user)
    setUser(session.user)
  }, [])

  const signIn = useCallback(async (email: string, password: string, platform = false) => {
    acceptSession(await (platform ? authApi.platformLogin({ email, password }) : authApi.login({ email, password })))
  }, [acceptSession])

  const signOut = useCallback(async () => {
    try {
      await authApi.logout(tokenStore.getRefreshToken())
    } catch {
      // Revoking server-side is best effort. Local state is cleared either
      // way, so the user is never stuck in a half-signed-out state.
    } finally {
      tokenStore.clear()
      // The exam pages' remembered exam and section last only while signed in.
      forgetExamChoices()
      setUser(null)
    }
  }, [])

  const refreshUser = useCallback(async () => {
    setUser(await authApi.fetchCurrentUser())
  }, [])

  const can = useCallback(
    (permission: string) => user?.permissions.includes(permission) ?? false,
    [user],
  )

  const hasRole = useCallback((role: string) => user?.roles.includes(role) ?? false, [user])

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      isInitialising,
      isAuthenticated: user !== null,
      signIn,
      acceptSession,
      signOut,
      can,
      hasRole,
      refreshUser,
    }),
    [user, isInitialising, signIn, acceptSession, signOut, can, hasRole, refreshUser],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext)
  if (!context) {
    throw new Error('useAuth must be used inside an AuthProvider')
  }
  return context
}
