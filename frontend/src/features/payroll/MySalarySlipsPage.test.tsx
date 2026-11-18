import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as payroll from '@/api/endpoints/payroll'
import { ApiError } from '@/api/client'
import { MySalarySlipsPage } from './MySalarySlipsPage'

vi.mock('@/api/endpoints/payroll', () => ({ fetchMySalarySlips: vi.fn() }))

function renderPage() {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter>
        <MySalarySlipsPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

const slip = (id: string, period: string, status: 'ISSUED' | 'PAID', netPay: string) =>
  ({ id, slipNumber: `SAL-${period}-${id}`, period, status, netPay, paidOn: status === 'PAID' ? `${period}-28` : null }) as never

beforeEach(() => vi.resetAllMocks())

/** My salary slips (owner, 2026-11-18): the person's own issued and paid slips, each to print. */
describe('My salary slips', () => {
  it('lists my slips newest first, with the net pay, paid or issued, and a print link to my own slip', async () => {
    vi.mocked(payroll.fetchMySalarySlips).mockResolvedValue([slip('s2', '2026-10', 'ISSUED', '41000.00'), slip('s1', '2026-09', 'PAID', '40500.00')])
    renderPage()
    const items = await screen.findAllByRole('listitem')
    expect(items).toHaveLength(2)
    expect(items[0]).toHaveTextContent('Issued')
    expect(items[1]).toHaveTextContent('Paid')
    expect(screen.getByText('₹41,000.00')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Print slip SAL-2026-10-s2/ })).toHaveAttribute('href', '/print/my-salary-slip/s2')
  })

  it('says so plainly when there are none yet', async () => {
    vi.mocked(payroll.fetchMySalarySlips).mockResolvedValue([])
    renderPage()
    expect(await screen.findByText('No salary slips yet')).toBeInTheDocument()
  })

  it('explains an account with no staff record instead of a bare error', async () => {
    vi.mocked(payroll.fetchMySalarySlips).mockRejectedValue(new ApiError(404, 'RESOURCE_NOT_FOUND', 'Staff member not found: me'))
    renderPage()
    expect(await screen.findByText(/no staff record linked to your account/)).toBeInTheDocument()
  })
})
