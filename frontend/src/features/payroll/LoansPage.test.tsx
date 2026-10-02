import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/payroll'
import * as staffApi from '@/api/endpoints/staff'
import type { StaffLoan, StaffLoanDetail } from '@/api/types'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { LoansPage } from './LoansPage'
import { LoanReceiptPrintPage } from './print/LoanReceiptPrintPage'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))
vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ can: (p: string) => auth.permissions.includes(p) }),
}))
vi.mock('@/api/endpoints/payroll', () => ({
  fetchLoans: vi.fn(),
  fetchLoan: vi.fn(),
  requestLoan: vi.fn(),
  approveLoan: vi.fn(),
  rejectLoan: vi.fn(),
  cancelLoan: vi.fn(),
  repayLoan: vi.fn(),
  fetchLoanReceipt: vi.fn(),
}))
vi.mock('@/api/endpoints/staff', () => ({ fetchStaff: vi.fn() }))

const mocked = vi.mocked(api)
const mockedStaff = vi.mocked(staffApi)

const REQUESTED: StaffLoan = {
  id: 'loan-1', loanNumber: 'LN-2026-000001', status: 'REQUESTED', staffId: 's1', staffName: 'Priya Nair',
  employeeNumber: 'EMP-1', designation: 'Teacher', photoUrl: null, amount: '20000.00', instalment: '2000.00',
  startPeriod: '2026-10', reason: 'Medical expenses', repaid: '0.00', remaining: '20000.00',
  requestedAt: '2026-10-01T05:00:00Z', yours: false,
}

const APPROVED: StaffLoan = {
  ...REQUESTED, status: 'APPROVED', repaid: '4000.00', remaining: '16000.00',
  approvedAt: '2026-10-01T06:00:00Z', disbursedOn: '2026-10-01', disbursementMethod: 'CASH',
}

function detail(loan: StaffLoan, history: StaffLoanDetail['history'] = []): StaffLoanDetail {
  return { loan, history, skippedPeriods: [] }
}

