import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/reports'
import { ReportsPage } from './ReportsPage'

vi.mock('@/api/endpoints/reports', () => ({
  fetchReportCatalogue: vi.fn(),
  runReport: vi.fn(),
  downloadReport: vi.fn(),
}))

describe('ReportsPage', () => {
  it('groups the staff attendance reports under Staff', async () => {
    vi.mocked(api).fetchReportCatalogue.mockResolvedValue([
      { id: 'fee-collection', name: 'Fee collection', description: 'Payments in a range.', category: 'FINANCIAL', permission: 'report:financial', parameters: [] },
      { id: 'staff-attendance-summary', name: 'Staff attendance summary', description: 'Per staff member.', category: 'STAFF', permission: 'staff_attendance:read', parameters: [] },
      { id: 'staff-attendance-daily', name: 'Staff attendance, day by day', description: 'With entry times.', category: 'STAFF', permission: 'staff_attendance:read', parameters: [] },
    ])
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <MemoryRouter>
          <ReportsPage />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    const staffHeading = await screen.findByRole('heading', { name: 'Staff' })
    const group = staffHeading.parentElement!
    expect(within(group).getByText('Staff attendance summary')).toBeInTheDocument()
    expect(within(group).getByText('Staff attendance, day by day')).toBeInTheDocument()
    expect(within(group).queryByText('Fee collection')).not.toBeInTheDocument()
  }, 20_000)
})
