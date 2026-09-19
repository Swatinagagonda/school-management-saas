import { useQuery } from '@tanstack/react-query'
import {
  ArrowRight,
  Building2,
  CalendarRange,
  CheckCircle2,
  Circle,
  Clock,
  Users,
} from 'lucide-react'
import { Link } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { fetchDashboard } from '@/api/endpoints/schoolAdmin'
import type { Dashboard, SetupTask } from '@/api/types'
import { Badge, type BadgeTone } from '@/components/ui/Badge'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { useAuth } from '@/features/auth/AuthProvider'

/**
 * Administrator dashboard.
 *
 * <p>Every figure comes from GET /api/v1/dashboard/admin, which computes it
 * from the database for the caller's own school. Nothing on this screen is
 * hardcoded or placeholder.
 *
 * <p>Modules that do not exist yet are shown as upcoming setup tasks rather
 * than as zeroes: "0 students" is indistinguishable from real data.
 */
export function DashboardPage() {
  const { user } = useAuth()
  const { data, isPending, isError, error, refetch } = useQuery({
    queryKey: ['dashboard', 'admin'],
    queryFn: fetchDashboard,
  })

  return (
    <PageContainer>
      <PageHeader
        title={`Welcome back, ${user?.firstName ?? ''}`.trim()}
        description={data ? data.school.name : undefined}
      />

      {isPending && <DashboardSkeleton />}

      {isError && (
        <ErrorState
          title="Could not load your dashboard"
          message={error instanceof ApiError ? error.message : 'An unexpected error occurred.'}
          correlationId={error instanceof ApiError ? error.correlationId : undefined}
          onRetry={() => void refetch()}
        />
      )}

      {data && (
        <div className="space-y-6">
          <TrialBanner data={data} />

          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            <StatCard
              icon={<Building2 className="size-4" aria-hidden="true" />}
              label="Campuses"
              value={String(data.usage.campuses)}
              detail={`of ${data.usage.maxCampuses} allowed on ${data.subscription.planName}`}
              tone={data.usage.campuses >= data.usage.maxCampuses ? 'warning' : 'brand'}
            />
            <StatCard
              icon={<Users className="size-4" aria-hidden="true" />}
              label="Active users"
              value={String(data.usage.activeUsers)}
              detail="people who can sign in"
              tone="brand"
            />
            <StatCard
              icon={<CalendarRange className="size-4" aria-hidden="true" />}
              label="Current session"
              value={data.currentSession?.name ?? 'Not set'}
              detail={
                data.currentSession
                  ? `${data.currentSession.startDate} to ${data.currentSession.endDate}`
                  : 'Set one to start recording data'
              }
              tone={data.currentSession ? 'success' : 'warning'}
            />
          </div>

          <SetupChecklist tasks={data.setupTasks} />
        </div>
      )}
    </PageContainer>
  )
}

/* -------------------------------------------------------------------------- */

function TrialBanner({ data }: { data: Dashboard }) {
  const days = data.subscription.daysRemainingInTrial
  if (data.school.status !== 'TRIAL' || days == null) return null

  // Urgency escalates as the trial runs out, but the copy never nags.
  const tone = days <= 3 ? 'danger' : days <= 7 ? 'warning' : 'info'
  const styles: Record<string, string> = {
    danger: 'border-danger-100 bg-danger-50 text-danger-700',
    warning: 'border-warning-100 bg-warning-50 text-warning-700',
    info: 'border-info-100 bg-info-50 text-info-600',
  }

  return (
    <div className={`flex items-start gap-2.5 rounded-lg border px-4 py-3 text-sm ${styles[tone]}`}>
      <Clock className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
      <span>
        <strong className="font-semibold">
          {days === 0 ? 'Your trial ends today' : `${days} day${days === 1 ? '' : 's'} left in your trial`}
        </strong>{' '}
        on the {data.subscription.planName} plan.
      </span>
    </div>
  )
}

function StatCard({
  icon,
  label,
  value,
  detail,
  tone,
}: {
  icon: React.ReactNode
  label: string
  value: string
  detail: string
  tone: BadgeTone
}) {
  const accents: Record<string, string> = {
    brand: 'bg-brand-50 text-brand-700',
    success: 'bg-success-50 text-success-700',
    warning: 'bg-warning-50 text-warning-700',
    danger: 'bg-danger-50 text-danger-700',
    info: 'bg-info-50 text-info-600',
    neutral: 'bg-ink-100 text-ink-700',
  }

  return (
    <Card>
      <CardBody>
        <div className="flex items-center gap-2">
          <span className={`flex size-7 items-center justify-center rounded-md ${accents[tone]}`}>
            {icon}
          </span>
          <p className="text-sm font-medium text-ink-500">{label}</p>
        </div>
        <p className="mt-3 truncate text-2xl font-semibold text-ink-900">{value}</p>
        <p className="mt-1 text-xs text-ink-500">{detail}</p>
      </CardBody>
    </Card>
  )
}

function SetupChecklist({ tasks }: { tasks: SetupTask[] }) {
  const actionable = tasks.filter((task) => task.available)
  const done = actionable.filter((task) => task.done).length

  return (
    <Card>
      <CardHeader
        title="Getting started"
        description={`${done} of ${actionable.length} steps complete`}
        action={
          <Badge tone={done === actionable.length ? 'success' : 'brand'}>
            {Math.round((done / Math.max(actionable.length, 1)) * 100)}%
          </Badge>
        }
      />
      <CardBody className="p-0">
        <ul className="divide-y divide-ink-200">
          {tasks.map((task) => (
            <li key={task.key} className="flex items-start gap-3 px-5 py-3.5">
              {task.done ? (
                <CheckCircle2 className="mt-0.5 size-5 shrink-0 text-success-600" aria-hidden="true" />
              ) : (
                <Circle
                  className={`mt-0.5 size-5 shrink-0 ${task.available ? 'text-ink-300' : 'text-ink-200'}`}
                  aria-hidden="true"
                />
              )}

              <div className="min-w-0 flex-1">
                <p
                  className={`text-sm font-medium ${
                    task.available ? 'text-ink-900' : 'text-ink-400'
                  }`}
                >
                  {task.label}
                </p>
                <p className="mt-0.5 text-xs text-ink-500">{task.description}</p>
              </div>

              {task.available && !task.done ? (
                <Link
                  to={task.actionPath}
                  className="inline-flex shrink-0 items-center gap-1 text-sm font-medium text-brand-600 hover:text-brand-700"
                >
                  Set up
                  <ArrowRight className="size-3.5" aria-hidden="true" />
                </Link>
              ) : !task.available ? (
                <span className="shrink-0 rounded-full bg-ink-100 px-2 py-0.5 text-[10px] font-medium text-ink-500">
                  Soon
                </span>
              ) : null}
            </li>
          ))}
        </ul>
      </CardBody>
    </Card>
  )
}

function DashboardSkeleton() {
  return (
    <div className="space-y-6" role="status" aria-label="Loading dashboard">
      <span className="sr-only">Loading</span>
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {[0, 1, 2].map((i) => (
          <Card key={i}>
            <CardBody>
              <Skeleton className="h-4 w-24" />
              <Skeleton className="mt-3 h-8 w-16" />
              <Skeleton className="mt-2 h-3 w-32" />
            </CardBody>
          </Card>
        ))}
      </div>
      <Card>
        <CardBody className="space-y-3">
          {[0, 1, 2, 3].map((i) => (
            <Skeleton key={i} className="h-10 w-full" />
          ))}
        </CardBody>
      </Card>
    </div>
  )
}
