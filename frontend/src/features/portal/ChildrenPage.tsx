import { useQuery } from '@tanstack/react-query'
import { ChevronRight, Users } from 'lucide-react'
import { Link } from 'react-router-dom'
import { fetchChildren } from '@/api/endpoints/portal'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Badge } from '@/components/ui/Badge'
import { Card } from '@/components/ui/Card'
import { EmptyState } from '@/components/ui/States'
import { humanize, studentStatusTone } from './format'
import { PortalQuery } from './PortalQuery'

/**
 * A parent's children -- exactly the list the server returns.
 *
 * Nothing here filters or adds: a child appears only because the school
 * linked them to this account and switched their portal access on.
 */
export function ChildrenPage() {
  const query = useQuery({ queryKey: ['portal', 'children'], queryFn: fetchChildren })

  return (
    <PageContainer>
      <PageHeader title="My children" description="Children the school has shared with your account." />

      <PortalQuery
        query={query}
        isEmpty={(children) => children.length === 0}
        empty={
          <EmptyState
            title="No children are shared with you yet"
            description="The school decides which children each account can see. Please contact the school office if one is missing."
            icon={<Users className="size-6" aria-hidden="true" />}
          />
        }
      >
        {(children) => (
          <Card>
            <ul className="divide-y divide-ink-100">
              {children.map((child) => (
                <li key={child.id}>
                  <Link
                    to={`/portal/children/${child.id}`}
                    className="flex items-center gap-3 px-5 py-4 hover:bg-ink-50"
                  >
                    <div className="min-w-0 flex-1">
                      <p className="truncate font-medium text-ink-900">{child.fullName}</p>
                      <p className="text-sm text-ink-500">
                        {[child.className, child.sectionName].filter(Boolean).join(' - ') ||
                          'Not placed in a class this session'}
                      </p>
                    </div>
                    {child.status !== 'ACTIVE' && (
                      <Badge tone={studentStatusTone(child.status)}>{humanize(child.status)}</Badge>
                    )}
                    <ChevronRight className="size-4 shrink-0 text-ink-400" aria-hidden="true" />
                  </Link>
                </li>
              ))}
            </ul>
          </Card>
        )}
      </PortalQuery>
    </PageContainer>
  )
}
