import type { AuthenticatedUser } from '@/api/types'
import { roleLabel } from '@/components/layout/navigation'

/**
 * The accounts signed in to recently on this device, for "Switch account":
 * a principal who also holds the admin login, a teacher who is also a parent.
 *
 * Only a name, a role and an email are kept -- never a password or a token --
 * and choosing one signs out and opens the sign-in page with the email filled
 * in. Nothing stays signed in. On this device only, and forgettable.
 */
export interface RecentAccount {
  email: string
  name: string
  role: string
  /** The sign-in page this account uses. */
  door: string
  at: number
}

const KEY = 'recent-accounts'
const MAX = 5

function doorFor(user: AuthenticatedUser): string {
  const staff = user.permissions.some((p) => !p.startsWith('portal:'))
  if (staff) return '/login?as=staff'
  return user.permissions.includes('portal:student') ? '/portal/login?as=student' : '/portal/login?as=parent'
}

export function recentAccounts(): RecentAccount[] {
  try {
    const stored = JSON.parse(window.localStorage.getItem(KEY) ?? '[]')
    return Array.isArray(stored)
      ? stored.filter((a): a is RecentAccount => typeof a?.email === 'string' && typeof a?.door === 'string')
      : []
  } catch {
    return []
  }
}

/** Remembers an account just signed in to, most recent first. */
export function rememberAccount(user: AuthenticatedUser) {
  // A phone-only login has no email to fill in; it signs in with a code instead.
  const email = user.email
  if (!email) return
  try {
    const entry: RecentAccount = {
      email,
      name: user.fullName,
      role: roleLabel(user.roles),
      door: doorFor(user),
      at: Date.now(),
    }
    const others = recentAccounts().filter((a) => a.email.toLowerCase() !== email.toLowerCase())
    window.localStorage.setItem(KEY, JSON.stringify([entry, ...others].slice(0, MAX)))
  } catch {
    // Storage blocked: switching still works through "Use another account".
  }
}

export function forgetAccounts() {
  try {
    window.localStorage.removeItem(KEY)
  } catch {
    // Nothing kept, nothing to forget.
  }
}

/** The sign-in page for an account, with its email filled in. */
export function signInPath(account: Pick<RecentAccount, 'door' | 'email'>): string {
  return `${account.door}&email=${encodeURIComponent(account.email)}`
}
