import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/childBus'
import { ChildBusPage } from './ChildBusPage'

vi.mock('@/api/endpoints/childBus', async (original) => ({
  ...(await original<typeof import('@/api/endpoints/childBus')>()),
  fetchChildBus: vi.fn(),
}))
// Leaflet needs a real browser; the map shows what it was given.
vi.mock('@/features/transport/BusMap', () => ({
  BusMap: ({ stops, bus }: { stops: { name: string; mine: boolean }[]; bus: { latitude: number } | null }) => (
    <p>Map: {stops.length} stops, my stop {stops.find((s) => s.mine)?.name}, {bus ? 'bus shown' : 'no bus'}</p>
  ),
}))

const base = (over: Partial<api.ChildBus> = {}): api.ChildBus => ({
  childId: 'k1', childName: 'Asha Rao', onBus: true, busNumber: 'KA 01', routeName: 'North', stopName: 'Lake View',
  stopMorningTime: '07:40:00', morningStart: '07:15:00',
  stops: [
    { name: 'Gate', latitude: '12.96', longitude: '77.59', mine: false },
    { name: 'Lake View', latitude: '12.98', longitude: '77.61', mine: true },
  ],
  trip: null, ...over,
})

function show() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/portal/children/k1/bus']}>
        <Routes><Route path="/portal/children/:childId/bus" element={<ChildBusPage />} /></Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => vi.clearAllMocks())

describe('ChildBusPage', () => {
  it('with no trip: the route, the stop, the usual time, and no bus on the map', async () => {
    vi.mocked(api.fetchChildBus).mockResolvedValue(base())
    show()
    expect(await screen.findByRole('heading', { name: "Asha Rao's stop: Lake View" })).toBeInTheDocument()
    expect(screen.getByText(/No trip running now\. The morning bus usually reaches Lake View at 07:40\./)).toBeInTheDocument()
    expect(screen.getByText('Map: 2 stops, my stop Lake View, no bus')).toBeInTheDocument()
    expect(api.fetchChildBus).toHaveBeenCalledWith('k1')
  })

  it('while the bus comes: the minutes, the stops away, the steps, the child boarded, and the bus on the map', async () => {
    vi.mocked(api.fetchChildBus).mockResolvedValue(base({
      trip: {
        direction: 'MORNING', startedAt: '2026-12-24T01:45:00Z', lastSeenAt: '2026-12-24T02:05:00Z',
        busLatitude: '12.9775', busLongitude: '77.6075', step: 'TWO_STOPS_AWAY', minutesAway: 6, stopsAway: 2,
      },
    }))
    show()
    expect(await screen.findByText('About 6 min to your stop · 2 stops away.')).toBeInTheDocument()
    expect(screen.getByText('2 stops away').closest('li')).toHaveAttribute('aria-current', 'step')
    expect(screen.getByText('Map: 2 stops, my stop Lake View, bus shown')).toBeInTheDocument()
  })

  it('after the morning trip: reached school, with the child dropped; no bus on the map', async () => {
    vi.mocked(api.fetchChildBus).mockResolvedValue(base({
      trip: {
        direction: 'MORNING', startedAt: '2026-12-24T01:45:00Z', endedAt: '2026-12-24T02:30:00Z', step: 'REACHED_SCHOOL',
        boardedAt: '2026-12-24T02:10:00Z', droppedAt: '2026-12-24T02:30:00Z',
      },
    }))
    show()
    expect(await screen.findByText(/The bus reached school at/)).toBeInTheDocument()
    expect(screen.getByText(/Boarded at .* · Dropped at /)).toBeInTheDocument()
    expect(screen.getByText('Map: 2 stops, my stop Lake View, no bus')).toBeInTheDocument()
  })

  it('a child who does not use the bus', async () => {
    vi.mocked(api.fetchChildBus).mockResolvedValue({ childId: 'k1', childName: 'Asha Rao', onBus: false, stops: [] })
    show()
    expect(await screen.findByText(/Asha Rao does not use the school bus/)).toBeInTheDocument()
  })
})
