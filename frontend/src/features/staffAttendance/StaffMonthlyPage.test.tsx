import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/staffAttendance'
import type { StaffMonth } from '@/api/types'
import { StaffMonthlyPage } from './StaffMonthlyPage'

/* Staff monthly attendance (owner, 2026-11-06), like the students'. Written, not run. */

vi.mock('@/api/endpoints/staffAttendance', () => ({ fetchStaffMonth: vi.fn() }))
const staff = vi.mocked(api)

const MONTH: StaffMonth = {
  month: '2026-11', from: '2026-11-01', to: '2026-11-03', dates: ['2026-11-01', '2026-11-02', '2026-11-03'],
  schoolDays: 2, schoolDaysSoFar: 2,
  rows: [
    { staffId: 'a', employeeNumber: 'E1', name: 'Arvind Iyengar', designation: 'TGT Science',
      days: [{ date: '2026-11-01', status: null, working: false }, { date: '2026-11-02', status: 'PRESENT', working: true },
        { date: '2026-11-03', status: 'HALF_DAY', working: true }],
      present: 1, late: 0, halfDay: 1, absent: 0, leave: 0, countedDays: 2, percentage: '75.00' },
    { staffId: 'b', employeeNumber: 'E2', name: 'Deepak Chauhan', designation: 'PRT',
      days: [{ date: '2026-11-01', status: null, working: false }, { date: '2026-11-02', status: null, working: true },
        { date: '2026-11-03', status: null, working: true }],
      present: 0, late: 0, halfDay: 0, absent: 0, leave: 0, countedDays: 0, percentage: null },
  ],
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      {/* The page shows toasts (its Excel download): the app wraps every page in this. */}
      <ToastProvider>
        <MemoryRouter>
          <StaffMonthlyPage />
        </MemoryRouter>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  staff.fetchStaffMonth.mockResolvedValue(MONTH)
})

describe('Staff monthly attendance', () => {
  it('shows each person by day, with a percentage, and "Not marked" for someone with nothing marked', async () => {
    renderPage()
    expect((await screen.findAllByText('Arvind Iyengar')).length).toBeGreaterThan(0)
    expect(screen.getAllByText('75.00%').length).toBeGreaterThan(0)
    expect(screen.getAllByText('Not marked').length).toBeGreaterThan(0)
    expect(screen.queryByText('0.00%')).not.toBeInTheDocument()
    expect(screen.getByText('2 school days')).toBeInTheDocument()
  })
})
