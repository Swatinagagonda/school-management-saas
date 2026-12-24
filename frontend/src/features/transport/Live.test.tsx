import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/transport'
import { LivePage } from './LivePage'
import { TripDetailPage } from './TripDetailPage'
import { TripsPage } from './TripsPage'

vi.mock('@/api/endpoints/transport', async (original) => ({
  ...(await original<typeof import('@/api/endpoints/transport')>()),
  fetchLiveBuses: vi.fn(), fetchTrips: vi.fn(), fetchTripDetail: vi.fn(), fetchBuses: vi.fn(), fetchRoutes: vi.fn(),
}))
// Leaflet needs a real browser; the map says what it was given.
vi.mock('./LiveMap', () => ({
  LiveMap: ({ pins, path, at }: { pins: { label: string; warn: boolean }[]; path?: unknown[]; at?: [number, number] | null }) => (
    <p>Map: {pins.map((p) => `${p.label}${p.warn ? '!' : ''}`).join(', ')}{path ? ` · path ${path.length}` : ''}{at ? ` · at ${at[0]}` : ''}</p>
  ),
}))

const live = (over: Partial<api.LiveBus> = {}): api.LiveBus => ({
  tripId: 't1', busNumber: 'KA 01', routeName: 'North', direction: 'MORNING', driverName: 'Raju Driver',
  startedAt: '2026-12-24T01:30:00Z', lastSeenAt: '2026-12-24T02:00:00Z', latitude: '12.96', longitude: '77.59',
  nextStop: 'Lake View', boarded: 3, children: 5, warnings: { lateMinutes: null, notMoving: false, noSignal: false }, ...over,
})
const row: api.TripRow = {
  tripId: 't1', day: '2026-12-24', busNumber: 'KA 01', routeName: 'North', direction: 'MORNING', driverName: 'Raju Driver',
  startedAt: '2026-12-24T01:30:00Z', endedAt: '2026-12-24T02:30:00Z', endReason: 'ENDED', boarded: 1, dropped: 1, children: 2,
}

function show(ui: React.ReactNode, path = '/', pattern = '/') {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}><Routes><Route path={pattern} element={ui} /></Routes></MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
  vi.mocked(api.fetchBuses).mockResolvedValue([{ id: 'b1', busNumber: 'KA 01', seats: 40, active: true, routes: 1, version: 0 }])
  vi.mocked(api.fetchRoutes).mockResolvedValue([])
})

describe('LivePage', () => {
  it('shows every running bus on the map and in the list, with its warnings on the screen', async () => {
    vi.mocked(api.fetchLiveBuses).mockResolvedValue([
      live(),
      live({ tripId: 't2', busNumber: 'KA 02', routeName: 'South', warnings: { lateMinutes: 12, notMoving: true, noSignal: false } }),
    ])
    show(<LivePage />)
    expect(await screen.findByText('Map: KA 01, KA 02!')).toBeInTheDocument()
    expect(screen.getByText(/2 buses running · 1 with a warning/)).toBeInTheDocument()
    expect(screen.getByText('Late by 12 min')).toBeInTheDocument()
    expect(screen.getByText('Not moving for 10 min')).toBeInTheDocument()
    expect(screen.getAllByText(/Next: Lake View · 3 of 5 on board/)).toHaveLength(2)
  })

  it('says so when no bus is running', async () => {
    vi.mocked(api.fetchLiveBuses).mockResolvedValue([])
    show(<LivePage />)
    expect(await screen.findByText('No bus is running now')).toBeInTheDocument()
  })
})

describe('TripsPage', () => {
  it('lists trips and filters by bus', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchTrips).mockResolvedValue([row, { ...row, tripId: 't2', endReason: 'NO_SIGNAL' }])
    show(<TripsPage />)
    expect(await screen.findAllByText('North')).toHaveLength(2)
    expect(screen.getByText('Ended by itself: no signal')).toBeInTheDocument()
    await screen.findByRole('option', { name: 'KA 01' })
    await user.selectOptions(screen.getByLabelText('Bus'), 'b1')
    await waitFor(() => expect(api.fetchTrips).toHaveBeenLastCalledWith(expect.objectContaining({ busId: 'b1' })))
  })
})

describe('TripDetailPage', () => {
  it('shows stops reached, who was not ticked, and replays the path with the slider', async () => {
    vi.mocked(api.fetchTripDetail).mockResolvedValue({
      trip: row,
      stops: [{ name: 'Gate', planned: '07:20:00', reachedAt: '2026-12-24T01:52:00Z' }, { name: 'Lake View', planned: '07:40:00', reachedAt: null }],
      children: [
        { name: 'Asha Rao', stopName: 'Lake View', boardedAt: '2026-12-24T02:05:00Z' },
        { name: 'Bala K', stopName: 'Gate', boardedAt: null },
      ],
      replayKept: true,
      path: [
        { latitude: '12.96', longitude: '77.59', at: '2026-12-24T01:50:00Z' },
        { latitude: '12.97', longitude: '77.60', at: '2026-12-24T02:00:00Z' },
      ],
    })
    show(<TripDetailPage />, '/transport/trips/t1', '/transport/trips/:id')
    expect(await screen.findByText('Map: · path 2 · at 12.97')).toBeInTheDocument()
    expect(screen.getByText('Not ticked as boarded: Bala K')).toBeInTheDocument()
    expect(screen.getByText(/Planned 07:20 · reached/)).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Moment of the trip'), { target: { value: '0' } })
    expect(await screen.findByText('Map: · path 2 · at 12.96')).toBeInTheDocument()
  })

  it('after 30 days: no replay, the rest stays', async () => {
    vi.mocked(api.fetchTripDetail).mockResolvedValue({ trip: row, stops: [], children: [], replayKept: false, path: [] })
    show(<TripDetailPage />, '/transport/trips/t1', '/transport/trips/:id')
    expect(await screen.findByText('The path is kept for 30 days; this trip is older.')).toBeInTheDocument()
  })
})
