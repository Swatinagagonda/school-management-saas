import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Search, Users } from 'lucide-react'
import { useId, useState } from 'react'
import { fetchSections } from '@/api/endpoints/academics'
import { assignStop, fetchRoutes, fetchTransportStudents, removeFromBus, type TransportStudent } from '@/api/endpoints/transport'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Card } from '@/components/ui/Card'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { Table, TBody, Td, Th, THead, Tr } from '@/components/ui/Table'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { errorText } from '@/features/students/useStudentPdfs'
import { cn } from '@/lib/cn'

/**
 * Transport › Children's stops (owner, 2026-12-24, step T1; renamed from Children the same day): every class at once (the first choice), or one class; search
 * by name or admission number; then each child's route and stop, saved as soon as the stop is chosen. "Not on the
 * bus" takes a child off.
 */
const ALL = ''

export function ChildrenPage() {
  const id = useId()
  const [sectionId, setSectionId] = useState(ALL)
  const [search, setSearch] = useState('')
  const sections = useQuery({ queryKey: ['sections'], queryFn: fetchSections })
  const routes = useQuery({ queryKey: ['transport', 'routes'], queryFn: fetchRoutes })
  const list = useQuery({
    queryKey: ['transport', 'students', sectionId], queryFn: () => fetchTransportStudents(sectionId || undefined),
  })
  const all = list.data ?? []
  const text = search.trim().toLowerCase()
  const rows = text ? all.filter((r) => r.name.toLowerCase().includes(text) || (r.admissionNumber ?? '').toLowerCase().includes(text)) : all
  const onBus = all.filter((r) => r.stopId).length

  return (
    <PageContainer>
      <PageHeader title="Children's stops" description="Which route and stop each child uses." />
      <div className="mb-4 flex flex-wrap items-end gap-3">
        <label htmlFor={id} className="block w-full max-w-xs text-sm font-medium text-ink-800">Class
          <select id={id} value={sectionId} onChange={(e) => setSectionId(e.target.value)} className={cn(fieldStyles, 'mt-1')}>
            <option value={ALL}>All classes</option>
            {(sections.data ?? []).map((s) => <option key={s.id} value={s.id}>{s.displayName}</option>)}
          </select>
        </label>
        <label className="relative block w-full max-w-xs">
          <span className="sr-only">Search children</span>
          <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-ink-400" aria-hidden="true" />
          <input value={search} onChange={(e) => setSearch(e.target.value)} placeholder="Name or admission number"
            className={cn(fieldStyles, 'pl-9')} />
        </label>
      </div>
      {(routes.data ?? []).length === 0 && routes.isSuccess && (
        <div className="mb-4"><Alert tone="info">Add a route with its stops first, in Routes.</Alert></div>
      )}
      {list.isPending ? <TableSkeleton />
        : list.isError ? <ErrorState title="The children could not be loaded" message="Check your connection and try again." onRetry={() => void list.refetch()} />
          : rows.length === 0 ? (
            <EmptyState icon={<Users className="size-6" aria-hidden="true" />} title={text ? 'No child matches' : 'No children here'}
              description={text ? 'Try another name or admission number.' : 'Children enrolled this year appear here.'} />
          )
            : (
              <Card>
                <p className="px-4 pt-3 text-sm text-ink-600">{onBus} of {all.length} use the bus.</p>
                <Table>
                  <THead>
                    <Th>Child</Th>
                    {!sectionId && <Th>Class</Th>}
                    <Th>Route</Th>
                    <Th>Stop</Th>
                  </THead>
                  <TBody>
                    {rows.map((r) => <ChildRow key={r.studentId} row={r} sectionId={sectionId} showClass={!sectionId} />)}
                  </TBody>
                </Table>
              </Card>
            )}
    </PageContainer>
  )
}

function ChildRow({ row, sectionId, showClass }: { row: TransportStudent; sectionId: string; showClass: boolean }) {
  const queryClient = useQueryClient()
  const routes = useQuery({ queryKey: ['transport', 'routes'], queryFn: fetchRoutes })
  const [routeId, setRouteId] = useState(row.routeId ?? '')
  const [error, setError] = useState<string | null>(null)
  const route = (routes.data ?? []).find((r) => r.id === routeId)
  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: ['transport', 'students', sectionId] })
    void queryClient.invalidateQueries({ queryKey: ['transport', 'routes'] })
  }
  const assign = useMutation({
    mutationFn: (stopId: string) => assignStop(row.studentId, routeId, stopId),
    onSuccess: refresh,
    onError: (err) => setError(errorText(err, 'Not saved.')),
  })
  const off = useMutation({
    mutationFn: () => removeFromBus(row.studentId),
    onSuccess: refresh,
    onError: (err) => setError(errorText(err, 'Not saved.')),
  })
  return (
    <Tr>
      <Td className="font-medium text-ink-900">
        {row.name}
        {row.admissionNumber && <span className="block text-xs font-normal text-ink-500">{row.admissionNumber}</span>}
        {error && <span className="block text-xs font-normal text-danger-600">{error}</span>}
      </Td>
      {showClass && <Td className="whitespace-nowrap">{row.className} {row.sectionName}</Td>}
      <Td>
        <select aria-label={`Route for ${row.name}`} value={routeId} className={cn(fieldStyles, 'h-9')}
          onChange={(e) => {
            setError(null)
            setRouteId(e.target.value)
            if (e.target.value === '' && row.stopId) off.mutate()
          }}>
          <option value="">Not on the bus</option>
          {(routes.data ?? []).map((r) => <option key={r.id} value={r.id}>{r.name}</option>)}
        </select>
      </Td>
      <Td>
        <select aria-label={`Stop for ${row.name}`} disabled={!route} value={routeId === row.routeId ? row.stopId ?? '' : ''}
          className={cn(fieldStyles, 'h-9')}
          onChange={(e) => { setError(null); if (e.target.value) assign.mutate(e.target.value) }}>
          <option value="">{route ? 'Choose the stop' : '—'}</option>
          {(route?.stops ?? []).map((s) => <option key={s.id} value={s.id}>{s.position}. {s.name}</option>)}
        </select>
      </Td>
    </Tr>
  )
}
