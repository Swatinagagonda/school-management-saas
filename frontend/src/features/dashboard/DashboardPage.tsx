import { useQuery } from '@tanstack/react-query'
import {
  ArrowRight,
  Banknote,
  BarChart3,
  CalendarCheck2,
  CalendarDays,
  CalendarRange,
  CheckCircle2,
  ChevronDown,
  CloudSun,
  ClipboardCheck,
  GraduationCap,
  HeartHandshake,
  LayoutList,
  Megaphone,
  Moon,
  Pin,
  Receipt,
  Sparkles,
  Sun,
  TrendingUp,
  UserCheck,
  Users,
  Wallet,
} from 'lucide-react'
import { Fragment, useId, useState, type ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { ApiError } from '@/api/client'
import {
  fetchClassBoard,
  fetchClassFees,
  fetchMoneyFigures,
  fetchMyCollection,
  fetchStaffFigures,
  fetchStudentFigures,
} from '@/api/endpoints/dashboard'
import { fetchCollectionSummary, fetchPayments } from '@/api/endpoints/finance'
import { fetchNoticeBoard } from '@/api/endpoints/notices'
import { fetchDashboard } from '@/api/endpoints/schoolAdmin'
import { fetchStaffDay } from '@/api/endpoints/staffAttendance'
import type { ClassBoard, Dashboard, MoneyFigures, SetupTask, StaffDayBoard } from '@/api/types'
import { PageContainer } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Progress } from '@/components/ui/Progress'
import { Table, TBody, Td, Th, THead, Tr } from '@/components/ui/Table'
import { EmptyState, ErrorState, Skeleton } from '@/components/ui/States'
import { SchoolMark } from '@/components/layout/SchoolMark'
import { LeaveRequestsCard } from '@/features/leave/LeaveRequestsCard'
import { StudentLeaveCard } from '@/features/leave/StudentLeaveCard'
import { EnquiriesCard } from '@/features/enquiries/EnquiriesCard'
import { HomeworkDashboardCard } from '@/features/homework/HomeworkDashboardCard'
import { PrincipalAiCard } from '@/features/ai/PrincipalAiCard'
import { LeaderboardCard } from '@/features/performance/LeaderboardCard'
import { PerformanceDashboardCard } from '@/features/performance/StudentPerformancePage'
import { MarksToEnterCard } from '@/features/exams/PapersToMark'
import { usePapersToMark } from '@/features/exams/papersToMarkQuery'
import { QUICK_LINK_LIMIT, visibleShortcuts } from '@/components/layout/shortcuts'
import { useAuth } from '@/features/auth/AuthProvider'
import { compareMoney, formatMoney } from '@/features/finance/money'
import { useCampusScope } from '@/features/scope/useCampusScope'
import { cn } from '@/lib/cn'
import { MonthBars, Ring } from './charts'
import { ClassTable } from './ClassTable'
import { dayMonth, showDate } from '@/lib/dates'
import { PrincipalAwayLine } from './PrincipalAwayLine'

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
  // The school's money on the dashboard: "Full school figures" (dashboard:finance, V68). The principal and the
  // accountant hold it; a school admin has it, or only their own collection, as the principal chose (2026-12-01).
  const canFinance = can('dashboard:finance')
  const canOwnCollection = can('dashboard:own_collection') && !canFinance
  // A branch admin's figures are their campus's (the server counts their campus only, 2026-12-01): said on the card.
  const scope = useCampusScope()
  const ownCampus = user?.campusId ? scope.campuses.find((c) => c.id === user.campusId)?.name ?? null : null
  const canPayments = can('invoice:read')
  const canNotices = can('notice:read')
  const canStaffAttendance = can('staff_attendance:read')

  // The figures are fetched afresh on every visit (staleTime 0): a payment,
  // an expense or a register taken on another screen or another phone shows
  // the moment someone comes back here.
  const live = { staleTime: 0 } as const
  const admin = useQuery({ queryKey: ['dashboard', 'admin'], queryFn: fetchDashboard, enabled: isAdmin })
  const students = useQuery({ queryKey: ['dashboard', 'students'], queryFn: fetchStudentFigures, enabled: canStudents, ...live })
  const staff = useQuery({ queryKey: ['dashboard', 'staff'], queryFn: fetchStaffFigures, enabled: canStaff, ...live })
  const board = useQuery({ queryKey: ['dashboard', 'classes'], queryFn: () => fetchClassBoard(), enabled: canAttendance, ...live })
  const classFees = useQuery({ queryKey: ['dashboard', 'class-fees'], queryFn: () => fetchClassFees(), enabled: canFinance, ...live })
  const money = useQuery({ queryKey: ['dashboard', 'money'], queryFn: fetchMoneyFigures, enabled: canFinance, ...live })
  const mine = useQuery({ queryKey: ['dashboard', 'my-collection'], queryFn: fetchMyCollection, enabled: canOwnCollection, ...live })
  const staffToday = useQuery({
    queryKey: ['dashboard', 'staff-attendance'],
    queryFn: () => fetchStaffDay(),
    enabled: canStaffAttendance,
    ...live,
  })
  const finance = useQuery({
    queryKey: ['dashboard', 'finance', monthStart, today],
    queryFn: () => fetchCollectionSummary(monthStart, today),
    enabled: canFinance,
    ...live,
  })
  const payments = useQuery({
    queryKey: ['dashboard', 'payments'],
    queryFn: () => fetchPayments(0, 5),
    enabled: canPayments,
    ...live,
  })
  const notices = useQuery({ queryKey: ['dashboard', 'notices'], queryFn: fetchNoticeBoard, enabled: canNotices })

  const totals = board.data?.totals
  const notTaken = board.data?.rows.filter((r) => r.strength > 0 && r.notMarked === r.strength).length ?? 0
  const monthName = new Date().toLocaleDateString('en-IN', { month: 'long' })

  const setupTasks = admin.data?.setupTasks.filter((task) => task.available) ?? []
  const setupIncomplete = setupTasks.some((task) => !task.done)

  const myPapers = usePapersToMark(can('marks:enter') && user?.staffMember === true)

  const shortcuts = visibleShortcuts(can)
  // At most six, in the order declared: whoever holds the everyday jobs
  // sees those, and a principal who holds none of them sees the approvals
  // that are theirs instead of a panel with one tile in it.
  const quickLinks = shortcuts.filter((shortcut) => shortcut.quick).slice(0, QUICK_LINK_LIMIT)

  // A line of live figures under the greeting. Each is included only if its
  // data was actually fetched for this reader, so the banner never states a
  // number nobody asked the server for.
  const facts = [
    canStudents && students.data ? `${students.data.total} ${students.data.total === 1 ? 'student' : 'students'}` : null,
    canStaff && staff.data ? `${staff.data.total} staff` : null,
    canAttendance && board.data
      ? notTaken === 0
        ? 'every register taken'
        : `${notTaken} ${notTaken === 1 ? 'class' : 'classes'} still to mark`
      : null,
  ]
    .filter(Boolean)
    .join(' \u00b7 ') || 'Your school at a glance'

  // How many figures this reader gets in the row under the greeting.
  const kpiCount = [canStudents && !students.isError, canStudents && !students.isError, canStaff && !staff.isError,
    canAttendance && !board.isError, canFinance && !finance.isError].filter(Boolean).length

  const attention = attentionItems({
    unpaidInvoices: canFinance ? (money.data?.unpaidInvoices ?? 0) : 0,
    outstanding: canFinance ? money.data?.outstanding : undefined,
    setupTasks,
  })

  // ------------------------------------------------------------ the cards
  // Each card once, here; the layout below places them for the reader's role
  // (Step D, 2026-10-31). Nothing is dropped: a card either shows near the
  // top, or under "School figures", for exactly the roles that saw it before.
  const studentsToday = canAttendance && (
      <Card className="min-w-0">
        <CardHeader
          icon={<CalendarCheck2 className="size-[18px]" aria-hidden="true" />}
          title="Students today"
        />
        {board.isPending ? (
          <PanelSkeleton rows={2} />
        ) : board.isError ? (
          <ErrorState message={errorMessage(board.error)} onRetry={() => void board.refetch()} />
        ) : totals == null || totals.strength === 0 ? (
          <EmptyState
            icon={<CalendarCheck2 className="size-6" aria-hidden="true" />}
            title="No students in a section"
            description="The register appears here once children are enrolled."
          />
        ) : (
          <CardBody className="py-2.5">
            <StudentRing totals={totals} />
            {/* Under the ring, not beside the title: CardHeader lets a
                wide action squeeze the heading, and "Students today"
                was being truncated to "Students to...". */}
            <CardAction
              to={can('attendance:mark') ? '/attendance/mark' : '/attendance'}
              icon={<ClipboardCheck className="size-3.5" aria-hidden="true" />}
              label={can('attendance:mark') ? 'Take attendance' : 'Open registers'}
            />
          </CardBody>
        )}
      </Card>
  )
  const staffTodayCard = canStaffAttendance && (
      <Card className="min-w-0">
        <CardHeader
          icon={<UserCheck className="size-[18px]" aria-hidden="true" />}
          title="Staff today"
        />
        {staffToday.isPending ? (
          <PanelSkeleton rows={2} />
        ) : staffToday.isError ? (
          <ErrorState message={errorMessage(staffToday.error)} onRetry={() => void staffToday.refetch()} />
        ) : staffToday.data.staff.length === 0 ? (
          <EmptyState
            icon={<UserCheck className="size-6" aria-hidden="true" />}
            title="No staff yet"
            description="Staff attendance appears here once staff are added."
          />
        ) : (
          <CardBody className="py-2.5">
            <StaffRing day={staffToday.data} />
            {/* A principal holds staff_attendance:read and not
                :mark, so they get the register to look at rather
                than a button that would refuse them. */}
            <CardAction
              to="/staff/attendance"
              icon={<UserCheck className="size-3.5" aria-hidden="true" />}
              label={can('staff_attendance:mark') ? 'Mark staff attendance' : 'Open staff register'}
            />
          </CardBody>
        )}
      </Card>
  )
  const quickLinksCard = quickLinks.length > 0 && (
      <Card className="min-w-0">
        <CardHeader icon={<Sparkles className="size-[18px]" aria-hidden="true" />} title="Quick links" />
        {/* Three across, so six tiles are two rows rather than four. */}
        <CardBody className="grid grid-cols-3 gap-1.5 sm:grid-cols-6 lg:grid-cols-3">
          {quickLinks.map((shortcut) => (
            <Link
              key={shortcut.to}
              to={shortcut.to}
              className="flex flex-col items-center gap-1 rounded-lg border border-ink-200/80 px-1 py-2 text-center transition-colors hover:border-brand-200 hover:bg-brand-50"
            >
              <span className="flex size-7 items-center justify-center rounded-md bg-brand-50 text-brand-700">
                <shortcut.icon className="size-3.5" aria-hidden="true" />
              </span>
              <span className="text-[10px] font-medium leading-tight text-ink-700">{shortcut.label}</span>
            </Link>
          ))}
        </CardBody>
      </Card>
  )
  const classByClass = (canAttendance || canFinance) && (
        <Card>
          <CardHeader
            icon={<LayoutList className="size-[18px]" aria-hidden="true" />}
            title="Class by class"
            description={[canAttendance && "Today's register", canFinance && `${monthName} fees`].filter(Boolean).join(' and ')}
            action={
              canAttendance ? (
                <Link to="/attendance" className="inline-flex items-center gap-1 text-sm font-medium text-brand-700 hover:text-brand-800">
                  Registers
                  <ArrowRight className="size-3.5" aria-hidden="true" />
                </Link>
              ) : undefined
            }
          />
          {(canAttendance && board.isPending) || (canFinance && classFees.isPending) ? (
            <PanelSkeleton rows={3} />
          ) : board.isError || classFees.isError ? (
            <ErrorState
              message={errorMessage(board.error ?? classFees.error)}
              onRetry={() => {
                if (board.isError) void board.refetch()
                if (classFees.isError) void classFees.refetch()
              }}
            />
          ) : (board.data?.rows.length ?? classFees.data?.rows.length ?? 0) === 0 ? (
            <EmptyState
              icon={<LayoutList className="size-6" aria-hidden="true" />}
              title="No sections yet"
              description="Classes appear here once sections are set up for the current session."
            />
          ) : (
            <ClassTable board={board.data} fees={classFees.data} />
          )}
        </Card>
  )
  const incomeAndExpenses = canFinance && (
        <Card>
          <CardHeader
            icon={<Banknote className="size-[18px]" aria-hidden="true" />}
            title="Income and expenses"
            description={(money.data ? `Today, ${monthName} and the year from 1 April` : 'Fees collected and money spent')
              + (ownCampus ? ` · ${ownCampus} campus only` : '')}
            action={
              <Link to="/finance" className="inline-flex items-center gap-1 text-sm font-medium text-brand-700 hover:text-brand-800">
                Overview
                <ArrowRight className="size-3.5" aria-hidden="true" />
              </Link>
            }
          />
          {finance.isPending || money.isPending ? (
            <PanelSkeleton rows={2} />
          ) : finance.isError || money.isError ? (
            <ErrorState
              message={errorMessage(finance.error ?? money.error)}
              onRetry={() => {
                if (finance.isError) void finance.refetch()
                if (money.isError) void money.refetch()
              }}
            />
          ) : (
            <CardBody>
              <MoneyTable money={money.data} />
              <dl className="mt-4 grid grid-cols-1 gap-4 sm:grid-cols-3">
                <Figure
                  label={`Net in ${monthName}`}
                  value={formatMoney(money.data.netThisMonth)}
                  tone={money.data.netThisMonth.startsWith('-') ? 'warning' : 'success'}
                  note="Collected minus spent"
                />
                <Figure
                  label="Dues"
                  value={formatMoney(money.data.outstanding)}
                  tone="warning"
                  note={`${money.data.unpaidInvoices} unpaid ${money.data.unpaidInvoices === 1 ? 'fee bill' : 'fee bills'}`}
                />
                <Figure label={`Billed in ${monthName}`} value={formatMoney(finance.data.billed)} />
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
  )
  const twelveMonths = canFinance && money.data && (
        <Card>
          <CardHeader
            icon={<TrendingUp className="size-[18px]" aria-hidden="true" />}
            title="Twelve months"
            description="Fees collected against money spent, and each month's fees paid and unpaid"
          />
          <CardBody className="grid gap-8 lg:grid-cols-2">
            <div className="min-w-0">
              <p className="mb-2 text-sm font-medium text-ink-900">Income and expenses</p>
              <MonthBars
                title="Income and expenses by month"
                groups={money.data.months.map((m) => ({ month: m.month, values: { income: m.income, expenses: m.expenses } }))}
                series={[
                  { key: 'income', label: 'Collected', fill: 'fill-success-500', swatch: 'bg-success-500' },
                  { key: 'expenses', label: 'Spent', fill: 'fill-danger-500', swatch: 'bg-danger-500' },
                ]}
              />
            </div>
            <div className="min-w-0">
              <p className="mb-2 text-sm font-medium text-ink-900">Fees paid and unpaid</p>
              <MonthBars
                title="Each month's fees, paid and unpaid"
                stacked
                groups={money.data.months.map((m) => ({ month: m.month, values: { paid: m.paid, unpaid: m.unpaid } }))}
                series={[
                  { key: 'paid', label: 'Paid', fill: 'fill-brand-500', swatch: 'bg-brand-500' },
                  { key: 'unpaid', label: 'Unpaid', fill: 'fill-warning-500', swatch: 'bg-warning-500' },
                ]}
              />
            </div>
          </CardBody>
        </Card>
  )
  const myCollection = canOwnCollection && (
        <Card>
          <CardHeader
            icon={<Banknote className="size-[18px]" aria-hidden="true" />}
            title="My collection"
            description="Only the fees you collected. A reversed receipt is taken off."
          />
          {mine.isPending ? (
            <PanelSkeleton rows={1} />
          ) : mine.isError ? (
            <ErrorState message={errorMessage(mine.error)} onRetry={() => void mine.refetch()} />
          ) : (
            <CardBody>
              <dl className="grid grid-cols-1 gap-4 sm:grid-cols-3">
                <Figure label="Today" value={formatMoney(mine.data.collected.today)} tone="success" />
                <Figure label={`In ${monthName}`} value={formatMoney(mine.data.collected.month)} />
                <Figure label="This year (from 1 April)" value={formatMoney(mine.data.collected.year)} />
              </dl>
            </CardBody>
          )}
        </Card>
  )
  const recentPayments = canPayments && (
        <Card>
          <CardHeader
            icon={<Receipt className="size-[18px]" aria-hidden="true" />}
            title="Recent payments"
            description="The latest receipts issued"
            action={
              <Link to="/fees/invoices" className="inline-flex items-center gap-1 text-sm font-medium text-brand-700 hover:text-brand-800">
                Fee bills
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
                      {dayMonth(new Date(payment.paymentDate))}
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
  )
  const noticeBoard = canNotices && (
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
                  <p className="mt-1.5 text-xs text-ink-500">
                    {notice.audienceLabel}
                    {notice.publishedAt &&
                      ` · ${dayMonth(new Date(notice.publishedAt))}`}
                  </p>
                </li>
              ))}
            </ul>
          )}
        </Card>
  )

  // Money is the accountant's day: with no registers to show, their money cards
  // lead. A teacher's day is their registers: Class by class stays open.
  const moneyFirst = (canFinance || canPayments) && !canAttendance && !canStaffAttendance
  const registersOpen = canAttendance && !canFinance
  const rings = (studentsToday || staffTodayCard) && (
    <div className={cn('grid gap-3', studentsToday && staffTodayCard && 'sm:grid-cols-2')}>
      {studentsToday}
      {staffTodayCard}
    </div>
  )
  const setupCard = isAdmin && admin.isPending ? (
    <Card>
      <PanelSkeleton rows={3} />
    </Card>
  ) : isAdmin && admin.data && setupIncomplete ? <SetupProgress tasks={setupTasks} /> : null
  // Under the top row, the rest flows into two columns that the browser balances by their real
  // height, whatever is in them (owner, 2026-11-01: a fixed left and right split left a gap on
  // one side or the other as the cards' contents changed). One column on a phone, in this order.
  const flow = [
    // With no rings beside it at the top, Quick links leads the flow.
    !rings && quickLinksCard && <Fragment key="links">{quickLinksCard}</Fragment>,
    // The accountant's day.
    moneyFirst && incomeAndExpenses && <Fragment key="income">{incomeAndExpenses}</Fragment>,
    moneyFirst && recentPayments && <Fragment key="payments">{recentPayments}</Fragment>,
    // Waiting on the reader, so above what merely needs attention.
    myCollection && <Fragment key="mine">{myCollection}</Fragment>,
    can('leave:approve') && <LeaveRequestsCard key="leave" />,
    // The principal's summary and fixed questions with AI, when the school has it on (owner, 2026-11-28).
    can('dashboard:principal') && <PrincipalAiCard key="ai" />,
    // A class teacher's own class; or, for the principal, what came to them while a class teacher is away.
    (can('attendance:mark') || can('leave:approve')) && <StudentLeaveCard key="student-leave" />,
    // A teacher's papers still missing marks, each opening straight into marks entry (owner, 2026-11-01).
    myPapers.data && myPapers.data.some((p) => p.entered < p.total) && <MarksToEnterCard key="marks" papers={myPapers.data} />,
    // Homework posted this week, and for a class teacher today's subjects set (owner, 2026-11-06).
    can('homework:post') && user?.staffMember === true && <HomeworkDashboardCard key="homework" />,
    // Families asking about a place: booked visits first.
    can('enquiry:read') && <EnquiriesCard key="enquiries" />,
    // Student performance by class, for the principal or an admin the principal allows (owner, 2026-12-16).
    can('performance:read') && (can('dashboard:principal') || can('dashboard:admin')) && <PerformanceDashboardCard key="performance" />,
    // The class leaderboard, staff only: every class for the principal, a class teacher's own class (owner, 2026-12-17).
    can('performance:read') && <LeaderboardCard key="leaderboard" />,
    <Attention key="attention" items={attention} />,
    setupCard && <Fragment key="setup">{setupCard}</Fragment>,
    noticeBoard && <Fragment key="notices">{noticeBoard}</Fragment>,
  ].filter(Boolean)
  // The long figures, folded under "School figures" unless already shown above.
  const figures = [
    !registersOpen && classByClass && <Fragment key="classes">{classByClass}</Fragment>,
    !moneyFirst && incomeAndExpenses && <Fragment key="income">{incomeAndExpenses}</Fragment>,
    twelveMonths && <Fragment key="twelve">{twelveMonths}</Fragment>,
    !moneyFirst && recentPayments && <Fragment key="payments">{recentPayments}</Fragment>,
    isAdmin && admin.data && <SchoolPlan key="plan" data={admin.data} />,
    isAdmin && admin.data && !setupIncomplete && (
      <Card key="setup-done">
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
    ),
  ].filter(Boolean)
  const figureNames = [
    !registersOpen && (canAttendance || canFinance) && 'class by class',
    !moneyFirst && canFinance && 'income and expenses',
    canFinance && 'twelve months',
    !moneyFirst && canPayments && 'recent payments',
    isAdmin && 'school and plan',
  ].filter(Boolean) as string[]

  return (
    <PageContainer width="wide">
      {/* ---------------------------------------------------------- banner */}
      {/* The facts line is the reason this is worth its height: a banner that
          only says the date and your own name is decoration, and was cut once
          already for exactly that. Everything in it is live and permission
          -checked, so a teacher is never shown a staff count. */}
      <section data-fixed-colors className="relative mb-2.5 overflow-hidden rounded-2xl bg-linear-to-br from-brand-800 via-brand-600 to-teal-600 px-5 py-5 text-white shadow-raised sm:px-6 sm:py-6">
        {/* Glow and shapes: decoration only, and never over the text column. */}
        <div className="pointer-events-none absolute -right-12 -top-20 size-56 rounded-full bg-white/15 blur-2xl" aria-hidden="true" />
        <div className="pointer-events-none absolute -bottom-24 right-24 size-48 rounded-full bg-teal-200/20 blur-2xl" aria-hidden="true" />
        <div className="pointer-events-none absolute right-8 top-5 hidden size-16 rotate-12 rounded-2xl border border-white/20 sm:block" aria-hidden="true" />
        <div className="pointer-events-none absolute right-28 -bottom-6 hidden size-20 rounded-full border border-white/15 sm:block" aria-hidden="true" />

        <div className="relative flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between sm:gap-6">
          {/* Phone: the mark sits above the greeting. From sm, beside it. */}
          <div className="flex min-w-0 flex-col items-start gap-3 sm:flex-row sm:items-center sm:gap-4">
            <SchoolMark size="lg" onColour label={user?.schoolName ?? 'School'} />
            <div className="min-w-0">
              <h1 className="flex items-center gap-2 text-xl font-semibold tracking-tight sm:text-2xl">
                <TimeOfDayIcon />
                {greeting()}, {user?.firstName}
              </h1>
              {/* text-white, not white/80: this line carries real figures and
                  sits on the lighter end of the gradient at phone width. */}
              <p className="mt-0.5 text-sm text-white">{facts}</p>
            </div>
          </div>

          <div className="flex shrink-0 flex-wrap items-center gap-2">
            <span className="inline-flex items-center gap-1.5 rounded-full bg-black/20 px-2.5 py-1 text-xs font-medium ring-1 ring-white/30 backdrop-blur-sm">
              <CalendarDays className="size-3.5" aria-hidden="true" />
              {dayMonth(new Date(), { weekday: true, year: true })}
            </span>
            {admin.data?.currentSession && (
              <span className="inline-flex items-center gap-1.5 rounded-full bg-black/20 px-2.5 py-1 text-xs font-medium ring-1 ring-white/30 backdrop-blur-sm">
                <CalendarRange className="size-3.5" aria-hidden="true" />
                {admin.data.currentSession.name}
              </span>
            )}
          </div>
        </div>
      </section>
      {/* "Principal away": one quiet line, not a banner (owner, 2026-12-07). */}
      <PrincipalAwayLine />

      {admin.isError && (
        <Alert tone="danger" className="mb-4" title="Could not load school summary">
          {errorMessage(admin.error)}
        </Alert>
      )}

      {/* ------------------------------------------------------------ KPIs */}
      {/* One row on a laptop, as many across as this reader has figures (no
          empty slot at the end), two across on a phone. */}
      <div className={cn('mb-2.5 grid grid-cols-2 gap-3', KPI_COLUMNS[kpiCount] ?? 'lg:grid-cols-5')}>
        {canStudents && !students.isError && (
          <MiniStat
            label="Students"
            icon={<GraduationCap className="size-3.5" aria-hidden="true" />}
            value={students.data?.total ?? 0}
            isLoading={students.isPending}
            detail={students.data ? splitLine([
              [students.data.boys, 'boy', 'boys'], [students.data.girls, 'girl', 'girls'], [students.data.other, 'other', 'other'],
            ]) : null}
            tone="brand"
            to="/students"
          />
        )}
        {canStudents && !students.isError && (
          <MiniStat
            label="Parents"
            icon={<HeartHandshake className="size-3.5" aria-hidden="true" />}
            value={students.data?.parents ?? 0}
            isLoading={students.isPending}
            detail={students.data ? `${students.data.parentsWithLogin} with a login` : null}
            tone="info"
          />
        )}
        {canStaff && !staff.isError && (
          <MiniStat
            label="Staff"
            icon={<Users className="size-3.5" aria-hidden="true" />}
            value={staff.data?.total ?? 0}
            isLoading={staff.isPending}
            detail={staff.data ? splitLine([
              [staff.data.male, 'male', 'male'], [staff.data.female, 'female', 'female'], [staff.data.other, 'other', 'other'],
            ]) : null}
            tone="neutral"
            to="/staff"
          />
        )}
        {canAttendance && !board.isError && (
          <MiniStat
            label="Present today"
            icon={<CalendarCheck2 className="size-3.5" aria-hidden="true" />}
            value={totals?.strength ? `${totals.present}/${totals.strength}` : '\u2014'}
            isLoading={board.isPending}
            detail={
              !totals?.strength
                ? 'No students in a section'
                : `${percent(totals.present, totals.strength)}%${notTaken === 0 ? '' : ` \u00b7 ${notTaken} not taken`}`
            }
            tone={totals?.strength && notTaken === 0 ? 'success' : 'warning'}
            to="/attendance"
          />
        )}
        {canFinance && !finance.isError && (
          <MiniStat
            label="Collected"
            icon={<Wallet className="size-3.5" aria-hidden="true" />}
            value={formatMoney(finance.data?.collected)}
            isLoading={finance.isPending}
            detail={finance.data ? `${monthName} \u00b7 of ${formatMoney(finance.data.billed)} billed` : null}
            tone="success"
            to="/finance"
          />
        )}
      </div>

      {/* ---------------------------------------------- today, and to do */}
      {/* The top row: today's attendance rings beside Quick links, about the same height. */}
      {rings && (
        <div className="mb-3 grid items-start gap-3 lg:grid-cols-3">
          <div className="min-w-0 lg:col-span-2">{rings}</div>
          {quickLinksCard}
        </div>
      )}
      {/* The rest in two balanced columns from a laptop up (CSS columns); a card is never split. One
          or two cards cannot balance (a teacher's), so they stack at full width instead: the columns
          start at three cards that actually show (a leave card with nothing waiting draws nothing). */}
      <div data-dashboard-flow className="mb-4 gap-3 lg:[&:has(>:not(:empty)~:not(:empty)~:not(:empty))]:columns-2">
        {flow.map((card, index) => (
          <div key={index} className="mb-3 min-w-0 break-inside-avoid [&:empty]:hidden">
            {card}
          </div>
        ))}
      </div>

      {/* A teacher's registers, class by class, open: it is their day. */}
      {registersOpen && classByClass && <div className="mt-6">{classByClass}</div>}

      {/* --------------------------------------------- the long figures */}
      {figures.length > 0 && <SchoolFigures names={figureNames}>{figures}</SchoolFigures>}

      {!isAdmin && !canStudents && !canStaff && !canAttendance && !canFinance && !canNotices && !canStaffAttendance && (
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

/** The figures row's columns on a laptop, by how many figures there are. Full class names, so Tailwind keeps them. */
const KPI_COLUMNS: Record<number, string> = { 1: 'lg:grid-cols-1', 2: 'lg:grid-cols-2', 3: 'lg:grid-cols-3', 4: 'lg:grid-cols-4', 5: 'lg:grid-cols-5' }

const FIGURES_OPEN_KEY = 'dashboard.figuresOpen'

function readFiguresOpen(): boolean {
  try {
    return localStorage.getItem(FIGURES_OPEN_KEY) === '1'
  } catch {
    return false
  }
}

/**
 * The long figures (class by class, money, the year), folded by default so the
 * dashboard is one short screen (Step D, 2026-10-31). One click opens them;
 * the choice is remembered on this device.
 */
function SchoolFigures({ names, children }: { names: string[]; children: ReactNode }) {
  const [open, setOpen] = useState(readFiguresOpen)
  const id = useId()
  function toggle() {
    setOpen((value) => {
      try {
        localStorage.setItem(FIGURES_OPEN_KEY, value ? '0' : '1')
      } catch {
        // Not remembered; it still opens for this visit.
      }
      return !value
    })
  }
  const list = names.join(', ')
  return (
    <section className="mt-6" aria-label="School figures">
      <button
        type="button"
        onClick={toggle}
        aria-expanded={open}
        aria-controls={id}
        className="flex w-full items-center gap-3 rounded-xl border border-ink-200/80 bg-white px-5 py-3.5 text-left shadow-xs transition-colors hover:bg-ink-50"
      >
        <span className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-brand-50 text-brand-700">
          <BarChart3 className="size-[18px]" aria-hidden="true" />
        </span>
        <span className="min-w-0 flex-1">
          <span className="block text-sm font-semibold text-ink-900">School figures</span>
          <span className="block truncate text-xs text-ink-500">{list.charAt(0).toUpperCase() + list.slice(1)}</span>
        </span>
        <span className="text-sm font-medium text-brand-700">{open ? 'Hide' : 'Show'}</span>
        <ChevronDown className={cn('size-4 text-ink-500 transition-transform', open && 'rotate-180')} aria-hidden="true" />
      </button>
      {open && (
        <div id={id} className="mt-3 space-y-6">
          {children}
        </div>
      )}
    </section>
  )
}

/** The one action a ring card offers, full width under the chart. */
function CardAction({ to, icon, label }: { to: string; icon: ReactNode; label: string }) {
  return (
    <Link
      to={to}
      className="mt-3 flex min-h-9 w-full items-center justify-center gap-1.5 rounded-lg bg-brand-600 px-3 text-xs font-medium text-white transition-colors hover:bg-brand-700"
    >
      {icon}
      {label}
    </Link>
  )
}

/**
 * Sun, cloud-sun or moon, matching the greeting beside it.
 *
 * Decorative: the greeting already says morning, afternoon or evening in
 * words, so the icon is hidden from assistive technology rather than
 * repeating it.
 */
function TimeOfDayIcon() {
  const hour = new Date().getHours()
  const Icon = hour < 12 ? Sun : hour < 17 ? CloudSun : Moon
  return <Icon className="size-5 shrink-0 text-white/90" aria-hidden="true" />
}

/** The tile colour on a compact stat, by what the figure means. */
const MINI_TONES: Record<string, string> = {
  brand: 'bg-brand-50 text-brand-700',
  success: 'bg-success-50 text-success-700',
  warning: 'bg-warning-50 text-warning-700',
  danger: 'bg-danger-50 text-danger-700',
  info: 'bg-info-50 text-info-700',
  neutral: 'bg-ink-100 text-ink-600',
}

/**
 * A headline figure in about 80px, so five fit one laptop row.
 *
 * The full StatCard is three times the height for the same number: it carries
 * a solid tile, a tinted surface and room for a progress bar. Up here the job
 * is to be read in a glance and leave the screen for the work, so the detail
 * line is one short phrase and anything longer belongs on the page the card
 * links to.
 */
function MiniStat({ label, value, icon, detail, tone = 'brand', to, isLoading = false }: {
  label: string
  value: ReactNode
  icon: ReactNode
  detail?: ReactNode
  tone?: keyof typeof MINI_TONES
  to?: string
  isLoading?: boolean
}) {
  const body = (
    <>
      <div className="flex items-start justify-between gap-2">
        <p className="min-w-0 truncate text-xs font-medium text-ink-500">{label}</p>
        <span className={cn('flex size-6 shrink-0 items-center justify-center rounded-md', MINI_TONES[tone])}>
          {icon}
        </span>
      </div>
      {isLoading ? (
        <Skeleton className="mt-1.5 h-6 w-16" />
      ) : (
        <p className="mt-0.5 truncate text-xl font-semibold leading-tight text-ink-900 tabular">{value}</p>
      )}
      {detail != null && detail !== '' && (
        <p className="truncate text-[11px] leading-tight text-ink-500">{detail}</p>
      )}
    </>
  )
  const shell = 'min-w-0 rounded-xl border border-ink-200/70 bg-white px-3 py-2.5 shadow-xs'
  return to ? (
    <Link to={to} className={cn(shell, 'transition-colors hover:border-brand-200 hover:bg-brand-50/40')}>
      {body}
    </Link>
  ) : (
    <div className={shell}>{body}</div>
  )
}

interface AttentionItem {
  key: string
  label: string
  detail: string
  to: string
  tone: 'danger' | 'warning' | 'info'
  icon: typeof ClipboardCheck
}

/**
 * The five things most worth doing something about, worst first.
 *
 * Every row is derived from a figure already on this page -- nothing is
 * invented, and an item appears only when its count is real and its data was
 * actually fetched. An empty list is a good day, and says so, rather than
 * padding itself to five.
 */
function attentionItems({ unpaidInvoices, outstanding, setupTasks }: {
  unpaidInvoices: number
  outstanding?: string
  setupTasks: SetupTask[]
}): AttentionItem[] {
  const items: AttentionItem[] = []

  if (unpaidInvoices > 0) {
    items.push({
      key: 'dues',
      // The amount leads, not the count: a principal acts on money owed, and
      // the finance panel below already states the invoice count.
      label: outstanding ? `${formatMoney(outstanding)} still owed` : 'Fees still owed',
      detail: `Across ${unpaidInvoices} unpaid ${unpaidInvoices === 1 ? 'fee bill' : 'fee bills'}`,
      to: '/fees/defaulters',
      tone: 'danger',
      icon: Receipt,
    })
  }
  // Deliberately NOT here: unmarked student and staff registers. Each has a
  // ring a few hundred pixels above that states the same count and carries a
  // button to act on it, and the "Present today" tile says it a third time.
  // A list of what needs attention should not be where the page repeats
  // itself.
  for (const task of setupTasks.filter((t) => !t.done)) {
    items.push({
      key: `setup-${task.key}`,
      label: task.label,
      detail: task.description,
      to: task.actionPath,
      tone: 'info',
      icon: Sparkles,
    })
  }
  return items.slice(0, 5)
}

const ATTENTION_TONES: Record<AttentionItem['tone'], string> = {
  danger: 'bg-danger-50 text-danger-700',
  warning: 'bg-warning-50 text-warning-700',
  info: 'bg-info-50 text-info-700',
}

function Attention({ items }: { items: AttentionItem[] }) {
  return (
    <Card className="min-w-0">
      <CardHeader
        icon={<TrendingUp className="size-[18px]" aria-hidden="true" />}
        title="Needs your attention"
      />
      {items.length === 0 ? (
        <CardBody className="flex items-center gap-2.5 py-4 text-sm text-ink-600">
          <CheckCircle2 className="size-4 shrink-0 text-success-600" aria-hidden="true" />
          Nothing is waiting on you.
        </CardBody>
      ) : (
        <ul className="divide-y divide-ink-100">
          {items.map((item) => (
            <li key={item.key}>
              {/* One line from sm, two on a phone. Five two-line rows pushed
                  this card past the fold once the banner came back, and the
                  detail reads perfectly well beside the label on a wide card. */}
              <Link to={item.to} className="flex min-h-9 items-center gap-3 px-5 py-1.5 transition-colors hover:bg-brand-50/50">
                <span className={cn('flex size-6 shrink-0 items-center justify-center rounded-md', ATTENTION_TONES[item.tone])}>
                  <item.icon className="size-3.5" aria-hidden="true" />
                </span>
                {/* The figure, and under it what it is: on two lines, so neither is cut off in the narrow
                    right-hand column (Step D). */}
                <span className="min-w-0 flex-1">
                  <span className="block text-sm font-medium leading-tight text-ink-900">{item.label}</span>
                  <span className="block text-xs leading-tight text-ink-500">{item.detail}</span>
                </span>
                <ArrowRight className="size-4 shrink-0 text-ink-300" aria-hidden="true" />
              </Link>
            </li>
          ))}
        </ul>
      )}
    </Card>
  )
}

/** "12 boys · 1 girl", leaving out a zero "other". */
function splitLine(parts: [count: number, one: string, many: string][]): string {
  return parts
    .filter(([count, one]) => count > 0 || one !== 'other')
    .map(([count, one, many]) => `${count} ${count === 1 ? one : many}`)
    .join(' · ')
}

/** A whole percentage, for display. */
function percent(part: number, whole: number): number {
  return whole === 0 ? 0 : Math.round((part / whole) * 100)
}

function Figure({ label, value, tone, note }: { label: string; value: string; tone?: 'success' | 'warning'; note?: string }) {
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
      {note && <dd className="text-xs text-ink-500">{note}</dd>}
    </div>
  )
}

/** Income and expenses for today, this month and this financial year. */
function MoneyTable({ money }: { money: MoneyFigures }) {
  const yearFrom = dayMonth(new Date(money.yearStart), { year: true })
  const rows = [
    { label: 'Collected', period: money.income, tone: 'text-success-700' },
    { label: 'Spent', period: money.expenses, tone: 'text-ink-900' },
  ]
  return (
    <Table containerClassName="-mx-5 sm:mx-0">
      <THead>
        <Th className="px-3! sm:px-4!">
          <span className="sr-only">Money</span>
        </Th>
        <Th align="right" className="px-3! sm:px-4!">Today</Th>
        <Th align="right" className="px-3! sm:px-4!">This month</Th>
        <Th align="right" className="px-3! sm:px-4!" title={`From ${yearFrom}`}>
          This year
        </Th>
      </THead>
      <TBody>
        {rows.map((row) => (
          <Tr key={row.label}>
            <Th scope="row" className="px-3! py-2.5 text-left text-sm! font-medium! normal-case! tracking-normal! text-ink-700! sm:px-4!">
              {row.label}
            </Th>
            <Td align="right" className={cn('whitespace-nowrap px-3! py-2.5 font-medium tabular sm:px-4!', row.tone)}>{formatMoney(row.period.today)}</Td>
            <Td align="right" className={cn('whitespace-nowrap px-3! py-2.5 font-medium tabular sm:px-4!', row.tone)}>{formatMoney(row.period.month)}</Td>
            <Td align="right" className={cn('whitespace-nowrap px-3! py-2.5 font-medium tabular sm:px-4!', row.tone)}>{formatMoney(row.period.year)}</Td>
          </Tr>
        ))}
      </TBody>
    </Table>
  )
}

/**
 * Today's student register as a ring.
 *
 * The "Present today" tile above states the one number that matters; this says
 * what the rest of the school is doing, which that tile's single bar cannot:
 * an absence and a register nobody has taken yet look identical in a
 * present-out-of-strength figure, and they mean very different things.
 *
 * Leave is blue rather than amber on purpose. Authorised leave is not a
 * warning, and amber sat close enough to the absent red that the two were
 * hard to tell apart -- for anyone, before colour-blindness is considered.
 */
function StudentRing({ totals }: { totals: ClassBoard['totals'] }) {
  const parts = [
    { label: 'Present', value: totals.present, stroke: 'stroke-success-600', swatch: 'bg-success-600' },
    { label: 'Absent', value: totals.absent, stroke: 'stroke-danger-600', swatch: 'bg-danger-600' },
    { label: 'On leave', value: totals.leave, stroke: 'stroke-brand-600', swatch: 'bg-brand-600' },
    { label: 'Not marked', value: totals.notMarked, stroke: 'stroke-ink-300', swatch: 'bg-ink-300' },
  ]
  return (
    <Ring
      title="Student attendance today"
      parts={parts}
      centre={`${percent(totals.present, totals.strength)}%`}
      centreLabel="present"
    />
  )
}

/** Today's staff register as a ring: who is in, who is not, and who is not marked yet. */
function StaffRing({ day }: { day: StaffDayBoard }) {
  const count = (status: string) => day.staff.filter((s) => s.status === status).length
  const parts = [
    { label: 'Present', value: count('PRESENT'), stroke: 'stroke-success-500', swatch: 'bg-success-500' },
    { label: 'Late', value: count('LATE'), stroke: 'stroke-warning-500', swatch: 'bg-warning-500' },
    { label: 'Half day', value: count('HALF_DAY'), stroke: 'stroke-info-500', swatch: 'bg-info-500' },
    { label: 'Absent', value: count('ABSENT'), stroke: 'stroke-danger-500', swatch: 'bg-danger-500' },
    { label: 'On leave', value: count('LEAVE'), stroke: 'stroke-ink-400', swatch: 'bg-ink-400' },
    { label: 'Not marked', value: day.staff.filter((s) => !s.status).length, stroke: 'stroke-ink-200', swatch: 'bg-ink-200' },
  ]
  return (
    <Ring
      title="Staff attendance today"
      parts={parts}
      centre={`${day.atSchool}/${day.staff.length}`}
      centreLabel="at school"
      hideZeroParts
    />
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
                  ({showDate(currentSession.startDate)} to {showDate(currentSession.endDate)})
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
