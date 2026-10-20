import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Inbox, Plus, Search } from 'lucide-react'
import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { fetchClasses } from '@/api/endpoints/academics'
import { fetchEnquiries, fetchEnquiryCounts } from '@/api/endpoints/enquiries'
import type { EnquiryStatus } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Pagination } from '@/components/ui/Pagination'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { useDebounced } from '@/hooks/useDebounced'
import { cn } from '@/lib/cn'
import { showDate } from '@/lib/dates'
import { showPhone } from '@/lib/phone'
import { EnquiryDialog } from './EnquiryDialog'
import { EnquiryFormDialog } from './EnquiryFormDialog'
import {
  childName,
  ENQUIRY_SOURCE_LABELS,
  ENQUIRY_STATUS_LABELS,
  ENQUIRY_STATUS_TONES,
  parentName,
  shortTime,
} from './labels'

const FILTERS: { label: string; status?: EnquiryStatus }[] = [
  { label: 'All' },
  { label: 'New', status: 'NEW' },
  { label: 'Contacted', status: 'CONTACTED' },
  { label: 'Visit booked', status: 'VISIT_BOOKED' },
  { label: 'Admitted', status: 'ADMITTED' },
  { label: 'Closed', status: 'CLOSED' },
]

const PAGE_SIZE = 20

/**
 * Admission enquiries: families asking about a place, followed from the
 * first call to admission. Opened with {@code ?new=1} (from "+ New"), the
 * new-enquiry form is already open.
 */
