import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/staffAttendance'
import type { StaffDayBoard } from '@/api/types'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { CheckinSettingsCard } from './CheckinSettingsCard'
import { StaffAttendancePage } from './StaffAttendancePage'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))
vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ can: (p: string) => auth.permissions.includes(p) }),
}))
vi.mock('@/api/endpoints/staffAttendance', () => ({
  fetchStaffDay: vi.fn(),
  markStaffDay: vi.fn(),
  fetchCheckinSettings: vi.fn(),
  updateCheckinSettings: vi.fn(),
}))

const mocked = vi.mocked(api)

const BOARD: StaffDayBoard = {
  date: '2026-09-29', lateAfter: '09:15:00', atSchool: 1, notMarked: 2,
  staff: [
    { staffId: 's1', employeeNumber: 'EMP-1', name: 'Priya Nair', designation: 'Teacher', status: 'PRESENT',
      checkInAt: '2026-09-29T03:20:00Z', source: 'QR',
      scanFrom: { address: '103.21.4.7', distanceMeters: 40, accuracyMeters: 15, via: 'LOCATION' } },
    { staffId: 's2', employeeNumber: 'EMP-2', name: 'Ravi Rao', designation: 'Clerk' },
    { staffId: 's3', employeeNumber: 'EMP-3', name: 'Uma Shetty', designation: 'Peon' },
  ],
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <MemoryRouter>
          <StaffAttendancePage />
        </MemoryRouter>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

describe('StaffAttendancePage', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    mocked.fetchStaffDay.mockResolvedValue(BOARD)
  })

  it('shows who scanned in and when, and saves only what was changed by hand', async () => {
    auth.permissions = ['staff_attendance:read', 'staff_attendance:mark']
    mocked.markStaffDay.mockResolvedValue(BOARD)
    renderPage()

    expect(await screen.findByText('Scanned')).toBeInTheDocument()
    expect(screen.getByText('Scanned from 103.21.4.7 · 40 m from school (±15 m)')).toBeInTheDocument()
    expect(screen.getByText((_, el) => el?.tagName === 'P' && /1 at school · 2 not marked/.test(el.textContent ?? ''))).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Scan cards/ })).toHaveAttribute('href', '/scan')

    await userEvent.selectOptions(screen.getByLabelText('Attendance for Ravi Rao'), 'LEAVE')
    await userEvent.click(screen.getByRole('button', { name: 'Mark everyone not marked as absent' }))
    await userEvent.click(screen.getByRole('button', { name: 'Save 2 changes' }))

    await waitFor(() => expect(mocked.markStaffDay).toHaveBeenCalled())
    expect(mocked.markStaffDay.mock.calls[0]![0]).toEqual({
      date: expect.any(String),
      entries: [{ staffId: 's2', status: 'LEAVE' }, { staffId: 's3', status: 'ABSENT' }],
    })
  })

  it('is read-only without staff_attendance:mark', async () => {
    auth.permissions = ['staff_attendance:read']
    renderPage()

    expect(await screen.findByLabelText('Attendance for Ravi Rao')).toBeDisabled()
    expect(screen.queryByRole('button', { name: /Save/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Scan cards/ })).not.toBeInTheDocument()
  })
})

describe('CheckinSettingsCard', () => {
  function renderCard() {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <ToastProvider>
          <CheckinSettingsCard />
        </ToastProvider>
      </QueryClientProvider>,
    )
  }
  const settings = { lateAfter: '09:15:00', requireLocation: false, radiusMeters: 200, requireNetwork: true, allowedNetworks: '', newCardsOnly: false }

  beforeEach(() => {
    vi.resetAllMocks()
  })

  it('offers the public address it sees in one tap', async () => {
    mocked.fetchCheckinSettings.mockResolvedValue({ ...settings, yourAddress: '103.21.4.7' })
    renderCard()

    expect(await screen.findByRole('button', { name: 'Add this connection (103.21.4.7)' })).toBeInTheDocument()
  }, 20_000)

  it('accept only the new ID cards: off until the admin turns it on, then saved', async () => {
    const user = userEvent.setup()
    mocked.fetchCheckinSettings.mockResolvedValue({ ...settings, requireNetwork: false })
    mocked.updateCheckinSettings.mockResolvedValue({ ...settings, requireNetwork: false, newCardsOnly: true })
    renderCard()

    const box = await screen.findByRole('checkbox', { name: 'Accept only the new staff ID cards' })
    expect(box).not.toBeChecked()
    expect(screen.getByText(/The old printed check-in cards then stop working/)).toBeInTheDocument()
    await user.click(box)
    await user.click(screen.getByRole('button', { name: 'Save check-in settings' }))
    await waitFor(() => expect(mocked.updateCheckinSettings).toHaveBeenCalledWith(expect.objectContaining({ newCardsOnly: true })))
  }, 20_000)

  it('does not offer a private address, and says why', async () => {
    mocked.fetchCheckinSettings.mockResolvedValue({ ...settings, yourAddress: '10.0.0.5' })
    renderCard()

    expect(await screen.findByRole('note')).toHaveTextContent('(10.0.0.5), a private address')
    expect(screen.queryByRole('button', { name: /Add this connection/ })).not.toBeInTheDocument()
  }, 20_000)
})
