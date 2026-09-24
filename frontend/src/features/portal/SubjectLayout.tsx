import { useQuery } from '@tanstack/react-query'
import { ArrowLeft } from 'lucide-react'
import { Link, NavLink, Outlet } from 'react-router-dom'
import { fetchProfile, scopeKey } from '@/api/endpoints/portal'
import { PageContainer } from '@/components/layout/PageHeader'
import { Badge } from '@/components/ui/Badge'
import { Skeleton } from '@/components/ui/States'
import { FEES_PERMISSION } from '@/features/auth/access'
import { useAuth } from '@/features/auth/AuthProvider'
import { cn } from '@/lib/cn'
import { humanize, studentStatusTone } from './format'
import { PortalQuery } from './PortalQuery'
import { scopePath, usePortalScope } from './usePortalScope'

/**
 * The frame around one child's pages (parent) or the student's own.
 *
 * Loads the profile first. If the server will not show it -- the child is
 * not this parent's, access was switched off, or they were archived -- the
 * same "not available" message replaces every tab, and nothing below asks
 * the server for anything else.
 *
 * The Fees and Payments tabs need portal:fees, which only parents hold (D1).
 * Hiding them is for tidiness; the server refuses those calls regardless.
 */
export function SubjectLayout() {
  const scope = usePortalScope()
  const { can } = useAuth()
  const query = useQuery({ queryKey: [...scopeKey(scope), 'profile'], queryFn: () => fetchProfile(scope) })
  const root = scopePath(scope)

  const tabs = [
    { label: 'Profile', to: root, end: true },
    { label: 'Attendance', to: `${root}/attendance` },
    { label: 'Results', to: `${root}/results` },
    { label: 'Timetable', to: `${root}/timetable` },
  ]
  if (scope.kind === 'child' && can(FEES_PERMISSION)) {
    tabs.push({ label: 'Fees', to: `${root}/invoices` }, { label: 'Payments', to: `${root}/payments` })
  }

  return (
    <PageContainer>
      {scope.kind === 'child' && (
        <Link
          to="/portal/children"
          className="mb-3 inline-flex items-center gap-1 text-sm text-ink-600 hover:text-ink-900"
        >
          <ArrowLeft className="size-4" aria-hidden="true" />
          All children
        </Link>
      )}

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
            <div className="mb-4 flex flex-wrap items-center gap-2">
              <h1 className="text-xl font-semibold text-ink-900">{profile.fullName}</h1>
              {profile.status !== 'ACTIVE' && (
                <Badge tone={studentStatusTone(profile.status)}>{humanize(profile.status)}</Badge>
              )}
            </div>

            {/* Phones get a grid of every tab, so none is hidden off-screen (the
                active one included); wider screens get underlined tabs. */}
            <nav aria-label="Sections" className="mb-6 sm:border-b sm:border-ink-200">
              <ul className="grid grid-cols-3 gap-1.5 sm:flex sm:gap-1">
                {tabs.map((tab) => (
                  <li key={tab.to}>
                    <NavLink
                      to={tab.to}
                      end={tab.end}
                      className={({ isActive }) =>
                        cn(
                          'flex min-h-10 items-center justify-center rounded-md px-3 py-2 text-sm font-medium whitespace-nowrap',
                          'sm:min-h-0 sm:rounded-none sm:border-b-2',
                          isActive
                            ? 'bg-brand-50 text-brand-700 sm:border-brand-600 sm:bg-transparent'
                            : 'bg-ink-100 text-ink-600 hover:text-ink-900 sm:border-transparent sm:bg-transparent',
                        )
                      }
                    >
                      {tab.label}
                    </NavLink>
                  </li>
                ))}
              </ul>
            </nav>

            <Outlet />
          </>
        )}
      </PortalQuery>
    </PageContainer>
  )
}
