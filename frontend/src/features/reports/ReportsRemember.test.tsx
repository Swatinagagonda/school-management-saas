import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as printApi from '@/api/endpoints/print'
import * as reportsApi from '@/api/endpoints/reports'
import type { ReportDefinition, ReportTable } from '@/api/types'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { ReportsPage } from './ReportsPage'

vi.mock('@/api/endpoints/reports', () => ({
  fetchReportCatalogue: vi.fn(),
  runReport: vi.fn(),
  downloadReport: vi.fn(),
  downloadReportExcel: vi.fn(() => Promise.resolve()),
  saveBlob: vi.fn(),
}))
vi.mock('@/api/endpoints/print', () => ({ downloadReportPdf: vi.fn(), fetchPrintLetterhead: vi.fn() }))
vi.mock('@/lib/printLetterhead', () => ({ withLetterhead: vi.fn((r: unknown) => Promise.resolve(r)) }))
vi.mock('@/lib/tableExport', () => ({ downloadExcel: vi.fn(() => Promise.resolve()), printTable: vi.fn() }))
vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ user: { id: 'u-1', schoolName: 'Green Valley', firstName: 'Meena', lastName: 'Rao' } }),
}))

const reports = vi.mocked(reportsApi)
const print = vi.mocked(printApi)

const STUDENTS: ReportDefinition = {
  id: 'students', name: 'Student list', description: 'Every student', category: 'ACADEMIC',
  parameters: [{ name: 'q', label: 'Name has', kind: 'TEXT', required: false, options: [] }],
} as unknown as ReportDefinition

const TABLE: ReportTable = {
  reportId: 'students', title: 'Student list', columns: [{ header: 'Name', align: 'LEFT', money: false }],
  summary: [], rows: [['Asha Rao']], rowCount: 1, truncated: false, appliedParameters: {},
} as unknown as ReportTable

function renderPage(path = '/reports') {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <MemoryRouter initialEntries={[path]}>
          <ReportsPage />
        </MemoryRouter>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  localStorage.clear()
  reports.fetchReportCatalogue.mockResolvedValue([STUDENTS])
  reports.runReport.mockResolvedValue(TABLE)
})

describe('Reports: last choices and one row of buttons', () => {
  it('opens on the report chosen last, with its filters filled in', async () => {
    localStorage.setItem('reports:last:u-1', JSON.stringify({ reportId: 'students', values: { students: { q: 'Asha' } } }))
    renderPage()
    expect(await screen.findByLabelText(/Name has/)).toHaveValue('Asha')
  })

  it('after running: Print, PDF and Excel in one row; PDF is the server-made file for the same filters', async () => {
    const user = userEvent.setup()
    const blob = new Blob(['%PDF-'])
    print.downloadReportPdf.mockResolvedValue({ blob, fileName: 'students.pdf' })
    renderPage()

    await user.click(await screen.findByRole('button', { name: /Student list/ }))
    await user.type(screen.getByLabelText(/Name has/), 'Asha')
    await user.click(screen.getByRole('button', { name: 'Run report' }))

    const row = await screen.findByRole('group', { name: 'Print or save' })
    expect(within(row).getAllByRole('button').map((b) => b.textContent)).toEqual(['Print', 'PDF', 'Excel'])
    await user.click(within(row).getByRole('button', { name: 'PDF' }))
    await waitFor(() => expect(reports.saveBlob).toHaveBeenCalledWith(blob, 'students.pdf'))
    expect(print.downloadReportPdf).toHaveBeenCalledWith('students', { q: 'Asha' })
    // The filters are kept for next time.
    expect(JSON.parse(localStorage.getItem('reports:last:u-1')!).values.students).toEqual({ q: 'Asha' })
  })

  it('opens a report sent from another page, filled in and already run (Staff attendance › Download report)', async () => {
    renderPage('/reports?report=students&q=Kavitha')
    expect(await screen.findByRole('group', { name: 'Print or save' })).toBeInTheDocument()
    expect(reports.runReport).toHaveBeenCalledWith('students', { q: 'Kavitha' })
    expect(screen.getByLabelText(/Name has/)).toHaveValue('Kavitha')
  })
})
