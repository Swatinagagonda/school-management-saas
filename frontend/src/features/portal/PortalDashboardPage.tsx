import { useQuery } from '@tanstack/react-query'
import {
  ArrowRight,
  Award,
  CalendarCheck2,
  CalendarRange,
  Megaphone,
  Receipt,
  Users,
  Wallet,
  type LucideIcon,
} from 'lucide-react'
import { Link } from 'react-router-dom'
import { fetchPortalDashboard } from '@/api/endpoints/portal'
import type { PortalChildCard } from '@/api/types'
import { PageContainer } from '@/components/layout/PageHeader'
import { PersonPhoto } from '@/components/ui/PersonPhoto'
import { Badge } from '@/components/ui/Badge'
import { Card, CardBody } from '@/components/ui/Card'
import { Progress } from '@/components/ui/Progress'
import { EmptyState, Skeleton } from '@/components/ui/States'
import { PARENT_PERMISSION } from '@/features/auth/access'
import { useAuth } from '@/features/auth/AuthProvider'
import { formatMoney, isPositive } from '@/features/finance/money'
import { cn } from '@/lib/cn'
import { HomeworkDueCard } from './HomeworkDueCard'
import { PortalQuery } from './PortalQuery'

/**
 * The portal's first screen (DSH-5).
 *
 * One card per child the server says this parent may see, or the student's
 * own card. Every figure comes from GET /portal/dashboard; the balance is
 * present only when the server decided the reader may see fees.
 */
export function PortalDashboardPage() {
  const { user, can } = useAuth()
  const query = useQuery({ queryKey: ['portal', 'dashboard'], queryFn: fetchPortalDashboard })
  const isParent = can(PARENT_PERMISSION)

  return (
    <PageContainer>
      <section className="relative mb-6 overflow-hidden rounded-2xl border border-brand-100 bg-linear-to-br from-brand-50 via-white to-white px-5 py-6 sm:px-7">
        <div className="pointer-events-none absolute -right-10 -top-16 size-48 rounded-full bg-brand-100/70 blur-2xl" aria-hidden="true" />
        <div className="relative">
          <p className="text-xs font-semibold uppercase tracking-wider text-brand-600">
            {isParent ? 'Parent Portal' : 'Student Portal'}
          </p>
          <h1 className="mt-1 text-2xl font-semibold tracking-tight text-ink-950">
            Welcome, {user?.firstName}
          </h1>
          <p className="mt-1 text-sm text-ink-500">
            {isParent
              ? `Everything ${user?.schoolName ?? 'the school'} shares about your children, in one place.`
              : `Your attendance, results and timetable at ${user?.schoolName ?? 'school'}.`}
          </p>
        </div>
      </section>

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
            <HomeworkDueCard student={data.viewer === 'STUDENT'} />
            {data.viewer === 'PARENT' && (
              <h2 className="text-sm font-semibold uppercase tracking-wide text-ink-500">
                {data.children.length === 1 ? 'Your child' : `Your children (${data.children.length})`}
              </h2>
            )}
            <ul className={cn('grid gap-5', data.children.length > 1 && 'lg:grid-cols-2')}>
              {data.children.map((card) => (
                <li key={card.id} className="min-w-0">
                  <ChildSummaryCard card={card} student={data.viewer === 'STUDENT'} />
                </li>
              ))}
            </ul>

            <Link
              to="/portal/notices"
              className="group flex items-center gap-4 rounded-xl border border-ink-200/80 bg-white p-4 shadow-card transition-[box-shadow,border-color] hover:border-brand-200 hover:shadow-raised sm:p-5"
            >
              <span className="flex size-11 shrink-0 items-center justify-center rounded-xl bg-brand-50 text-brand-600 ring-1 ring-brand-100">
                <Megaphone className="size-5" aria-hidden="true" />
              </span>
              <span className="min-w-0 flex-1">
                <span className="block text-sm font-semibold text-ink-900">School notices</span>
                <span className="block text-sm text-ink-500">
                  {data.notices === 1 ? '1 notice' : `${data.notices} notices`} on the board
                </span>
              </span>
              <span className="inline-flex items-center gap-1 text-sm font-medium text-brand-700">
                <span className="hidden sm:inline">Read notices</span>
                <ArrowRight className="size-4 transition-transform group-hover:translate-x-0.5" aria-hidden="true" />
              </span>
            </Link>
          </div>
        )}
      </PortalQuery>
    </PageContainer>
  )
}

