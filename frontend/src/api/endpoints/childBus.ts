import { apiClient } from '@/api/client'

/** A parent's live view of their own child's bus (owner, 2026-12-24, step T3). */

export type BusStep = 'STARTED' | 'ON_THE_WAY' | 'TWO_STOPS_AWAY' | 'ARRIVING' | 'AT_STOP' | 'PASSED' | 'REACHED_SCHOOL' | 'TRIP_ENDED'

export interface StopPin { name: string; latitude: number | string; longitude: number | string; mine: boolean }

export interface LiveTrip {
  direction: 'MORNING' | 'EVENING'
  startedAt: string
  endedAt?: string | null
  lastSeenAt?: string | null
  busLatitude?: number | string | null
  busLongitude?: number | string | null
  step: BusStep
  minutesAway?: number | null
  stopsAway?: number | null
  boardedAt?: string | null
  droppedAt?: string | null
}

export interface ChildBus {
  childId: string
  childName: string
  onBus: boolean
  busNumber?: string | null
  routeName?: string | null
  stopName?: string | null
  stopMorningTime?: string | null
  stopEveningTime?: string | null
  morningStart?: string | null
  eveningStart?: string | null
  stops: StopPin[]
  trip?: LiveTrip | null
}

export async function fetchChildBus(childId: string): Promise<ChildBus> {
  const { data } = await apiClient.get<ChildBus>(`/portal/children/${encodeURIComponent(childId)}/bus`)
  return data
}
