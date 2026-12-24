import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Bus as BusIcon, Pencil, Plus, Trash2 } from 'lucide-react'
import { useId, useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchCampuses } from '@/api/endpoints/schoolAdmin'
import { fetchStaff } from '@/api/endpoints/staff'
import { addBus, deleteBus, fetchBuses, updateBus, type Bus } from '@/api/endpoints/transport'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { Modal } from '@/components/ui/Modal'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { Table, TBody, Td, Th, THead, Tr } from '@/components/ui/Table'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { Required, RequiredNote } from '@/components/ui/Required'
import { errorText } from '@/features/students/useStudentPdfs'
import { cn } from '@/lib/cn'

const CONFLICT = 'Someone else changed this bus. Close this and open it again.'

function problem(err: unknown, fallback: string): string {
  return err instanceof ApiError && err.status === 409 ? CONFLICT : errorText(err, fallback)
}

/** Transport › Buses (owner, 2026-12-24, step T1): the school's buses, their drivers and attendants. */
export function BusesPage() {
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const buses = useQuery({ queryKey: ['transport', 'buses'], queryFn: fetchBuses })
  const [editing, setEditing] = useState<Bus | 'new' | null>(null)
  const [error, setError] = useState<string | null>(null)
  const remove = useMutation({
    mutationFn: (b: Bus) => deleteBus(b.id, b.version),
    onSuccess: () => { void queryClient.invalidateQueries({ queryKey: ['transport'] }) },
    onError: (err) => setError(problem(err, 'The bus could not be removed.')),
  })
  const rows = buses.data ?? []

  return (
    <PageContainer>
      <PageHeader title="Buses" description="The school's buses, with their drivers and attendants."
        action={<Button leftIcon={<Plus className="size-4" aria-hidden="true" />} onClick={() => { setError(null); setEditing('new') }}>Add bus</Button>} />
      {error && <div className="mb-4"><Alert tone="danger">{error}</Alert></div>}
      {buses.isPending ? <TableSkeleton />
        : buses.isError ? <ErrorState title="The buses could not be loaded" message="Check your connection and try again." onRetry={() => void buses.refetch()} />
          : rows.length === 0 ? (
            <EmptyState icon={<BusIcon className="size-6" aria-hidden="true" />} title="No buses yet" description="Add the school's first bus with Add bus." />
          ) : (
            <Card>
              <Table>
                <THead>
                  <Th>Bus</Th>
                  <Th>Seats</Th>
                  <Th>Driver</Th>
                  <Th>Attendant</Th>
                  <Th>Routes</Th>
                  <Th className="w-40"><span className="sr-only">Actions</span></Th>
                </THead>
                <TBody>
                  {rows.map((b) => (
                    <Tr key={b.id}>
                      <Td className="whitespace-nowrap font-medium text-ink-900">
                        {b.busNumber}
                        {!b.active && <span className="ml-2 rounded-full bg-ink-100 px-2 py-0.5 text-xs text-ink-600">Not in use</span>}
                      </Td>
                      <Td>{b.seats}</Td>
                      <Td>{b.driverName ? <>{b.driverName}<span className="block text-xs text-ink-500">{b.driverPhone}</span></> : <span className="text-ink-500">Not set</span>}</Td>
                      <Td>{b.attendantName ? <>{b.attendantName}<span className="block text-xs text-ink-500">{b.attendantPhone}</span></> : <span className="text-ink-500">None</span>}</Td>
                      <Td>{b.routes}</Td>
                      <Td>
                        <div className="flex justify-end gap-1">
                          <Button size="sm" variant="ghost" aria-label={`Change bus ${b.busNumber}`} leftIcon={<Pencil className="size-4" aria-hidden="true" />}
                            onClick={() => { setError(null); setEditing(b) }}>Change</Button>
                          <Button size="sm" variant="dangerGhost" aria-label={`Remove bus ${b.busNumber}`} leftIcon={<Trash2 className="size-4" aria-hidden="true" />}
                            onClick={async () => {
                              setError(null)
                              if (await confirm({
                                title: `Remove bus ${b.busNumber}?`,
                                description: 'It is taken off the list. A bus that runs a route cannot be removed; mark it not in use instead.',
                                confirmLabel: 'Remove bus',
                                tone: 'danger',
                              })) remove.mutate(b)
                            }}>Remove</Button>
                        </div>
                      </Td>
                    </Tr>
                  ))}
                </TBody>
              </Table>
            </Card>
          )}
      {editing && <BusDialog editing={editing === 'new' ? undefined : editing} onClose={() => setEditing(null)} />}
    </PageContainer>
  )
}