export function EnquiriesPage() {
  const { can } = useAuth()
  const canManage = can('enquiry:manage')
  const canAdmit = canManage && can('student:create')
  const [params, setParams] = useSearchParams()
  const [status, setStatus] = useState<EnquiryStatus | undefined>(undefined)
  const [search, setSearch] = useState('')
  const [classId, setClassId] = useState('')
  const [page, setPage] = useState(0)
  const [openId, setOpenId] = useState<string | null>(null)
  const creating = canManage && params.get('new') === '1'
  const debounced = useDebounced(search.trim(), 300)

  const list = useQuery({
    queryKey: ['enquiries', 'list', { status, search: debounced, classId, page }],
    queryFn: () => fetchEnquiries({ status, search: debounced, classId: classId || undefined, page, size: PAGE_SIZE }),
    placeholderData: keepPreviousData,
  })
  const counts = useQuery({ queryKey: ['enquiries', 'counts'], queryFn: fetchEnquiryCounts })
  const classes = useQuery({ queryKey: ['academics', 'classes'], queryFn: fetchClasses })

  function setCreating(open: boolean) {
    setParams((p) => {
      const next = new URLSearchParams(p)
      if (open) next.set('new', '1')
      else next.delete('new')
      return next
    }, { replace: true })
  }

  function count(f: (typeof FILTERS)[number]): number | undefined {
    if (!counts.data) return undefined
    if (!f.status) return Object.values(counts.data.byStatus).reduce((a, b) => a + b, 0)
    return counts.data.byStatus[f.status]
  }

  const filtered = Boolean(status || debounced || classId)

  return (
    <PageContainer>
      <PageHeader
        title="Enquiries"
        description={
          counts.data
            ? `${counts.data.open} still being followed up. Admit from an enquiry and nothing is typed twice.`
            : 'Families asking about a place, followed up to admission.'
        }
        action={
          canManage ? (
            <Button leftIcon={<Plus className="size-4" />} onClick={() => setCreating(true)}>New enquiry</Button>
          ) : undefined
        }
      />

      <div role="group" aria-label="Show" className="mb-4 flex flex-wrap gap-2">
        {FILTERS.map((f) => {
          const n = count(f)
          return (
            <button
              key={f.label}
              type="button"
              aria-pressed={status === f.status}
              aria-label={n === undefined ? f.label : `${f.label} (${n})`}
              onClick={() => { setStatus(f.status); setPage(0) }}
              className={cn(
                'inline-flex items-center gap-1.5 rounded-full border px-3 py-1 text-sm font-medium',
                status === f.status
                  ? 'border-brand-600 bg-brand-600 text-white'
                  : 'border-ink-200 bg-white text-ink-700 hover:bg-ink-50',
              )}
            >
              {f.label}
              {n !== undefined && (
                <span className={cn('tabular-nums', status === f.status ? 'text-white/80' : 'text-ink-500')}>{n}</span>
              )}
            </button>
          )
        })}
      </div>

      <div className="mb-4 grid gap-3 sm:grid-cols-[1fr_14rem]">
        <div className="relative">
          <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-ink-400" aria-hidden="true" />
          <input
            type="search"
            aria-label="Search enquiries"
            placeholder="Child, parent, phone or enquiry number"
            className={cn(fieldStyles, 'pl-9')}
            value={search}
            onChange={(e) => { setSearch(e.target.value); setPage(0) }}
          />
        </div>
        <select aria-label="Class wanted" className={fieldStyles} value={classId}
          onChange={(e) => { setClassId(e.target.value); setPage(0) }}>
          <option value="">Every class</option>
          {classes.data?.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
        </select>
      </div>

      <Card>
        <CardHeader title="Enquiries" icon={<Inbox className="size-[18px]" aria-hidden="true" />} />
        <CardBody className="p-0">
          {list.isPending && <TableSkeleton rows={5} columns={3} />}
          {list.isError && <ErrorState message="Enquiries could not be loaded." onRetry={() => void list.refetch()} />}
          {list.data && list.data.content.length === 0 && (
            <EmptyState
              title={filtered ? 'No enquiries match' : 'No enquiries yet'}
              description={
                filtered
                  ? 'Try another status, class or search.'
                  : canManage ? 'Record the first one with New enquiry when a family calls or walks in.' : 'Nobody has recorded an enquiry yet.'
              }
            />
          )}
          {list.data && list.data.content.length > 0 && (
            <ul className="divide-y divide-ink-100">
              {list.data.content.map((e) => (
                <li key={e.id}>
                  <button
                    type="button"
                    onClick={() => setOpenId(e.id)}
                    aria-label={`${childName(e)}, ${e.enquiryNumber}, ${ENQUIRY_STATUS_LABELS[e.status]}`}
                    className="flex w-full items-start gap-3 px-4 py-3 text-left hover:bg-ink-50 sm:items-center sm:px-5"
                  >
                    <div className="min-w-0 flex-1">
                      <p className="truncate text-sm font-medium text-ink-900">
                        {childName(e)}
                        {e.className && <span className="font-normal text-ink-500"> · {e.className}</span>}
                      </p>
                      <p className="truncate text-xs text-ink-500">
                        {parentName(e)} · {showPhone(e.phone)} · {ENQUIRY_SOURCE_LABELS[e.source]} · {e.enquiryNumber}
                      </p>
                    </div>
                    <div className="flex shrink-0 flex-col items-end gap-1 sm:flex-row sm:items-center sm:gap-3">
                      {e.status === 'VISIT_BOOKED' && e.visitOn && (
                        <span className="text-xs text-ink-600">
                          {showDate(e.visitOn)}{e.visitTime ? ` ${shortTime(e.visitTime)}` : ''}
                        </span>
                      )}
                      <Badge tone={ENQUIRY_STATUS_TONES[e.status]} className="justify-center sm:w-28">
                        {ENQUIRY_STATUS_LABELS[e.status]}
                      </Badge>
                    </div>
                  </button>
                </li>
              ))}
            </ul>
          )}
          {list.data && list.data.totalPages > 1 && (
            <Pagination
              page={list.data.page}
              totalPages={list.data.totalPages}
              totalElements={list.data.totalElements}
              size={list.data.size}
              first={list.data.first}
              last={list.data.last}
              onChange={setPage}
              isFetching={list.isFetching}
              noun="enquiries"
            />
          )}
        </CardBody>
      </Card>

      {openId && (
        <EnquiryDialog key={openId} enquiryId={openId} canManage={canManage} canAdmit={canAdmit} onClose={() => setOpenId(null)} />
      )}
      {canManage && (
        <EnquiryFormDialog key={creating ? 'open' : 'closed'} open={creating} onClose={() => setCreating(false)}
          onSaved={(saved) => setOpenId(saved.id)} />
      )}
    </PageContainer>
  )
}
