import { useQuery } from '@tanstack/react-query'
import { Outlet } from 'react-router-dom'
import { fetchProfile, scopeKey } from '@/api/endpoints/portal'
import { PageContainer } from '@/components/layout/PageHeader'
import { Skeleton } from '@/components/ui/States'
import { PortalQuery } from './PortalQuery'
import { usePortalScope } from './usePortalScope'

/**
 * The frame around one child's pages (parent) or the student's own.
 *
 * Loads the profile first. If the server will not show it -- the child is
 * not this parent's, access was switched off, or they were archived -- the
 * same "not available" message replaces every page, and nothing below asks
 * the server for anything else.
 *
 * Since 2026-11-06 (owner) the child's name, class and the pages (Attendance, Results, Timetable,
 * Homework, Profile, and for parents Leave, Fees and Payments) are in the portal's one menu row, so this
 * frame no longer draws a header or tabs of its own. Every address is the same as before.
 */
export function SubjectLayout() {
  const scope = usePortalScope()
  const query = useQuery({ queryKey: [...scopeKey(scope), 'profile'], queryFn: () => fetchProfile(scope) })

  return (
    <PageContainer>
      <PortalQuery
        query={query}
        subject={scope.kind === 'child' ? 'this child' : 'your student record'}
        skeleton={
          <div className="space-y-3" role="status" aria-label="Loading">
            <span className="sr-only">Loading</span>
            <Skeleton className="h-7 w-56" />
            <Skeleton className="h-9 w-full" />
          </div>
        }
      >
        {(profile) => (
          <>
            {/* The name shows in the row above; the page still has it as its heading for screen readers. */}
            <h1 className="sr-only">{profile.fullName}</h1>
            <Outlet />
          </>
        )}
      </PortalQuery>
    </PageContainer>
  )
}
