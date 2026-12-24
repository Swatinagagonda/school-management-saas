import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Bus, CheckCircle2, MapPin, Navigation, Radio, TriangleAlert } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import {
  agreeToNotice, endTrip, fetchDriveHome, fetchTrip, sendPoints, startTrip, tickChild,
  type Direction, type Point, type Trip, type TripChild,
} from '@/api/endpoints/drive'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { errorText } from '@/features/students/useStudentPdfs'
import { cn } from '@/lib/cn'

/** How often the phone sends what it has (owner, 2026-12-24: every 10 seconds). */
export const SEND_EVERY_MS = 10_000
const KEEP_AT_MOST = 120

/**
 * The driver's own trip screen (owner, 2026-12-24, step T2), made for a phone on the dashboard: agree to the notice
 * once, start a morning or evening trip on your route, keep the screen on while the phone sends the bus's location
 * every 10 seconds, tick children on and off, end the trip.
 */
export function DrivePage() {
  const queryClient = useQueryClient()
  const home = useQuery({ queryKey: ['drive'], queryFn: fetchDriveHome })
  const [tripId, setTripId] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const agree = useMutation({
    mutationFn: agreeToNotice,
    onSuccess: (h) => queryClient.setQueryData(['drive'], h),
    onError: (err) => setError(errorText(err, 'Not saved. Try again.')),
  })
  const start = useMutation({
    mutationFn: ({ routeId, direction }: { routeId: string; direction: Direction }) => startTrip(routeId, direction),
    onSuccess: (t) => { queryClient.setQueryData(['drive', 'trip', t.tripId], t); setTripId(t.tripId) },
    onError: (err) => setError(errorText(err, 'The trip could not be started.')),
  })

  if (home.isPending) return <PageContainer><Skeleton className="h-64 w-full" /></PageContainer>
  if (home.isError) return <PageContainer><ErrorState title="Your trips could not be loaded" message="Check the phone's internet and try again." onRetry={() => void home.refetch()} /></PageContainer>
  const h = home.data
  const running = tripId ?? h.runningTripId ?? null
  if (running) {
    return <TripScreen tripId={running} onDone={() => { setTripId(null); void queryClient.invalidateQueries({ queryKey: ['drive'] }) }} />
  }
  const morning = new Date().getHours() < 12

  return (
    <PageContainer>
      <PageHeader title="My trips" description="Start a trip when the bus leaves. Keep this screen open until you end it." />
      {error && <div className="mb-4"><Alert tone="danger">{error}</Alert></div>}
      {!h.noticeAgreed ? (
        <Card>
          <CardBody>
            <h2 className="text-base font-semibold text-ink-900">Before your first trip</h2>
            <ul className="mt-2 list-disc space-y-1 pl-5 text-sm text-ink-700">
              {h.notice.map((p) => <li key={p}>{p}</li>)}
            </ul>
            <Button className="mt-4 w-full" size="lg" isLoading={agree.isPending} onClick={() => { setError(null); agree.mutate() }}>{h.agreement}</Button>
          </CardBody>
        </Card>
      ) : h.buses.length === 0 ? (
        <Alert tone="info">No bus is given to you yet. Ask the school office to set you as a bus's driver.</Alert>
      ) : (
        <div className="space-y-4">
          {h.buses.map((b) => (
            <Card key={b.busId}>
              <CardBody>
                <p className="flex items-center gap-2 text-base font-semibold text-ink-900"><Bus className="size-5" aria-hidden="true" /> Bus {b.busNumber}</p>
                {b.routes.length === 0 && <p className="mt-2 text-sm text-ink-600">This bus has no route yet.</p>}
                {b.routes.map((r) => (
                  <div key={r.routeId} className="mt-3 rounded-lg border border-ink-200 p-3">
                    <p className="font-medium text-ink-900">{r.name}</p>
                    <p className="text-sm text-ink-600">{r.stops} stops · {r.children} {r.children === 1 ? 'child' : 'children'}</p>
                    <div className="mt-3 grid grid-cols-2 gap-2">
                      <Button size="lg" variant={morning ? 'primary' : 'secondary'} isLoading={start.isPending}
                        onClick={() => { setError(null); start.mutate({ routeId: r.routeId, direction: 'MORNING' }) }}>
                        Start morning trip
                      </Button>
                      <Button size="lg" variant={morning ? 'secondary' : 'primary'} isLoading={start.isPending}
                        onClick={() => { setError(null); start.mutate({ routeId: r.routeId, direction: 'EVENING' }) }}>
                        Start evening trip
                      </Button>
                    </div>
                  </div>
                ))}
              </CardBody>
            </Card>
          ))}
        </div>
      )}
    </PageContainer>
  )
}

type Signal = 'waiting' | 'sending' | 'denied' | 'unavailable' | 'offline'

