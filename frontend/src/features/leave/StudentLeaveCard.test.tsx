import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as leaveApi from '@/api/endpoints/leave'
import type { LeaveSummary } from '@/api/types'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { StudentLeaveCard } from './StudentLeaveCard'
import { clashLine } from './labels'

vi.mock('@/api/endpoints/leave', () => ({
  fetchStudentLeaveBoard: vi.fn(),
  fetchStudentLeave: vi.fn(),
  approveStudentLeave: vi.fn(),
  rejectStudentLeave: vi.fn(),
  fetchLeaveRequests: vi.fn(),
  fetchLeaveRequest: vi.fn(),
  approveLeave: vi.fn(),
  rejectLeave: vi.fn(),
}))

const leave = vi.mocked(leaveApi)

function child(over: Partial<LeaveSummary>): LeaveSummary {
  return {
    id: 'k-1', kind: 'STUDENT', status: 'REQUESTED', studentId: 'st-1', name: 'Asha Rao', designation: 'Grade 5 - A',
    leaveType: 'SICK', fromDate: '2026-11-09', toDate: '2026-11-10', halfDay: false, days: '2',
    requestedAt: '2026-10-27T10:00:00Z', clash: { date: '2026-11-09', others: 3, teaching: false, group: 'Grade 5 - A' },
    yours: false, rerouted: false, ...over,
  }
}

function renderCard() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>
          <MemoryRouter>
            <StudentLeaveCard />
          </MemoryRouter>
        </ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
})

describe('The student leave card', () => {
  it("a class teacher's card: the class, each child's row with the class clash, and no reason", async () => {
    leave.fetchStudentLeaveBoard.mockResolvedValue({ classTeacherOf: ['Grade 5 - A'], requests: [child({})] })
    renderCard()

    const card = await screen.findByTestId('student-leave-card')
    expect(within(card).getByText('Class teacher of Grade 5 - A')).toBeInTheDocument()
    expect(within(card).getByText('Grade 5 - A · 9–10 Nov · 2 days · Sick')).toBeInTheDocument()
    expect(within(card).getByText('3 others in Grade 5 - A on leave Mon, 9 Nov')).toBeInTheDocument()
    expect(within(card).getByRole('heading', { name: 'Student leave requests 1 waiting' })).toBeInTheDocument()
    expect(leave.fetchStudentLeave).not.toHaveBeenCalled()
  })

  it('approving calls the student endpoint and leaves the short empty message', async () => {
    const user = userEvent.setup()
    leave.fetchStudentLeaveBoard.mockResolvedValueOnce({ classTeacherOf: ['Grade 5 - A'], requests: [child({})] })
      .mockResolvedValue({ classTeacherOf: ['Grade 5 - A'], requests: [] })
    leave.approveStudentLeave.mockResolvedValue({ summary: { ...child({}), status: 'APPROVED' }, reason: 'x' })
    renderCard()

    const card = await screen.findByTestId('student-leave-card')
    await user.click(within(card).getByRole('button', { name: 'Approve leave for Asha Rao' }))
    expect(leave.approveStudentLeave).toHaveBeenCalledWith('k-1')
    expect(leave.approveLeave).not.toHaveBeenCalled()
    await waitFor(() => expect(within(card).getByText('No leave requests waiting.')).toBeInTheDocument())
  })

  it('for the principal: only when something came to them, marked as sent past an absent class teacher', async () => {
    leave.fetchStudentLeaveBoard.mockResolvedValue({ classTeacherOf: [], requests: [child({ rerouted: true, name: 'Tara Rao' })] })
    renderCard()
    const card = await screen.findByTestId('student-leave-card')
    expect(within(card).getByText('Class teacher away: sent to you')).toBeInTheDocument()
  })

  it('nobody to decide for, and no class of their own: no card at all', async () => {
    leave.fetchStudentLeaveBoard.mockResolvedValue({ classTeacherOf: [], requests: [] })
    renderCard()
    await waitFor(() => expect(leave.fetchStudentLeaveBoard).toHaveBeenCalled())
    expect(screen.queryByTestId('student-leave-card')).not.toBeInTheDocument()
  })

  it('the clash for one other child reads in the singular', () => {
    expect(clashLine(child({ clash: { date: '2026-11-09', others: 1, teaching: false, group: 'Grade 5 - A' } })))
      .toBe('1 other in Grade 5 - A on leave Mon, 9 Nov')
  })
})
