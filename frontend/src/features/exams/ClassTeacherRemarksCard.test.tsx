import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as examsApi from '@/api/endpoints/exams'
import type { RemarksSheet } from '@/api/types'
import { ClassTeacherRemarksCard } from './ClassTeacherRemarksCard'

vi.mock('@/api/endpoints/exams', () => ({ fetchRemarks: vi.fn(), saveRemark: vi.fn() }))

const exams = vi.mocked(examsApi)

const SHEET: RemarksSheet = {
  canEdit: true,
  classTeacher: 'Kavitha Rao',
  rows: [
    { studentId: 's1', studentName: 'Ananya Sharma', rollNumber: '1', remark: null, writtenBy: null },
    { studentId: 's2', studentName: 'Ravi Kumar', rollNumber: '2', remark: 'Works hard.', writtenBy: 'Kavitha Rao' },
  ],
}

function renderCard() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><ClassTeacherRemarksCard examId="e1" sectionId="sec1" /></QueryClientProvider>)
}

beforeEach(() => {
  vi.resetAllMocks()
  exams.fetchRemarks.mockResolvedValue(SHEET)
})

describe("Class teacher's remarks", () => {
  it('the class teacher writes a remark and Save stores it', async () => {
    const user = userEvent.setup()
    exams.saveRemark.mockResolvedValue({ ...SHEET.rows[0]!, remark: 'Does well in Mathematics.', writtenBy: 'Kavitha Rao' })
    renderCard()

    expect(await screen.findByText(/1 of 2 written/)).toBeInTheDocument()
    const save = screen.getByRole('button', { name: 'Save remark for Ananya Sharma' })
    expect(save).toBeDisabled()
    // The Save button's label names the student too, so ask for the text box itself.
    await user.type(screen.getByRole('textbox', { name: /Ananya Sharma/ }), 'Does well in Mathematics.')
    await user.click(save)
    await waitFor(() => expect(exams.saveRemark).toHaveBeenCalledWith('e1', 's1', 'Does well in Mathematics.'))
  })

  it('shows the saved remark, and offers no AI', async () => {
    renderCard()
    expect(await screen.findByRole('textbox', { name: /Ravi Kumar/ })).toHaveValue('Works hard.')
    expect(screen.queryByRole('button', { name: /AI/ })).not.toBeInTheDocument()
  })

  it('someone who cannot write them reads the remarks', async () => {
    exams.fetchRemarks.mockResolvedValue({ ...SHEET, canEdit: false })
    renderCard()
    expect(await screen.findByText('Works hard.')).toBeInTheDocument()
    expect(screen.getByText(/written by Kavitha Rao/)).toBeInTheDocument()
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument()
  })
})
