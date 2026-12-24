import { apiClient } from '@/api/client'

/** The driver's own trip screen, step T2 (owner, 2026-12-24, V92). */

export type Direction = 'MORNING' | 'EVENING'

export interface RouteChoice { routeId: string; name: string; morningStart?: string | null; eveningStart?: string | null; stops: number; children: number }
export interface BusChoice { busId: string; busNumber: string; routes: RouteChoice[] }
export interface DriveHome { noticeAgreed: boolean; notice: string[]; agreement: string; buses: BusChoice[]; runningTripId?: string | null }

export interface TripChild { studentId: string; name: string; boardedAt?: string | null; droppedAt?: string | null }
export interface TripStop {
  stopId: string; position: number; name: string; latitude: number | string; longitude: number | string
  time?: string | null; reached: boolean; children: TripChild[]
}
export interface Trip {
  tripId: string; busNumber: string; routeName: string; direction: Direction; startedAt: string; endedAt?: string | null
  endReason?: string | null; lastSeenAt?: string | null; nextStopId?: string | null; stops: TripStop[]
}
export interface Point { latitude: number; longitude: number; accuracy?: number; speed?: number; at: string }

export async function fetchDriveHome(): Promise<DriveHome> {
  const { data } = await apiClient.get<DriveHome>('/drive')
  return data
}

export async function agreeToNotice(): Promise<DriveHome> {
  const { data } = await apiClient.post<DriveHome>('/drive/notice')
  return data
}

export async function startTrip(routeId: string, direction: Direction): Promise<Trip> {
  const { data } = await apiClient.post<Trip>('/drive/trips', { routeId, direction })
  return data
}

export async function fetchTrip(id: string): Promise<Trip> {
  const { data } = await apiClient.get<Trip>(`/drive/trips/${encodeURIComponent(id)}`)
  return data
}

export async function sendPoints(id: string, points: Point[]): Promise<Trip> {
  const { data } = await apiClient.post<Trip>(`/drive/trips/${encodeURIComponent(id)}/locations`, { points })
  return data
}

export async function tickChild(id: string, studentId: string, change: { boarded?: boolean; dropped?: boolean }): Promise<Trip> {
  const { data } = await apiClient.put<Trip>(`/drive/trips/${encodeURIComponent(id)}/children/${encodeURIComponent(studentId)}`, change)
  return data
}

export async function endTrip(id: string): Promise<Trip> {
  const { data } = await apiClient.post<Trip>(`/drive/trips/${encodeURIComponent(id)}/end`)
  return data
}
