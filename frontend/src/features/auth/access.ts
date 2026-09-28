import type { AuthenticatedUser } from '@/api/types'

/**
 * Which side of the product a user belongs on.
 *
 * <p>These decide where to SEND someone, never what they may SEE: every
 * portal and staff endpoint is authorised on the server, which is the only
 * check that protects data. Getting one of these wrong costs a confusing
 * screen, not a leak.
 */

export const PARENT_PERMISSION = 'portal:parent'
export const STUDENT_PERMISSION = 'portal:student'
export const FEES_PERMISSION = 'portal:fees'
/** Administering portal logins; V14 grants it to SCHOOL_ADMIN alone. */
export const PORTAL_MANAGE_PERMISSION = 'portal:manage'

/** The system roles that are portal-only. Anything else is a staff role. */
const PORTAL_ROLES = new Set(['PARENT', 'STUDENT'])

/** Holds either portal permission: a parent, a student, or a teacher-parent (D2). */
export function hasPortal(user: AuthenticatedUser | null): boolean {
  return (
    user != null &&
    (user.permissions.includes(PARENT_PERMISSION) || user.permissions.includes(STUDENT_PERMISSION))
  )
}

/**
 * A portal account with nothing on the staff side.
 *
 * <p>These users are sent to /portal instead of the staff screens, which
 * would only show them an empty menu and a column of 403s. A teacher who is
 * also a parent holds a staff role, so stays on the staff side with a link
 * across.
 */
export function isPortalOnly(user: AuthenticatedUser | null): boolean {
  return (
    user != null &&
    hasPortal(user) &&
    user.roles.length > 0 &&
    user.roles.every((role) => PORTAL_ROLES.has(role))
  )
}
