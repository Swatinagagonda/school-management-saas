import { useQuery } from '@tanstack/react-query'
import { History } from 'lucide-react'
import { useId, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { fetchBuses, fetchRoutes, fetchTrips } from '@/api/endpoints/transport'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Card } from '@/components/ui/Card'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { Table, TBody, Td, Th, THead, Tr } from '@/components/ui/Table'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { showDate } from '@/lib/dates'
import { cn } from '@/lib/cn'

function clock(iso: string): string {
  return new Date(iso).toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit' })
}

/** Transport › Trips (owner, 2026-12-24, step T5): the last 90 days of trips, by day, bus or route; open one for its detail. */
export function TripsPage() {
  const navigate = useNavigate()
  const ids = { from: useId(), to: useId(), bus: useId(), route: useId() }
  const [f, setF] = useState({ from: '', to: '', busId: '', routeId: '' })
  const set = (key: keyof typeof f) => (e: { target: { value: string } }) => setF((x) => ({ ...x, [key]: e.target.value }))
  const buses = useQuery({ queryKey: ['transport', 'buses'], queryFn: fetchBuses })
  const routes = useQuery({ queryKey: ['transport', 'routes'], queryFn: fetchRoutes })
  const trips = useQuery({ queryKey: ['transport', 'trips', f], queryFn: () => fetchTrips(f) })
  const rows = trips.data ?? []
  const open = (id: string) => navigate(`/transport/trips/${id}`)

  return (
    <PageContainer>
      <PageHeader title="Trips" description="The last 90 days. Open a trip for its stops, children and replay." />
      <div className="mb-4 flex flex-wrap items-end gap-3">
        <label htmlFor={ids.from} className="text-sm font-medium text-ink-800">From
          <input id={ids.from} type="date" value={f.from} onChange={set('from')} className={cn(fieldStyles, 'mt-1')} />
        </label>
        <label htmlFor={ids.to} className="text-sm font-medium text-ink-800">To
          <input id={ids.to} type="date" value={f.to} onChange={set('to')} className={cn(fieldStyles, 'mt-1')} />
        </label>
        <label htmlFor={ids.bus} className="text-sm font-medium text-ink-800">Bus
          <select id={ids.bus} value={f.busId} onChange={set('busId')} className={cn(fieldStyles, 'mt-1')}>
            <option value="">All buses</option>
            {(buses.data ?? []).map((b) => <option key={b.id} value={b.id}>{b.busNumber}</option>)}
          </select>
        </label>
        <label htmlFor={ids.route} className="text-sm font-medium text-ink-800">Route
          <select id={ids.route} value={f.routeId} onChange={set('routeId')} className={cn(fieldStyles, 'mt-1')}>
            <option value="">All routes</option>
            {(routes.data ?? []).map((r) => <option key={r.id} value={r.id}>{r.name}</option>)}
          </select>
        </label>
      </div>
      {trips.isPending ? <TableSkeleton />
        : trips.isError ? <ErrorState title="The trips could not be loaded" message="Check your connection and try again." onRetry={() => void trips.refetch()} />
          : rows.length === 0 ? <EmptyState icon={<History className="size-6" aria-hidden="true" />} title="No trips" description="No trip matches these choices." />
            : (
              <Card>
                <Table>
                  <THead>
                    <Th>Day</Th>
                    <Th>Bus</Th>
                    <Th>Route</Th>
                    <Th>Trip</Th>
                    <Th>Driver</Th>
                    <Th>On board</Th>
                  </THead>
                  <TBody>
                    {rows.map((t) => (
                      <Tr key={t.tripId} className="cursor-pointer" onClick={() => open(t.tripId)}>
                        <Td className="whitespace-nowrap">
                          <a href={`/transport/trips/${t.tripId}`} onClick={(e) => { e.preventDefault(); open(t.tripId) }} className="font-medium text-ink-900 hover:underline">
                            {showDate(t.day)}
                          </a>
                        </Td>
                        <Td>{t.busNumber}</Td>
                        <Td>{t.routeName}</Td>
                        <Td className="whitespace-nowrap">
                          {t.direction === 'MORNING' ? 'Morning' : 'Evening'} · {clock(t.startedAt)}–{t.endedAt ? clock(t.endedAt) : 'running'}
                          {t.endReason === 'NO_SIGNAL' && <span className="block text-xs text-warning-700">Ended by itself: no signal</span>}
                        </Td>
                        <Td>{t.driverName}</Td>
                        <Td>{t.boarded} of {t.children}</Td>
                      </Tr>
                    ))}
                  </TBody>
                </Table>
              </Card>
            )}
    </PageContainer>
  )
}