function ChildSummaryCard({ card, student }: { card: PortalChildCard; student: boolean }) {
  const base = student ? '/portal/me' : `/portal/children/${card.id}`
  const placement = [card.className, card.sectionName].filter(Boolean).join(' - ')
  const percentage = card.attendancePercentage != null ? Number(card.attendancePercentage) : null

  const shortcuts: { label: string; to: string; icon: LucideIcon }[] = [
    { label: 'Attendance', to: `${base}/attendance`, icon: CalendarCheck2 },
    { label: 'Results', to: `${base}/results`, icon: Award },
    { label: 'Timetable', to: `${base}/timetable`, icon: CalendarRange },
  ]
  if (card.balanceDue != null) shortcuts.push({ label: 'Fees', to: `${base}/invoices`, icon: Receipt })

  return (
    <Card className="h-full overflow-hidden">
      <div className="flex items-center gap-4 border-b border-ink-100 px-5 py-4">
        <PersonPhoto name={card.fullName} photoUrl={card.photoUrl} size="lg" />
        <div className="min-w-0 flex-1">
          <h2 className="truncate text-base font-semibold text-ink-900">{card.fullName}</h2>
          <p className="truncate text-sm text-ink-500">{placement || 'Not placed in a class this session'}</p>
        </div>
      </div>

      <CardBody className="space-y-5">
        <dl className="grid grid-cols-2 gap-3">
          <div className="rounded-xl bg-ink-50 p-3.5 ring-1 ring-ink-100">
            <dt className="flex items-center gap-1.5 text-xs font-medium text-ink-500">
              <CalendarCheck2 className="size-3.5" aria-hidden="true" />
              Attendance
            </dt>
            <dd className="mt-1">
              <span className="flex flex-wrap items-center gap-2">
                <span
                  className={cn(
                    'font-semibold tabular',
                    card.attendancePercentage ? 'text-xl text-ink-950' : 'text-sm text-ink-500',
                  )}
                >
                  {card.attendancePercentage ? `${card.attendancePercentage}%` : 'No records yet'}
                </span>
                {card.belowMinimum && <Badge tone="warning">Below minimum</Badge>}
              </span>
              {percentage != null && (
                <Progress
                  value={percentage}
                  max={100}
                  tone={card.belowMinimum ? 'warning' : 'success'}
                  label="Attendance this session"
                  size="sm"
                  className="mt-2"
                />
              )}
            </dd>
          </div>
          <div className="rounded-xl bg-ink-50 p-3.5 ring-1 ring-ink-100">
            <dt className="flex items-center gap-1.5 text-xs font-medium text-ink-500">
              <Award className="size-3.5" aria-hidden="true" />
              Published results
            </dt>
            <dd className="mt-1 text-xl font-semibold text-ink-950 tabular">{card.publishedResults}</dd>
          </div>
          {card.balanceDue != null && (
            <div className="col-span-2 rounded-xl bg-ink-50 p-3.5 ring-1 ring-ink-100">
              <dt className="flex items-center gap-1.5 text-xs font-medium text-ink-500">
                <Wallet className="size-3.5" aria-hidden="true" />
                Balance due
              </dt>
              <dd className="mt-1 flex flex-wrap items-center gap-2">
                <span className="text-xl font-semibold text-ink-950 tabular">{formatMoney(card.balanceDue)}</span>
                {isPositive(card.balanceDue) ? (
                  <Badge tone="warning" withDot>
                    Outstanding
                  </Badge>
                ) : (
                  <Badge tone="success" withDot>
                    Settled
                  </Badge>
                )}
              </dd>
            </div>
          )}
        </dl>

        <nav aria-label={`${card.fullName} shortcuts`} className="grid grid-cols-2 gap-2 sm:grid-cols-4">
          {shortcuts.map((shortcut) => (
            <Link
              key={shortcut.label}
              to={shortcut.to}
              className="flex flex-col items-center gap-1.5 rounded-xl border border-ink-200/80 px-2 py-3 text-xs font-medium text-ink-700 transition-colors hover:border-brand-200 hover:bg-brand-50 hover:text-brand-700"
            >
              <shortcut.icon className="size-[18px] text-brand-600" aria-hidden="true" />
              {shortcut.label}
            </Link>
          ))}
        </nav>
      </CardBody>

      <Link
        to={base}
        className="group flex items-center justify-between border-t border-ink-100 bg-ink-50/60 px-5 py-3 text-sm font-medium text-brand-700 transition-colors hover:bg-brand-50"
      >
        {student ? 'Open my records' : `Open ${card.fullName.split(' ')[0]}'s records`}
        <ArrowRight className="size-4 transition-transform group-hover:translate-x-0.5" aria-hidden="true" />
      </Link>
    </Card>
  )
}

function DashboardSkeleton() {
  return (
    <div className="grid gap-5 lg:grid-cols-2" role="status" aria-label="Loading">
      <span className="sr-only">Loading</span>
      {[0, 1].map((key) => (
        <Card key={key}>
          <CardBody className="space-y-4">
            <div className="flex items-center gap-4">
              <Skeleton className="size-12 rounded-full" />
              <div className="flex-1 space-y-2">
                <Skeleton className="h-5 w-40" />
                <Skeleton className="h-4 w-24" />
              </div>
            </div>
            <Skeleton className="h-20 w-full" />
          </CardBody>
        </Card>
      ))}
    </div>
  )
}
