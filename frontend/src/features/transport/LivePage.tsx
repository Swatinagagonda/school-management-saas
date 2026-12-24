import { useQuery } from '@tanstack/react-query'
import { Bus, Clock, PauseCircle, WifiOff } from 'lucide-react'
import { useMemo } from 'react'
import { Link } from 'react-router-dom'
import { fetchLiveBuses, type LiveBus } from '@/api/endpoints/transport'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Card } from '@/components/ui/Card'
import { EmptyState, ErrorState, Skeleton } from '@/components/ui/States'
import { cn } from '@/lib/cn'
import { LiveMap } from './LiveMap'

/** Asks again every 10 seconds (owner, 2026-12-24). */
export const LIVE_REFRESH_MS = 10_000

function clock(iso: string): string {
  return new Date(iso).toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit' })
}

function warned(b: LiveBus): boolean {
  return b.warnings.lateMinutes != null || b.warnings.notMoving || b.warnings.noSignal
}

/**
 * Transport › Live (owner, 2026-12-24, step T5): every running bus on one map and in a list, with warnings shown on
 * the screen only (late, not moving, no signal). Nobody is sent anything.
 */
export function LivePage() {
  const live = useQuery({ queryKey: ['transport', 'live'], queryFn: fetchLiveBuses, refetchInterval: LIVE_REFRESH_MS })
  const buses = useMemo(() => live.data ?? [], [live.data])
  const pins = useMemo(() => buses.filter((b) => b.latitude != null && b.longitude != null).map((b) => ({
    key: b.tripId, label: b.busNumber, latitude: Number(b.latitude), longitude: Number(b.longitude), warn: warned(b),
  })), [buses])
  const warnings = buses.filter(warned).length

  return (
    <PageContainer>
      <PageHeader title="Live"
        description={buses.length === 0 ? 'Running buses appear here.' : `${buses.length} ${buses.length === 1 ? 'bus' : 'buses'} running${warnings ? ` · ${warnings} with a warning` : ''}. Refreshes every 10 seconds.`} />
      {live.isPending ? <Skeleton className="h-96 w-full" />
        : live.isError ? <ErrorState title="The live view could not be loaded" message="Check your connection and try again." onRetry={() => void live.refetch()} />
          : buses.length === 0 ? (
            <EmptyState icon={<Bus className="size-6" aria-hidden="true" />} title="No bus is running now"
              description="When a driver starts a trip, the bus appears here. Past trips are in Trips." />
          ) : (
            <div className="grid gap-4 lg:grid-cols-[minmax(0,1fr)_minmax(0,24rem)]">
              <LiveMap pins={pins} />
              <ul className="space-y-3" aria-label="Running buses">
                {buses.map((b) => (
                  <li key={b.tripId}>
                    <Card className={cn('p-3', warned(b) && 'ring-2 ring-warning-400')}>
                      <div className="flex items-center justify-between gap-2">
                        <p className="font-semibold text-ink-900">Bus {b.busNumber}</p>
                        <Link to={`/transport/trips/${b.tripId}`} className="text-sm font-medium text-brand-700 hover:underline">Open</Link>
                      </div>
                      <p className="text-sm text-ink-600">{b.routeName} · {b.direction === 'MORNING' ? 'morning' : 'evening'} · {b.driverName}</p>
                      <p className="text-sm text-ink-600">
                        {b.nextStop ? `Next: ${b.nextStop}` : 'All stops reached'} · {b.boarded} of {b.children} on board
                      </p>
                      {b.lastSeenAt && <p className="text-xs text-ink-500">Last seen {clock(b.lastSeenAt)}</p>}
                      <Warnings bus={b} />
                    </Card>
                  </li>
                ))}
              </ul>
            </div>
          )}
    </PageContainer>
  )
}

function Warnings({ bus }: { bus: LiveBus }) {
  const w = bus.warnings
  if (!warned(bus)) return null
  return (
    <ul className="mt-2 space-y-1 text-sm font-medium text-warning-700">
      {w.lateMinutes != null && <li className="flex items-center gap-1"><Clock className="size-4" aria-hidden="true" /> Late by {w.lateMinutes} min</li>}
      {w.notMoving && <li className="flex items-center gap-1"><PauseCircle className="size-4" aria-hidden="true" /> Not moving for 10 min</li>}
      {w.noSignal && <li className="flex items-center gap-1"><WifiOff className="size-4" aria-hidden="true" /> No signal: the driver's phone has sent nothing for 5 min</li>}
    </ul>
  )
}
