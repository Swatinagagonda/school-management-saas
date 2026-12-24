import { useQuery } from '@tanstack/react-query'
import { Bus, Check, Clock } from 'lucide-react'
import { useMemo } from 'react'
import { useParams } from 'react-router-dom'
import { fetchChildBus, type BusStep, type LiveTrip } from '@/api/endpoints/childBus'
import { Card, CardBody } from '@/components/ui/Card'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { BusMap } from '@/features/transport/BusMap'
import { cn } from '@/lib/cn'

/** While a trip runs, the page asks again every 10 seconds; otherwise every minute, to notice a trip starting. */
export const REFRESH_RUNNING_MS = 10_000
const REFRESH_IDLE_MS = 60_000

const MORNING_STEPS: { step: BusStep; label: string }[] = [
  { step: 'STARTED', label: 'Trip started' },
  { step: 'ON_THE_WAY', label: 'On the way' },
  { step: 'TWO_STOPS_AWAY', label: '2 stops away' },
  { step: 'ARRIVING', label: 'Arriving' },
  { step: 'AT_STOP', label: 'At your stop' },
  { step: 'REACHED_SCHOOL', label: 'Reached school' },
]
const EVENING_STEPS: { step: BusStep; label: string }[] = [
  { step: 'STARTED', label: 'Left school' },
  { step: 'ON_THE_WAY', label: 'On the way' },
  { step: 'TWO_STOPS_AWAY', label: '2 stops away' },
  { step: 'ARRIVING', label: 'Arriving' },
  { step: 'AT_STOP', label: 'At your stop' },
  { step: 'TRIP_ENDED', label: 'Trip ended' },
]

function clock(iso: string): string {
  return new Date(iso).toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit' })
}

/**
 * A parent's live view of their own child's bus (owner, 2026-12-24, step T3): while a trip runs, the bus on the map,
 * the time until it reaches the child's stop and the steps along the way; the child's own boarding. Parents only;
 * never another child, never an address.
 */
export function ChildBusPage() {
  const { childId = '' } = useParams()
  const bus = useQuery({
    queryKey: ['portal', 'bus', childId],
    queryFn: () => fetchChildBus(childId),
    refetchInterval: (q) => (q.state.data?.trip && !q.state.data.trip.endedAt ? REFRESH_RUNNING_MS : REFRESH_IDLE_MS),
  })
  const stops = useMemo(() => (bus.data?.stops ?? []).map((s) => ({
    name: s.name, latitude: Number(s.latitude), longitude: Number(s.longitude), mine: s.mine,
  })), [bus.data?.stops])
  const trip = bus.data?.trip ?? null
  const busPlace = useMemo(() => (trip && trip.busLatitude != null && trip.busLongitude != null && !trip.endedAt
    ? { latitude: Number(trip.busLatitude), longitude: Number(trip.busLongitude) } : null), [trip])

  if (bus.isPending) return <Skeleton className="h-80 w-full" />
  if (bus.isError) return <ErrorState title="The bus could not be loaded" message="Check your internet and try again." onRetry={() => void bus.refetch()} />
  const b = bus.data
  if (!b.onBus) {
    return (
      <Card>
        <CardBody className="flex items-center gap-3">
          <Bus className="size-6 text-ink-400" aria-hidden="true" />
          <p className="text-sm text-ink-700">{b.childName} does not use the school bus. If that is wrong, please tell the school office.</p>
        </CardBody>
      </Card>
    )
  }

  return (
    <div className="space-y-4">
      <Card>
        <CardBody>
          <p className="text-sm text-ink-500">Bus {b.busNumber ?? '—'} · {b.routeName}</p>
          <h1 className="text-lg font-semibold text-ink-900">{b.childName}'s stop: {b.stopName}</h1>
          {trip ? <TripLine trip={trip} /> : (
            <p className="mt-2 flex items-center gap-2 text-sm text-ink-700">
              <Clock className="size-4 text-ink-400" aria-hidden="true" />
              No trip running now.
              {b.stopMorningTime ? ` The morning bus usually reaches ${b.stopName} at ${b.stopMorningTime.slice(0, 5)}.`
                : b.morningStart ? ` The morning bus usually leaves at ${b.morningStart.slice(0, 5)}.` : ''}
            </p>
          )}
        </CardBody>
      </Card>
      {trip && <Steps trip={trip} />}
      <BusMap stops={stops} bus={busPlace} />
      <p className="text-xs text-ink-500">The bus's place shows only while a trip is running. It refreshes every 10 seconds.</p>
    </div>
  )
}

function TripLine({ trip }: { trip: LiveTrip }) {
  const own = [
    trip.boardedAt ? `Boarded at ${clock(trip.boardedAt)}` : null,
    trip.droppedAt ? `Dropped at ${clock(trip.droppedAt)}` : null,
  ].filter(Boolean).join(' · ')
  const main = trip.step === 'REACHED_SCHOOL' ? `The bus reached school at ${clock(trip.endedAt!)}.`
    : trip.step === 'TRIP_ENDED' ? `The trip ended at ${clock(trip.endedAt!)}.`
      : trip.step === 'AT_STOP' ? 'The bus is at your stop now.'
        : trip.step === 'PASSED' ? 'The bus has passed your stop.'
          : trip.step === 'STARTED' ? 'The trip has started. Waiting for the bus\'s first location.'
            : `About ${trip.minutesAway} min to your stop${trip.stopsAway ? ` · ${trip.stopsAway} ${trip.stopsAway === 1 ? 'stop' : 'stops'} away` : ''}.`
  return (
    <div className="mt-2" role="status">
      <p className="text-base font-semibold text-brand-700">{main}</p>
      {own && <p className="mt-1 text-sm text-success-700">{own}</p>}
      {trip.lastSeenAt && !trip.endedAt && <p className="mt-1 text-xs text-ink-500">Last seen at {clock(trip.lastSeenAt)}</p>}
    </div>
  )
}

function Steps({ trip }: { trip: LiveTrip }) {
  const steps = trip.direction === 'MORNING' ? MORNING_STEPS : EVENING_STEPS
  // "Passed" sits where "At your stop" is: the stop is behind the bus.
  const at = trip.step === 'PASSED' ? steps.findIndex((s) => s.step === 'AT_STOP') : steps.findIndex((s) => s.step === trip.step)
  return (
    <ol className="flex flex-wrap gap-2" aria-label="The trip so far">
      {steps.map((s, i) => (
        <li key={s.step} aria-current={i === at ? 'step' : undefined}
          className={cn('flex items-center gap-1 rounded-full border px-3 py-1 text-xs font-medium',
            i < at ? 'border-success-200 bg-success-50 text-success-700'
              : i === at ? 'border-brand-500 bg-brand-50 text-brand-700'
                : 'border-ink-200 text-ink-500')}>
          {i < at && <Check className="size-3.5" aria-hidden="true" />}
          {s.label}
        </li>
      ))}
    </ol>
  )
}