function BusDialog({ editing, onClose }: { editing?: Bus; onClose: () => void }) {
  const queryClient = useQueryClient()
  const ids = { number: useId(), seats: useId(), driver: useId(), name: useId(), phone: useId(), active: useId(), campus: useId() }
  const [form, setForm] = useState({
    busNumber: editing?.busNumber ?? '',
    seats: editing ? String(editing.seats) : '',
    driverId: editing?.driverId ?? '',
    attendantName: editing?.attendantName ?? '',
    attendantPhone: editing?.attendantPhone ?? '',
    campusId: editing?.campusId ?? '',
  })
  const [active, setActive] = useState(editing?.active ?? true)
  const [error, setError] = useState<string | null>(null)
  const set = (key: keyof typeof form) => (e: { target: { value: string } }) => setForm((f) => ({ ...f, [key]: e.target.value }))
  const staff = useQuery({ queryKey: ['transport', 'drivers'], queryFn: () => fetchStaff({ status: 'ACTIVE', size: 200 }) })
  const campuses = useQuery({ queryKey: ['campuses'], queryFn: fetchCampuses })
  const seats = Number(form.seats)
  const seatsOk = /^\d{1,3}$/.test(form.seats.trim()) && seats >= 1 && seats <= 120
  const save = useMutation({
    mutationFn: () => {
      const body = {
        busNumber: form.busNumber.trim(), seats, driverId: form.driverId || undefined,
        attendantName: form.attendantName.trim() || undefined, attendantPhone: form.attendantPhone.trim() || undefined,
        active, campusId: form.campusId || undefined,
      }
      return editing ? updateBus(editing.id, { ...body, version: editing.version }) : addBus(body)
    },
    onSuccess: () => { void queryClient.invalidateQueries({ queryKey: ['transport'] }); onClose() },
    onError: (err) => setError(problem(err, 'The bus could not be saved.')),
  })
  return (
    <Modal open onClose={onClose} size="md" title={editing ? `Change bus ${editing.busNumber}` : 'Add a bus'}
      footer={(
        <>
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button disabled={!form.busNumber.trim() || !seatsOk} isLoading={save.isPending} onClick={() => { setError(null); save.mutate() }}>
            {editing ? 'Save changes' : 'Add bus'}
          </Button>
        </>
      )}>
      <div className="space-y-3">
        {error && <Alert tone="danger">{error}</Alert>}
        <RequiredNote />
        <div className="grid gap-3 sm:grid-cols-2">
          <label htmlFor={ids.number} className="text-sm font-medium text-ink-800">Bus number<Required />
            <input id={ids.number} aria-required="true" value={form.busNumber} maxLength={20} placeholder="KA 01 AB 1234" onChange={set('busNumber')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.seats} className="text-sm font-medium text-ink-800">Seats<Required />
            <input id={ids.seats} aria-required="true" inputMode="numeric" value={form.seats} maxLength={3} onChange={set('seats')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.driver} className="text-sm font-medium text-ink-800 sm:col-span-2">Driver
            <select id={ids.driver} value={form.driverId} onChange={set('driverId')} className={cn(fieldStyles, 'mt-1')}>
              <option value="">Not set</option>
              {(staff.data?.content ?? []).map((s) => <option key={s.id} value={s.id}>{s.fullName}{s.designation ? ` (${s.designation})` : ''}</option>)}
            </select>
          </label>
          <label htmlFor={ids.name} className="text-sm font-medium text-ink-800">Attendant (if any)
            <input id={ids.name} value={form.attendantName} maxLength={120} onChange={set('attendantName')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.phone} className="text-sm font-medium text-ink-800">Attendant's phone (if any)
            <input id={ids.phone} type="tel" inputMode="tel" value={form.attendantPhone} maxLength={30} onChange={set('attendantPhone')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          {(campuses.data ?? []).length > 1 && (
            <label htmlFor={ids.campus} className="text-sm font-medium text-ink-800">Campus
              <select id={ids.campus} value={form.campusId} onChange={set('campusId')} className={cn(fieldStyles, 'mt-1')}>
                <option value="">Whole school</option>
                {(campuses.data ?? []).map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
              </select>
            </label>
          )}
        </div>
        {form.seats.trim() !== '' && !seatsOk && <p className="text-xs text-danger-600">Seats must be a whole number from 1 to 120.</p>}
        <p className="text-xs text-ink-500">The driver is one of your staff; add them in Teachers &amp; staff first if they are not listed.</p>
        <label htmlFor={ids.active} className="flex items-center gap-2 text-sm text-ink-800">
          <input id={ids.active} type="checkbox" checked={active} onChange={(e) => setActive(e.target.checked)} className="size-4" />
          In use
        </label>
      </div>
    </Modal>
  )
}
