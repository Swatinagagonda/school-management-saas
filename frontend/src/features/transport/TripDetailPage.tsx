import { useQuery } from '@tanstack/react-query'
import { ArrowLeft, CheckCircle2, Circle } from 'lucide-react'
import { useId, useMemo, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { fetchTripDetail } from '@/api/endpoints/transport'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { showDate } from '@/lib/dates'
import { LiveMap } from './LiveMap'

function clock(iso: string): string {
  return new Date(iso).toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit' })
}

/**
 * One trip (owner, 2026-12-24, step T5): the stops reached and when (against their planned times), the children
 * ticked and not, and, while its points are kept (30 days), its path with a slider to replay it.
 */
export function TripDetailPage() {
  const { id = '' } = useParams()
  const sliderId = useId()
  const trip = useQuery({ queryKey: ['transport', 'trip', id], queryFn: () => fetchTripDetail(id) })
  const path = useMemo<[number, number][]>(() => (trip.data?.path ?? []).map((p) => [Number(p.latitude), Number(p.longitude)]), [trip.data])
  const [step, setStep] = useState<number | null>(null)
  const pins = useMemo(() => [], [])

  if (trip.isPending) return <PageContainer><Skeleton className="h-96 w-full" /></PageContainer>
  if (trip.isError) return <PageContainer><ErrorState title="The trip could not be loaded" message="It may be older than 90 days." onRetry={() => void trip.refetch()} /></PageContainer>
  const d = trip.data
  const t = d.trip
  const at = path.length === 0 ? null : step == null ? path[path.length - 1]! : path[Math.min(step, path.length - 1)]!
  const atTime = d.path.length === 0 ? null : d.path[step == null ? d.path.length - 1 : Math.min(step, d.path.length - 1)]!.at
  const notTicked = d.children.filter((c) => !c.boardedAt && c.stopName)

  return (
    <PageContainer>
      <Link to="/transport/trips" className="mb-3 inline-flex items-center gap-1 text-sm font-medium text-brand-700 hover:underline">
        <ArrowLeft className="size-4" aria-hidden="true" /> Back to trips
      </Link>
      <PageHeader title={`Bus ${t.busNumber} · ${t.routeName}`}
        description={`${showDate(t.day)} · ${t.direction === 'MORNING' ? 'morning' : 'evening'} · ${t.driverName} · ${clock(t.startedAt)}–${t.endedAt ? clock(t.endedAt) : 'running'}${t.endReason === 'NO_SIGNAL' ? ' · ended by itself: no signal' : ''}`} />

      <div className="grid gap-4 lg:grid-cols-[minmax(0,1fr)_minmax(0,24rem)]">
        <Card>
          <CardHeader title="Replay" description={d.replayKept ? 'Drag the slider to move along the trip.' : 'The path is kept for 30 days; this trip is older.'} />
          <CardBody>
            {d.replayKept ? (
              <>
                <LiveMap pins={pins} path={path} at={at} />
                <label htmlFor={sliderId} className="mt-3 block text-sm text-ink-700">
                  {atTime ? `At ${clock(atTime)}` : ''}
                  <input id={sliderId} type="range" min={0} max={Math.max(0, path.length - 1)} value={step ?? path.length - 1}
                    onChange={(e) => setStep(Number(e.target.value))} className="mt-1 w-full" aria-label="Moment of the trip" />
                </label>
              </>
            ) : <p className="text-sm text-ink-600">No path to show.</p>}
          </CardBody>
        </Card>

        <div className="space-y-4">
          <Card>
            <CardHeader title="Stops" />
            <CardBody>
              <ol className="space-y-2" aria-label="Stops on this trip">
                {d.stops.map((s, i) => (
                  <li key={`${s.name}-${i}`} className="flex items-start gap-2 text-sm">
                    {s.reachedAt ? <CheckCircle2 className="mt-0.5 size-4 text-success-600" aria-label="Reached" /> : <Circle className="mt-0.5 size-4 text-ink-300" aria-label="Not reached" />}
                    <span>
                      <span className="font-medium text-ink-900">{s.name}</span>
                      <span className="block text-xs text-ink-500">
                        {s.planned ? `Planned ${s.planned.slice(0, 5)}` : 'No planned time'}{s.reachedAt ? ` · reached ${clock(s.reachedAt)}` : ''}
                      </span>
                    </span>
                  </li>
                ))}
              </ol>
            </CardBody>
          </Card>
          <Card>
            <CardHeader title={`Children (${t.boarded} of ${t.children} on board)`} />
            <CardBody>
              {notTicked.length > 0 && (
                <p className="mb-2 text-sm font-medium text-warning-700">Not ticked as boarded: {notTicked.map((c) => c.name).join(', ')}</p>
              )}
              <ul className="space-y-1 text-sm" aria-label="Children on this trip">
                {d.children.map((c) => (
                  <li key={c.name + (c.stopName ?? '')} className="flex justify-between gap-2">
                    <span className="text-ink-900">{c.name}<span className="block text-xs text-ink-500">{c.stopName ?? 'not on this route now'}</span></span>
                    <span className="text-right text-xs text-ink-600">
                      {c.boardedAt ? `Boarded ${clock(c.boardedAt)}` : 'Not boarded'}
                      {c.droppedAt ? <span className="block">Dropped {clock(c.droppedAt)}</span> : null}
                    </span>
                  </li>
                ))}
              </ul>
            </CardBody>
          </Card>
        </div>
      </div>
    </PageContainer>
  )
}
