import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as leaveApi from '@/api/endpoints/leave'
import type { LeaveSummary } from '@/api/types'
import { Sidebar } from '@/components/layout/Sidebar'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { LeaveRequestsCard } from './LeaveRequestsCard'
import { clashLine, leaveDates, leaveLine } from './labels'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({
    user: { schoolName: 'Green Valley', permissions: auth.permissions },
    can: (permission: string) => auth.permissions.includes(permission),
  }),
}))
vi.mock('@/api/endpoints/leave', () => ({
  fetchLeaveRequests: vi.fn(),
  fetchLeaveRequest: vi.fn(),
  approveLeave: vi.fn(),
  rejectLeave: vi.fn(),
}))

const leave = vi.mocked(leaveApi)

function row(over: Partial<LeaveSummary>): LeaveSummary {
  return {
    id: 'l-1', kind: 'STAFF', status: 'REQUESTED', staffId: 's-1', name: 'Kavitha Rao', designation: 'Teacher',
    staffType: 'TEACHING', photoUrl: null, leaveType: 'SICK', fromDate: '2026-11-09', toDate: '2026-11-11',
    halfDay: false, days: '3', cutShortOn: null, requestedAt: '2026-10-27T10:00:00Z', clash: null, yours: false, rerouted: false,
    ...over,
  }
}

const KAVITHA = row({ clash: { date: '2026-11-09', others: 2, teaching: true } })
const FARIDA = row({ id: 'l-2', name: 'Farida Shaikh', staffType: 'NON_TEACHING', leaveType: 'PERSONAL', fromDate: '2026-11-10', toDate: '2026-11-10', days: '1' })

function renderCard({ withMenu = false } = {}) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>
          <MemoryRouter>
            {withMenu && <Sidebar />}
            <LeaveRequestsCard />
          </MemoryRouter>
        </ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  window.localStorage.clear()
  auth.permissions = ['leave:approve', 'leave:request', 'staff:read', 'staff_attendance:read']
})

describe('The leave card on the dashboard', () => {
  it('lists each waiting request: name, dates, working days, type and the clash; never the reason', async () => {
    leave.fetchLeaveRequests.mockResolvedValue([KAVITHA, FARIDA])
    renderCard()

    const card = await screen.findByTestId('leave-card')
    const rows = await within(card).findAllByTestId('leave-row')
    expect(rows).toHaveLength(2)
    expect(within(rows[0]!).getByText('9–11 Nov · 3 days · Sick')).toBeInTheDocument()
    expect(within(rows[0]!).getByText('2 other teachers on leave Mon, 9 Nov')).toBeInTheDocument()
    expect(within(rows[1]!).getByText('10 Nov · 1 day · Personal')).toBeInTheDocument()
    expect(within(card).getByRole('heading', { name: 'Leave requests 2 waiting' })).toBeInTheDocument()
    expect(within(card).getByRole('link', { name: 'View all leave requests' })).toHaveAttribute('href', '/leave/requests')
    // The rows come from the list, which has no reason, and nothing fetches the detail.
    expect(leave.fetchLeaveRequest).not.toHaveBeenCalled()
    expect(within(card).queryByText(/reason/i)).not.toBeInTheDocument()
  })

  it('approving takes the row away at once, and the count on the card and in the menu go down', async () => {
    const user = userEvent.setup()
    leave.fetchLeaveRequests.mockResolvedValueOnce([KAVITHA, FARIDA]).mockResolvedValue([FARIDA])
    leave.approveLeave.mockResolvedValue({ summary: { ...KAVITHA, status: 'APPROVED' }, reason: 'x' })
    // An office admin's long menu, which folds: People is closed, so its heading carries the count.
    auth.permissions = [...auth.permissions, 'student:read', 'academics:read', 'attendance:read', 'invoice:read',
      'fee:collect', 'report:financial', 'school:read', 'payroll:read']
    renderCard({ withMenu: true })

    const card = await screen.findByTestId('leave-card')
    await within(card).findAllByTestId('leave-row')
    expect(screen.getByTestId('group-count')).toHaveTextContent('2 waiting')
    expect(screen.getByRole('button', { name: 'People 2 waiting' })).toHaveAttribute('aria-expanded', 'false')

    await user.click(within(card).getByRole('button', { name: 'Approve leave for Kavitha Rao' }))
    expect(leave.approveLeave).toHaveBeenCalledWith('l-1')
    await waitFor(() => expect(within(card).getAllByTestId('leave-row')).toHaveLength(1))
    expect(within(card).queryByText('Kavitha Rao')).not.toBeInTheDocument()
    expect(screen.getByTestId('group-count')).toHaveTextContent('1 waiting')

    // Opened, the count sits beside the item itself.
    await user.click(screen.getByRole('button', { name: 'People 1 waiting' }))
    expect(screen.getByRole('link', { name: 'Leave requests 1 waiting' })).toHaveAttribute('href', '/leave/requests')
  })

  it('rejecting asks for a short reason first, sends it, and takes the row away', async () => {
    const user = userEvent.setup()
    leave.fetchLeaveRequests.mockResolvedValueOnce([KAVITHA, FARIDA]).mockResolvedValue([KAVITHA])
    leave.rejectLeave.mockResolvedValue({ summary: { ...FARIDA, status: 'REJECTED' }, reason: 'x', decisionNote: 'Exams' })
    renderCard()

    const card = await screen.findByTestId('leave-card')
    await within(card).findAllByTestId('leave-row')
    await user.click(within(card).getByRole('button', { name: 'Reject leave for Farida Shaikh' }))

    const dialog = await screen.findByRole('dialog', { name: 'Reject leave for Farida Shaikh?' })
    const reject = within(dialog).getByRole('button', { name: 'Reject' })
    expect(reject).toBeDisabled()
    await user.type(within(dialog).getByLabelText(/Reason/), 'Exams that week')
    await user.click(reject)

    expect(leave.rejectLeave).toHaveBeenCalledWith('l-2', 'Exams that week')
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    await waitFor(() => expect(within(card).getAllByTestId('leave-row')).toHaveLength(1))
  }, 20_000)

  it('says so when nothing is waiting', async () => {
    leave.fetchLeaveRequests.mockResolvedValue([])
    renderCard()
    expect(await screen.findByText('No leave requests waiting.')).toBeInTheDocument()
  })

  it('your own request is listed but has no buttons: someone else decides', async () => {
    leave.fetchLeaveRequests.mockResolvedValue([row({ yours: true, name: 'Usha Menon' })])
    renderCard()
    expect(await screen.findByText('Yours: someone else decides')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Approve leave/ })).not.toBeInTheDocument()
  })
})

describe('How leave is written', () => {
  it('dates, days and the clash, in a few words', () => {
    expect(leaveDates('2026-11-09', '2026-11-09')).toBe('9 Nov')
    expect(leaveDates('2026-11-30', '2026-12-02')).toBe('30 Nov – 2 Dec')
    expect(leaveLine(row({ fromDate: '2026-11-10', toDate: '2026-11-10', days: '0.5', halfDay: true, leaveType: 'CASUAL' })))
      .toBe('10 Nov · Half day · Casual')
    expect(clashLine(row({ clash: { date: '2026-11-09', others: 1, teaching: false } }))).toBe('1 other member of staff on leave Mon, 9 Nov')
    expect(clashLine(row({ clash: null }))).toBeNull()
  })
})
