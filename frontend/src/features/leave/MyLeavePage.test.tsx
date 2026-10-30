import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as leaveApi from '@/api/endpoints/leave'
import type { LeaveDetail } from '@/api/types'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { MyLeavePage } from './MyLeavePage'

const auth = vi.hoisted(() => ({ user: { staffMember: true } as Record<string, unknown>, permissions: ['leave:request'] }))
vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ user: auth.user, can: (p: string) => auth.permissions.includes(p) }),
}))

vi.mock('@/api/endpoints/leave', () => ({
  fetchMyLeave: vi.fn(),
  previewLeave: vi.fn(),
  askLeave: vi.fn(),
  cancelLeave: vi.fn(),
}))

const leave = vi.mocked(leaveApi)

const WAITING: LeaveDetail = {
  summary: {
    id: 'l-1', kind: 'STAFF', status: 'REQUESTED', staffId: 's-1', name: 'Kavitha Rao', staffType: 'TEACHING',
    leaveType: 'SICK', fromDate: '2026-11-09', toDate: '2026-11-11', halfDay: false, days: '3',
    requestedAt: '2026-10-27T10:00:00Z', yours: true, rerouted: false,
  },
  reason: 'Surgery follow-up',
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>
          <MemoryRouter>
            <MyLeavePage />
          </MemoryRouter>
        </ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  auth.user = { staffMember: true }
  auth.permissions = ['leave:request']
  leave.fetchMyLeave.mockResolvedValue({
    requests: [WAITING], taken: [{ leaveType: 'CASUAL', days: '2' }], yearLabel: '2026-2027', yearFrom: '2026-04-01', yearTo: '2027-03-31',
  })
})

describe('My leave', () => {
  it('counts the working days as the dates are picked, and sends with a reason', async () => {
    const user = userEvent.setup()
    leave.previewLeave.mockResolvedValue({ days: '3', skipped: [{ date: '2026-11-08', why: 'Sunday' }], problem: null })
    leave.askLeave.mockResolvedValue(WAITING)
    renderPage()

    expect(await screen.findByText('Taken in 2026-2027')).toBeInTheDocument()
    expect(screen.getByText('2 days')).toBeInTheDocument()
    expect(await screen.findByTestId('leave-preview')).toHaveTextContent('3 days of leave (8 Nov Sunday skipped)')

    const send = screen.getByRole('button', { name: 'Ask for leave' })
    expect(send).toBeDisabled()
    await user.selectOptions(screen.getByLabelText('Type'), 'SICK')
    await user.type(screen.getByLabelText(/^Reason/), 'Fever')
    await waitFor(() => expect(send).toBeEnabled())
    await user.click(send)

    await waitFor(() => expect(leave.askLeave).toHaveBeenCalled())
    expect(leave.askLeave.mock.calls[0]![0]).toMatchObject({ leaveType: 'SICK', halfDay: false, reason: 'Fever' })
  }, 20_000)

  it('says what would stop the request, and will not send it', async () => {
    const user = userEvent.setup()
    leave.previewLeave.mockResolvedValue({ days: '1', skipped: [], problem: 'You already have leave asked for on 9 Nov' })
    renderPage()

    expect(await screen.findByText('You already have leave asked for on 9 Nov')).toBeInTheDocument()
    await user.type(screen.getByLabelText(/^Reason/), 'Fever')
    expect(screen.getByRole('button', { name: 'Ask for leave' })).toBeDisabled()
  }, 20_000)

  it('lists your requests with the reason, and a waiting one can be withdrawn', async () => {
    const user = userEvent.setup()
    leave.previewLeave.mockResolvedValue({ days: '1', skipped: [], problem: null })
    leave.cancelLeave.mockResolvedValue({ ...WAITING, summary: { ...WAITING.summary, status: 'CANCELLED' } })
    renderPage()

    expect(await screen.findByText('9–11 Nov · 3 days · Sick')).toBeInTheDocument()
    expect(screen.getByText('Surgery follow-up')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Withdraw' }))
    const dialog = await screen.findByRole('dialog', { name: 'Withdraw this request?' })
    await user.click(within(dialog).getByRole('button', { name: 'Withdraw' }))
    await waitFor(() => expect(leave.cancelLeave).toHaveBeenCalledWith('l-1'))
  }, 20_000)

  it('an office-only login is told why there is no leave of its own, and pointed to the requests', async () => {
    auth.user = { staffMember: false }
    auth.permissions = ['leave:request', 'leave:approve']
    renderPage()
    expect(screen.getByText('This login is an office account')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Open leave requests' })).toHaveAttribute('href', '/leave/requests')
    expect(screen.queryByRole('button', { name: 'Ask for leave' })).not.toBeInTheDocument()
    expect(leave.fetchMyLeave).not.toHaveBeenCalled()
  })

  it('when nobody else could approve it, says so and records it straight away', async () => {
    leave.previewLeave.mockResolvedValue({ days: '1', skipped: [], problem: null, recordedDirectly: true })
    renderPage()
    expect(await screen.findByText('Nobody else approves leave in this school, so this will be recorded straight away.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Record leave' })).toBeInTheDocument()
  })
})
