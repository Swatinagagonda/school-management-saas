import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowDown, ArrowLeft, ArrowUp, LocateFixed, Pencil, Trash2, X } from 'lucide-react'
import { useMemo, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { deleteRoute, fetchRoute, saveStops, type TransportRoute } from '@/api/endpoints/transport'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { errorText } from '@/features/students/useStudentPdfs'
import { cn } from '@/lib/cn'
import { RouteDialog } from './RouteDialog'
import { StopsMap } from './StopsMap'

interface Draft {
  key: string
  id?: string
  name: string
  latitude: number
  longitude: number
  morningTime: string
  eveningTime: string
  students: number
}

const CONFLICT = 'Someone else changed this route. Reload to see their changes.'

function problem(err: unknown, fallback: string): string {
  return err instanceof ApiError && err.status === 409 ? CONFLICT : errorText(err, fallback)
}

function drafts(route: TransportRoute): Draft[] {
  return route.stops.map((s) => ({
    key: s.id, id: s.id, name: s.name, latitude: Number(s.latitude), longitude: Number(s.longitude),
    morningTime: s.morningTime?.slice(0, 5) ?? '', eveningTime: s.eveningTime?.slice(0, 5) ?? '', students: s.students,
  }))
}

/**
 * One route (owner, 2026-12-24, step T1): its stops on the map. Click the map to add a stop, drag a pin to move it,
 * name each stop and give its times, put them in order, then Save stops. A stop children use cannot be removed until
 * they are moved. Only stop names are ever shown to families, never a home address.
 */
export function RouteEditorPage() {
  const { id = '' } = useParams()
  const route = useQuery({ queryKey: ['transport', 'route', id], queryFn: () => fetchRoute(id) })
  if (route.isPending) return <PageContainer><Skeleton className="h-96 w-full" /></PageContainer>
  if (route.isError) {
    return <PageContainer><ErrorState title="The route could not be loaded" message="It may have been removed." onRetry={() => void route.refetch()} /></PageContainer>
  }
  return <Editor key={route.data.id} r={route.data} />
}

function Editor({ r }: { r: TransportRoute }) {
  const id = r.id
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const [stops, setStops] = useState<Draft[]>(() => drafts(r))
  const [dirty, setDirty] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [saved, setSaved] = useState(false)
  const [editing, setEditing] = useState(false)
  const [focus, setFocus] = useState<{ latitude: number; longitude: number; at: number } | null>(null)

  const change = (next: Draft[]) => { setStops(next); setDirty(true); setSaved(false) }
  const save = useMutation({
    mutationFn: () => saveStops(id, stops.map((s) => ({
      id: s.id, name: s.name.trim(), latitude: s.latitude, longitude: s.longitude,
      morningTime: s.morningTime || undefined, eveningTime: s.eveningTime || undefined,
    })), r.version),
    onSuccess: (fresh) => {
      queryClient.setQueryData(['transport', 'route', id], fresh)
      void queryClient.invalidateQueries({ queryKey: ['transport', 'routes'] })
      setStops(drafts(fresh))
      setDirty(false)
      setSaved(true)
    },
    onError: (err) => setError(problem(err, 'The stops could not be saved.')),
  })
  const remove = useMutation({
    mutationFn: () => deleteRoute(id, r.version),
    onSuccess: () => { void queryClient.invalidateQueries({ queryKey: ['transport'] }); navigate('/transport/routes') },
    onError: (err) => setError(problem(err, 'The route could not be removed.')),
  })
  const mapStops = useMemo(() => stops.map((s) => ({ key: s.key, name: s.name, latitude: s.latitude, longitude: s.longitude })), [stops])
  const names = stops.map((s) => s.name.trim().toLowerCase())
  const nameProblem = names.some((n) => n === '') ? 'Give every stop a name.'
    : names.some((n, i) => names.indexOf(n) !== i) ? 'Two stops have the same name; give each its own.' : null

  return (
    <PageContainer>
      <Link to="/transport/routes" className="mb-3 inline-flex items-center gap-1 text-sm font-medium text-brand-700 hover:underline">
        <ArrowLeft className="size-4" aria-hidden="true" /> Back to routes
      </Link>
      <PageHeader title={r.name}
        description={[r.busNumber ? `Bus ${r.busNumber}` : 'No bus yet', r.morningStart ? `morning ${r.morningStart.slice(0, 5)}` : null,
          r.eveningStart ? `evening ${r.eveningStart.slice(0, 5)}` : null, `${r.students} ${r.students === 1 ? 'child' : 'children'}`]
          .filter(Boolean).join(' · ')}
        action={(
          <div className="flex flex-wrap gap-2">
            <Button variant="secondary" leftIcon={<Pencil className="size-4" aria-hidden="true" />} onClick={() => setEditing(true)}>Change details</Button>
            <Button variant="dangerGhost" leftIcon={<Trash2 className="size-4" aria-hidden="true" />} isLoading={remove.isPending}
              onClick={async () => {
                setError(null)
                if (await confirm({
                  title: `Remove ${r.name}?`,
                  description: 'The route and its stops are removed. A route children use cannot be removed until they are moved.',
                  confirmLabel: 'Remove route',
                  tone: 'danger',
                })) remove.mutate()
              }}>Remove</Button>
          </div>
        )} />
      {error && <div className="mb-4"><Alert tone="danger">{error}</Alert></div>}
      {saved && <div className="mb-4"><Alert tone="success">The stops are saved.</Alert></div>}

      <div className="grid gap-4 lg:grid-cols-[minmax(0,1fr)_minmax(0,24rem)]">
        <Card>
          <CardHeader title="Map" description="Click the map to add a stop. Drag a pin to move it."
            action={(
              <Button size="sm" variant="secondary" leftIcon={<LocateFixed className="size-4" aria-hidden="true" />}
                onClick={() => navigator.geolocation?.getCurrentPosition(
                  (p) => setFocus({ latitude: p.coords.latitude, longitude: p.coords.longitude, at: Date.now() }),
                  () => setError('Your location could not be found. Zoom in on the map instead.'),
                )}>
                Use my location
              </Button>
            )} />
          <CardBody>
            <StopsMap stops={mapStops} focus={focus}
              onAdd={(latitude, longitude) => change([...stops, {
                key: `new-${Date.now()}`, name: `Stop ${stops.length + 1}`, latitude, longitude, morningTime: '', eveningTime: '', students: 0,
              }])}
              onMove={(i, latitude, longitude) => change(stops.map((s, j) => (j === i ? { ...s, latitude, longitude } : s)))} />
            <p className="mt-2 text-xs text-ink-500">Families will see stop names only, never a child's home address.</p>
          </CardBody>
        </Card>

        <Card>
          <CardHeader title={`Stops (${stops.length})`} description="In the order the bus reaches them in the morning." />
          <CardBody>
            {stops.length === 0 ? (
              <p className="text-sm text-ink-600">No stops yet. Click the map where the bus stops.</p>
            ) : (
              <ol className="space-y-3" aria-label="Stops">
                {stops.map((s, i) => (
                  <li key={s.key} className="rounded-lg border border-ink-200 p-2">
                    <div className="flex items-center gap-2">
                      <span className="flex size-6 shrink-0 items-center justify-center rounded-full bg-brand-600 text-xs font-semibold text-white">{i + 1}</span>
                      <label className="min-w-0 flex-1">
                        <span className="sr-only">Name of stop {i + 1}</span>
                        <input value={s.name} maxLength={80} onChange={(e) => change(stops.map((x, j) => (j === i ? { ...x, name: e.target.value } : x)))}
                          className={cn(fieldStyles, 'h-9')} />
                      </label>
                      <Button size="sm" variant="ghost" aria-label={`Move stop ${i + 1} up`} disabled={i === 0}
                        onClick={() => change(swap(stops, i, i - 1))}><ArrowUp className="size-4" aria-hidden="true" /></Button>
                      <Button size="sm" variant="ghost" aria-label={`Move stop ${i + 1} down`} disabled={i === stops.length - 1}
                        onClick={() => change(swap(stops, i, i + 1))}><ArrowDown className="size-4" aria-hidden="true" /></Button>
                      <Button size="sm" variant="dangerGhost" aria-label={`Remove stop ${i + 1}`} disabled={s.students > 0}
                        title={s.students > 0 ? 'Move the children on this stop first' : undefined}
                        onClick={() => change(stops.filter((_, j) => j !== i))}><X className="size-4" aria-hidden="true" /></Button>
                    </div>
                    <div className="mt-2 grid grid-cols-2 gap-2 pl-8">
                      <label className="text-xs text-ink-600">Morning
                        <input type="time" value={s.morningTime} aria-label={`Morning time at stop ${i + 1}`}
                          onChange={(e) => change(stops.map((x, j) => (j === i ? { ...x, morningTime: e.target.value } : x)))}
                          className={cn(fieldStyles, 'mt-0.5 h-9')} />
                      </label>
                      <label className="text-xs text-ink-600">Evening
                        <input type="time" value={s.eveningTime} aria-label={`Evening time at stop ${i + 1}`}
                          onChange={(e) => change(stops.map((x, j) => (j === i ? { ...x, eveningTime: e.target.value } : x)))}
                          className={cn(fieldStyles, 'mt-0.5 h-9')} />
                      </label>
                    </div>
                    {s.students > 0 && <p className="mt-1 pl-8 text-xs text-ink-500">{s.students} {s.students === 1 ? 'child uses' : 'children use'} this stop.</p>}
                  </li>
                ))}
              </ol>
            )}
            {nameProblem && dirty && <p className="mt-3 text-xs text-danger-600">{nameProblem}</p>}
            <div className="mt-4 flex flex-wrap gap-2">
              <Button disabled={!dirty || Boolean(nameProblem)} isLoading={save.isPending} onClick={() => { setError(null); save.mutate() }}>Save stops</Button>
              {dirty && <Button variant="secondary" onClick={() => { setStops(drafts(r)); setDirty(false) }}>Undo changes</Button>}
            </div>
          </CardBody>
        </Card>
      </div>
      {editing && <RouteDialog editing={r} onClose={() => setEditing(false)}
        onSaved={(fresh) => { setEditing(false); queryClient.setQueryData(['transport', 'route', id], fresh) }} />}
    </PageContainer>
  )
}

function swap<T>(list: T[], a: number, b: number): T[] {
  const next = [...list]
  ;[next[a], next[b]] = [next[b]!, next[a]!]
  return next
}