function TripScreen({ tripId, onDone }: { tripId: string; onDone: () => void }) {
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const trip = useQuery({ queryKey: ['drive', 'trip', tripId], queryFn: () => fetchTrip(tripId) })
  const [error, setError] = useState<string | null>(null)
  const [signal, setSignal] = useState<Signal>('waiting')
  const [sentAt, setSentAt] = useState<number | null>(null)
  const [screenOn, setScreenOn] = useState(false)
  const buffer = useRef<Point[]>([])
  const ended = Boolean(trip.data?.endedAt)
  const hasGps = typeof navigator !== 'undefined' && 'geolocation' in navigator

  // The location: watched while the trip runs, kept, and sent every 10 seconds.
  useEffect(() => {
    if (ended || !hasGps) return
    const watch = navigator.geolocation.watchPosition(
      (p) => {
        buffer.current.push({
          latitude: Math.round(p.coords.latitude * 1e6) / 1e6, longitude: Math.round(p.coords.longitude * 1e6) / 1e6,
          accuracy: Math.round(p.coords.accuracy), speed: p.coords.speed == null ? undefined : Math.round(p.coords.speed * 3.6),
          at: new Date(p.timestamp).toISOString(),
        })
        if (buffer.current.length > KEEP_AT_MOST) buffer.current = buffer.current.slice(-KEEP_AT_MOST)
      },
      (e) => setSignal(e.code === e.PERMISSION_DENIED ? 'denied' : 'unavailable'),
      { enableHighAccuracy: true, maximumAge: 5000, timeout: 30_000 },
    )
    const timer = window.setInterval(() => {
      if (buffer.current.length === 0) return
      const points = buffer.current
      buffer.current = []
      sendPoints(tripId, points).then(
        (t) => { queryClient.setQueryData(['drive', 'trip', tripId], t); setSignal('sending'); setSentAt(Date.now()) },
        () => { buffer.current = [...points, ...buffer.current].slice(-KEEP_AT_MOST); setSignal('offline') },
      )
    }, SEND_EVERY_MS)
    return () => {
      navigator.geolocation.clearWatch(watch)
      window.clearInterval(timer)
    }
  }, [tripId, ended, hasGps, queryClient])

  // Keep the screen awake while the trip runs (where the phone allows it).
  useEffect(() => {
    if (ended) return
    let lock: WakeLockSentinel | null = null
    const ask = () => {
      if (document.visibilityState !== 'visible' || !('wakeLock' in navigator)) return
      navigator.wakeLock.request('screen').then((l) => { lock = l; setScreenOn(true); l.addEventListener('release', () => setScreenOn(false)) }, () => setScreenOn(false))
    }
    ask()
    document.addEventListener('visibilitychange', ask)
    return () => {
      document.removeEventListener('visibilitychange', ask)
      void lock?.release()
    }
  }, [ended])

  const tick = useMutation({
    mutationFn: ({ child, change }: { child: TripChild; change: { boarded?: boolean; dropped?: boolean } }) => tickChild(tripId, child.studentId, change),
    onSuccess: (t) => queryClient.setQueryData(['drive', 'trip', tripId], t),
    onError: (err) => setError(errorText(err, 'Not saved. Try again.')),
  })
  const end = useMutation({
    mutationFn: () => endTrip(tripId),
    onSuccess: (t) => queryClient.setQueryData(['drive', 'trip', tripId], t),
    onError: (err) => setError(errorText(err, 'The trip could not be ended. Try again.')),
  })

  if (trip.isPending) return <PageContainer><Skeleton className="h-64 w-full" /></PageContainer>
  if (trip.isError) return <PageContainer><ErrorState title="The trip could not be loaded" message="Check the phone's internet." onRetry={() => void trip.refetch()} /></PageContainer>
  const t: Trip = trip.data
  const morning = t.direction === 'MORNING'
  const next = t.stops.find((s) => s.stopId === t.nextStopId)

  if (t.endedAt) {
    return (
      <PageContainer>
        <Card>
          <CardBody className="flex flex-col items-center py-8 text-center">
            <CheckCircle2 className="size-12 text-success-600" aria-hidden="true" />
            <h1 className="mt-3 text-lg font-semibold text-ink-900">Trip ended</h1>
            <p className="mt-1 text-sm text-ink-600">
              Bus {t.busNumber} · {t.routeName} · {morning ? 'morning' : 'evening'}
              {t.endReason === 'NO_SIGNAL' ? ' · ended by itself after 3 hours with no location' : ''}
            </p>
            <Button className="mt-5" onClick={onDone}>Back to my trips</Button>
          </CardBody>
        </Card>
      </PageContainer>
    )
  }

  return (
    <PageContainer>
      <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
        <div>
          <p className="text-sm font-semibold text-ink-500">Bus {t.busNumber} · {t.routeName}</p>
          <h1 className="flex items-center gap-2 text-xl font-semibold text-ink-900">
            <Radio className="size-5 text-success-600" aria-hidden="true" /> {morning ? 'Morning' : 'Evening'} trip running
          </h1>
        </div>
        <Button variant="danger" size="lg" isLoading={end.isPending}
          onClick={async () => {
            setError(null)
            if (await confirm({
              title: 'End this trip?',
              description: 'The phone stops sending the bus\'s location.',
              confirmLabel: 'End trip',
              tone: 'danger',
            })) end.mutate()
          }}>End trip</Button>
      </div>
      {error && <div className="mb-3"><Alert tone="danger">{error}</Alert></div>}
      <SignalLine signal={hasGps ? signal : 'unavailable'} sentAt={sentAt} screenOn={screenOn} />

      {next && (
        <Card className="mb-3">
          <CardBody className="flex items-center gap-3">
            <Navigation className="size-6 text-brand-600" aria-hidden="true" />
            <div>
              <p className="text-xs text-ink-500">Next stop</p>
              <p className="text-lg font-semibold text-ink-900">{next.name}{next.time ? ` · ${next.time.slice(0, 5)}` : ''}</p>
            </div>
          </CardBody>
        </Card>
      )}

      <ol className="space-y-3" aria-label="Stops">
        {t.stops.map((s, i) => (
          <li key={s.stopId}>
            <Card className={cn(s.stopId === t.nextStopId && 'ring-2 ring-brand-500')}>
              <CardBody>
                <p className="flex items-center gap-2 font-medium text-ink-900">
                  {s.reached ? <CheckCircle2 className="size-5 text-success-600" aria-label="Reached" /> : <MapPin className="size-5 text-ink-400" aria-hidden="true" />}
                  {i + 1}. {s.name}{s.time ? <span className="text-sm font-normal text-ink-500">· {s.time.slice(0, 5)}</span> : null}
                </p>
                {s.children.length === 0 ? <p className="mt-1 pl-7 text-sm text-ink-500">No children at this stop.</p> : (
                  <ul className="mt-2 space-y-2 pl-7">
                    {s.children.map((c) => (
                      <li key={c.studentId} className="flex flex-wrap items-center justify-between gap-2">
                        <span className="text-sm text-ink-900">{c.name}</span>
                        <span className="flex gap-2">
                          <TickButton on={Boolean(c.boardedAt)} label={morning ? 'Boarded' : 'Boarded at school'} name={c.name}
                            onClick={() => tick.mutate({ child: c, change: { boarded: !c.boardedAt } })} />
                          <TickButton on={Boolean(c.droppedAt)} label={morning ? 'Dropped at school' : 'Dropped'} name={c.name}
                            onClick={() => tick.mutate({ child: c, change: { dropped: !c.droppedAt } })} />
                        </span>
                      </li>
                    ))}
                  </ul>
                )}
              </CardBody>
            </Card>
          </li>
        ))}
      </ol>
    </PageContainer>
  )
}

