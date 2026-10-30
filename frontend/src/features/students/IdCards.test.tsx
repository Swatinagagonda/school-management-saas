import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import * as reports from '@/api/endpoints/reports'
import * as pdfs from '@/api/endpoints/studentPdfs'
import * as printing from '@/lib/printPdf'
import { IdCardPreviewDialog, StudentIdCardButton } from './IdCards'

const toast = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => toast }))
vi.mock('@/lib/printPdf', () => ({ printPdf: vi.fn() }))
vi.mock('@/api/endpoints/reports', () => ({ saveBlob: vi.fn() }))
vi.mock('@/api/endpoints/studentPdfs', () => ({
  fetchStudentIdCard: vi.fn(),
  fetchStudentIdCardPreview: vi.fn(),
  fetchSectionIdCards: vi.fn(),
  fetchSectionIdCardsPreview: vi.fn(),
}))

const pdf = new Blob(['%PDF'], { type: 'application/pdf' })

function renderIn(ui: React.ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}>{ui}</QueryClientProvider>)
}

beforeEach(() => {
  vi.clearAllMocks()
  vi.mocked(pdfs.fetchStudentIdCardPreview).mockResolvedValue({ image: 'data:image/png;base64,AAAA', cards: 1, pages: 1, logo: 'OK' })
  vi.mocked(pdfs.fetchStudentIdCard).mockResolvedValue({ blob: pdf, fileName: 'id-card-ADM-1.pdf' })
})

describe('The ID card preview', () => {
  it("the student's page: ID card opens the card as it will print, nothing downloaded yet", async () => {
    const user = userEvent.setup()
    renderIn(<StudentIdCardButton studentId="st-1" name="Asha Rao" />)
    await user.click(screen.getByRole('button', { name: 'ID card' }))

    expect(await screen.findByRole('img', { name: 'ID card for Asha Rao' })).toHaveAttribute('src', 'data:image/png;base64,AAAA')
    expect(screen.getByRole('dialog', { name: 'ID card for Asha Rao' })).toHaveTextContent('Print on card or thick paper')
    expect(pdfs.fetchStudentIdCard).not.toHaveBeenCalled()
    expect(reports.saveBlob).not.toHaveBeenCalled()
  })

  it('Print sends the PDF to the printer; Download PDF saves it; the PDF is fetched once', async () => {
    const user = userEvent.setup()
    renderIn(<IdCardPreviewDialog target={{ kind: 'student', id: 'st-1', name: 'Asha Rao' }} onClose={() => undefined} />)
    await screen.findByRole('img', { name: 'ID card for Asha Rao' })

    await user.click(screen.getByRole('button', { name: 'Print' }))
    await waitFor(() => expect(printing.printPdf).toHaveBeenCalledWith(pdf))
    await user.click(screen.getByRole('button', { name: 'Download PDF' }))
    await waitFor(() => expect(reports.saveBlob).toHaveBeenCalledWith(pdf, 'id-card-ADM-1.pdf'))
    expect(toast.success).toHaveBeenCalledWith("Asha Rao's ID card is in your downloads.")
    expect(pdfs.fetchStudentIdCard).toHaveBeenCalledTimes(1)
  })

  it('the buttons wait for the preview', () => {
    vi.mocked(pdfs.fetchStudentIdCardPreview).mockReturnValue(new Promise(() => undefined))
    renderIn(<IdCardPreviewDialog target={{ kind: 'student', id: 'st-1', name: 'Asha Rao' }} onClose={() => undefined} />)
    expect(screen.getByRole('button', { name: 'Print' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Download PDF' })).toBeDisabled()
  })

  it('a missing or small logo is pointed out before printing', async () => {
    vi.mocked(pdfs.fetchStudentIdCardPreview).mockResolvedValue({ image: 'data:image/png;base64,AAAA', cards: 1, pages: 1, logo: 'LOW_QUALITY' })
    renderIn(<IdCardPreviewDialog target={{ kind: 'student', id: 'st-1', name: 'Asha Rao' }} onClose={() => undefined} />)
    expect(await screen.findByText('The logo is small and may print blurry')).toBeInTheDocument()
  })

  it("a refusal shows the server's reason in the window", async () => {
    vi.mocked(pdfs.fetchSectionIdCardsPreview).mockRejectedValue(
      new ApiError(422, 'BUSINESS_RULE_VIOLATION', 'No students are studying in Grade 6 B this session.'))
    renderIn(<IdCardPreviewDialog target={{ kind: 'section', id: 'sec-b', label: 'Grade 6 B' }} onClose={() => undefined} />)
    expect(await screen.findByRole('alert')).toHaveTextContent('No students are studying in Grade 6 B this session.')
    expect(screen.getByRole('button', { name: 'Download PDF' })).toBeDisabled()
  })
})
