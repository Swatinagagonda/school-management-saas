import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as financeApi from '@/api/endpoints/finance'
import * as studentsApi from '@/api/endpoints/students'
import type { InvoiceSummary, StudentSummary } from '@/api/types'
import { FeeCollectionPage } from './FeeCollectionPage'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))
vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => ({ can: (p: string) => auth.permissions.includes(p) }) }))
vi.mock('@/hooks/useDebounced', () => ({ useDebounced: (value: string) => value }))
vi.mock('@/api/endpoints/students', () => ({ fetchStudents: vi.fn(), fetchStudent: vi.fn() }))
vi.mock('@/api/endpoints/finance', () => ({
  fetchBillingCheck: vi.fn(),
  fetchStudentFeeSummary: vi.fn(),
  fetchStudentInvoices: vi.fn(),
  fetchStudentPayments: vi.fn(),
  previewPayAhead: vi.fn(),
  recordPayment: vi.fn(),
  recordPaymentAhead: vi.fn(),
}))

const asha = {
  id: 'st1', admissionNumber: 'ADM-1', fullName: 'Asha Rao', className: 'Grade 5', sectionName: 'A',
  primaryGuardianName: 'Ramesh Rao', primaryGuardianRelationship: 'FATHER',
} as StudentSummary
const bill = (id: string, period: string, net: string, balance: string, status: InvoiceSummary['status']): InvoiceSummary => ({
  id, invoiceNumber: `INV-${id}`, studentId: 'st1', studentName: 'Asha Rao', admissionNumber: 'ADM-1', billingPeriod: period,
  dueDate: `${period}-10`, discountAmount: '0.00', fineAmount: '0.00', netAmount: net, paidAmount: '0.00', balanceAmount: balance,
  status, fineWaived: false,
})

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter><FeeCollectionPage /></MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  auth.permissions = ['fee:collect']
  vi.mocked(studentsApi.fetchStudents).mockResolvedValue({ content: [asha], totalElements: 1 } as never)
  vi.mocked(financeApi.fetchStudentPayments).mockResolvedValue([])
  vi.mocked(financeApi.fetchBillingCheck).mockResolvedValue([])
  vi.mocked(financeApi.fetchStudentInvoices).mockResolvedValue([
    bill('3', '2026-10', '2500.00', '2500.00', 'ISSUED'),
    bill('1', '2026-08', '2500.00', '0.00', 'PAID'),
    bill('2', '2026-09', '2500.00', '1000.00', 'PARTIALLY_PAID'),
  ])
  vi.mocked(financeApi.fetchStudentFeeSummary).mockResolvedValue({
    yearly: false, defaultPlan: 'MONTHLY', billedThisYear: '7500.00', paidThisYear: '4000.00', dueNow: '3500.00',
    nextDueDate: '2026-09-10', sessionName: '2026-2027', yearEnd: '2027-03',
  })
  vi.mocked(studentsApi.fetchStudent).mockResolvedValue({
    guardians: [
      { id: 'g2', fullName: 'Sita Rao', relationship: 'MOTHER', primary: false },
      { id: 'g1', fullName: 'Ramesh Rao', relationship: 'FATHER', primary: true },
    ],
  } as never)
  vi.mocked(financeApi.previewPayAhead).mockResolvedValue({
    fromMonth: '2026-11', toMonth: '2027-03', monthsAhead: 5, totalToPay: '16000.00', yearCovered: false,
  })
})

async function pickAsha(user: ReturnType<typeof userEvent.setup>) {
  await user.type(screen.getByLabelText('Find a student'), 'As')
  const result = await screen.findByRole('button', { name: /Asha Rao/ })
  expect(result).toHaveTextContent('Grade 5 A · Father: Ramesh Rao')
  await user.click(result)
}

