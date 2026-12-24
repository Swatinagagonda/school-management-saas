import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useId, useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchCampuses } from '@/api/endpoints/schoolAdmin'
import { addRoute, fetchBuses, updateRoute, type TransportRoute } from '@/api/endpoints/transport'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { Required, RequiredNote } from '@/components/ui/Required'
import { errorText } from '@/features/students/useStudentPdfs'
import { cn } from '@/lib/cn'

/** Add a route, or change its name, bus and start times (owner, 2026-12-24, step T1). */
export function RouteDialog({ editing, onClose, onSaved }: {
  editing?: TransportRoute
  onClose: () => void
  onSaved: (route: TransportRoute) => void
}) {
  const queryClient = useQueryClient()
  const ids = { name: useId(), bus: useId(), morning: useId(), evening: useId(), active: useId(), campus: useId() }
  const [form, setForm] = useState({
    name: editing?.name ?? '',
    busId: editing?.busId ?? '',
    morningStart: editing?.morningStart?.slice(0, 5) ?? '',
    eveningStart: editing?.eveningStart?.slice(0, 5) ?? '',
    campusId: editing?.campusId ?? '',
  })
  const [active, setActive] = useState(editing?.active ?? true)
  const [error, setError] = useState<string | null>(null)
  const set = (key: keyof typeof form) => (e: { target: { value: string } }) => setForm((f) => ({ ...f, [key]: e.target.value }))
  const buses = useQuery({ queryKey: ['transport', 'buses'], queryFn: fetchBuses })
  const campuses = useQuery({ queryKey: ['campuses'], queryFn: fetchCampuses })
  const save = useMutation({
    mutationFn: () => {
      const body = {
        name: form.name.trim(), busId: form.busId || undefined, morningStart: form.morningStart || undefined,
        eveningStart: form.eveningStart || undefined, active, campusId: form.campusId || undefined,
      }
      return editing ? updateRoute(editing.id, { ...body, version: editing.version }) : addRoute(body)
    },
    onSuccess: (saved) => { void queryClient.invalidateQueries({ queryKey: ['transport'] }); onSaved(saved) },
    onError: (err) => setError(err instanceof ApiError && err.status === 409
      ? 'Someone else changed this route. Close this and open it again.'
      : errorText(err, 'The route could not be saved.')),
  })
  return (
    <Modal open onClose={onClose} size="md" title={editing ? `Change ${editing.name}` : 'Add a route'}
      footer={(
        <>
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button disabled={!form.name.trim()} isLoading={save.isPending} onClick={() => { setError(null); save.mutate() }}>
            {editing ? 'Save changes' : 'Add route'}
          </Button>
        </>
      )}>
      <div className="space-y-3">
        {error && <Alert tone="danger">{error}</Alert>}
        <RequiredNote />
        <div className="grid gap-3 sm:grid-cols-2">
          <label htmlFor={ids.name} className="text-sm font-medium text-ink-800">Route name<Required />
            <input id={ids.name} aria-required="true" value={form.name} maxLength={80} placeholder="North route" onChange={set('name')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.bus} className="text-sm font-medium text-ink-800">Bus
            <select id={ids.bus} value={form.busId} onChange={set('busId')} className={cn(fieldStyles, 'mt-1')}>
              <option value="">Not set</option>
              {(buses.data ?? []).map((b) => <option key={b.id} value={b.id}>{b.busNumber}</option>)}
            </select>
          </label>
          <label htmlFor={ids.morning} className="text-sm font-medium text-ink-800">Morning start
            <input id={ids.morning} type="time" value={form.morningStart} onChange={set('morningStart')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.evening} className="text-sm font-medium text-ink-800">Evening start (from school)
            <input id={ids.evening} type="time" value={form.eveningStart} onChange={set('eveningStart')} className={cn(fieldStyles, 'mt-1')} />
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
        <label htmlFor={ids.active} className="flex items-center gap-2 text-sm text-ink-800">
          <input id={ids.active} type="checkbox" checked={active} onChange={(e) => setActive(e.target.checked)} className="size-4" />
          Running
        </label>
      </div>
    </Modal>
  )
}
