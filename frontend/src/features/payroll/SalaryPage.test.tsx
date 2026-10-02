import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/payroll'
import type { SalaryMonth, SalarySlip } from '@/api/types'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { localMonth } from '@/lib/dates'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { SalarySlipPrintPage } from './print/SalarySlipPrintPage'
import { SalaryPage } from './SalaryPage'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))
vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ can: (p: string) => auth.permissions.includes(p) }),
}))
vi.mock('@/api/endpoints/payroll', () => ({
  fetchPayrollSettings: vi.fn(),
  updatePayrollSettings: vi.fn(),
  fetchSalaryMonth: vi.fn(),
  generateSalaries: vi.fn(),
  issueAllSlips: vi.fn(),
  addSlipLine: vi.fn(),
  removeSlipLine: vi.fn(),
  issueSlip: vi.fn(),
  paySlip: vi.fn(),
  cancelSlip: vi.fn(),
  deleteDraftSlip: vi.fn(),
  fetchSlipPrint: vi.fn(),
  fetchMonthPrint: vi.fn(),
  skipSlipLoan: vi.fn(),
  unskipSlipLoan: vi.fn(),
}))

const mocked = vi.mocked(api)

const SLIP: SalarySlip = {
  id: 'slip-1', slipNumber: 'SAL-2026-000001', period: '2026-08', status: 'DRAFT',
  staffId: 's1', employeeNumber: 'EMP-2026-000001', staffName: 'Priya Nair', designation: 'Teacher',
  department: 'Mathematics', photoUrl: null,
  dayBasis: 'CALENDAR_DAYS', latesPerDayCut: 0, basisDays: 31,
  presentDays: 23, lateDays: 1, halfDays: 0, absentDays: 2, leaveDays: 0, offDays: 5, unmarkedDays: 0,
  notEmployedDays: 0, cutDays: '2.0', paidDays: '29.0',
  basicSalary: '31000.00', attendanceCut: '2000.00', bonusTotal: '0.00', deductionTotal: '0.00',
  netPay: '29000.00', grossPay: '31000.00', totalDeduction: '2000.00', lines: [], skippedLoans: [],
  generatedAt: '2026-09-01T04:00:00Z', yours: false,
}

function month(slips: SalarySlip[]): SalaryMonth {
  const drafts = slips.filter((s) => s.status === 'DRAFT').length
  const issued = slips.filter((s) => s.status === 'ISSUED').length
  return {
    period: '2026-08', monthOver: true, eligible: 2,
    totals: { slips: slips.length, drafts, issued, paid: 0, netTotal: '29000.00', paidTotal: '0.00', unpaidTotal: '29000.00' },
    slips,
  }
}

function renderAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>
          <MemoryRouter initialEntries={[path]}>
            <Routes>
              <Route path="/payroll" element={<SalaryPage />} />
              <Route path="/print/salary-slip/:id" element={<SalarySlipPrintPage />} />
            </Routes>
          </MemoryRouter>
        </ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

