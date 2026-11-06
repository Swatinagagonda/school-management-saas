import { useQuery } from '@tanstack/react-query'
import {
  ArrowRight,
  Award,
  BookOpenCheck,
  CalendarCheck2,
  CalendarRange,
  Megaphone,
  Pin,
  Receipt,
  Users,
  Wallet,
} from 'lucide-react'
import { useState, type ReactNode } from 'react'
import { Link } from 'react-router-dom'
import {
  childScope,
  fetchHomework,
  fetchPortalDashboard,
  fetchPortalNotices,
  fetchResult,
  fetchResults,
  fetchTimetable,
  meScope,
  scopeKey,
  type PortalScope,
} from '@/api/endpoints/portal'
import type { PortalChildCard } from '@/api/types'
import { PageContainer } from '@/components/layout/PageHeader'
import { PersonPhoto } from '@/components/ui/PersonPhoto'
import { Badge } from '@/components/ui/Badge'
import { Card, CardBody } from '@/components/ui/Card'
import { Progress } from '@/components/ui/Progress'
import { EmptyState, Skeleton } from '@/components/ui/States'
import { FEES_PERMISSION, PARENT_PERMISSION } from '@/features/auth/access'
import { useAuth } from '@/features/auth/AuthProvider'
import { formatMoney, isPositive } from '@/features/finance/money'
import { dueLabel } from '@/features/homework/dueDays'
import { cn } from '@/lib/cn'
import { localToday } from '@/lib/dates'
import { readLastChild } from './lastChild'
import { usePortalChild } from './portalChild'
import { PortalQuery } from './PortalQuery'

/**
 * The portal's first screen (DSH-5), rebuilt around what families open every day (owner, 2026-11-06):
 * homework first, then today's timetable, the school's pinned notices, and the figures at a glance. On a
 * laptop the first two sit left and the last two right; on a phone they stack in that same order.
 *
 * A parent with several children sees one at a time, switched with the chips above the menu row; the last
 * one chosen comes back next time (this browser only). A student who is not placed in a class this year sees one clear line
 * instead of empty homework and timetable boxes.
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
              : `Your homework, timetable, attendance and results at ${user?.schoolName ?? 'school'}.`}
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
        {(data) => <Home cards={data.children} student={data.viewer === 'STUDENT'} notices={data.notices} userId={user?.id} />}
      </PortalQuery>
    </PageContainer>
  )
}

function Home({ cards, student, notices, userId }: { cards: PortalChildCard[]; student: boolean; notices: number; userId?: string }) {
  // The child is chosen with the chips above the menu row (the shell); outside the shell, the last one chosen.
  const shared = usePortalChild()
  const [fallbackId] = useState(() => readLastChild(userId))
  const wanted = shared?.chosen?.id ?? fallbackId
  const card = cards.find((c) => c.id === wanted) ?? cards[0]!
  const scope: PortalScope = student ? meScope : childScope(card.id)
  const root = student ? '/portal/me' : `/portal/children/${card.id}`
  const placed = Boolean(card.className)

  return (
    <div className="space-y-5">

      {!placed && (
        <p role="status" className="rounded-xl border border-warning-200 bg-warning-50 px-4 py-3 text-sm text-warning-800">
          {student ? 'You are' : `${card.fullName.split(' ')[0]} is`} not placed in a class for this school year yet,
          so there is no homework or timetable to show. The school office will do this.
        </p>
      )}

      <div className="grid gap-5 lg:grid-cols-2 lg:items-start">
        <div className="space-y-5">
          {placed && <HomeworkBlock scope={scope} root={root} />}
          {placed && <TodayBlock scope={scope} root={root} />}
        </div>
        <div className="space-y-5">
          <NoticesBlock count={notices} />
          <Glance card={card} student={student} scope={scope} root={root} placed={placed} />
        </div>
      </div>
    </div>
  )
}

/** A block of the home page: an icon, a heading, a link to the full page, and its content. */
function Block({ icon, title, link, children }: { icon: ReactNode; title: string; link?: { to: string; label: string }; children: ReactNode }) {
  return (
    <Card>
      <CardBody>
        <div className="mb-3 flex items-center gap-3">
          <span className="flex size-9 shrink-0 items-center justify-center rounded-xl bg-brand-50 text-brand-600 ring-1 ring-brand-100">
            {icon}
          </span>
          <h2 className="min-w-0 flex-1 text-base font-semibold text-ink-900">{title}</h2>
          {link && (
            <Link to={link.to} className="inline-flex shrink-0 items-center gap-1 text-sm font-medium text-brand-700 hover:underline">
              {link.label}
              <ArrowRight className="size-4" aria-hidden="true" />
            </Link>
          )}
        </div>
        {children}
      </CardBody>
    </Card>
  )
}

