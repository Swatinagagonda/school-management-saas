import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as financeApi from '@/api/endpoints/finance'
import type { DayCash } from '@/api/types'
import { localToday } from '@/lib/dates'
import { DailyCollectionsPage } from './DailyCollectionsPage'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ can: (p: string) => auth.permissions.includes(p) }),
}))
vi.mock('@/api/endpoints/finance', () => ({ fetchDailyCollections: vi.fn(), fetchDayCash: vi.fn() }))
vi.mock('@/api/endpoints/schoolAdmin', () => ({ fetchCampuses: vi.fn() }))

const api = vi.mocked(financeApi)

const DAY: DayCash = {
  date: '2026-09-29',
  allCampuses: true,
  staffNamesShown: true,
  expenses: [
    { category: 'Utilities', description: 'Electricity', method: 'CASH', amount: '500.00', recordedBy: 'Lakshmi Iyer' },
    { category: 'Stationery', description: null, method: 'ONLINE', amount: '300.00', recordedBy: 'Lakshmi Iyer' },
  ],
  expensesTotal: '800.00',
  repayments: [
    { receiptNumber: 'LR-2026-000001', staffName: 'Priya Nair', loanNumber: 'LN-2026-000001', method: 'CASH', amount: '700.00', receivedBy: 'Vikram Shetty' },
  ],
  repaymentsTotal: '700.00',
  people: [
    { name: 'Lakshmi Iyer', feesCash: '8000.00', loansCash: '0.00', spentCash: '500.00', toHandOver: '7500.00' },
    { name: 'Vikram Shetty', feesCash: '-1000.00', loansCash: '700.00', spentCash: '0.00', toHandOver: '-300.00' },
  ],
  totals: { name: null, feesCash: '7000.00', loansCash: '700.00', spentCash: '500.00', toHandOver: '7200.00' },
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <DailyCollectionsPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('DailyCollectionsPage', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    auth.permissions = ['invoice:read']
  })

  it("totals today's money by collector and offers the printed sheet", async () => {
    api.fetchDailyCollections.mockResolvedValue({
      date: localToday(), receiptCount: 3, total: '11000.00', byMethod: { CASH: '8000.00', ONLINE: '3000.00' },
      collectors: [
        { name: 'Lakshmi Iyer', receiptCount: 2, total: '8000.00', byMethod: { CASH: '8000.00' } },
        { name: 'Vikram Shetty', receiptCount: 1, total: '3000.00', byMethod: { ONLINE: '3000.00' } },
      ],
      receipts: [],
    })
    renderPage()

    expect(await screen.findByText('₹11,000.00')).toBeInTheDocument()
    const lakshmi = screen.getByRole('row', { name: /Lakshmi Iyer/ })
    expect(within(lakshmi).getAllByText('₹8,000.00')).toHaveLength(2)
    expect(within(lakshmi).getByText('—')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Print sheet/ })).toHaveAttribute(
      'href', `/print/daily?date=${localToday()}`,
    )
    expect(api.fetchDailyCollections).toHaveBeenCalledWith(localToday(), { campusId: undefined })
  })

  it('says plainly when nothing was collected', async () => {
    api.fetchDailyCollections.mockResolvedValue({
      date: localToday(), receiptCount: 0, total: '0.00', byMethod: {}, collectors: [], receipts: [],
    })
    renderPage()

    expect(await screen.findByText('Nothing collected on this day')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Print sheet/ })).not.toBeInTheDocument()
  })

  it('says the sheet is by date, and leaves out the cash for someone without the accounts', async () => {
    api.fetchDailyCollections.mockResolvedValue({
      date: localToday(), receiptCount: 0, total: '0.00', byMethod: {}, collectors: [], receipts: [],
    })
    renderPage()

    expect(await screen.findByText(/dated this day\. Anything entered later with this date appears here too\./)).toBeInTheDocument()
    expect(api.fetchDayCash).not.toHaveBeenCalled()
    expect(screen.queryByText('Cash for the day, to hand over')).not.toBeInTheDocument()
  })

  it("shows each person's cash for the day to hand over, the expenses and the loan repayments", async () => {
    auth.permissions = ['invoice:read', 'report:financial']
    api.fetchDailyCollections.mockResolvedValue({
      date: localToday(), receiptCount: 1, total: '8000.00', byMethod: { CASH: '8000.00' },
      collectors: [{ name: 'Lakshmi Iyer', receiptCount: 1, total: '8000.00', byMethod: { CASH: '8000.00' } }],
      receipts: [],
    })
    api.fetchDayCash.mockResolvedValue(DAY)
    renderPage()

    const table = await screen.findByRole('table', { name: 'Cash for the day, to hand over' })
    expect(screen.getByText(/not the total in the drawer/)).toBeInTheDocument()
    expect(within(table).getByRole('row', { name: /Lakshmi Iyer/ })).toHaveTextContent('₹7,500.00')
    // A reversal done today takes cash off whoever did it.
    expect(within(table).getByRole('row', { name: /Vikram Shetty/ })).toHaveTextContent('-₹1,000.00')
    expect(within(table).getByRole('row', { name: /Total/ })).toHaveTextContent('₹7,200.00')

    expect(screen.getByText('Electricity', { exact: false })).toBeInTheDocument()
    expect(screen.getByText('Priya Nair')).toBeInTheDocument()
    expect(api.fetchDayCash).toHaveBeenCalledWith(localToday(), undefined)
  })

  it('shows a day with expenses but no receipts, names no staff without payroll, and notes the campus rule', async () => {
    auth.permissions = ['invoice:read', 'report:financial']
    api.fetchDailyCollections.mockResolvedValue({
      date: localToday(), receiptCount: 0, total: '0.00', byMethod: {}, collectors: [], receipts: [],
    })
    api.fetchDayCash.mockResolvedValue({
      ...DAY,
      allCampuses: false,
      staffNamesShown: false,
      repayments: [{ ...DAY.repayments[0]!, staffName: null, loanNumber: null }],
    })
    renderPage()

    expect(await screen.findByText('Staff loan')).toBeInTheDocument()
    expect(screen.queryByText('Priya Nair')).not.toBeInTheDocument()
    expect(screen.getByText(/Expenses with no campus are counted under All campuses only/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Print sheet/ })).toBeInTheDocument()
  })
})