function TickButton({ on, label, name, onClick }: { on: boolean; label: string; name: string; onClick: () => void }) {
  return (
    <button type="button" aria-pressed={on} aria-label={`${label}: ${name}`} onClick={onClick}
      className={cn('min-h-11 rounded-lg border px-3 text-sm font-medium',
        on ? 'border-success-600 bg-success-600 text-white' : 'border-ink-300 bg-white text-ink-800 hover:bg-ink-50')}>
      {on ? `✓ ${label}` : label}
    </button>
  )
}

function SignalLine({ signal, sentAt, screenOn }: { signal: Signal; sentAt: number | null; screenOn: boolean }) {
  if (signal === 'denied') {
    return <div className="mb-3"><Alert tone="danger">The phone is not sharing its location. Allow location for this site in the browser's settings, then reload.</Alert></div>
  }
  if (signal === 'unavailable') {
    return <div className="mb-3"><Alert tone="warning">The phone's location is not available. Switch on location (GPS) and keep the phone where it can see the sky.</Alert></div>
  }
  return (
    <p className={cn('mb-3 flex flex-wrap items-center gap-x-4 gap-y-1 text-sm', signal === 'offline' ? 'text-warning-700' : 'text-ink-600')} role="status">
      <span className="flex items-center gap-1">
        {signal === 'offline' ? <TriangleAlert className="size-4" aria-hidden="true" /> : <Radio className="size-4" aria-hidden="true" />}
        {signal === 'waiting' ? 'Finding the bus\'s location…'
          : signal === 'offline' ? 'No internet: the locations are kept and sent when it is back.'
            : `Location sent${sentAt ? ` at ${new Date(sentAt).toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit', second: '2-digit' })}` : ''}`}
      </span>
      <span>{screenOn ? 'The screen stays on.' : 'Keep this screen on and the phone charging.'}</span>
    </p>
  )
}
