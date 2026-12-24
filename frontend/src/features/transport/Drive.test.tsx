import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/drive'
import { DrivePage, SEND_EVERY_MS } from './DrivePage'

vi.mock('@/api/endpoints/drive', async (original) => ({
  ...(await original<typeof import('@/api/endpoints/drive')>()),
  fetchDriveHome: vi.fn(), agreeToNotice: vi.fn(), startTrip: vi.fn(), fetchTrip: vi.fn(), sendPoints: vi.fn(),
  tickChild: vi.fn(), endTrip: vi.fn(),
}))
const confirmed = vi.fn(() => Promise.resolve(true))
vi.mock('@/components/ui/ConfirmProvider', () => ({ useConfirm: () => confirmed }))

const home = (over: Partial<api.DriveHome> = {}): api.DriveHome => ({
  noticeAgreed: true, notice: ['While a trip is running, this phone sends the bus\'s location.'], agreement: 'I understand, and I agree.',
  buses: [{ busId: 'b1', busNumber: 'KA 01', routes: [{ routeId: 'r1', name: 'North', stops: 2, children: 1 }] }],
  runningTripId: null, ...over,
})
const trip = (over: Partial<api.Trip> = {}): api.Trip => ({
  tripId: 't1', busNumber: 'KA 01', routeName: 'North', direction: 'MORNING', startedAt: '2026-12-24T01:30:00Z', nextStopId: 's1',
  stops: [
    { stopId: 's1', position: 1, name: 'Temple Road', latitude: 12.9716, longitude: 77.5946, time: '07:20:00', reached: false,
      children: [{ studentId: 'k1', name: 'Asha Rao' }] },
    { stopId: 's2', position: 2, name: 'Market Circle', latitude: 12.975, longitude: 77.6, reached: false, children: [] },
  ],
  ...over,
})

let onPosition: ((p: GeolocationPosition) => void) | null = null
let onFailure: ((e: GeolocationPositionError) => void) | null = null

function show() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(<QueryClientProvider client={client}><MemoryRouter><DrivePage /></MemoryRouter></QueryClientProvider>)
}

beforeEach(() => {
  vi.clearAllMocks()
  onPosition = null
  onFailure = null
  Object.defineProperty(navigator, 'geolocation', {
    configurable: true,
    value: {
      watchPosition: vi.fn((ok: (p: GeolocationPosition) => void, fail: (e: GeolocationPositionError) => void) => {
        onPosition = ok
        onFailure = fail
        return 7
      }),
      clearWatch: vi.fn(),
    },
  })
  vi.mocked(api.fetchDriveHome).mockResolvedValue(home())
  vi.mocked(api.fetchTrip).mockResolvedValue(trip())
})

afterEach(() => vi.useRealTimers())

describe('DrivePage', () => {
  it('asks for the notice first, once', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchDriveHome).mockResolvedValue(home({ noticeAgreed: false }))
    vi.mocked(api.agreeToNotice).mockResolvedValue(home())
    show()
    expect(await screen.findByText(/this phone sends the bus's location/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Start morning trip' })).toBeNull()
    await user.click(screen.getByRole('button', { name: 'I understand, and I agree.' }))
    expect(await screen.findByRole('button', { name: 'Start morning trip' })).toBeInTheDocument()
  })

  it('says so when no bus is given to the driver', async () => {
    vi.mocked(api.fetchDriveHome).mockResolvedValue(home({ buses: [] }))
    show()
    expect(await screen.findByText(/No bus is given to you yet/)).toBeInTheDocument()
  })

  it('starts a trip, sends the location every 10 seconds, ticks a child, and ends the trip', async () => {
    const user = userEvent.setup({ advanceTimers: (ms) => vi.advanceTimersByTime(ms) })
    vi.useFakeTimers({ shouldAdvanceTime: true })
    vi.mocked(api.startTrip).mockResolvedValue(trip())
    vi.mocked(api.sendPoints).mockResolvedValue(trip({ nextStopId: 's2' }))
    vi.mocked(api.tickChild).mockResolvedValue(trip({
      stops: [{ ...trip().stops[0]!, children: [{ studentId: 'k1', name: 'Asha Rao', boardedAt: '2026-12-24T01:40:00Z' }] }, trip().stops[1]!],
    }))
    vi.mocked(api.endTrip).mockResolvedValue(trip({ endedAt: '2026-12-24T02:30:00Z', endReason: 'ENDED' }))
    show()
    await user.click(await screen.findByRole('button', { name: 'Start morning trip' }))
    await waitFor(() => expect(api.startTrip).toHaveBeenCalledWith('r1', 'MORNING'))
    expect(await screen.findByText('Morning trip running')).toBeInTheDocument()
    expect(screen.getByText('Temple Road · 07:20')).toBeInTheDocument()

    await waitFor(() => expect(onPosition).not.toBeNull())
    act(() => onPosition!({
      coords: { latitude: 12.97171, longitude: 77.59472, accuracy: 9.6, speed: 5, altitude: null, altitudeAccuracy: null, heading: null },
      timestamp: Date.parse('2026-12-24T01:35:00Z'),
    } as unknown as GeolocationPosition))
    await act(async () => { vi.advanceTimersByTime(SEND_EVERY_MS) })
    await waitFor(() => expect(api.sendPoints).toHaveBeenCalledWith('t1', [
      { latitude: 12.97171, longitude: 77.59472, accuracy: 10, speed: 18, at: '2026-12-24T01:35:00.000Z' },
    ]))
    expect(await screen.findByText(/Location sent at/)).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Boarded: Asha Rao' }))
    await waitFor(() => expect(api.tickChild).toHaveBeenCalledWith('t1', 'k1', { boarded: true }))
    expect(await screen.findByRole('button', { name: 'Boarded: Asha Rao', pressed: true })).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'End trip' }))
    expect(confirmed).toHaveBeenCalled()
    expect(await screen.findByRole('heading', { name: 'Trip ended' })).toBeInTheDocument()
  })

  it('tells the driver plainly when the phone will not share its location', async () => {
    vi.mocked(api.fetchDriveHome).mockResolvedValue(home({ runningTripId: 't1' }))
    show()
    expect(await screen.findByText('Morning trip running')).toBeInTheDocument()
    await waitFor(() => expect(onFailure).not.toBeNull())
    act(() => onFailure!({ code: 1, PERMISSION_DENIED: 1, POSITION_UNAVAILABLE: 2, TIMEOUT: 3, message: 'denied' } as GeolocationPositionError))
    expect(await screen.findByText(/The phone is not sharing its location/)).toBeInTheDocument()
  })
})