describe('SalaryPage', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    auth.permissions = ['payroll:read', 'payroll:manage']
    mocked.fetchPayrollSettings.mockResolvedValue({ dayBasis: 'CALENDAR_DAYS', latesPerDayCut: 0 })
  })

  it('generates a month and says who was skipped and why', async () => {
    mocked.fetchSalaryMonth.mockResolvedValueOnce(month([])).mockResolvedValue(month([SLIP]))
    mocked.generateSalaries.mockResolvedValue({
      period: '2026-08', created: 1, refreshed: 0, locked: 0,
      skipped: [{ staffId: 's2', name: 'Ravi Rao', reason: 'No basic salary on their profile' }],
    })
    renderAt('/payroll')

    await userEvent.click(await screen.findByRole('button', { name: /Generate salary for/ }))

    expect(await screen.findByText('Ravi Rao: No basic salary on their profile')).toBeInTheDocument()
    expect(mocked.generateSalaries).toHaveBeenCalledWith(expect.stringMatching(/^\d{4}-\d{2}$/))
    expect(await screen.findByRole('button', { name: /Priya Nair, Draft, net pay ₹29,000.00/ })).toBeInTheDocument()
  }, 20_000)

  it('adds a bonus to a draft and issues it', async () => {
    mocked.fetchSalaryMonth.mockResolvedValue(month([SLIP]))
    const withBonus: SalarySlip = {
      ...SLIP, bonusTotal: '2000.00', netPay: '31000.00', grossPay: '33000.00',
      lines: [{ id: 'l1', kind: 'BONUS', label: 'Festival bonus', amount: '2000.00' }],
    }
    mocked.addSlipLine.mockResolvedValue(withBonus)
    mocked.issueSlip.mockResolvedValue({ ...withBonus, status: 'ISSUED' })
    renderAt('/payroll')

    await userEvent.click(await screen.findByRole('button', { name: /Priya Nair, Draft/ }))
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByText('2.0 days of pay, at basic ÷ 31 days in the month')).toBeInTheDocument()

    await userEvent.type(within(dialog).getByLabelText('What for'), 'Festival bonus')
    await userEvent.type(within(dialog).getByLabelText('Amount'), '2000')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Add' }))

    await waitFor(() => expect(mocked.addSlipLine).toHaveBeenCalledWith('slip-1', {
      kind: 'BONUS', label: 'Festival bonus', amount: '2000',
    }))
    expect(await within(dialog).findByText('₹31,000.00')).toBeInTheDocument()

    await userEvent.click(within(dialog).getByRole('button', { name: 'Issue slip' }))
    await waitFor(() => expect(mocked.issueSlip).toHaveBeenCalledWith('slip-1'))
  }, 20_000)

  it('marks an issued slip paid, asking for a reference for a bank transfer', async () => {
    const issued: SalarySlip = { ...SLIP, status: 'ISSUED' }
    mocked.fetchSalaryMonth.mockResolvedValue(month([issued]))
    mocked.paySlip.mockResolvedValue({ ...issued, status: 'PAID', paidOn: '2026-09-01', paymentMethod: 'BANK_TRANSFER' })
    renderAt('/payroll')

    await userEvent.click(await screen.findByRole('button', { name: /Priya Nair, Issued/ }))
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).queryByLabelText('What for')).not.toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: 'Mark paid' }))

    const record = within(dialog).getByRole('button', { name: 'Record payment' })
    expect(record).toBeDisabled()
    await userEvent.type(within(dialog).getByLabelText('Reference'), 'NEFT-778812')
    await userEvent.click(record)

    await waitFor(() => expect(mocked.paySlip).toHaveBeenCalledWith('slip-1', {
      paidOn: expect.any(String), method: 'BANK_TRANSFER', reference: 'NEFT-778812',
    }))
  }, 20_000)

  it('shows a loan repayment with the balance left, and skips it for the month', async () => {
    // The slip belongs to the month on screen, so the page takes the dialog's update.
    const withLoan: SalarySlip = {
      ...SLIP, period: localMonth(), deductionTotal: '2000.00', netPay: '27000.00', totalDeduction: '4000.00',
      lines: [{ id: 'l9', kind: 'DEDUCTION', label: 'Loan repayment LN-2026-000001', amount: '2000.00', loanId: 'loan-1', balanceAfter: '3000.00' }],
    }
    const skipped: SalarySlip = { ...SLIP, period: localMonth(), skippedLoans: [{ loanId: 'loan-1', loanNumber: 'LN-2026-000001' }] }
    mocked.fetchSalaryMonth.mockResolvedValueOnce(month([withLoan])).mockResolvedValue(month([skipped]))
    mocked.skipSlipLoan.mockResolvedValue(skipped)
    renderAt('/payroll')

    await userEvent.click(await screen.findByRole('button', { name: /Priya Nair, Draft/ }))
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByText('₹3,000.00 left on the loan after this month')).toBeInTheDocument()
    expect(within(dialog).queryByRole('button', { name: 'Remove Loan repayment LN-2026-000001' })).not.toBeInTheDocument()

    await userEvent.click(within(dialog).getByRole('button', { name: 'Skip Loan repayment LN-2026-000001 this month' }))

    await waitFor(() => expect(mocked.skipSlipLoan).toHaveBeenCalledWith('slip-1', 'loan-1'))
    expect(await within(dialog).findByText(/Loan LN-2026-000001 is not deducted this month/)).toBeInTheDocument()
  }, 20_000)

  it('does not offer to change or issue your own slip', async () => {
    mocked.fetchSalaryMonth.mockResolvedValue(month([{ ...SLIP, yours: true }]))
    renderAt('/payroll')

    await userEvent.click(await screen.findByRole('button', { name: /Priya Nair, Draft/ }))
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByText('This is your own salary slip. Someone else must change, issue or pay it.'))
      .toBeInTheDocument()
    expect(within(dialog).queryByRole('button', { name: 'Issue slip' })).not.toBeInTheDocument()
    expect(within(dialog).queryByLabelText('What for')).not.toBeInTheDocument()
  }, 20_000)

  it('is read-only with payroll:read alone', async () => {
    auth.permissions = ['payroll:read']
    mocked.fetchSalaryMonth.mockResolvedValue(month([SLIP]))
    renderAt('/payroll')

    await userEvent.click(await screen.findByRole('button', { name: /Priya Nair, Draft/ }))
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).queryByRole('button', { name: 'Issue slip' })).not.toBeInTheDocument()
    expect(within(dialog).queryByLabelText('What for')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Generate/ })).not.toBeInTheDocument()
    expect(screen.queryByText('Salary settings')).not.toBeInTheDocument()
  }, 20_000)
})

describe('SalarySlipPrintPage', () => {
  it('prints the slip with net pay in words, and marks a draft as not final', async () => {
    mocked.fetchSlipPrint.mockResolvedValue({
      school: { name: 'Green Valley School', city: 'Mysuru', hasLogo: false, currency: 'INR' },
      slips: [{ slip: SLIP, netInWords: 'Rupees Twenty Nine Thousand Only' }],
    })
    renderAt('/print/salary-slip/slip-1')

    expect(await screen.findByText('Rupees Twenty Nine Thousand Only')).toBeInTheDocument()
    expect(screen.getByText('Draft · not final')).toBeInTheDocument()
    expect(screen.getByText('Green Valley School')).toBeInTheDocument()
    expect(screen.getByText('Gross')).toBeInTheDocument()
    expect(screen.getAllByText('₹2,000.00').length).toBeGreaterThan(0)
  }, 20_000)
})
