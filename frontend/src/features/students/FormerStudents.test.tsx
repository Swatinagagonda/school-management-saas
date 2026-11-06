import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as financeApi from '@/api/endpoints/finance'
import * as schoolAdminApi from '@/api/endpoints/schoolAdmin'
import * as studentsApi from '@/api/endpoints/students'
import type { InvoiceSummary } from '@/api/types'
import { FormerStudentsPage } from './FormerStudentsPage'
import { LeaveSchoolDialog } from './LeaveSchoolDialog'

vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => ({ can: () => true }) }))
vi.mock('@/hooks/useDebounced', () => ({ useDebounced: (value: string) => value }))
vi.mock('@/api/endpoints/students', () => ({ fetchStudents: vi.fn(), changeStudentStatus: vi.fn() }))
vi.mock('@/api/endpoints/schoolAdmin', () => ({ fetchSessions: vi.fn() }))
vi.mock('@/api/endpoints/finance', () => ({ fetchStudentInvoices: vi.fn() }))

function renderIt(node: React.ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(<QueryClientProvider client={client}><MemoryRouter>{node}</MemoryRouter></QueryClientProvider>)
}

const bill = (balance: string, status: InvoiceSummary['status'] = 'OVERDUE') => ({ balanceAmount: balance, netAmount: '4300.00', status }) as InvoiceSummary

beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(schoolAdminApi.fetchSessions).mockResolvedValue([
    { id: 'y26', name: '2026-27', startDate: '2026-04-01', endDate: '2027-03-31', current: true },
  ])
  vi.mocked(studentsApi.fetchStudents).mockResolvedValue({
    content: [{ id: 'st1', fullName: 'Ravi Rao', admissionNumber: 'ADM-7', status: 'TRANSFERRED', leftOn: '2026-10-31', leavingReason: 'Family moved' }],
    page: 0, size: 25, totalElements: 1, totalPages: 1, first: true, last: true,
  } as never)
  vi.mocked(studentsApi.changeStudentStatus).mockResolvedValue({} as never)
})

describe('Former students', () => {
  it('lists those who left, and narrows by the year they left and by name', async () => {
    const user = userEvent.setup()
    renderIt(<FormerStudentsPage />)
    expect(await screen.findByRole('link', { name: 'Ravi Rao' })).toHaveAttribute('href', '/students/st1')
    expect(screen.getByText(/ADM-7 · left 31-10-2026 · Family moved/)).toBeInTheDocument()
    expect(studentsApi.fetchStudents).toHaveBeenCalledWith(expect.objectContaining({ former: true }))

    await user.selectOptions(await screen.findByLabelText('Year left'), 'y26')
    expect(studentsApi.fetchStudents).toHaveBeenLastCalledWith(expect.objectContaining({ leftFrom: '2026-04-01', leftTo: '2027-03-31' }))
    await user.type(screen.getByLabelText('Find by name or admission number'), 'ADM-7')
    expect(studentsApi.fetchStudents).toHaveBeenLastCalledWith(expect.objectContaining({ search: 'ADM-7' }))
  })
})

describe('Marking a student as left', () => {
  it('warns about unpaid fees without blocking, and saves the status, day and reason', async () => {
    vi.mocked(financeApi.fetchStudentInvoices).mockResolvedValue([bill('3800.00'), bill('0.00', 'PAID'), bill('4300.00')])
    const user = userEvent.setup()
    renderIt(<LeaveSchoolDialog student={{ id: 'st1', fullName: 'Ravi Rao' }} initialStatus="TRANSFERRED" open onClose={() => {}} />)

    expect(await screen.findByText(/₹8,100.00 is still unpaid on 2 fee bills/)).toBeInTheDocument()
    await user.clear(screen.getByLabelText('Date left'))
    await user.type(screen.getByLabelText('Date left'), '2026-10-31')
    await user.type(screen.getByLabelText('Reason'), 'Family moved')
    await user.click(screen.getByRole('button', { name: 'Mark as Transferred' }))
    expect(studentsApi.changeStudentStatus).toHaveBeenCalledWith('st1', { status: 'TRANSFERRED', leftOn: '2026-10-31', reason: 'Family moved' })
  })

  it('says nothing about fees when all are paid', async () => {
    vi.mocked(financeApi.fetchStudentInvoices).mockResolvedValue([bill('0.00', 'PAID')])
    renderIt(<LeaveSchoolDialog student={{ id: 'st1', fullName: 'Ravi Rao' }} open onClose={() => {}} />)
    await screen.findByRole('button', { name: 'Mark as Withdrawn' })
    expect(screen.queryByText(/still unpaid/)).not.toBeInTheDocument()
  })
})
