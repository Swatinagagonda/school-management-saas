import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import type { ReactNode } from 'react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as financeApi from '@/api/endpoints/finance'
import type { DayCash, InvoiceResponse, Letterhead, PaymentResponse, VoucherSheet } from '@/api/types'
import { DailySheetPrintPage } from './DailySheetPrintPage'
import { ReceiptPrintPage } from './ReceiptPrintPage'
import { VoucherPrintPage } from './VoucherPrintPage'

vi.mock('@/api/endpoints/finance', () => ({
  fetchReceiptPrint: vi.fn(),
  fetchVoucher: vi.fn(),
  fetchVouchers: vi.fn(),
  fetchDailyCollections: vi.fn(),
  fetchDayCash: vi.fn(),
}))
const auth = vi.hoisted(() => ({ permissions: [] as string[] }))
vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ can: (p: string) => auth.permissions.includes(p) }),
}))
vi.mock('@/api/client', async (original) => ({
  ...(await original<typeof import('@/api/client')>()),
  fetchImageDataUrl: vi.fn(),
}))

const api = vi.mocked(financeApi)

const SCHOOL: Letterhead = {
  name: 'Green Valley School', address: '12 MG Road', city: 'Mysuru', phone: '0821 2345678',
  email: null, hasLogo: false, currency: 'INR',
}

const PAYMENT: PaymentResponse = {
  id: 'p1', receiptNumber: 'RCP-2026-000042', studentId: 's1', studentName: 'Asha Rao', admissionNumber: 'ADM-0007',
  amount: '12500.00', method: 'CASH', referenceNumber: null, paymentDate: '2026-09-29', status: 'COMPLETED',
  reversal: false, reversalOfReceipt: null, notes: null, receivedByName: 'Lakshmi Iyer',
  allocations: [{ invoiceId: 'i1', invoiceNumber: 'INV-2026-000010', allocatedAmount: '12500.00', invoiceBalanceAfter: '0.00' }],
}

const INVOICE: InvoiceResponse = {
  id: 'i1', invoiceNumber: 'INV-2026-000010', studentId: 's1', studentName: 'Asha Rao', admissionNumber: 'ADM-0007',
  className: 'Class 5', billingPeriod: '2026-10', issueDate: '2026-10-01', dueDate: '2026-10-10',
  grossAmount: '5000.00', discountAmount: '500.00', fineAmount: '0.00', netAmount: '4500.00', paidAmount: '0.00',
  balanceAmount: '4500.00', status: 'ISSUED', voidReason: null, fineWaived: false,
  items: [{ id: 'l1', description: 'Tuition', amount: '5000.00', discountAmount: '500.00', netAmount: '4500.00' }],
}