/** Homework due from today on, soonest first: up to five, each with its subject and first line. */
function HomeworkBlock({ scope, root }: { scope: PortalScope; root: string }) {
  const today = localToday()
  const query = useQuery({ queryKey: [...scopeKey(scope), 'homework'], queryFn: () => fetchHomework(scope) })
  const coming = (query.data ?? [])
    .filter((h) => h.dueOn >= today)
    .sort((a, b) => a.dueOn.localeCompare(b.dueOn))
  const shown = coming.slice(0, 5)

  return (
    <Block icon={<BookOpenCheck className="size-[18px]" aria-hidden="true" />} title="Homework" link={{ to: `${root}/homework`, label: 'All homework' }}>
      {query.isPending ? (
        <Skeleton className="h-16 w-full" />
      ) : shown.length === 0 ? (
        <p className="text-sm text-ink-500">Nothing due. New homework shows here as soon as a teacher posts it.</p>
      ) : (
        <ul className="divide-y divide-ink-100">
          {shown.map((h) => (
            <li key={h.id} className="flex items-start gap-3 py-2.5 first:pt-0 last:pb-0">
              <div className="min-w-0 flex-1">
                <p className="text-sm font-medium text-ink-900">{h.subjectName}</p>
                <p className="truncate text-sm text-ink-600">{h.body.split('\n')[0]}</p>
                {h.files.length > 0 && (
                  <p className="text-xs text-ink-500">{h.files.length === 1 ? '1 attachment' : `${h.files.length} attachments`}</p>
                )}
              </div>
              <Badge tone={h.dueOn === today ? 'warning' : 'info'}>{dueLabel(h.dueOn, today)}</Badge>
            </li>
          ))}
        </ul>
      )}
      {coming.length > shown.length && (
        <p className="mt-2 text-xs text-ink-500">{coming.length - shown.length} more in All homework.</p>
      )}
    </Block>
  )
}

function minutes(time: string): number {
  const [h, m] = time.split(':').map(Number)
  return (h ?? 0) * 60 + (m ?? 0)
}

/** Today's lessons, period by period, with the one under way marked. A day off says so. */
function TodayBlock({ scope, root }: { scope: PortalScope; root: string }) {
  const query = useQuery({ queryKey: [...scopeKey(scope), 'timetable'], queryFn: () => fetchTimetable(scope) })
  const now = new Date()
  const day = ((now.getDay() + 6) % 7) + 1
  const nowMinutes = now.getHours() * 60 + now.getMinutes()
  const grid = query.data
  const lessons = (grid?.entries ?? [])
    .filter((e) => e.dayOfWeek === day)
    .sort((a, b) => a.startTime.localeCompare(b.startTime))
  const working = grid ? grid.workingDays.includes(day) : true

  return (
    <Block icon={<CalendarRange className="size-[18px]" aria-hidden="true" />} title="Today's timetable" link={{ to: `${root}/timetable`, label: 'Week' }}>
      {query.isPending ? (
        <Skeleton className="h-16 w-full" />
      ) : !working ? (
        <p className="text-sm text-ink-500">No school today.</p>
      ) : lessons.length === 0 ? (
        <p className="text-sm text-ink-500">No lessons on the timetable for today.</p>
      ) : (
        <ol className="space-y-1">
          {lessons.map((e) => {
            const current = nowMinutes >= minutes(e.startTime) && nowMinutes < minutes(e.endTime)
            return (
              <li
                key={e.id}
                aria-current={current ? 'true' : undefined}
                className={cn('flex items-center gap-3 rounded-lg px-2 py-1.5 text-sm', current && 'bg-brand-50 ring-1 ring-brand-200')}
              >
                <span className="w-24 shrink-0 text-xs text-ink-500 tabular-nums">
                  {e.startTime.slice(0, 5)}–{e.endTime.slice(0, 5)}
                </span>
                <span className="min-w-0 flex-1 truncate font-medium text-ink-900">{e.subjectName}</span>
                {current && <Badge tone="brand">Now</Badge>}
              </li>
            )
          })}
        </ol>
      )}
    </Block>
  )
}

/** The school's pinned notices (up to two), else the latest two; the board one click away. */
function NoticesBlock({ count }: { count: number }) {
  const query = useQuery({ queryKey: ['portal', 'notices'], queryFn: fetchPortalNotices })
  const all = query.data ?? []
  const pinned = all.filter((n) => n.pinned)
  const shown = (pinned.length > 0 ? pinned : all).slice(0, 2)

  return (
    <Block icon={<Megaphone className="size-[18px]" aria-hidden="true" />} title="School notices" link={{ to: '/portal/notices', label: 'All notices' }}>
      {shown.length > 0 && (
        <ul className="mb-2 space-y-2">
          {shown.map((n) => (
            <li key={n.id} className="rounded-lg bg-ink-50 px-3 py-2">
              <p className="flex items-center gap-1.5 text-sm font-medium text-ink-900">
                {n.pinned && <Pin className="size-3.5 shrink-0 text-brand-600" aria-label="Pinned" />}
                <span className="truncate">{n.title}</span>
              </p>
              <p className="line-clamp-2 text-sm text-ink-600">{n.content}</p>
            </li>
          ))}
        </ul>
      )}
      <p className="text-sm text-ink-500">{count === 1 ? '1 notice' : `${count} notices`} on the board</p>
    </Block>
  )
}

