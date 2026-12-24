import { apiClient } from '@/api/client'

/** Bus tracking, step T1 (owner, 2026-12-24, V91): buses, routes, stops and children's stops. */

export interface Bus {
  id: string
  busNumber: string
  seats: number
  driverId?: string | null
  driverName?: string | null
  driverPhone?: string | null
  attendantName?: string | null
  attendantPhone?: string | null
  active: boolean
  campusId?: string | null
  campusName?: string | null
  routes: number
  version: number
}

export interface BusRequest {
  busNumber: string
  seats: number
  driverId?: string
  attendantName?: string
  attendantPhone?: string
  active?: boolean
  campusId?: string
  version?: number
}

/** "HH:mm:ss" from the server; sent back as "HH:mm". */
export interface Stop {
  id: string
  position: number
  name: string
  latitude: number | string
  longitude: number | string
  morningTime?: string | null
  eveningTime?: string | null
  students: number
}

export interface TransportRoute {
  id: string
  name: string
  busId?: string | null
  busNumber?: string | null
  morningStart?: string | null
  eveningStart?: string | null
  active: boolean
  campusId?: string | null
  campusName?: string | null
  stops: Stop[]
  students: number
  version: number
}

export interface RouteRequest {
  name: string
  busId?: string
  morningStart?: string
  eveningStart?: string
  active?: boolean
  campusId?: string
  version?: number
}

export interface StopRequest {
  id?: string
  name: string
  latitude: number
  longitude: number
  morningTime?: string
  eveningTime?: string
}

export interface TransportStudent {
  studentId: string
  name: string
  admissionNumber?: string | null
  className?: string | null
  sectionName?: string | null
  routeId?: string | null
  routeName?: string | null
  stopId?: string | null
  stopName?: string | null
}

const BASE = '/transport'

export async function fetchBuses(): Promise<Bus[]> {
  const { data } = await apiClient.get<Bus[]>(`${BASE}/buses`)
  return data
}

export async function addBus(body: BusRequest): Promise<Bus> {
  const { data } = await apiClient.post<Bus>(`${BASE}/buses`, body)
  return data
}

export async function updateBus(id: string, body: BusRequest): Promise<Bus> {
  const { data } = await apiClient.put<Bus>(`${BASE}/buses/${encodeURIComponent(id)}`, body)
  return data
}

export async function deleteBus(id: string, version: number): Promise<void> {
  await apiClient.delete(`${BASE}/buses/${encodeURIComponent(id)}`, { params: { version } })
}

export async function fetchRoutes(): Promise<TransportRoute[]> {
  const { data } = await apiClient.get<TransportRoute[]>(`${BASE}/routes`)
  return data
}

export async function fetchRoute(id: string): Promise<TransportRoute> {
  const { data } = await apiClient.get<TransportRoute>(`${BASE}/routes/${encodeURIComponent(id)}`)
  return data
}

export async function addRoute(body: RouteRequest): Promise<TransportRoute> {
  const { data } = await apiClient.post<TransportRoute>(`${BASE}/routes`, body)
  return data
}

export async function updateRoute(id: string, body: RouteRequest): Promise<TransportRoute> {
  const { data } = await apiClient.put<TransportRoute>(`${BASE}/routes/${encodeURIComponent(id)}`, body)
  return data
}

export async function deleteRoute(id: string, version: number): Promise<void> {
  await apiClient.delete(`${BASE}/routes/${encodeURIComponent(id)}`, { params: { version } })
}

/** All of a route's stops, in order, at once (with the route's version seen). */
export async function saveStops(id: string, stops: StopRequest[], version: number): Promise<TransportRoute> {
  const { data } = await apiClient.put<TransportRoute>(`${BASE}/routes/${encodeURIComponent(id)}/stops`, { stops, version })
  return data
}

/** One class's children, or every class's when no class is given. */
export async function fetchTransportStudents(sectionId?: string): Promise<TransportStudent[]> {
  const { data } = await apiClient.get<TransportStudent[]>(`${BASE}/students`, { params: sectionId ? { sectionId } : {} })
  return data
}

export async function assignStop(studentId: string, routeId: string, stopId: string): Promise<TransportStudent> {
  const { data } = await apiClient.put<TransportStudent>(`${BASE}/students/${encodeURIComponent(studentId)}`, { routeId, stopId })
  return data
}

export async function removeFromBus(studentId: string): Promise<void> {
  await apiClient.delete(`${BASE}/students/${encodeURIComponent(studentId)}`)
}

// ── The office's live view, trips and replay (owner, 2026-12-24, step T5) ──

export interface LiveWarnings { lateMinutes?: number | null; notMoving: boolean; noSignal: boolean }

export interface LiveBus {
  tripId: string; busNumber: string; routeName: string; direction: 'MORNING' | 'EVENING'; driverName: string
  startedAt: string; lastSeenAt?: string | null; latitude?: number | string | null; longitude?: number | string | null
  nextStop?: string | null; boarded: number; children: number; warnings: LiveWarnings
}

export interface TripRow {
  tripId: string; day: string; busNumber: string; routeName: string; direction: 'MORNING' | 'EVENING'; driverName: string
  startedAt: string; endedAt?: string | null; endReason?: 'ENDED' | 'NO_SIGNAL' | null; boarded: number; dropped: number; children: number
}

export interface TripDetail {
  trip: TripRow
  stops: { name: string; planned?: string | null; reachedAt?: string | null }[]
  children: { name: string; stopName?: string | null; boardedAt?: string | null; droppedAt?: string | null }[]
  replayKept: boolean
  path: { latitude: number | string; longitude: number | string; at: string }[]
}

export async function fetchLiveBuses(): Promise<LiveBus[]> {
  const { data } = await apiClient.get<LiveBus[]>(`${BASE}/live`)
  return data
}

export async function fetchTrips(f: { from?: string; to?: string; busId?: string; routeId?: string }): Promise<TripRow[]> {
  const params: Record<string, string> = {}
  if (f.from) params.from = f.from
  if (f.to) params.to = f.to
  if (f.busId) params.busId = f.busId
  if (f.routeId) params.routeId = f.routeId
  const { data } = await apiClient.get<TripRow[]>(`${BASE}/trips`, { params })
  return data
}

export async function fetchTripDetail(id: string): Promise<TripDetail> {
  const { data } = await apiClient.get<TripDetail>(`${BASE}/trips/${encodeURIComponent(id)}`)
  return data
}
