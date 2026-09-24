import { useQuery } from '@tanstack/react-query'
import { ArrowRight, Megaphone, Users } from 'lucide-react'
import { Link } from 'react-router-dom'
import { fetchPortalDashboard } from '@/api/endpoints/portal'
import type { PortalChildCard } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Badge } from '@/components/ui/Badge'
import { Card, CardBody } from '@/components/ui/Card'
import { EmptyState, Skeleton } from '@/components/ui/States'
import { useAuth } from '@/features/auth/AuthProvider'
import { formatMoney, isPositive } from '@/features/finance/money'
import { PortalQuery } from './PortalQuery'

/**
 * The portal's first screen (DSH-5).
 *
 * One card per child the server says this parent may see, or the student's
 * own card. Every figure comes from GET /portal/dashboard; the balance is
 * present only when the server decided the reader may see fees.
 */
export function PortalDashboardPage() {
  const { user } = useAuth()
  const query = useQuery({ queryKey: ['portal', 'dashboard'], queryFn: fetchPortalDashboard })

  return (
    <PageContainer>
      <PageHeader title={`Welcome, ${user?.firstName ?? ''}`.trim()} description={user?.schoolName} />

      <PortalQuery
        query={query}
        skeleton={<DashboardSkeleton />}
        isEmpty={(data) => data.children.length === 0}
        empty={
          <EmptyState
            title="No children are shared with you yet"
            description="The school decides which children each account can see. Please contact the school office if one is missing."
            icon={<Users className="size-6" aria-hidden="true" />}
          />
        }
      >
        {(data) => (
          <div className="space-y-6">
            <ul className="grid gap-4 sm:grid-cols-2">
              {data.children.map((card) => (
                <li key={card.id}>
                  <ChildSummaryCard card={card} student={data.viewer === 'STUDENT'} />
                </li>
              ))}
            </ul>

            <Card>
              <CardBody className="flex items-center justify-between gap-4">
                <div className="flex items-center gap-3">
                  <Megaphone className="size-5 text-brand-600" aria-hidden="true" />
                  <p className="text-sm text-ink-700">
                    {data.notices === 1 ? '1 notice' : `${data.notices} notices`} on the board
                  </p>
                </div>
                <Link to="/portal/notices" className="text-sm font-medium text-brand-700 hover:underline">
                  Read notices
                </Link>
              </CardBody>
            </Card>
          </div>
        )}
      </PortalQuery>
    </PageContainer>
  )
}

function ChildSummaryCard({ card, student }: { card: PortalChildCard; student: boolean }) {
  const to = student ? '/portal/me' : `/portal/children/${card.id}`
  const placement = [card.className, card.sectionName].filter(Boolean).join(' - ')

  return (
    <Card className="h-full">
      <CardBody className="space-y-4">
        <div>
          <h2 className="text-base font-semibold text-ink-900">{card.fullName}</h2>
          <p className="text-sm text-ink-500">{placement || 'Not placed in a class this session'}</p>
        </div>

        <dl className="grid grid-cols-2 gap-3 text-sm">
          <div>
            <dt className="text-ink-500">Attendance</dt>
            <dd className="mt-0.5 flex flex-wrap items-center gap-2 font-medium text-ink-900">
              {card.attendancePercentage ? `${card.attendancePercentage}%` : 'No records yet'}
              {card.belowMinimum && <Badge tone="warning">Below minimum</Badge>}
            </dd>
          </div>
          <div>
            <dt className="text-ink-500">Published results</dt>
            <dd className="mt-0.5 font-medium text-ink-900">{card.publishedResults}</dd>
          </div>
          {card.balanceDue != null && (
            <div className="col-span-2">
              <dt className="text-ink-500">Balance due</dt>
              <dd className="mt-0.5 flex items-center gap-2 font-medium text-ink-900">
                {formatMoney(card.balanceDue)}
                {isPositive(card.balanceDue) ? (
                  <Badge tone="warning">Outstanding</Badge>
                ) : (
                  <Badge tone="success">Settled</Badge>
                )}
              </dd>
            </div>
          )}
        </dl>

        <Link
          to={to}
          className="inline-flex items-center gap-1 text-sm font-medium text-brand-700 hover:underline"
        >
          {student ? 'Open my records' : `Open ${card.fullName.split(' ')[0]}'s records`}
          <ArrowRight className="size-4" aria-hidden="true" />
        </Link>
      </CardBody>
    </Card>
  )
}

function DashboardSkeleton() {
  return (
    <div className="grid gap-4 sm:grid-cols-2" role="status" aria-label="Loading">
      <span className="sr-only">Loading</span>
      {[0, 1].map((key) => (
        <Card key={key}>
          <CardBody className="space-y-3">
            <Skeleton className="h-5 w-40" />
            <Skeleton className="h-4 w-24" />
            <Skeleton className="h-10 w-full" />
          </CardBody>
        </Card>
      ))}
    </div>
  )
}
