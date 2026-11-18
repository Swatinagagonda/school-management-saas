import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as academicsApi from '@/api/endpoints/academics'
import * as attendanceApi from '@/api/endpoints/attendance'
import type { RegisterResponse } from '@/api/types'
import { localMonth } from '@/lib/dates'
import { AttendanceRegisterPage } from './AttendanceRegisterPage'

/* The monthly register (owner, 2026-11-06): nothing marked is "Not marked", never a red 0.00%. Written, not run. */

vi.mock('@/api/endpoints/attendance', () => ({ fetchRegister: vi.fn() }))
vi.mock('@/api/endpoints/academics', () => ({ fetchSections: vi.fn() }))

const register = vi.mocked(attendanceApi)
const academics = vi.mocked(academicsApi)

function response(days: string[], marked: boolean): RegisterResponse {
  return {
    sectionId: 's', sectionName: 'Class 2 - A', from: days[0]!, to: days[days.length - 1]!, dates: days, schoolDays: days.length,
    rows: [{
      studentId: 'st', admissionNumber: 'A1', studentName: 'Ananya Kulkarni', rollNumber: '1',
      days: days.map((date) => ({ date, status: marked ? 'PRESENT' : null, working: true, holiday: false })),
      presentDays: marked ? days.length : 0, absentDays: 0, lateDays: 0, halfDays: 0, excusedDays: 0,
      countedDays: marked ? days.length : 0, percentage: marked ? '100.00' : '0.00',
    }],
  }
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      {/* The page shows toasts (its Excel download): the app wraps every page in this. */}
      <ToastProvider>
        <MemoryRouter>
          <AttendanceRegisterPage />
        </MemoryRouter>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  academics.fetchSections.mockResolvedValue([{ id: 's', name: 'A', displayName: 'Class 2 - A' }] as never)
})

describe('Monthly attendance', () => {
  it('shows "Not marked" instead of a red 0.00% for a student with no attendance', async () => {
    register.fetchRegister.mockResolvedValue(response(['2026-11-02', '2026-11-03'], false))
    const user = userEvent.setup()
    renderPage()
    // The sections load after the dropdown shows: wait for the option, then choose it.
    await screen.findByRole('option', { name: 'Class 2 - A' })
    await user.selectOptions(await screen.findByLabelText(/Section/), 's')

    expect((await screen.findAllByText(/Not marked|—/)).length).toBeGreaterThan(0)
    expect(screen.queryByText('0.00%')).not.toBeInTheDocument()
  })

  it('a month still to come says so, and cannot be chosen past this month', async () => {
    register.fetchRegister.mockResolvedValue(response(['2099-12-01', '2099-12-02'], false))
    const user = userEvent.setup()
    renderPage()
    // The sections load after the dropdown shows: wait for the option, then choose it.
    await screen.findByRole('option', { name: 'Class 2 - A' })
    await user.selectOptions(await screen.findByLabelText(/Section/), 's')

    expect(await screen.findByText(/This month has not started yet/)).toBeInTheDocument()
    expect(screen.getByLabelText(/Month/)).toHaveAttribute('max', localMonth())
  })
})
