import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { AlarmClock, IndianRupee, Plus, Search } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { fetchEndingSoon, fetchPlatformSchools } from '@/api/endpoints/platform'
import type { PlatformSchoolRow, SubscriptionPhase } from '@/api/types'
import { DataTable } from '@/components/data/DataTable'
import { type DataColumn, usePageFor, usePageSize } from '@/components/data/table'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Badge } from '@/components/ui/Badge'
import { AddSchoolDialog } from './AddSchoolDialog'
import { Card, CardBody } from '@/components/ui/Card'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { day, daysWords, PHASE_LABELS, PHASE_TONES, whenTime } from './labels'

const STATUSES: { value: SubscriptionPhase | ''; label: string }[] = [
  { value: '', label: 'Every status' },
  { value: 'TRIAL', label: 'Trial' },
  { value: 'ACTIVE', label: 'Active' },
  { value: 'EXPIRED', label: 'Expired (and read-only)' },
  { value: 'SUSPENDED', label: 'Suspended' },
]

/** Super Admin, Schools (2026-11-07): every school, newest first. */
export function PlatformSchoolsPage() {
  const [search, setSearch] = useState('')
  const [status, setStatus] = useState<SubscriptionPhase | ''>('')
  const [hideTest, setHideTest] = useState(true)
  const [pageSize, setPageSize] = usePageSize('platform-schools', 20)
  const [page, setPage] = usePageFor(JSON.stringify({ search, status, hideTest, pageSize }))
  const query = useQuery({
    queryKey: ['platform', 'schools', { search, status, hideTest, page, pageSize }],
    queryFn: () => fetchPlatformSchools({ search, status, hideTest }, page, pageSize),
    placeholderData: keepPreviousData,
  })
  const ending = useQuery({ queryKey: ['platform', 'ending-soon'], queryFn: fetchEndingSoon })

  const columns: DataColumn<PlatformSchoolRow>[] = [
    { key: 'id', header: 'ID', width: 90, value: (s) => s.schoolId, cell: (s) => <span className="font-mono text-xs">{s.schoolId}</span> },
    {
      key: 'name',
      header: 'School',
      value: (s) => s.name,
      cell: (s) => (
        <>
          <Link to={`/platform/schools/${s.id}`} className="font-medium text-brand-700 hover:underline">{s.name}</Link>
          <p className="text-xs text-ink-500">{s.adminEmail ?? '—'}</p>
        </>
      ),
    },
    { key: 'plan', header: 'Plan', value: (s) => s.planName },
    {
      key: 'status',
      header: 'Status',
      value: (s) => PHASE_LABELS[s.phase],
      cell: (s) => (
        <>
          <Badge tone={PHASE_TONES[s.phase]}>{PHASE_LABELS[s.phase]}</Badge>
          {s.test && <span className="ml-1.5 text-xs text-ink-400">test</span>}
        </>
      ),
    },
    { key: 'trial', header: 'Trial ends', hideWhenNarrow: true, value: (s) => s.trialEndsOn, cell: (s) => day(s.trialEndsOn) },
    { key: 'paid', header: 'Paid until', value: (s) => s.paidUntil, cell: (s) => day(s.paidUntil) },
    { key: 'students', header: 'Students', align: 'right', value: (s) => s.students },
    { key: 'login', header: 'Last sign-in', hideWhenNarrow: true, value: (s) => s.lastLogin, cell: (s) => <span className="text-xs">{whenTime(s.lastLogin)}</span> },
  ]

  const [addingSchool, setAddingSchool] = useState(false)

  return (
    <PageContainer width="wide">
      <PageHeader
        title="Schools"
        description="Every school on the platform. Search, then open a school to give a trial, change its plan or suspend it."
        action={
          <div className="flex flex-wrap gap-2">
            {/* The provider adds each school with its principal (owner, 2026-12-07). */}
            <button type="button" onClick={() => setAddingSchool(true)}
              className="inline-flex min-h-10 items-center gap-2 rounded-lg px-4 text-sm font-medium text-brand-700 ring-1 ring-brand-200 hover:bg-brand-50">
              <Plus className="size-4" aria-hidden="true" /> Add school
            </button>
            <Link to="/platform/payments/record"
              className="inline-flex min-h-10 items-center gap-2 rounded-lg bg-brand-600 px-4 text-sm font-medium text-white hover:bg-brand-700">
              <IndianRupee className="size-4" aria-hidden="true" /> Record payment
            </Link>
          </div>
        }
      />
      {(ending.data?.length ?? 0) > 0 && (
        <Link to="/platform/ending-soon"
          className="mb-4 flex items-center gap-2 rounded-lg border border-warning-100 bg-warning-50 px-4 py-3 text-sm text-warning-700 hover:underline">
          <AlarmClock className="size-4 shrink-0" aria-hidden="true" />
          {ending.data!.length} {ending.data!.length === 1 ? 'school ends' : 'schools end'} soon
        </Link>
      )}
      <Card>
        <CardBody className="grid gap-3 sm:grid-cols-[1fr_auto_auto] sm:items-center">
          <div className="relative">
            <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-ink-400" aria-hidden="true" />
            <input type="search" aria-label="Search schools" placeholder="School ID, name or admin email"
              className={`${fieldStyles} pl-9`} value={search} onChange={(e) => setSearch(e.target.value)} />
          </div>
          <select aria-label="Status" className={fieldStyles} value={status} onChange={(e) => setStatus(e.target.value as SubscriptionPhase | '')}>
            {STATUSES.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
          </select>
          <label className="flex items-center gap-2 text-sm text-ink-700">
            <input type="checkbox" className="size-4 rounded border-ink-300" checked={hideTest} onChange={(e) => setHideTest(e.target.checked)} />
            Hide test schools
          </label>
        </CardBody>
        <CardBody className="p-0">
          {query.isPending ? (
            <TableSkeleton rows={6} />
          ) : query.isError ? (
            <ErrorState message="The schools could not be loaded." onRetry={() => void query.refetch()} />
          ) : query.data.content.length === 0 ? (
            <EmptyState title="No schools match" description={hideTest ? 'Test schools are hidden; untick "Hide test schools" to see them.' : 'Try another search.'} />
          ) : (
            <DataTable
              columns={columns}
              page={query.data}
              rowKey={(s) => s.id}
              caption="Schools"
              noun="schools"
              onPageChange={setPage}
              pageSize={pageSize}
              onPageSizeChange={setPageSize}
              isFetching={query.isFetching}
              mobileRow={(s) => (
                <Link to={`/platform/schools/${s.id}`} className="block px-4 py-3">
                  <div className="flex items-center justify-between gap-2">
                    <p className="min-w-0 truncate font-medium text-ink-900">{s.name}</p>
                    <Badge tone={PHASE_TONES[s.phase]}>{PHASE_LABELS[s.phase]}</Badge>
                  </div>
                  <p className="mt-0.5 text-xs text-ink-500">
                    <span className="font-mono">{s.schoolId}</span> · {s.planName} · {s.students} students
                    {s.daysLeft != null && ` · ends ${daysWords(s.daysLeft)}`}
                  </p>
                </Link>
              )}
            />
          )}
        </CardBody>
      </Card>
      {addingSchool && <AddSchoolDialog onClose={() => setAddingSchool(false)} />}
    </PageContainer>
  )
}
