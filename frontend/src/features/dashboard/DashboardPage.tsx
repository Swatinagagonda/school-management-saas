import { useQuery } from '@tanstack/react-query'
import {
  ArrowRight,
  Banknote,
  CalendarCheck2,
  CalendarRange,
  CheckCircle2,
  ClipboardCheck,
  GraduationCap,
  Megaphone,
  PenLine,
  Pin,
  Receipt,
  Send,
  Sparkles,
  UserPlus,
  Users,
  Wallet,
} from 'lucide-react'
import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { fetchSectionStatus } from '@/api/endpoints/attendance'
import { fetchCollectionSummary, fetchPayments } from '@/api/endpoints/finance'
import { fetchNoticeBoard } from '@/api/endpoints/notices'
import { fetchDashboard } from '@/api/endpoints/schoolAdmin'
import { fetchStaff } from '@/api/endpoints/staff'
import { fetchStudents } from '@/api/endpoints/students'
import type { Dashboard, SetupTask } from '@/api/types'
import { PageContainer } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Badge } from '@/components/ui/Badge'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Progress } from '@/components/ui/Progress'
import { StatCard } from '@/components/ui/StatCard'
import { EmptyState, ErrorState, Skeleton } from '@/components/ui/States'
import { useAuth } from '@/features/auth/AuthProvider'
import { compareMoney, formatMoney } from '@/features/finance/money'
import { cn } from '@/lib/cn'

