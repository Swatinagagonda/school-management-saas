import { useQuery } from '@tanstack/react-query'
import { MapPinned, Plus } from 'lucide-react'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { fetchRoutes } from '@/api/endpoints/transport'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { Table, TBody, Td, Th, THead, Tr } from '@/components/ui/Table'
import { RouteDialog } from './RouteDialog'

/** Transport › Routes (owner, 2026-12-24, step T1): each route with its bus, times, stops and children. */
export function RoutesPage() {
  const navigate = useNavigate()
  const routes = useQuery({ queryKey: ['transport', 'routes'], queryFn: fetchRoutes })
  const [adding, setAdding] = useState(false)
  const rows = routes.data ?? []
  const open = (id: string) => navigate(`/transport/routes/${id}`)

  return (
    <PageContainer>
      <PageHeader title="Routes" description="Each route's bus, times and stops on the map."
        action={<Button leftIcon={<Plus className="size-4" aria-hidden="true" />} onClick={() => setAdding(true)}>Add route</Button>} />
      {routes.isPending ? <TableSkeleton />
        : routes.isError ? <ErrorState title="The routes could not be loaded" message="Check your connection and try again." onRetry={() => void routes.refetch()} />
          : rows.length === 0 ? (
            <EmptyState icon={<MapPinned className="size-6" aria-hidden="true" />} title="No routes yet" description="Add a route, then put its stops on the map." />
          ) : (
            <Card>
              <Table>
                <THead>
                  <Th>Route</Th>
                  <Th>Bus</Th>
                  <Th>Morning</Th>
                  <Th>Evening</Th>
                  <Th>Stops</Th>
                  <Th>Children</Th>
                </THead>
                <TBody>
                  {rows.map((r) => (
                    <Tr key={r.id} className="cursor-pointer" onClick={() => open(r.id)}>
                      <Td className="font-medium text-ink-900">
                        <a href={`/transport/routes/${r.id}`} onClick={(e) => { e.preventDefault(); open(r.id) }} className="hover:underline">{r.name}</a>
                        {!r.active && <span className="ml-2 rounded-full bg-ink-100 px-2 py-0.5 text-xs text-ink-600">Not running</span>}
                      </Td>
                      <Td>{r.busNumber ?? <span className="text-ink-500">Not set</span>}</Td>
                      <Td>{r.morningStart?.slice(0, 5) ?? '—'}</Td>
                      <Td>{r.eveningStart?.slice(0, 5) ?? '—'}</Td>
                      <Td>{r.stops.length}</Td>
                      <Td>{r.students}</Td>
                    </Tr>
                  ))}
                </TBody>
              </Table>
            </Card>
          )}
      {adding && <RouteDialog onClose={() => setAdding(false)} onSaved={(saved) => { setAdding(false); open(saved.id) }} />}
    </PageContainer>
  )
}