describe('Fee collection', () => {
  it('shows class, section and parent; the fee summary; the fees due now first, or a part payment', async () => {
    const user = userEvent.setup()
    renderPage()
    await pickAsha(user)
    expect(screen.queryByRole('button', { name: /Asha Rao/ })).not.toBeInTheDocument()
    expect(await screen.findByText(/Grade 5 A · Father: Ramesh Rao · ADM-1/)).toBeInTheDocument()
    const summary = await screen.findByRole('region', { name: 'Fees for this family' })
    expect(summary).toHaveTextContent('Fee summary · 2026-2027')
    expect(summary).toHaveTextContent('Paid so far₹4,000.00')
    expect(screen.getByRole('radio', { name: /Fees due now/ })).toBeChecked()
    expect(screen.getByText('Still due after this').parentElement).toHaveTextContent('₹0.00')
    await user.click(screen.getByRole('radio', { name: /Enter an amount/ }))
    await user.type(screen.getByLabelText('Amount'), '500')
    expect(screen.getByText('Still due after this').parentElement).toHaveTextContent('₹3,000.00')
    // An accountant takes no more than is due, and sees no "Full school year".
    expect(screen.queryByRole('radio', { name: /Full school year/ })).not.toBeInTheDocument()
  })

  it('money brought by lists the guardians, the main one first, and goes on the payment', async () => {
    vi.mocked(financeApi.recordPayment).mockResolvedValue({ id: 'pay-1', receiptNumber: 'RCP-1' } as never)
    vi.spyOn(window, 'open').mockReturnValue(null)
    const user = userEvent.setup()
    renderPage()
    await pickAsha(user)
    const brought = await screen.findByLabelText('Money brought by')
    expect(within(brought).getAllByRole('option').map((o) => o.textContent)).toEqual(['Ramesh Rao (Father)', 'Sita Rao (Mother)'])
    await user.selectOptions(brought, 'g2')
    await user.click(screen.getByRole('button', { name: /Record payment/ }))
    expect(vi.mocked(financeApi.recordPayment).mock.calls[0]![0]).toMatchObject({ amount: '3500.00', receivedFrom: 'Sita Rao (Mother)' })
  })

  it('the principal can take the full school year: the bills ahead are made only when it is recorded', async () => {
    auth.permissions = ['fee:collect', 'fee:generate']
    vi.mocked(financeApi.recordPaymentAhead).mockResolvedValue({ id: 'pay-2', receiptNumber: 'RCP-2' } as never)
    vi.spyOn(window, 'open').mockReturnValue(null)
    const user = userEvent.setup()
    renderPage()
    await pickAsha(user)
    const year = await screen.findByRole('radio', { name: /Full school year 2026-2027/ })
    expect(year.closest('label')).toHaveTextContent('includes Nov 2026 to Mar 2027')
    await user.click(year)
    await user.click(screen.getByRole('button', { name: /Record payment/ }))
    expect(financeApi.recordPayment).not.toHaveBeenCalled()
    expect(vi.mocked(financeApi.recordPaymentAhead).mock.calls[0]).toEqual([expect.objectContaining({ amount: '16000.00' }), '2027-03'])
  })

  it('lists unpaid bills first, oldest first, as "due of"; paid ones fold under "Show 1 paid bill"', async () => {
    const user = userEvent.setup()
    renderPage()
    await pickAsha(user)
    const rows = await screen.findAllByRole('listitem')
    expect(rows.map((row) => row.textContent)).toEqual([
      expect.stringContaining('₹1,000 due of ₹2,500'),
      expect.stringContaining('₹2,500 due of ₹2,500'),
    ])
    expect(within(rows[0]!).getByText(/Sep 2026/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Show 1 paid bill' }))
    expect(screen.getByText('Paid ₹2,500')).toBeInTheDocument()
  })

  it('warns about a month whose fees are due but not billed, only to those who make fee bills', async () => {
    vi.mocked(financeApi.fetchBillingCheck).mockResolvedValue([
      { period: '2026-10', feesDue: true, billsMade: false },
      { period: '2026-11', feesDue: false, billsMade: false },
    ])
    auth.permissions = ['fee:collect', 'fee:generate']
    renderPage()
    const warning = await screen.findByTestId('bills-not-made')
    expect(warning).toHaveTextContent('October fee bills are not made yet.')
    expect(within(warning).getByRole('link', { name: 'Make them in Fee bills' })).toHaveAttribute('href', '/fees/invoices')
  })

  it('finds a former student too, marked Left, so their dues can still be collected', async () => {
    vi.mocked(studentsApi.fetchStudents).mockResolvedValue({
      content: [{ ...asha, status: 'TRANSFERRED', leftOn: '2026-10-31', className: undefined, sectionName: undefined }],
      totalElements: 1,
    } as never)
    const user = userEvent.setup()
    renderPage()
    await user.type(screen.getByLabelText('Find a student'), 'As')
    const result = await screen.findByRole('button', { name: /Asha Rao/ })
    expect(within(result).getByText('Left')).toBeInTheDocument()
    expect(result).toHaveTextContent('Left 31-10-2026 · Transferred · Father: Ramesh Rao')
    expect(studentsApi.fetchStudents).toHaveBeenCalledWith(expect.not.objectContaining({ status: 'ACTIVE' }))
  })

  it('does not warn someone who cannot make fee bills', async () => {
    vi.mocked(financeApi.fetchBillingCheck).mockResolvedValue([{ period: '2026-10', feesDue: true, billsMade: false }])
    renderPage()
    await screen.findByLabelText('Find a student')
    expect(screen.queryByTestId('bills-not-made')).not.toBeInTheDocument()
    expect(financeApi.fetchBillingCheck).not.toHaveBeenCalled()
  })
})

/* "Make it easy input" (owner, 2026-12-11): the method is one tap; the receipt opens straight after the payment. */
describe('Fee collection: one tap and the receipt', () => {
  it('UPI in one tap asks for the reference; saving opens the receipt', async () => {
    const tab = { opener: {}, closed: false, location: { href: '' }, close: vi.fn() }
    const open = vi.spyOn(window, 'open').mockReturnValue(tab as never)
    vi.mocked(financeApi.recordPayment).mockResolvedValue({ id: 'pay-9', receiptNumber: 'RCP-9' } as never)
    const user = userEvent.setup()
    renderPage()
    await pickAsha(user)
    await screen.findByRole('radio', { name: /Fees due now/ })
    expect(screen.getByRole('radio', { name: 'Cash' })).toHaveAttribute('aria-checked', 'true')
    expect(screen.queryByLabelText('Reference')).not.toBeInTheDocument()
    await user.click(screen.getByRole('radio', { name: 'UPI / Online' }))
    await user.type(screen.getByLabelText('Reference'), 'UPI123')
    await user.click(screen.getByRole('button', { name: /Record payment/ }))
    expect(await screen.findByText(/Receipt RCP-9/)).toBeInTheDocument()
    expect(vi.mocked(financeApi.recordPayment).mock.calls[0]![0]).toMatchObject({ method: 'ONLINE', referenceNumber: 'UPI123' })
    expect(open).toHaveBeenCalled()
    expect(tab.location.href).toBe('/print/receipt/pay-9')
    open.mockRestore()
  })
})