/** Today in the browser's own calendar, as the API's yyyy-MM-dd. */
function localDate(date = new Date()): string {
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

function greeting(): string {
  const hour = new Date().getHours()
  return hour < 12 ? 'Good morning' : hour < 17 ? 'Good afternoon' : 'Good evening'
}

/** Money as a plain number, for proportions only -- never displayed. */
function amount(value: string | undefined): number {
  const n = Number(value ?? 0)
  return Number.isFinite(n) ? n : 0
}

function humanize(value: string) {
  return value.charAt(0) + value.slice(1).toLowerCase().replaceAll('_', ' ')
}

function errorMessage(error: unknown) {
  return error instanceof ApiError ? error.message : 'An unexpected error occurred.'
}

/**
 * The staff home page.
 *
 * Composed from the panels the caller is allowed to see, each backed by an
 * existing endpoint and asked for only when the permission is held -- so a
 * teacher gets attendance and notices, an accountant gets the money, and an
 * administrator gets everything plus setup and plan. Nothing here is
 * hardcoded or estimated; a panel with no data says so rather than showing a
 * zero that looks like a fact.
 */
export function DashboardPage() {
  const { user, can } = useAuth()
  const today = localDate()
  const monthStart = today.slice(0, 8) + '01'

  const isAdmin = can('dashboard:admin')
  const canStudents = can('student:read')
  const canStaff = can('staff:read')
  const canAttendance = can('attendance:read')
  const canFinance = can('report:financial')
  const canPayments = can('invoice:read')
  const canNotices = can('notice:read')

  const admin = useQuery({ queryKey: ['dashboard', 'admin'], queryFn: fetchDashboard, enabled: isAdmin })
  const students = useQuery({
    queryKey: ['dashboard', 'students'],
    queryFn: () => fetchStudents({ status: 'ACTIVE', size: 1, page: 0 }),
    enabled: canStudents,
  })
  const staff = useQuery({
    queryKey: ['dashboard', 'staff'],
    queryFn: () => fetchStaff({ size: 1, page: 0 }),
    enabled: canStaff,
  })
  const attendance = useQuery({
    queryKey: ['dashboard', 'attendance', today],
    queryFn: () => fetchSectionStatus(today),
    enabled: canAttendance,
  })
  const finance = useQuery({
    queryKey: ['dashboard', 'finance', monthStart, today],
    queryFn: () => fetchCollectionSummary(monthStart, today),
    enabled: canFinance,
  })
  const payments = useQuery({
    queryKey: ['dashboard', 'payments'],
    queryFn: () => fetchPayments(0, 5),
    enabled: canPayments,
  })
  const notices = useQuery({ queryKey: ['dashboard', 'notices'], queryFn: fetchNoticeBoard, enabled: canNotices })

  const sections = attendance.data ?? []
  const marked = sections.filter((s) => s.marked).length
  const monthName = new Date().toLocaleDateString(undefined, { month: 'long' })

  const actions = [
    can('attendance:mark') && { label: 'Mark attendance', to: '/attendance/mark', icon: ClipboardCheck },
    can('fee:collect') && { label: 'Collect fees', to: '/fees', icon: Receipt },
    can('student:create') && { label: 'Admit student', to: '/students/new', icon: UserPlus },
    can('marks:enter') && { label: 'Enter marks', to: '/exams/marks', icon: PenLine },
    can('notice:manage') && { label: 'Post a notice', to: '/notices/manage', icon: Send },
  ].filter(Boolean) as { label: string; to: string; icon: typeof ClipboardCheck }[]

  const setupTasks = admin.data?.setupTasks.filter((task) => task.available) ?? []
  const setupIncomplete = setupTasks.some((task) => !task.done)

  return (
    <PageContainer width="wide">
      {/* ------------------------------------------------------------ hero */}
      <section className="relative mb-6 overflow-hidden rounded-2xl bg-linear-to-br from-brand-700 via-brand-600 to-brand-500 px-5 py-6 text-white shadow-raised sm:px-8 sm:py-7">
        <div
          className="pointer-events-none absolute -right-16 -top-24 size-72 rounded-full bg-white/10 blur-2xl"
          aria-hidden="true"
        />
        <div
          className="pointer-events-none absolute -bottom-28 right-40 size-64 rounded-full bg-brand-300/20 blur-2xl"
          aria-hidden="true"
        />
        <div className="relative flex flex-col gap-5 lg:flex-row lg:items-end lg:justify-between">
          <div className="min-w-0">
            <p className="text-sm font-medium text-brand-100">
              {new Date().toLocaleDateString(undefined, { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' })}
            </p>
            <h1 className="mt-1 text-2xl font-semibold tracking-tight sm:text-3xl">
              {greeting()}, {user?.firstName}
            </h1>
            <div className="mt-3 flex flex-wrap items-center gap-2 text-sm">
              <span className="font-medium text-white/90">{user?.schoolName}</span>
              {admin.data?.currentSession && (
                <span className="inline-flex items-center gap-1.5 rounded-full bg-white/15 px-2.5 py-0.5 text-xs font-medium ring-1 ring-white/20">
                  <CalendarRange className="size-3.5" aria-hidden="true" />
                  Session {admin.data.currentSession.name}
                </span>
              )}
            </div>
          </div>
          {actions.length > 0 && (
            <div className="flex flex-wrap gap-2">
              {actions.slice(0, 4).map((action, index) => (
                <Link
                  key={action.to}
                  to={action.to}
                  className={cn(
                    'inline-flex min-h-10 items-center gap-2 rounded-lg px-3.5 py-2 text-sm font-medium transition-colors',
                    'focus-visible:outline-white',
                    index === 0
                      ? 'bg-white text-brand-700 shadow-xs hover:bg-brand-50'
                      : 'bg-white/12 text-white ring-1 ring-white/25 hover:bg-white/20',
                  )}
                >
                  <action.icon className="size-4" aria-hidden="true" />
                  {action.label}
                </Link>
              ))}
            </div>
          )}
        </div>
      </section>

      {admin.data && <TrialNotice data={admin.data} />}

      {admin.isError && (
        <Alert tone="danger" className="mb-6" title="Could not load school summary">
          {errorMessage(admin.error)}
        </Alert>
      )}

      {/* ------------------------------------------------------------ KPIs */}
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-[repeat(auto-fit,minmax(15rem,1fr))]">
        {canStudents && !students.isError && (
          <StatCard
            label="Active students"
            icon={<GraduationCap className="size-[18px]" aria-hidden="true" />}
            value={students.data?.totalElements ?? 0}
            isLoading={students.isPending}
            detail="Enrolled and current"
            to="/students"
          />
        )}
        {canStaff && !staff.isError && (
          <StatCard
            label="Teachers & staff"
            icon={<Users className="size-[18px]" aria-hidden="true" />}
            value={staff.data?.totalElements ?? 0}
            isLoading={staff.isPending}
            detail="On the staff register"
            tone="info"
            to="/staff"
          />
        )}
        {canAttendance && !attendance.isError && (
          <StatCard
            label="Attendance today"
            icon={<CalendarCheck2 className="size-[18px]" aria-hidden="true" />}
            value={sections.length ? `${marked} / ${sections.length}` : '—'}
            isLoading={attendance.isPending}
            detail={sections.length ? 'Sections with the register taken' : 'No sections to mark today'}
            tone={sections.length && marked === sections.length ? 'success' : 'warning'}
            to="/attendance"
          >
            {sections.length > 0 && (
              <Progress
                value={marked}
                max={sections.length}
                tone={marked === sections.length ? 'success' : 'brand'}
                label="Sections marked today"
                size="sm"
              />
            )}
          </StatCard>
        )}
        {canFinance && !finance.isError && (
          <StatCard
            label={`Collected in ${monthName}`}
            icon={<Wallet className="size-[18px]" aria-hidden="true" />}
            value={formatMoney(finance.data?.collected)}
            isLoading={finance.isPending}
            detail={finance.data ? <>of {formatMoney(finance.data.billed)} billed this month</> : null}
            tone="success"
            to="/finance"
          >
            {finance.data && amount(finance.data.billed) > 0 && (
              <Progress
                value={amount(finance.data.collected)}
                max={amount(finance.data.billed)}
                tone="success"
                label="Collected against billed this month"
                size="sm"
              />
            )}
          </StatCard>
        )}
        {isAdmin && admin.data && !canStaff && (
          <StatCard
            label="Active users"
            icon={<Users className="size-[18px]" aria-hidden="true" />}
            value={admin.data.usage.activeUsers}
            detail="People who can sign in"
            tone="info"
          />
        )}
      </div>

      {/* ---------------------------------------------------------- panels */}
      <div className="mt-6 grid gap-6 lg:grid-cols-3">
        <div className="min-w-0 space-y-6 lg:col-span-2">
          {canAttendance && (
            <Card>
              <CardHeader
                icon={<ClipboardCheck className="size-[18px]" aria-hidden="true" />}
                title="Today's registers"
                description={sections.length ? `${marked} of ${sections.length} sections marked` : 'Attendance by section'}
                action={
                  <Link to="/attendance" className="inline-flex items-center gap-1 text-sm font-medium text-brand-700 hover:text-brand-800">
                    View all
                    <ArrowRight className="size-3.5" aria-hidden="true" />
                  </Link>
                }
              />
              {attendance.isPending ? (
                <PanelSkeleton rows={3} />
              ) : attendance.isError ? (
                <ErrorState message={errorMessage(attendance.error)} onRetry={() => void attendance.refetch()} />
              ) : sections.length === 0 ? (
                <EmptyState
                  icon={<ClipboardCheck className="size-6" aria-hidden="true" />}
                  title="No sections to mark"
                  description="Registers appear here once sections have enrolled students."
                />
              ) : (
                <ul className="divide-y divide-ink-100">
                  {sections.slice(0, 6).map((section) => (
                    <li key={section.sectionId} className="flex items-center gap-4 px-5 py-3">
                      <div className="min-w-0 flex-1">
                        <p className="truncate text-sm font-medium text-ink-900">{section.sectionName}</p>
                        <p className="truncate text-xs text-ink-500">
                          {section.classTeacherName ?? 'No class teacher'} · {section.enrolledStudents} students
                        </p>
                      </div>
                      <div className="hidden w-32 sm:block">
                        <Progress
                          value={section.markedCount}
                          max={Math.max(section.enrolledStudents, 1)}
                          tone={section.marked ? 'success' : 'neutral'}
                          label={`${section.sectionName} students marked`}
                          size="sm"
                        />
                      </div>
                      {section.marked ? (
                        <Badge tone="success" withDot>
                          Marked
                        </Badge>
                      ) : can('attendance:mark') ? (
                        <Link
                          to="/attendance/mark"
                          className="rounded-lg px-2.5 py-1 text-xs font-semibold text-brand-700 ring-1 ring-brand-200 transition-colors hover:bg-brand-50"
                        >
                          Mark now
                        </Link>
                      ) : (
                        <Badge tone="warning" withDot>
                          Pending
                        </Badge>
                      )}
                    </li>
                  ))}
                </ul>
              )}
            </Card>
          )}

          {canFinance && (
            <Card>
              <CardHeader
                icon={<Banknote className="size-[18px]" aria-hidden="true" />}
                title={`Finance in ${monthName}`}
                description="Billed, collected and spent since the 1st"
                action={
                  <Link to="/finance" className="inline-flex items-center gap-1 text-sm font-medium text-brand-700 hover:text-brand-800">
                    Overview
                    <ArrowRight className="size-3.5" aria-hidden="true" />
                  </Link>
                }
              />
              {finance.isPending ? (
                <PanelSkeleton rows={2} />
              ) : finance.isError ? (
                <ErrorState message={errorMessage(finance.error)} onRetry={() => void finance.refetch()} />
              ) : (
                <CardBody>
                  <dl className="grid grid-cols-2 gap-4 sm:grid-cols-4">
                    <Figure label="Billed" value={formatMoney(finance.data.billed)} />
                    <Figure label="Collected" value={formatMoney(finance.data.collected)} tone="success" />
                    <Figure label="Outstanding" value={formatMoney(finance.data.outstanding)} tone="warning" />
                    <Figure label="Expenses" value={formatMoney(finance.data.expenses)} />
                  </dl>
                  {Object.keys(finance.data.collectedByMethod).length > 0 && (
                    <div className="mt-5 border-t border-ink-100 pt-4">
                      <p className="mb-3 text-xs font-semibold uppercase tracking-wide text-ink-500">Collected by method</p>
                      <ul className="space-y-2.5">
                        {Object.entries(finance.data.collectedByMethod)
                          .sort(([, a], [, b]) => compareMoney(b, a))
                          .map(([method, value]) => (
                            <li key={method} className="grid grid-cols-[7rem_1fr_auto] items-center gap-3 text-sm">
                              <span className="truncate text-ink-600">{humanize(method)}</span>
                              <Progress
                                value={amount(value)}
                                max={amount(finance.data.collected)}
                                label={`${humanize(method)} share of collections`}
                                size="sm"
                              />
                              <span className="text-right font-medium text-ink-900 tabular">{formatMoney(value)}</span>
                            </li>
                          ))}
                      </ul>
                    </div>
                  )}
                </CardBody>
              )}
            </Card>
          )}

          {canPayments && (
            <Card>
              <CardHeader
                icon={<Receipt className="size-[18px]" aria-hidden="true" />}
                title="Recent payments"
                description="The latest receipts issued"
                action={
                  <Link to="/fees/invoices" className="inline-flex items-center gap-1 text-sm font-medium text-brand-700 hover:text-brand-800">
                    Invoices
                    <ArrowRight className="size-3.5" aria-hidden="true" />
                  </Link>
                }
              />
              {payments.isPending ? (
                <PanelSkeleton rows={3} />
              ) : payments.isError ? (
                <ErrorState message={errorMessage(payments.error)} onRetry={() => void payments.refetch()} />
              ) : payments.data.content.length === 0 ? (
                <EmptyState
                  icon={<Receipt className="size-6" aria-hidden="true" />}
                  title="No payments yet"
                  description="Receipts appear here as fees are collected."
                />
              ) : (
                <ul className="divide-y divide-ink-100">
                  {payments.data.content.map((payment) => (
                    <li key={payment.id} className="flex items-center gap-3 px-5 py-3">
                      <span className="flex size-9 shrink-0 items-center justify-center rounded-full bg-success-50 text-success-600 ring-1 ring-success-100">
                        <Receipt className="size-4" aria-hidden="true" />
                      </span>
                      <div className="min-w-0 flex-1">
                        <p className="truncate text-sm font-medium text-ink-900">{payment.studentName}</p>
                        <p className="truncate text-xs text-ink-500">
                          {payment.receiptNumber} · {humanize(payment.method)} ·{' '}
                          {new Date(payment.paymentDate).toLocaleDateString(undefined, { day: 'numeric', month: 'short' })}
                        </p>
                      </div>
                      <span
                        className={cn(
                          'text-sm font-semibold tabular',
                          payment.reversal ? 'text-danger-600' : 'text-ink-900',
                        )}
                      >
                        {formatMoney(payment.amount)}
                      </span>
                    </li>
                  ))}
                </ul>
              )}
            </Card>
          )}
        </div>

        <div className="min-w-0 space-y-6">
          {isAdmin && admin.isPending && (
            <Card>
              <PanelSkeleton rows={3} />
            </Card>
          )}
          {isAdmin && admin.data && setupIncomplete && <SetupProgress tasks={setupTasks} />}

          {canNotices && (
            <Card>
              <CardHeader
                icon={<Megaphone className="size-[18px]" aria-hidden="true" />}
                title="Notice board"
                action={
                  <Link to="/notices" className="inline-flex items-center gap-1 text-sm font-medium text-brand-700 hover:text-brand-800">
                    All
                    <ArrowRight className="size-3.5" aria-hidden="true" />
                  </Link>
                }
              />
              {notices.isPending ? (
                <PanelSkeleton rows={3} />
              ) : notices.isError ? (
                <ErrorState message={errorMessage(notices.error)} onRetry={() => void notices.refetch()} />
              ) : notices.data.length === 0 ? (
                <EmptyState
                  icon={<Megaphone className="size-6" aria-hidden="true" />}
                  title="Nothing on the board"
                  description="Published notices for staff appear here."
                />
              ) : (
                <ul className="divide-y divide-ink-100">
                  {notices.data.slice(0, 4).map((notice) => (
                    <li key={notice.id} className="px-5 py-3.5">
                      <div className="flex items-start gap-2">
                        {notice.pinned && <Pin className="mt-0.5 size-3.5 shrink-0 text-brand-600" aria-label="Pinned" />}
                        <p className="min-w-0 flex-1 text-sm font-medium text-ink-900">{notice.title}</p>
                      </div>
                      <p className="mt-1 line-clamp-2 text-xs leading-5 text-ink-500">{notice.content}</p>
                      <p className="mt-1.5 text-xs text-ink-400">
                        {notice.audienceLabel}
                        {notice.publishedAt &&
                          ` · ${new Date(notice.publishedAt).toLocaleDateString(undefined, { day: 'numeric', month: 'short' })}`}
                      </p>
                    </li>
                  ))}
                </ul>
              )}
            </Card>
          )}

          {isAdmin && admin.data && <SchoolPlan data={admin.data} />}
          {isAdmin && admin.data && !setupIncomplete && (
            <Card>
              <CardBody className="flex items-center gap-3">
                <span className="flex size-9 items-center justify-center rounded-full bg-success-50 text-success-600 ring-1 ring-success-100">
                  <CheckCircle2 className="size-5" aria-hidden="true" />
                </span>
                <div>
                  <p className="text-sm font-semibold text-ink-900">Setup complete</p>
                  <p className="text-xs text-ink-500">Every available setup step is done.</p>
                </div>
              </CardBody>
            </Card>
          )}
        </div>
      </div>

      {!isAdmin && !canStudents && !canStaff && !canAttendance && !canFinance && !canNotices && (
        <Card className="mt-6">
          <EmptyState
            icon={<Sparkles className="size-6" aria-hidden="true" />}
            title="Your workspace is ready"
            description="Use the navigation to open the screens your role gives you."
          />
        </Card>
      )}
    </PageContainer>
  )
}

/* -------------------------------------------------------------------------- */

function Figure({ label, value, tone }: { label: string; value: string; tone?: 'success' | 'warning' }) {
  return (
    <div className="rounded-lg bg-ink-50 px-3 py-2.5 ring-1 ring-ink-100">
      <dt className="text-xs font-medium text-ink-500">{label}</dt>
      <dd
        className={cn(
          'mt-0.5 truncate text-base font-semibold tabular',
          tone === 'success' ? 'text-success-700' : tone === 'warning' ? 'text-warning-700' : 'text-ink-900',
        )}
      >
        {value}
      </dd>
    </div>
  )
}

function TrialNotice({ data }: { data: Dashboard }) {
  const days = data.subscription.daysRemainingInTrial
  if (data.school.status !== 'TRIAL' || days == null) return null
  // Urgency escalates as the trial runs out, but the copy never nags.
  const tone = days <= 3 ? 'danger' : days <= 7 ? 'warning' : 'info'
  return (
    <Alert tone={tone} className="mb-6">
      <strong className="font-semibold">
        {days === 0 ? 'Your trial ends today' : `${days} day${days === 1 ? '' : 's'} left in your trial`}
      </strong>{' '}
      on the {data.subscription.planName} plan.
    </Alert>
  )
}

/**
 * Onboarding, compact: one progress bar, the pending steps as actions, and
 * the finished ones as a single line. Steps whose module the server marks as
 * unavailable are left out -- "coming soon" on a setup list reads as broken.
 */
function SetupProgress({ tasks }: { tasks: SetupTask[] }) {
  const done = tasks.filter((task) => task.done)
  const pending = tasks.filter((task) => !task.done)

  return (
    <Card className="overflow-hidden">
      <div className="border-b border-ink-100 bg-linear-to-br from-brand-50 to-white px-5 py-4">
        <div className="flex items-center justify-between gap-3">
          <p className="text-[15px] font-semibold text-ink-900">Finish setting up</p>
          <span className="text-sm font-semibold text-brand-700 tabular">
            {done.length}/{tasks.length}
          </span>
        </div>
        <Progress value={done.length} max={tasks.length} label="Setup steps complete" className="mt-3" />
      </div>
      <ul className="divide-y divide-ink-100">
        {pending.map((task) => (
          <li key={task.key}>
            <Link to={task.actionPath} className="group flex items-center gap-3 px-5 py-3 transition-colors hover:bg-brand-50/50">
              <span className="size-4 shrink-0 rounded-full border-2 border-dashed border-brand-300" aria-hidden="true" />
              <span className="min-w-0 flex-1">
                <span className="block text-sm font-medium text-ink-900">{task.label}</span>
                <span className="block truncate text-xs text-ink-500">{task.description}</span>
              </span>
              <ArrowRight className="size-4 shrink-0 text-ink-300 transition-colors group-hover:text-brand-600" aria-hidden="true" />
            </Link>
          </li>
        ))}
      </ul>
      {done.length > 0 && (
        <div className="flex flex-wrap gap-1.5 border-t border-ink-100 px-5 py-3">
          {done.map((task) => (
            <span
              key={task.key}
              className="inline-flex items-center gap-1 rounded-full bg-success-50 px-2 py-0.5 text-xs font-medium text-success-700"
            >
              <CheckCircle2 className="size-3" aria-hidden="true" />
              {task.label}
            </span>
          ))}
        </div>
      )}
    </Card>
  )
}

function SchoolPlan({ data }: { data: Dashboard }) {
  const { usage, subscription, currentSession } = data
  return (
    <Card>
      <CardHeader title="School & plan" description={subscription.planName} />
      <CardBody className="space-y-4">
        <Usage label="Campuses" used={usage.campuses} max={usage.maxCampuses} />
        {subscription.maxStudents != null && (
          <p className="text-xs text-ink-500">Plan allows up to {subscription.maxStudents} students.</p>
        )}
        <dl className="grid grid-cols-2 gap-3 text-sm">
          <div>
            <dt className="text-xs text-ink-500">Active users</dt>
            <dd className="font-semibold text-ink-900 tabular">{usage.activeUsers}</dd>
          </div>
          <div>
            <dt className="text-xs text-ink-500">Sessions</dt>
            <dd className="font-semibold text-ink-900 tabular">{usage.academicSessions}</dd>
          </div>
          {currentSession && (
            <div className="col-span-2">
              <dt className="text-xs text-ink-500">Current session</dt>
              <dd className="font-medium text-ink-900">
                {currentSession.name}{' '}
                <span className="font-normal text-ink-500">
                  ({currentSession.startDate} to {currentSession.endDate})
                </span>
              </dd>
            </div>
          )}
        </dl>
      </CardBody>
    </Card>
  )
}

function Usage({ label, used, max }: { label: string; used: number; max: number }) {
  const full = used >= max
  return (
    <div>
      <div className="mb-1.5 flex items-center justify-between text-sm">
        <span className="text-ink-600">{label}</span>
        <span className={cn('font-medium tabular', full ? 'text-warning-700' : 'text-ink-900')}>
          {used} of {max}
        </span>
      </div>
      <Progress value={used} max={max} tone={full ? 'warning' : 'brand'} label={`${label} used`} size="sm" />
    </div>
  )
}

function PanelSkeleton({ rows }: { rows: number }): ReactNode {
  return (
    <div className="space-y-3 px-5 py-4" role="status" aria-label="Loading">
      <span className="sr-only">Loading</span>
      {Array.from({ length: rows }).map((_, i) => (
        <Skeleton key={i} className="h-9 w-full" />
      ))}
    </div>
  )
}