function renderAt(path: string, route: string, element: ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path={route} element={element} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('printouts', () => {
  beforeEach(() => vi.resetAllMocks())

  it('prints a receipt twice, parent and school copy, with the amount in words', async () => {
    api.fetchReceiptPrint.mockResolvedValue({
      school: SCHOOL, payment: PAYMENT, className: 'Class 5', sectionName: 'A', rollNumber: '12',
      amountInWords: 'Rupees Twelve Thousand Five Hundred Only',
    })
    renderAt('/print/receipt/p1', '/print/receipt/:id', <ReceiptPrintPage />)

    const parent = await screen.findByRole('region', { name: 'Parent copy' })
    const school = screen.getByRole('region', { name: 'School copy' })
    for (const copy of [parent, school]) {
      expect(within(copy).getByText('RCP-2026-000042')).toBeInTheDocument()
      expect(within(copy).getByText('Green Valley School')).toBeInTheDocument()
      expect(within(copy).getByText('Rupees Twelve Thousand Five Hundred Only')).toBeInTheDocument()
      expect(within(copy).getByText('Class 5, Section A')).toBeInTheDocument()
      expect(within(copy).getByText('Lakshmi Iyer')).toBeInTheDocument()
    }
    expect(screen.getByRole('button', { name: 'Print' })).toBeEnabled()
    expect(api.fetchReceiptPrint).toHaveBeenCalledWith('p1')
  })

  // Owner, 2026-12-11: a receipt with all the information.
  it('a receipt shows the parent, the school year, each fee by name, what is still owed and what is next', async () => {
    api.fetchReceiptPrint.mockResolvedValue({
      school: SCHOOL, payment: PAYMENT, className: 'Class 5', sectionName: 'A', rollNumber: '12',
      amountInWords: 'Rupees Twelve Thousand Five Hundred Only',
      sessionName: '2026-2027', parentName: 'Ramesh Iyer', parentRelationship: 'FATHER', parentPhone: '+919845000111',
      bills: PAYMENT.allocations.map((a: { invoiceNumber: string }) => ({ invoiceNumber: a.invoiceNumber, billingPeriod: '2026-12',
        lines: [{ name: 'Tuition fee', amount: '2083.33' }, { name: 'Admission fee', amount: '5000.00' }, { name: 'Discount', amount: '-500.00' }] })),
      balanceDue: '4166.68', nextDueAmount: '4166.68', nextDueDate: '2027-01-15', nextDueLabel: 'Part 2',
      yearToPay: '8333.36', paidThisYear: '2083.33', remainingThisYear: '6250.03',
    })
    renderAt('/print/receipt/p1', '/print/receipt/:id', <ReceiptPrintPage />)
    const parent = await screen.findByRole('region', { name: 'Parent copy' })
    expect(within(parent).getByText('2026-2027')).toBeInTheDocument()
    expect(within(parent).getByText('Ramesh Iyer · +919845000111')).toBeInTheDocument()
    expect(within(parent).getAllByText('Tuition fee').length).toBeGreaterThan(0)
    expect(within(parent).getAllByText('Admission fee').length).toBeGreaterThan(0)
    expect(within(parent).getAllByText('Discount').length).toBeGreaterThan(0)
    expect(within(parent).getByText('Still due on bills made')).toBeInTheDocument()
    // The year's totals (owner, 2026-12-11): the whole, paid now, paid so far, what remains.
    expect(within(parent).getByText('Fees for this year').nextElementSibling).toHaveTextContent('₹8,333.36')
    expect(within(parent).getByText('Paid now').nextElementSibling).toHaveTextContent('₹12,500.00')
    expect(within(parent).getByText('Paid so far this year').nextElementSibling).toHaveTextContent('₹2,083.33')
    expect(within(parent).getByText('Remaining for the year').nextElementSibling).toHaveTextContent('₹6,250.03')
    expect(within(parent).getByText(/by .*2027 \(Part 2\)/)).toBeInTheDocument()
  })

  it('prints a voucher in three copies with bank details and the amount after the due date', async () => {
    const sheet: VoucherSheet = {
      school: SCHOOL,
      bank: { bankName: 'Canara Bank', accountName: 'Green Valley School', accountNumber: '0123456789', ifsc: 'CNRB0000123', upiId: 'gvs@okicici' },
      lateFee: { mode: 'FIXED', amount: '150.00', graceDays: 5 },
      voucherNote: 'Fees once paid are not refunded.',
      vouchers: [{
        invoice: INVOICE, sectionName: 'A', rollNumber: '12', amountInWords: 'Rupees Four Thousand Five Hundred Only',
        lateFrom: '2026-10-16', amountAfterDue: '4650.00',
      }],
    }
    api.fetchVoucher.mockResolvedValue(sheet)
    renderAt('/print/voucher/i1', '/print/voucher/:id', <VoucherPrintPage />)

    const copies = ['Parent copy', 'Bank copy', 'School copy']
    for (const name of copies) {
      const copy = await screen.findByRole('region', { name })
      expect(within(copy).getByText('Fee voucher · October 2026')).toBeInTheDocument()
      expect(within(copy).getByText('Payable by 10/10/2026')).toBeInTheDocument()
      expect(within(copy).getByText('₹4,500.00', { selector: 'dd' })).toBeInTheDocument()
      expect(within(copy).getByText(/From 16\/10\/2026: ₹4,650.00/)).toBeInTheDocument()
      expect(within(copy).getByText(/pay by 15\/10\/2026 to avoid the late fee/)).toBeInTheDocument()
      expect(within(copy).getByText('CNRB0000123')).toBeInTheDocument()
      expect(within(copy).getByText('gvs@okicici')).toBeInTheDocument()
      expect(within(copy).getByText('Concession')).toBeInTheDocument()
    }
  })

  it('prints a month of vouchers for the chosen section, and says so when there are none', async () => {
    api.fetchVouchers.mockResolvedValue({
      school: SCHOOL, bank: {}, lateFee: { mode: 'NONE', amount: '0.00', graceDays: 0 }, vouchers: [],
    })
    renderAt('/print/vouchers?period=2026-10&classId=c5&sectionId=s5a', '/print/vouchers', <VoucherPrintPage />)

    expect(await screen.findByText('No unpaid fee bills for October 2026 in this selection.')).toBeInTheDocument()
    expect(api.fetchVouchers).toHaveBeenCalledWith('2026-10', { campusId: undefined, classId: 'c5', sectionId: 's5a' })
  })

  it('prints the daily sheet with a line and a signature space for each collector', async () => {
    api.fetchDailyCollections.mockResolvedValue({
      date: '2026-09-29', receiptCount: 2, total: '15000.00', byMethod: { CASH: '12500.00', CHEQUE: '2500.00' },
      collectors: [
        { name: 'Lakshmi Iyer', receiptCount: 1, total: '12500.00', byMethod: { CASH: '12500.00' } },
        { name: 'Vikram Shetty', receiptCount: 1, total: '2500.00', byMethod: { CHEQUE: '2500.00' } },
      ],
      receipts: [PAYMENT, { ...PAYMENT, id: 'p2', receiptNumber: 'RCP-2026-000043', amount: '2500.00', method: 'CHEQUE', referenceNumber: 'CHQ 118', receivedByName: 'Vikram Shetty' }],
    })
    renderAt('/print/daily?date=2026-09-29', '/print/daily', <DailySheetPrintPage />)

    expect(await screen.findByText('29/09/2026')).toBeInTheDocument()
    const rows = screen.getAllByRole('row')
    expect(rows.some((row) => within(row).queryByText('Lakshmi Iyer') && within(row).queryAllByText('₹12,500.00').length === 2)).toBe(true)
    expect(screen.getByText('Signature')).toBeInTheDocument()
    expect(api.fetchDailyCollections).toHaveBeenCalledWith('2026-09-29', { campusId: undefined })
  })

  it('puts the cash to hand over, with a signature each, and the expenses on the sheet', async () => {
    auth.permissions = ['invoice:read', 'report:financial']
    api.fetchDailyCollections.mockResolvedValue({
      date: '2026-09-29', receiptCount: 1, total: '12500.00', byMethod: { CASH: '12500.00' },
      collectors: [{ name: 'Lakshmi Iyer', receiptCount: 1, total: '12500.00', byMethod: { CASH: '12500.00' } }],
      receipts: [PAYMENT],
    })
    const day: DayCash = {
  date: '2026-09-29',
  allCampuses: true,
  expenses: [
    { category: 'Utilities', description: 'Electricity', method: 'CASH', amount: '500.00', recordedBy: 'Lakshmi Iyer' },
    { category: 'Stationery', description: null, method: 'ONLINE', amount: '300.00', recordedBy: 'Lakshmi Iyer' },
  ],
  expensesTotal: '800.00',
  people: [
    { name: 'Lakshmi Iyer', feesCash: '8000.00', spentCash: '500.00', toHandOver: '7500.00' },
    { name: 'Vikram Shetty', feesCash: '-1000.00', spentCash: '0.00', toHandOver: '-1000.00' },
  ],
  totals: { name: null, feesCash: '7000.00', spentCash: '500.00', toHandOver: '6500.00' },
}
    api.fetchDayCash.mockResolvedValue(day)
    renderAt('/print/daily?date=2026-09-29', '/print/daily', <DailySheetPrintPage />)

    expect(await screen.findByText('Cash for the day, to hand over')).toBeInTheDocument()
    expect(screen.getByText(/dated this day/)).toBeInTheDocument()
    expect(screen.getByText(/not the total in the drawer/)).toBeInTheDocument()
    // One signature column, on the cash table rather than the collectors.
    expect(screen.getAllByText('Signature')).toHaveLength(1)
    // The amount can show more than once in a row (given out and the net), so count, don't single out.
    const vikram = screen.getAllByRole('row').find((row) => within(row).queryAllByText('Vikram Shetty').length > 0
      && within(row).queryAllByText('-₹1,000.00').length > 0)
    expect(vikram).toBeDefined()
    expect(screen.getByText('₹800.00')).toBeInTheDocument()
    expect(api.fetchDayCash).toHaveBeenCalledWith('2026-09-29', undefined)
  })
})