function renderPage(path = '/payroll/loans') {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <MemoryRouter initialEntries={[path]}>
          <Routes>
            <Route path="/payroll/loans" element={<LoansPage />} />
            <Route path="/print/loan-receipt/:id" element={<LoanReceiptPrintPage />} />
          </Routes>
        </MemoryRouter>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

describe('LoansPage', () => {
  beforeEach(() => {
    vi.resetAllMocks()
  })

  it('lets a school admin approve a request and record how it was handed over', async () => {
    auth.permissions = ['payroll:read', 'payroll:manage', 'loan:approve']
    mocked.fetchLoans.mockResolvedValue([REQUESTED])
    mocked.fetchLoan.mockResolvedValue(detail(REQUESTED))
    mocked.approveLoan.mockResolvedValue(APPROVED)
    renderPage()

    await userEvent.click(await screen.findByRole('button', { name: /Priya Nair, LN-2026-000001, Waiting for approval/ }))
    const dialog = await screen.findByRole('dialog')
    await userEvent.click(await within(dialog).findByRole('button', { name: 'Approve' }))
    await userEvent.click(within(dialog).getByRole('button', { name: 'Approve and hand over ₹20,000.00' }))

    await waitFor(() => expect(mocked.approveLoan).toHaveBeenCalledWith('loan-1', {
      disbursedOn: expect.any(String), method: 'CASH', reference: undefined,
    }))
  }, 20_000)

  it('does not let even a school admin approve their own loan', async () => {
    auth.permissions = ['payroll:read', 'payroll:manage', 'loan:approve']
    const mine = { ...REQUESTED, yours: true }
    mocked.fetchLoans.mockResolvedValue([mine])
    mocked.fetchLoan.mockResolvedValue(detail(mine))
    renderPage()

    await userEvent.click(await screen.findByRole('button', { name: /Priya Nair/ }))
    const dialog = await screen.findByRole('dialog')
    expect(await within(dialog).findByText('This is your own loan. Someone else must approve it or record a repayment.'))
      .toBeInTheDocument()
    expect(within(dialog).queryByRole('button', { name: 'Approve' })).not.toBeInTheDocument()
    expect(within(dialog).queryByRole('button', { name: 'Reject' })).not.toBeInTheDocument()
  }, 20_000)

  it('does not let an accountant approve, but lets them withdraw a request', async () => {
    auth.permissions = ['payroll:read', 'payroll:manage']
    mocked.fetchLoans.mockResolvedValue([REQUESTED])
    mocked.fetchLoan.mockResolvedValue(detail(REQUESTED))
    renderPage()

    await userEvent.click(await screen.findByRole('button', { name: /Priya Nair/ }))
    const dialog = await screen.findByRole('dialog')
    expect(await within(dialog).findByRole('button', { name: 'Withdraw request' })).toBeInTheDocument()
    expect(within(dialog).queryByRole('button', { name: 'Approve' })).not.toBeInTheDocument()
    expect(within(dialog).queryByRole('button', { name: 'Reject' })).not.toBeInTheDocument()
  }, 20_000)

  it('shows every deduction with the balance after, and records a repayment by hand', async () => {
    auth.permissions = ['payroll:read', 'payroll:manage']
    mocked.fetchLoans.mockResolvedValue([APPROVED])
    mocked.fetchLoan.mockResolvedValue(detail(APPROVED, [
      { source: 'SALARY', period: '2026-10', date: '2026-10-31', slipNumber: 'SAL-2026-000004', slipStatus: 'ISSUED', amount: '2000.00', balanceAfter: '18000.00' },
      { source: 'CASH', date: '2026-11-05', reference: 'R-77', repaymentId: 'rep-0', receiptNumber: 'LR-2026-000001',
        amount: '2000.00', balanceAfter: '16000.00' },
    ]))
    mocked.repayLoan.mockResolvedValue({ id: 'rep-1', receiptNumber: 'LR-2026-000002', loan: { ...APPROVED, remaining: '6000.00' } })
    renderPage()

    await userEvent.click(await screen.findByRole('button', { name: /Priya Nair, LN-2026-000001, Being repaid, ₹16,000.00 left/ }))
    const dialog = await screen.findByRole('dialog')
    expect(await within(dialog).findByText('Salary SAL-2026-000004')).toBeInTheDocument()
    expect(within(dialog).getByText('By hand · LR-2026-000001 · R-77')).toBeInTheDocument()
    expect(within(dialog).getByRole('link', { name: 'Print receipt LR-2026-000001' }))
      .toHaveAttribute('href', '/print/loan-receipt/rep-0')
    expect(within(dialog).getByText('₹18,000.00')).toBeInTheDocument()

    await userEvent.click(within(dialog).getByRole('button', { name: 'Record repayment by hand' }))
    await userEvent.type(within(dialog).getByLabelText('Amount'), '10000')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Record repayment' }))

    await waitFor(() => expect(mocked.repayLoan).toHaveBeenCalledWith('loan-1', {
      amount: '10000', paidOn: expect.any(String), method: 'CASH', reference: undefined,
    }))
    // Straight after recording, the receipt is one tap away, as with fee payments.
    const bar = await within(dialog).findByRole('status')
    expect(bar).toHaveTextContent('Repayment recorded. Receipt LR-2026-000002.')
    expect(within(bar).getByRole('link', { name: 'Print receipt' })).toHaveAttribute('href', '/print/loan-receipt/rep-1')
  }, 20_000)

  it('prints a repayment receipt like a fee receipt: two copies, amount in words, who received it', async () => {
    mocked.fetchLoanReceipt.mockResolvedValue({
      school: { name: 'Green Valley School', city: 'Mysuru', hasLogo: false, currency: 'INR' },
      receiptNumber: 'LR-2026-000002', paidOn: '2026-11-05', staffName: 'Priya Nair', employeeNumber: 'EMP-1',
      designation: 'Teacher', loanNumber: 'LN-2026-000001', loanAmount: '20000.00', amount: '10000.00',
      amountInWords: 'Rupees Ten Thousand Only', method: 'BANK_TRANSFER', reference: 'NEFT-2002',
      receivedByName: 'Meena Rao', leftAfter: '6000.00',
    })
    renderPage('/print/loan-receipt/rep-1')

    const staffCopy = await screen.findByRole('region', { name: 'Staff copy' })
    expect(screen.getByRole('region', { name: 'School copy' })).toBeInTheDocument()
    expect(within(staffCopy).getByText('Loan repayment receipt')).toBeInTheDocument()
    expect(within(staffCopy).getByText('LN-2026-000001')).toBeInTheDocument()
    expect(within(staffCopy).getByText('₹10,000.00')).toBeInTheDocument()
    expect(within(staffCopy).getByText('Rupees Ten Thousand Only')).toBeInTheDocument()
    expect(within(staffCopy).getByText('Meena Rao')).toBeInTheDocument()
    expect(within(staffCopy).getByText('Authorised signature')).toBeInTheDocument()
  }, 20_000)

  it('records a new loan over a number of months', async () => {
    auth.permissions = ['payroll:read', 'payroll:manage']
    mocked.fetchLoans.mockResolvedValue([])
    mockedStaff.fetchStaff.mockResolvedValue({
      content: [{ id: 's1', employeeNumber: 'EMP-1', firstName: 'Priya', lastName: 'Nair', fullName: 'Priya Nair',
        designation: 'Teacher', staffType: 'TEACHING', status: 'ACTIVE', phone: '+919000000001', hasLogin: false }],
      page: 0, size: 100, totalElements: 1, totalPages: 1, first: true, last: true,
    } as never)
    mocked.requestLoan.mockResolvedValue(REQUESTED)
    renderPage()

    await userEvent.click(await screen.findByRole('button', { name: 'New loan' }))
    const dialog = await screen.findByRole('dialog')
    await userEvent.selectOptions(await within(dialog).findByLabelText('Staff member'), 's1')
    await userEvent.type(within(dialog).getByLabelText('Amount'), '20000')
    await userEvent.type(within(dialog).getByLabelText('Reason'), 'Medical expenses')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Record request' }))

    await waitFor(() => expect(mocked.requestLoan).toHaveBeenCalledWith({
      staffId: 's1', amount: '20000', months: 10, startPeriod: expect.stringMatching(/^\d{4}-\d{2}$/), reason: 'Medical expenses',
    }))
  }, 20_000)
})
