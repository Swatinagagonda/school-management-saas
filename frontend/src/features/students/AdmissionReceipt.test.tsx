import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import * as pdfs from '@/api/endpoints/studentPdfs'
import { AdmissionReceiptButton, JustAdmittedNote } from './AdmissionReceipt'

const toast = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => toast }))
vi.mock('@/api/endpoints/studentPdfs', () => ({ downloadAdmissionReceipt: vi.fn(), downloadStudentIdCard: vi.fn() }))

function renderIn(ui: React.ReactNode) {
  const client = new QueryClient({ defaultOptions: { mutations: { retry: false } } })
  return render(<QueryClientProvider client={client}>{ui}</QueryClientProvider>)
}

beforeEach(() => vi.clearAllMocks())

describe('The admission receipt', () => {
  it('a just-admitted child: the note says so and saves the receipt in one tap', async () => {
    vi.mocked(pdfs.downloadAdmissionReceipt).mockResolvedValue(undefined)
    const user = userEvent.setup()
    renderIn(<JustAdmittedNote studentId="st-1" name="Asha Rao" />)

    expect(screen.getByText('Asha Rao is admitted.')).toBeInTheDocument()
    expect(screen.getByText('Give the family their admission receipt.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Save admission receipt (PDF)' }))
    expect(pdfs.downloadAdmissionReceipt).toHaveBeenCalledWith('st-1')
    await vi.waitFor(() => expect(toast.success).toHaveBeenCalledWith("Asha Rao's admission receipt is in your downloads."))
  })

  it("the page's button, and the server's reason when it cannot", async () => {
    vi.mocked(pdfs.downloadAdmissionReceipt).mockRejectedValue(new ApiError(404, 'RESOURCE_NOT_FOUND', 'Student not found'))
    const user = userEvent.setup()
    renderIn(<AdmissionReceiptButton studentId="st-9" name="Gone Away" />)

    await user.click(screen.getByRole('button', { name: 'Admission receipt (PDF)' }))
    await vi.waitFor(() => expect(toast.error).toHaveBeenCalledWith('Student not found'))
  })
})
