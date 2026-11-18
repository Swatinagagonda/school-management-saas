import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/reports'
import type { ReportTable } from '@/api/types'
import * as exporter from '@/lib/tableExport'
import { ReportsPage } from './ReportsPage'

vi.mock('@/api/endpoints/reports', () => ({
  fetchReportCatalogue: vi.fn(),
  runReport: vi.fn(),
  downloadReport: vi.fn(),
  downloadReportExcel: vi.fn(() => Promise.resolve()),
}))
vi.mock('@/lib/tableExport', () => ({ downloadExcel: vi.fn(() => Promise.resolve()), printTable: vi.fn() }))
// The letterhead is added before printing (2026-11-06); here the request goes through as it is.
vi.mock('@/lib/printLetterhead', () => ({ withLetterhead: vi.fn((request: unknown) => Promise.resolve(request)) }))
vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => ({ user: { schoolName: 'Green Valley' } }) }))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => ({ error: vi.fn(), success: vi.fn() }) }))

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <ReportsPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

const expenses: ReportTable = {
  reportId: 'expenses',
  title: 'Expenses',
  columns: [
    { header: 'Date', align: 'LEFT', money: false },
    { header: 'Category', align: 'LEFT', money: false },
    { header: 'Amount', align: 'RIGHT', money: true },
  ],
  summary: [{ label: 'Total', value: '1500.00' }],
  rows: [['2026-06-05', 'Utilities', '1200.00'], ['2026-07-02', 'Stationery', '300.00']],
  rowCount: 2,
  truncated: false,
  appliedParameters: { from: '2026-06-01', to: '2026-07-31' },
}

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

  it('asks for a month and free text, runs, and sends the result to Excel and to print', async () => {
    vi.mocked(api).fetchReportCatalogue.mockResolvedValue([
      {
        id: 'expenses', name: 'Expenses', description: 'Every expense.', category: 'FINANCIAL', permission: 'report:financial',
        parameters: [
          { name: 'month', label: 'Month', kind: 'MONTH', required: true, help: null },
          { name: 'category', label: 'Category', kind: 'TEXT', required: false, help: 'Leave blank for every category.' },
        ],
      },
    ])
    vi.mocked(api).runReport.mockResolvedValue(expenses)
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: /Expenses/ }))
    const month = screen.getByLabelText(/Month/)
    expect(month).toHaveAttribute('type', 'month')
    fireEvent.change(month, { target: { value: '2026-06' } })
    await user.type(screen.getByLabelText(/Category/), 'Utilities')
    await user.click(screen.getByRole('button', { name: 'Run report' }))

    expect(await screen.findByText('Stationery')).toBeInTheDocument()
    expect(api.runReport).toHaveBeenCalledWith('expenses', { month: '2026-06', category: 'Utilities' })

    // Excel is made on the server with every row since 2026-11-06; the printout keeps the on-screen rows.
    await user.click(screen.getByRole('button', { name: 'Excel' }))
    await waitFor(() => expect(api.downloadReportExcel).toHaveBeenCalledWith('expenses', { month: '2026-06', category: 'Utilities' }))
    await user.click(screen.getByRole('button', { name: 'Print' }))
    await waitFor(() => expect(exporter.printTable).toHaveBeenCalledTimes(1))
    const request = vi.mocked(exporter.printTable).mock.calls[0]![0]
    expect(request.fileName).toBe('expenses-2026-06-01-2026-07-31')
    expect(request.columns.map((c) => c.kind)).toEqual(['text', 'text', 'money'])
    expect(request.summary).toEqual([{ label: 'Total', value: '1500.00' }])
    expect(request.subtitle).toBe('Green Valley · from 2026-06-01, to 2026-07-31')

  }, 20_000)

  it('the CSV button asks for the required month first instead of spinning with no file (2026-11-18)', async () => {
    vi.mocked(api).fetchReportCatalogue.mockResolvedValue([
      {
        id: 'expenses', name: 'Expenses', description: 'Every expense.', category: 'FINANCIAL', permission: 'report:financial',
        parameters: [{ name: 'month', label: 'Month', kind: 'MONTH', required: true, help: null }],
      },
    ])
    vi.mocked(api).downloadReport.mockResolvedValue()
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: /Expenses/ }))
    const csv = screen.getByRole('button', { name: 'CSV (for accounting software)' })
    // Whatever the page filled in, the month is left empty here.
    fireEvent.change(screen.getByLabelText(/Month/), { target: { value: '' } })

    await user.click(csv)
    expect(api.downloadReport).not.toHaveBeenCalled()
    expect(screen.getByLabelText(/Month/)).toBeInvalid()

    fireEvent.change(screen.getByLabelText(/Month/), { target: { value: '2026-06' } })
    await user.click(csv)
    // The page remembers earlier choices (the category from the test above): only the month matters here.
    await waitFor(() => expect(api.downloadReport).toHaveBeenCalledWith('expenses', expect.objectContaining({ month: '2026-06' })))
  }, 20_000)

  it('says print and PDF hold only the rows on screen when the report was cut short; Excel has every row', async () => {
    vi.mocked(api).fetchReportCatalogue.mockResolvedValue([
      { id: 'expenses', name: 'Expenses', description: 'Every expense.', category: 'FINANCIAL', permission: 'report:financial', parameters: [] },
    ])
    vi.mocked(api).runReport.mockResolvedValue({ ...expenses, rowCount: 6000, truncated: true })
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: /Expenses/ }))
    await user.click(screen.getByRole('button', { name: 'Run report' }))

    expect(await screen.findByText(/Print and PDF include only these; Excel has every row/)).toBeInTheDocument()
  }, 20_000)
})
