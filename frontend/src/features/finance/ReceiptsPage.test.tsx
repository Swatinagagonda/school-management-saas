import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as financeApi from '@/api/endpoints/finance'
import type { PageResponse, PaymentResponse } from '@/api/types'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { localToday } from '@/lib/dates'
import { ReceiptsPage } from './ReceiptsPage'

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ user: { id: 'u-1', permissions: ['invoice:read'] }, can: (p: string) => p === 'invoice:read' }),
}))
vi.mock('@/api/endpoints/finance', () => ({ fetchPayments: vi.fn() }))
vi.mock('@/api/endpoints/academics', () => ({ fetchClasses: vi.fn() }))
vi.mock('@/api/endpoints/schoolAdmin', () => ({ fetchCampuses: vi.fn() }))

const api = vi.mocked(financeApi)

function receipt(overrides: Partial<PaymentResponse>): PaymentResponse {
  return {
    id: 'p1', receiptNumber: 'RCP-2026-000001', studentId: 's1', studentName: 'Asha Rao', admissionNumber: 'ADM-0007',
    amount: '50000.00', method: 'CASH', referenceNumber: null, paymentDate: '2026-09-29', status: 'COMPLETED',
    reversal: false, reversalOfReceipt: null, notes: null, receivedByName: 'Lakshmi Iyer', allocations: [],
    ...overrides,
  }
}

function page(content: PaymentResponse[]): PageResponse<PaymentResponse> {
  return { content, page: 0, size: 25, totalElements: content.length, totalPages: 1, first: true, last: true }
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <MemoryRouter>
          <ReceiptsPage />
        </MemoryRouter>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

describe('ReceiptsPage', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    localStorage.clear()
  })

  it("shows today's receipts with who received them, and a reversal as a negative line", async () => {
    api.fetchPayments.mockResolvedValue(page([
      receipt({}),
      receipt({ id: 'p2', receiptNumber: 'RCP-2026-000002', amount: '-50000.00', reversal: true, reversalOfReceipt: 'RCP-2026-000001' }),
    ]))
    renderPage()

    expect((await screen.findAllByText('Lakshmi Iyer')).length).toBeGreaterThan(0)
    expect(screen.getAllByText('-₹50,000.00').length).toBeGreaterThan(0)
    // Opens on this month so far (2026-11-13), not only today.
    const today = localToday()
    expect(api.fetchPayments).toHaveBeenCalledWith(0, 25, expect.objectContaining({ from: `${today.slice(0, 7)}-01`, to: today }))
    // Every receipt can be reprinted, in a new tab.
    const print = screen.getAllByRole('link', { name: 'Print receipt RCP-2026-000001' })[0]
    expect(print).toHaveAttribute('href', '/print/receipt/p1')
    expect(print).toHaveAttribute('target', '_blank')
  })

  it('asks for sensible dates instead of calling the server with a backwards range', async () => {
    api.fetchPayments.mockResolvedValue(page([]))
    renderPage()
    await waitFor(() => expect(api.fetchPayments).toHaveBeenCalledTimes(1))

    const from = screen.getByLabelText('From')
    await userEvent.clear(from)
    await userEvent.type(from, '2099-01-01')

    expect(await screen.findByText('The start date is after the end date.')).toBeInTheDocument()
    const sentFrom = api.fetchPayments.mock.calls.map((call) => call[2]?.from)
    expect(sentFrom).not.toContain('2099-01-01')
  })
})
