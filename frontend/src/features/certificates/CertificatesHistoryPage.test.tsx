import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/certificates'
import * as reports from '@/api/endpoints/reports'
import { printPdf } from '@/lib/printPdf'
import { CertificatesHistoryPage } from './CertificatesHistoryPage'

vi.mock('@/api/endpoints/certificates', async (original) => ({
  ...(await original<typeof import('@/api/endpoints/certificates')>()),
  fetchCertificates: vi.fn(), cancelCertificate: vi.fn(), fetchCertificatesPdf: vi.fn(),
}))
vi.mock('@/lib/printPdf', () => ({ printPdf: vi.fn() }))
vi.mock('@/api/endpoints/reports', async (original) => ({
  ...(await original<typeof import('@/api/endpoints/reports')>()), saveBlob: vi.fn(),
}))
vi.mock('@/hooks/useDebounced', () => ({ useDebounced: <T,>(v: T) => v }))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => ({ success: vi.fn(), error: vi.fn() }) }))
const perms = vi.hoisted(() => ({ issue: true }))
vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => ({ can: (p: string) => p !== 'certificate:issue' || perms.issue }) }))

const cert = (id: string, extra: Partial<api.Certificate> = {}): api.Certificate => ({
  id, studentId: 's', studentName: 'Asha Rao', className: 'Grade 5 – A', kind: 'ACADEMIC_EXCELLENCE',
  title: 'Academic Excellence', serial: `CERT-2026-000${id}`, issuedOn: '2026-12-13', issuedBy: 'Meena Rao',
  cancelled: false, ...extra,
})
const page = (content: api.Certificate[]) => ({ content, page: 0, size: 25, totalElements: content.length, totalPages: 1, first: true, last: true })

// jsdom has no object URLs; the preview only needs one to show the PDF.
Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:preview'), revokeObjectURL: vi.fn() })

function show() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><MemoryRouter><CertificatesHistoryPage /></MemoryRouter></QueryClientProvider>)
}

beforeEach(() => {
  vi.clearAllMocks()
  perms.issue = true
  vi.mocked(api.fetchCertificates).mockResolvedValue(page([cert('1'), cert('2', { studentName: 'Ravi K', cancelled: true, cancelReason: 'Wrong name' })]))
})

/* Owner, 2026-12-13, step C2: the issue history, Reprint and Cancel. */
describe('Certificates issued', () => {
  it('lists serial, student, class, award, date and issuer; a cancelled one says so and cannot be reprinted', async () => {
    show()
    const row = (await screen.findByText('CERT-2026-0001')).closest('tr')!
    expect(within(row).getByText('Asha Rao')).toBeInTheDocument()
    expect(within(row).getByText('13-12-2026')).toBeInTheDocument()
    expect(within(row).getByText('Meena Rao')).toBeInTheDocument()
    expect(within(row).getByText('Certificate of Academic Excellence')).toBeInTheDocument()
    const cancelled = screen.getByText('CERT-2026-0002').closest('tr')!
    expect(within(cancelled).getByText('Cancelled')).toBeInTheDocument()
    expect(within(cancelled).getByText('Wrong name')).toBeInTheDocument()
    expect(within(cancelled).queryByRole('button', { name: /Reprint/ })).toBeNull()
  })

  it('searches by name, serial or award, by award and dates, and can show cancelled ones', async () => {
    const user = userEvent.setup()
    show()
    await screen.findByText('CERT-2026-0001')
    await user.type(screen.getByLabelText('Search'), 'asha')
    await user.selectOptions(screen.getByLabelText('Award'), 'MOST_IMPROVED')
    await user.click(screen.getByRole('checkbox', { name: 'Show cancelled' }))
    await waitFor(() => expect(api.fetchCertificates).toHaveBeenLastCalledWith(expect.objectContaining({
      q: 'asha', kind: 'MOST_IMPROVED', withCancelled: true, page: 0 })))
  })

  it('Reprint shows the same certificate to check, then Print or Download; Cancel asks why first', async () => {
    const user = userEvent.setup()
    const file = { blob: new Blob(['%PDF'], { type: 'application/pdf' }), fileName: 'Certificate-CERT-2026-0001.pdf' }
    vi.mocked(api.fetchCertificatesPdf).mockResolvedValue(file)
    vi.mocked(api.cancelCertificate).mockResolvedValue(cert('1', { cancelled: true }))
    show()
    await user.click(await screen.findByRole('button', { name: 'Reprint CERT-2026-0001' }))
    expect(api.fetchCertificatesPdf).toHaveBeenCalledWith(['1'])
    const view = await screen.findByRole('dialog', { name: 'Check before printing' })
    expect(within(view).getByTitle('Certificate preview')).toBeInTheDocument()
    expect(printPdf).not.toHaveBeenCalled()
    await user.click(within(view).getByRole('button', { name: 'Print' }))
    expect(printPdf).toHaveBeenCalledWith(file.blob)
    await user.click(within(view).getByRole('button', { name: 'Download' }))
    expect(reports.saveBlob).toHaveBeenCalledWith(file.blob, 'Certificate-CERT-2026-0001.pdf')
    await user.click(within(view).getByRole('button', { name: 'Close' }))
    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Check before printing' })).toBeNull())
    await user.click(screen.getByRole('button', { name: 'Cancel CERT-2026-0001' }))
    const dialog = screen.getByRole('dialog')
    expect(within(dialog).getByRole('button', { name: 'Cancel the certificate' })).toBeDisabled()
    await user.type(within(dialog).getByLabelText('Why is it cancelled?'), 'Printed with the wrong name')
    await user.click(within(dialog).getByRole('button', { name: 'Cancel the certificate' }))
    await waitFor(() => expect(api.cancelCertificate).toHaveBeenCalledWith('1', 'Printed with the wrong name'))
  })

  it('without the issue permission there is no Cancel, only Reprint', async () => {
    perms.issue = false
    show()
    expect(await screen.findByRole('button', { name: 'Reprint CERT-2026-0001' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /^Cancel CERT/ })).toBeNull()
  })
})