/** Attendance, the latest published result, and for parents the fees: each opening its page. */
function Glance({ card, student, scope, root, placed }: {
  card: PortalChildCard
  student: boolean
  scope: PortalScope
  root: string
  placed: boolean
}) {
  const { can } = useAuth()
  const percentage = card.attendancePercentage != null ? Number(card.attendancePercentage) : null
  const placement = [card.className, card.sectionName].filter(Boolean).join(' - ')
  const exams = useQuery({ queryKey: [...scopeKey(scope), 'results'], queryFn: () => fetchResults(scope), enabled: card.publishedResults > 0 })
  const latestId = exams.data?.[0]?.id
  const latest = useQuery({
    queryKey: [...scopeKey(scope), 'results', latestId],
    queryFn: () => fetchResult(scope, latestId!),
    enabled: Boolean(latestId),
  })

  return (
    <Card className="overflow-hidden">
      <div className="flex items-center gap-4 border-b border-ink-100 px-5 py-4">
        <PersonPhoto name={card.fullName} photoUrl={card.photoUrl} size="lg" />
        <div className="min-w-0 flex-1">
          <h2 className="truncate text-base font-semibold text-ink-900">{card.fullName}</h2>
          <p className="truncate text-sm text-ink-500">{placement || 'Not placed in a class this session'}</p>
        </div>
      </div>
      {placed && (
        <CardBody>
          <dl className="grid grid-cols-2 gap-3">
            <GlanceItem to={`${root}/attendance`} icon={<CalendarCheck2 className="size-3.5" aria-hidden="true" />} label="Attendance">
              <span className="flex flex-wrap items-center gap-2">
                <span className={cn('font-semibold tabular', card.attendancePercentage ? 'text-xl text-ink-950' : 'text-sm text-ink-500')}>
                  {card.attendancePercentage ? `${card.attendancePercentage}%` : 'No records yet'}
                </span>
                {card.belowMinimum && <Badge tone="warning">Below minimum</Badge>}
              </span>
              {percentage != null && (
                <Progress value={percentage} max={100} tone={card.belowMinimum ? 'warning' : 'success'} label="Attendance this session" size="sm" className="mt-2" />
              )}
            </GlanceItem>
            <GlanceItem to={`${root}/results`} icon={<Award className="size-3.5" aria-hidden="true" />} label="Latest result">
              {latest.data ? (
                <>
                  <span className="text-xl font-semibold text-ink-950 tabular">{latest.data.percentage}%</span>
                  {latest.data.grade && <span className="ml-2 text-sm font-medium text-ink-700">{latest.data.grade}</span>}
                  <span className="block truncate text-xs text-ink-500">{latest.data.examName}</span>
                </>
              ) : (
                <span className="text-sm text-ink-500">{card.publishedResults === 0 ? 'None published yet' : `${card.publishedResults} published`}</span>
              )}
            </GlanceItem>
            {!student && card.balanceDue != null && can(FEES_PERMISSION) && (
              <GlanceItem to={`${root}/invoices`} icon={<Wallet className="size-3.5" aria-hidden="true" />} label="Balance due" wide>
                <span className="flex flex-wrap items-center gap-2">
                  <span className="text-xl font-semibold text-ink-950 tabular">{formatMoney(card.balanceDue)}</span>
                  {isPositive(card.balanceDue) ? (
                    <Badge tone="warning" withDot>Outstanding</Badge>
                  ) : (
                    <Badge tone="success" withDot>Settled</Badge>
                  )}
                  <Receipt className="ml-auto size-4 text-ink-400" aria-hidden="true" />
                </span>
              </GlanceItem>
            )}
          </dl>
        </CardBody>
      )}
      <Link
        to={root}
        className="group flex items-center justify-between border-t border-ink-100 bg-ink-50/60 px-5 py-3 text-sm font-medium text-brand-700 transition-colors hover:bg-brand-50"
      >
        {student ? 'Open my records' : `Open ${card.fullName.split(' ')[0]}'s records`}
        <ArrowRight className="size-4 transition-transform group-hover:translate-x-0.5" aria-hidden="true" />
      </Link>
    </Card>
  )
}

function GlanceItem({ to, icon, label, wide = false, children }: { to: string; icon: ReactNode; label: string; wide?: boolean; children: ReactNode }) {
  return (
    <div className={cn('rounded-xl bg-ink-50 ring-1 ring-ink-100 transition-colors hover:bg-brand-50/60', wide && 'col-span-2')}>
      <Link to={to} className="block p-3.5">
        <dt className="flex items-center gap-1.5 text-xs font-medium text-ink-500">
          {icon}
          {label}
        </dt>
        <dd className="mt-1">{children}</dd>
      </Link>
    </div>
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
