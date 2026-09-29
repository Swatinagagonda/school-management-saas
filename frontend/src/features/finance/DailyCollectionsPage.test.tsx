import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as financeApi from '@/api/endpoints/finance'
import { localToday } from '@/lib/dates'
import { DailyCollectionsPage } from './DailyCollectionsPage'

vi.mock('@/api/endpoints/finance', () => ({ fetchDailyCollections: vi.fn() }))
vi.mock('@/api/endpoints/schoolAdmin', () => ({ fetchCampuses: vi.fn() }))

const api = vi.mocked(financeApi)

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
  beforeEach(() => vi.resetAllMocks())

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
})
