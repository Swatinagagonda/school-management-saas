import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { BriefcaseBusiness, Link2, Plus, Search } from 'lucide-react'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { fetchCandidates, fetchStageCounts, STAGE_LABELS, STAGE_ORDER, type HiringStage } from '@/api/endpoints/hiring'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { Pagination } from '@/components/ui/Pagination'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { Table, TBody, Td, Th, THead, Tr } from '@/components/ui/Table'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useDebounced } from '@/hooks/useDebounced'
import { cn } from '@/lib/cn'
import { showDate } from '@/lib/dates'
import { ApplyLinkDialog } from './ApplyLinkDialog'
import { CandidateFormDialog } from './CandidateFormDialog'
import { SourceBadge, StageBadge } from './StageBadge'

/**
 * Staff › Hiring (owner, 2026-12-15, step H1): every candidate, newest first, by stage; search by name, phone or post.
 * Add a candidate here; open one to move their stage and record interview rounds.
 */
export function HiringPage() {
  const navigate = useNavigate()
  const [stage, setStage] = useState<HiringStage | undefined>(undefined)
  const [search, setSearch] = useState('')
  const [page, setPage] = useState(0)
  const [adding, setAdding] = useState(false)
  const [linking, setLinking] = useState(false)
  const [fromLink, setFromLink] = useState(false)
  const q = useDebounced(search.trim(), 300)

  const counts = useQuery({ queryKey: ['hiring', 'counts'], queryFn: fetchStageCounts })
  const list = useQuery({
    queryKey: ['hiring', 'candidates', q, stage, fromLink, page],
    queryFn: () => fetchCandidates({ q, stage, source: fromLink ? 'APPLY_LINK' : undefined, page }),
    placeholderData: keepPreviousData,
  })
  const rows = list.data?.content ?? []
  const total = counts.data ? Object.values(counts.data.byStage).reduce((a, b) => a + b, 0) : undefined

  return (
    <PageContainer>
      <PageHeader title="Hiring" description="Candidates for posts at the school, from applying to joining."
        action={(
          <div className="flex flex-wrap gap-2">
            <Button variant="secondary" leftIcon={<Link2 className="size-4" aria-hidden="true" />} onClick={() => setLinking(true)}>Apply link</Button>
            <Button leftIcon={<Plus className="size-4" aria-hidden="true" />} onClick={() => setAdding(true)}>Add candidate</Button>
          </div>
        )} />
      {(counts.data?.removingSoon ?? 0) > 0 && (
        <div className="mb-4">
          <Alert tone="warning">
            {counts.data!.removingSoon === 1 ? '1 application will' : `${counts.data!.removingSoon} applications will`} be removed
            in 30 days: no activity for almost 12 months (DPDP). Update one to keep it, or record that the candidate
            agreed to be kept on file.
          </Alert>
        </div>
      )}
      <div role="tablist" aria-label="Stage" className="mb-4 flex flex-wrap gap-2">
        {([undefined, ...STAGE_ORDER] as (HiringStage | undefined)[]).map((s) => {
          const n = s ? counts.data?.byStage[s] : total
          return (
            <button key={s ?? 'all'} type="button" role="tab" aria-selected={stage === s}
              onClick={() => { setStage(s); setPage(0) }}
              className={cn('rounded-full border px-3 py-1 text-sm',
                stage === s ? 'border-brand-500 bg-brand-50 font-semibold text-brand-700' : 'border-ink-200 text-ink-700 hover:bg-ink-50')}>
              {s ? STAGE_LABELS[s] : 'All'}{n !== undefined ? ` (${n})` : ''}
            </button>
          )
        })}
      </div>
      <div className="mb-4 flex flex-wrap items-center gap-3">
      <label className="relative block w-full max-w-md">
        <span className="sr-only">Search candidates</span>
        <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-ink-400" aria-hidden="true" />
        <input value={search} onChange={(e) => { setSearch(e.target.value); setPage(0) }}
          placeholder="Name, phone or post" className={cn(fieldStyles, 'pl-9')} />
      </label>
        <button type="button" aria-pressed={fromLink} onClick={() => { setFromLink((v) => !v); setPage(0) }}
          className={cn('inline-flex items-center gap-1.5 rounded-full border px-3 py-1 text-sm',
            fromLink ? 'border-brand-500 bg-brand-50 font-semibold text-brand-700' : 'border-ink-200 text-ink-700 hover:bg-ink-50')}>
          <Link2 className="size-4" aria-hidden="true" />
          From apply link{counts.data?.fromApplyLink !== undefined ? ` (${counts.data.fromApplyLink})` : ''}
        </button>
      </div>

      {list.isPending && <TableSkeleton />}
      {list.isError && <ErrorState title="The candidates could not be loaded" message="Check your connection and try again." onRetry={() => void list.refetch()} />}
      {list.data && rows.length === 0 && (
        <EmptyState icon={<BriefcaseBusiness className="size-6" aria-hidden="true" />} title="No candidates here"
          description={fromLink ? 'No one has applied through the apply link yet.' : 'Add a candidate when someone applies for a post.'} />
      )}
      {rows.length > 0 && (
        <Card>
          <Table>
            <THead>
              <Th>Name</Th>
              <Th>Applied for</Th>
              <Th>Phone</Th>
              <Th>Applied on</Th>
              <Th>Stage</Th>
            </THead>
            <TBody>
              {rows.map((c) => (
                <Tr key={c.id} className="cursor-pointer" onClick={() => navigate(`/hiring/${c.id}`)}>
                  <Td className="whitespace-nowrap font-medium text-ink-900">
                    <a href={`/hiring/${c.id}`} onClick={(e) => { e.preventDefault(); navigate(`/hiring/${c.id}`) }} className="hover:underline">
                      {c.fullName}
                    </a>
                    {c.source === 'APPLY_LINK' && <SourceBadge />}
                  </Td>
                  <Td>{c.appliedFor}</Td>
                  <Td className="whitespace-nowrap">{c.phone}</Td>
                  <Td className="whitespace-nowrap">{showDate(c.appliedOn)}</Td>
                  <Td><StageBadge stage={c.stage} /></Td>
                </Tr>
              ))}
            </TBody>
          </Table>
          {list.data && list.data.totalPages > 1 && (
            <Pagination page={list.data.page} totalPages={list.data.totalPages} totalElements={list.data.totalElements}
              size={list.data.size} first={list.data.first} last={list.data.last} onChange={setPage} isFetching={list.isFetching} />
          )}
        </Card>
      )}
      {adding && (
        <CandidateFormDialog open onClose={() => setAdding(false)}
          onSaved={(saved) => { setAdding(false); navigate(`/hiring/${saved.candidate.id}`) }} />
      )}
      {linking && <ApplyLinkDialog onClose={() => setLinking(false)} />}
    </PageContainer>
  )
}
