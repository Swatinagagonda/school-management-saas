import { LockKeyhole } from 'lucide-react'
import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { PageContainer } from '@/components/layout/PageHeader'
import { Card, CardBody } from '@/components/ui/Card'
import { EmptyState } from '@/components/ui/States'
import { useAuth } from '@/features/auth/AuthProvider'

/**
 * A page only some roles have, opened by its address by someone else (owner, 2026-11-19).
 *
 * <p>For looks only: the server is the real guard and refuses the requests anyway. This shows one
 * calm line instead of "Something went wrong", using the same permission as the menu, and does not
 * load the page, so nothing is asked of the server.
 */
export function RoleOnly({ permission, anyPermission, notForRole, children }: {
  permission?: string
  anyPermission?: string[]
  /** A role refused even with the permission: the principal has no "My leave" (owner, 2026-12-07). */
  notForRole?: string
  children: ReactNode
}) {
  const { can, hasRole } = useAuth()
  // No permission named: anyone signed in, except the role refused ("My salary slips", 2026-12-07).
  const byPermission = permission ? can(permission) : anyPermission ? anyPermission.some((p) => can(p)) : true
  const allowed = byPermission &&
    !(notForRole && hasRole(notForRole))
  if (allowed) return <>{children}</>
  return <NotForYourRole />
}

export function NotForYourRole() {
  return (
    <PageContainer>
      <Card>
        <CardBody>
          <EmptyState
            icon={<LockKeyhole className="size-6" aria-hidden="true" />}
            title="This page is not part of your role"
            description="Your account does not include it. The menu shows everything you can open."
            action={
              <Link to="/" className="inline-flex items-center rounded-lg bg-brand-600 px-4 py-2 text-sm font-semibold text-white hover:bg-brand-700">
                Back to the dashboard
              </Link>
            }
          />
        </CardBody>
      </Card>
    </PageContainer>
  )
}
