import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/staffAttendance'
import type { StaffDayBoard } from '@/api/types'
import { ToastProvider } from '@/components/ui/ToastProvider'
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
      checkInAt: '2026-09-29T03:20:00Z', source: 'QR' },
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
