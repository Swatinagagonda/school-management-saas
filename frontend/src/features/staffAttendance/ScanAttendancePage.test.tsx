import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/staffAttendance'
import type { ScanResult } from '@/api/types'
import { ScanAttendancePage } from './ScanAttendancePage'

/** A stand-in camera: the test decides what it "sees". */
const camera = vi.hoisted(() => ({
  onDecode: null as null | ((result: { data: string }) => void),
  start: vi.fn<() => Promise<void>>(),
  stop: vi.fn(),
}))

vi.mock('qr-scanner', () => ({
  default: class {
    constructor(_video: HTMLVideoElement, onDecode: (result: { data: string }) => void) {
      camera.onDecode = onDecode
    }
    start() {
      return camera.start()
    }
    stop() {
      camera.stop()
    }
    destroy() {}
  },
}))
vi.mock('@/api/endpoints/staffAttendance', () => ({
  scanCard: vi.fn(),
  fetchStaffDay: vi.fn(),
  fetchCheckinSettings: vi.fn(),
}))
vi.mock('@/api/client', async (original) => ({
  ...(await original<typeof import('@/api/client')>()),
  fetchImageDataUrl: vi.fn(() => Promise.resolve('data:image/png;base64,AA==')),
}))
vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ can: () => true }),
}))
vi.mock('./feedback', () => ({ signal: vi.fn(), unlockSound: vi.fn() }))

const mocked = vi.mocked(api)
const PRIYA = `SMSTAFF1:${'a'.repeat(32)}`
const RAVI = `SMSTAFF1:${'b'.repeat(32)}`

function answer(overrides: Partial<ScanResult>): ScanResult {
  return {
    outcome: 'MARKED', status: 'PRESENT', staffId: 's1', name: 'Priya Nair', designation: 'Maths teacher',
    photoUrl: null, checkInAt: '2026-09-29T03:20:00Z', atSchoolToday: 1, message: 'Present · 08:50',
    ...overrides,
  }
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <ScanAttendancePage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

async function scan(text: string) {
  await act(async () => {
    camera.onDecode?.({ data: text })
  })
}

describe('ScanAttendancePage', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    camera.start.mockResolvedValue(undefined)
    mocked.fetchCheckinSettings.mockResolvedValue({ lateAfter: '09:15:00', requireLocation: false, radiusMeters: 200, requireNetwork: false, newCardsOnly: false })
    mocked.fetchStaffDay.mockResolvedValue({ date: '2026-09-29', lateAfter: '09:15:00', atSchool: 13, notMarked: 7, staff: [] })
  })
  afterEach(() => vi.useRealTimers())

  it('opens straight to the camera and shows today\'s count', async () => {
    renderPage()
    await waitFor(() => expect(camera.start).toHaveBeenCalled())
    expect(await screen.findByText('13 marked present today')).toBeInTheDocument()
  })

  it('marks a card with no button to press, flashes the name, and counts it', async () => {
    mocked.scanCard.mockResolvedValue(answer({ atSchoolToday: 14 }))
    renderPage()
    await waitFor(() => expect(camera.onDecode).not.toBeNull())

    await scan(PRIYA)

    expect(await screen.findByRole('status')).toHaveTextContent('Present')
    expect(screen.getByRole('status')).toHaveTextContent('Priya Nair')
    expect(screen.getByText('14 marked present today')).toBeInTheDocument()
    expect(mocked.scanCard).toHaveBeenCalledWith({ code: PRIYA, latitude: undefined, longitude: undefined, accuracyMeters: undefined })
  })

  it('sends a card held in front of the camera once, and the next card straight away', async () => {
    mocked.scanCard
      .mockResolvedValueOnce(answer({}))
      .mockResolvedValueOnce(answer({ outcome: 'ALREADY_MARKED', name: 'Ravi Rao', message: 'Already marked Present at 08:40.' }))
    renderPage()
    await waitFor(() => expect(camera.onDecode).not.toBeNull())

    await scan(PRIYA)
    await scan(PRIYA)
    await scan(PRIYA)
    await scan(RAVI)

    expect(mocked.scanCard).toHaveBeenCalledTimes(2)
    // A duplicate is a different, clearly visible answer -- and scanning goes on.
    expect(await screen.findByText('Already marked')).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('Ravi Rao')
  })

  it('clears the flash by itself, ready for the next card', async () => {
    mocked.scanCard.mockResolvedValue(answer({}))
    renderPage()
    await waitFor(() => expect(camera.onDecode).not.toBeNull())

    await scan(PRIYA)
    expect(await screen.findByRole('status')).toBeInTheDocument()
    await waitFor(() => expect(screen.queryByRole('status')).not.toBeInTheDocument(), { timeout: 2000 })
  })

  it('refuses anything that is not a staff card without asking the server', async () => {
    renderPage()
    await waitFor(() => expect(camera.onDecode).not.toBeNull())

    await scan('upi://pay?pa=canteen@okaxis')

    expect(await screen.findByRole('status')).toHaveTextContent('That is not a staff ID card.')
    expect(mocked.scanCard).not.toHaveBeenCalled()
  })

  it('shows a refused scan in red with the reason', async () => {
    mocked.scanCard.mockResolvedValue(answer({
      outcome: 'BLOCKED', status: null, name: null, designation: null,
      message: 'This phone is about 4200 m from school. Scans only count at school.',
    }))
    renderPage()
    await waitFor(() => expect(camera.onDecode).not.toBeNull())

    await scan(PRIYA)

    const flash = await screen.findByRole('status')
    expect(flash).toHaveTextContent('Not marked')
    expect(flash).toHaveTextContent('4200 m from school')
    expect(flash.className).toContain('bg-danger-600')
  })

  it('offers the manual register when the camera is not allowed', async () => {
    camera.start.mockRejectedValue(new Error('NotAllowedError: Permission denied'))
    renderPage()

    expect(await screen.findByText('Camera access was not allowed')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Mark attendance by hand' })).toHaveAttribute('href', '/staff/attendance')
  })

  it('sends the phone\'s position with each scan when the school checks location', async () => {
    mocked.fetchCheckinSettings.mockResolvedValue({
      lateAfter: '09:15:00', requireLocation: true, latitude: 12.3, longitude: 76.6, radiusMeters: 200, requireNetwork: false, newCardsOnly: false,
    })
    const watchPosition = vi.fn((ok: PositionCallback) => {
      ok({ coords: { latitude: 12.3001, longitude: 76.6002, accuracy: 12 } } as GeolocationPosition)
      return 1
    })
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: { watchPosition, clearWatch: vi.fn() },
    })
    mocked.scanCard.mockResolvedValue(answer({}))
    renderPage()

    expect(await screen.findByText('Location ready')).toBeInTheDocument()
    await scan(PRIYA)

    await waitFor(() => expect(mocked.scanCard).toHaveBeenCalledWith({
      code: PRIYA, latitude: 12.3001, longitude: 76.6002, accuracyMeters: 12,
    }))
  })
})
