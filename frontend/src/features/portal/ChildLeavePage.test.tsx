import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as leaveApi from '@/api/endpoints/leave'
import type { LeaveDetail } from '@/api/types'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { ChildLeavePage } from './ChildLeavePage'

vi.mock('@/api/endpoints/leave', () => ({
  fetchChildLeave: vi.fn(),
  previewChildLeave: vi.fn(),
  askChildLeave: vi.fn(),
  cancelChildLeave: vi.fn(),
}))

const leave = vi.mocked(leaveApi)

const APPROVED: LeaveDetail = {
  summary: {
    id: 'k-1', kind: 'STUDENT', status: 'APPROVED', studentId: 'st-1', name: 'Asha Rao', designation: 'Grade 5 - A',
    leaveType: 'FAMILY', fromDate: '2099-11-09', toDate: '2099-11-10', halfDay: false, days: '2',
    requestedAt: '2026-10-27T10:00:00Z', yours: true, rerouted: false,
  },
  reason: 'Cousin’s wedding',
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>
          <MemoryRouter initialEntries={['/portal/children/st-1/leave']}>
            <Routes>
              <Route path="/portal/children/:childId/leave" element={<ChildLeavePage />} />
            </Routes>
          </MemoryRouter>
        </ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  leave.fetchChildLeave.mockResolvedValue([APPROVED])
})

describe("A parent asking for their child's leave", () => {
  it('counts the school days, then sends for this child: whole days, a family type', async () => {
    const user = userEvent.setup()
    leave.previewChildLeave.mockResolvedValue({ days: '2', skipped: [{ date: '2026-11-08', why: 'Sunday' }], problem: null })
    leave.askChildLeave.mockResolvedValue(APPROVED)
    renderPage()

    await waitFor(() => expect(screen.getByTestId('leave-preview')).toHaveTextContent('2 days of school (8 Nov Sunday skipped)'))
    expect(screen.getByRole('option', { name: 'Family event' })).toBeInTheDocument()
    expect(screen.queryByRole('option', { name: 'Casual' })).not.toBeInTheDocument()

    await user.selectOptions(screen.getByLabelText('Type'), 'FAMILY')
    await user.type(screen.getByLabelText(/^Reason/), 'Wedding')
    await user.click(screen.getByRole('button', { name: 'Ask for leave' }))
    await waitFor(() => expect(leave.askChildLeave).toHaveBeenCalled())
    expect(leave.askChildLeave.mock.calls[0]![0]).toBe('st-1')
    expect(leave.askChildLeave.mock.calls[0]![1]).toMatchObject({ leaveType: 'FAMILY', reason: 'Wedding' })
  }, 20_000)

  it('says what would stop it and does not send', async () => {
    const user = userEvent.setup()
    leave.previewChildLeave.mockResolvedValue({ days: '1', skipped: [], problem: 'Sick leave can be asked for up to 3 days back' })
    renderPage()
    expect(await screen.findByText('Sick leave can be asked for up to 3 days back')).toBeInTheDocument()
    await user.type(screen.getByLabelText(/^Reason/), 'Fever')
    expect(screen.getByRole('button', { name: 'Ask for leave' })).toBeDisabled()
  }, 20_000)

  it('lists the requests; approved leave not yet taken can be called off', async () => {
    const user = userEvent.setup()
    leave.previewChildLeave.mockResolvedValue({ days: '1', skipped: [], problem: null })
    leave.cancelChildLeave.mockResolvedValue({ ...APPROVED, summary: { ...APPROVED.summary, status: 'CANCELLED' } })
    renderPage()

    expect(await screen.findByText('Approved')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Call off' }))
    const dialog = await screen.findByRole('dialog', { name: 'Call off this leave?' })
    await user.click(within(dialog).getByRole('button', { name: 'Call off' }))
    await waitFor(() => expect(leave.cancelChildLeave).toHaveBeenCalledWith('st-1', 'k-1'))
  }, 20_000)
})
