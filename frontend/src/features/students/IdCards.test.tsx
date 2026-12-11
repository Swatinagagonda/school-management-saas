import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import * as reports from '@/api/endpoints/reports'
import * as pdfs from '@/api/endpoints/studentPdfs'
import * as printing from '@/lib/printPdf'
import { IdCardPreviewDialog, StaffIdCardButton, StudentIdCardButton } from './IdCards'

const toast = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => toast }))
vi.mock('@/lib/printPdf', () => ({ printPdf: vi.fn() }))
vi.mock('@/api/endpoints/reports', () => ({ saveBlob: vi.fn() }))
vi.mock('@/api/endpoints/studentPdfs', () => ({
  fetchStudentIdCard: vi.fn(),
  fetchStudentIdCardPreview: vi.fn(),
  fetchSectionIdCards: vi.fn(),
  fetchSectionIdCardsPreview: vi.fn(),
  fetchStaffIdCard: vi.fn(),
  fetchStaffIdCardPreview: vi.fn(),
  fetchAllStaffIdCards: vi.fn(),
  fetchAllStaffIdCardsPreview: vi.fn(),
  fetchSectionIdCardCheck: vi.fn(() => Promise.resolve([])),
  fetchAllStaffIdCardCheck: vi.fn(() => Promise.resolve([])),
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

describe('Staff ID cards', () => {
  it("the staff member's page: Staff ID card opens their card; Download PDF saves it", async () => {
    const user = userEvent.setup()
    vi.mocked(pdfs.fetchStaffIdCardPreview).mockResolvedValue({ image: 'data:image/png;base64,BBBB', cards: 1, pages: 1, logo: 'OK' })
    vi.mocked(pdfs.fetchStaffIdCard).mockResolvedValue({ blob: pdf, fileName: 'staff-id-card-EMP-7.pdf' })
    renderIn(<StaffIdCardButton staffId="sf-7" name="Lakshmi Narayanan" />)
    await user.click(screen.getByRole('button', { name: 'Staff ID card' }))

    expect(await screen.findByRole('img', { name: 'Staff ID card for Lakshmi Narayanan' })).toHaveAttribute('src', 'data:image/png;base64,BBBB')
    expect(pdfs.fetchStaffIdCardPreview).toHaveBeenCalledWith('sf-7')
    expect(pdfs.fetchStaffIdCard).not.toHaveBeenCalled()
    await user.click(screen.getByRole('button', { name: 'Download PDF' }))
    await waitFor(() => expect(reports.saveBlob).toHaveBeenCalledWith(pdf, 'staff-id-card-EMP-7.pdf'))
    expect(toast.success).toHaveBeenCalledWith("Lakshmi Narayanan's ID card is in your downloads.")
  })

  it("everyone's cards: the first page, the totals, and Print", async () => {
    const user = userEvent.setup()
    vi.mocked(pdfs.fetchAllStaffIdCardsPreview).mockResolvedValue({ image: 'data:image/png;base64,CCCC', cards: 12, pages: 2, logo: 'OK' })
    vi.mocked(pdfs.fetchAllStaffIdCards).mockResolvedValue({ blob: pdf, fileName: 'staff-id-cards.pdf' })
    renderIn(<IdCardPreviewDialog target={{ kind: 'allStaff' }} onClose={() => undefined} />)

    expect(await screen.findByRole('img', { name: 'First page of the staff ID cards' })).toBeInTheDocument()
    expect(screen.getByRole('dialog', { name: 'Staff ID cards' })).toHaveTextContent('12 cards on 2 A4 pages. Page 1 shown.')
    await user.click(screen.getByRole('button', { name: 'Print' }))
    await waitFor(() => expect(printing.printPdf).toHaveBeenCalledWith(pdf))
  })

  it("a refusal shows the server's reason", async () => {
    vi.mocked(pdfs.fetchStaffIdCardPreview).mockRejectedValue(
      new ApiError(422, 'BUSINESS_RULE_VIOLATION', 'Only someone who works here gets an ID card. Gone Away has resigned.'))
    renderIn(<IdCardPreviewDialog target={{ kind: 'staff', id: 'sf-1', name: 'Gone Away' }} onClose={() => undefined} />)
    expect(await screen.findByRole('alert')).toHaveTextContent('Gone Away has resigned.')
  })
})

describe('The ID card preview (2026-12-06): two-sided cards', () => {
  it('with a back, it says to print on both sides, flipping on the long edge; without one it says nothing', async () => {
    vi.mocked(pdfs.fetchSectionIdCardsPreview).mockResolvedValueOnce({ image: 'data:image/png;base64,AAAA', cards: 30, pages: 8, logo: 'OK', twoSided: true })
    const first = renderIn(<IdCardPreviewDialog target={{ kind: 'section', id: 's-1', label: 'Grade 5 A' }} onClose={() => {}} />)
    expect(await screen.findByText(/print on both sides of the paper, flipping\s+on the long edge/)).toBeInTheDocument()
    first.unmount()
    vi.mocked(pdfs.fetchSectionIdCardsPreview).mockResolvedValueOnce({ image: 'data:image/png;base64,AAAA', cards: 30, pages: 4, logo: 'OK', twoSided: false })
    renderIn(<IdCardPreviewDialog target={{ kind: 'section', id: 's-1', label: 'Grade 5 A' }} onClose={() => {}} />)
    expect(await screen.findByRole('img')).toBeInTheDocument()
    expect(screen.queryByText(/print on both sides/)).toBeNull()
  })
})

describe('The ID card preview (2026-12-06): missing photos', () => {
  it('says how many students have no photo; nothing when all have one', async () => {
    vi.mocked(pdfs.fetchSectionIdCardsPreview).mockResolvedValueOnce({ image: 'data:image/png;base64,AAAA', cards: 30, pages: 4, logo: 'OK', withoutPhoto: 3 })
    const first = renderIn(<IdCardPreviewDialog target={{ kind: 'section', id: 's-1', label: 'Grade 5 A' }} onClose={() => {}} />)
    expect(await screen.findByText(/3 students have no photo/)).toBeInTheDocument()
    expect(screen.getByText(/empty Photo box/)).toBeInTheDocument()
    first.unmount()
    vi.mocked(pdfs.fetchAllStaffIdCardsPreview).mockResolvedValueOnce({ image: 'data:image/png;base64,AAAA', cards: 9, pages: 1, logo: 'OK', withoutPhoto: 1 })
    const second = renderIn(<IdCardPreviewDialog target={{ kind: 'allStaff' }} onClose={() => {}} />)
    expect(await screen.findByText(/1 staff member has no photo/)).toBeInTheDocument()
    second.unmount()
    vi.mocked(pdfs.fetchSectionIdCardsPreview).mockResolvedValueOnce({ image: 'data:image/png;base64,AAAA', cards: 30, pages: 4, logo: 'OK', withoutPhoto: 0 })
    renderIn(<IdCardPreviewDialog target={{ kind: 'section', id: 's-1', label: 'Grade 5 A' }} onClose={() => {}} />)
    expect(await screen.findByRole('img')).toBeInTheDocument()
    expect(screen.queryByText(/no photo/)).toBeNull()
  })
})

/* Owner, 2026-12-11 (from sdev's ID card maker): how the cards come out, and a check before printing. */
describe('ID cards: output and check before printing', () => {
  const section = { kind: 'section' as const, id: 'sec-a', label: 'Grade 5 A' }
  beforeEach(() => {
    vi.mocked(pdfs.fetchSectionIdCardsPreview).mockResolvedValue({ image: 'data:image/png;base64,AAAA', cards: 30, pages: 4, logo: 'OK' })
    vi.mocked(pdfs.fetchSectionIdCards).mockResolvedValue({ blob: pdf, fileName: 'id-cards.pdf' })
  })

  it('lists the cards that need a look, each linked to the student', async () => {
    vi.mocked(pdfs.fetchSectionIdCardCheck).mockResolvedValue([
      { id: 'st-9', name: 'Ravi Kumar', problems: ['No photo', 'No blood group'] },
    ])
    renderIn(<IdCardPreviewDialog target={section} onClose={() => undefined} />)
    const list = await screen.findByTestId('check-list')
    expect(list).toHaveTextContent('1 card needs a look before printing')
    expect(list).toHaveTextContent('No photo · No blood group')
    expect(screen.getByRole('link', { name: 'Ravi Kumar' })).toHaveAttribute('href', '/students/st-9')
  })

  it('says all is well when every card is complete', async () => {
    vi.mocked(pdfs.fetchSectionIdCardCheck).mockResolvedValue([])
    renderIn(<IdCardPreviewDialog target={section} onClose={() => undefined} />)
    expect(await screen.findByTestId('check-ok')).toHaveTextContent('Every card has its photo and details')
  })

  it('PVC prints and downloads a PDF; pictures download a zip and cannot be printed', async () => {
    const user = userEvent.setup()
    renderIn(<IdCardPreviewDialog target={section} onClose={() => undefined} />)
    await screen.findByRole('img', { name: 'First page of the ID cards for Grade 5 A' })
    expect(screen.getByRole('radio', { name: 'A4 sheets' })).toHaveAttribute('aria-checked', 'true')

    await user.click(screen.getByRole('radio', { name: 'PVC card printer' }))
    await user.click(screen.getByRole('button', { name: 'Print' }))
    await waitFor(() => expect(pdfs.fetchSectionIdCards).toHaveBeenLastCalledWith('sec-a', undefined, undefined, 'PVC'))

    vi.mocked(pdfs.fetchSectionIdCards).mockResolvedValue({ blob: pdf, fileName: 'id-cards-png.zip' })
    await user.click(screen.getByRole('radio', { name: 'PNG pictures' }))
    expect(screen.getByRole('button', { name: 'Print' })).toBeDisabled()
    await user.click(screen.getByRole('button', { name: 'Download zip' }))
    await waitFor(() => expect(reports.saveBlob).toHaveBeenCalledWith(pdf, 'id-cards-png.zip'))
    expect(pdfs.fetchSectionIdCards).toHaveBeenLastCalledWith('sec-a', undefined, undefined, 'PNG')
  })

  it("a single student's card has no output choice or check", async () => {
    renderIn(<IdCardPreviewDialog target={{ kind: 'student', id: 'st-1', name: 'Asha Rao' }} onClose={() => undefined} />)
    await screen.findByRole('img', { name: 'ID card for Asha Rao' })
    expect(screen.queryByRole('radiogroup', { name: 'How the cards come out' })).not.toBeInTheDocument()
    expect(pdfs.fetchSectionIdCardCheck).not.toHaveBeenCalled()
  })
})
