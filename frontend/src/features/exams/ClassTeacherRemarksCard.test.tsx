import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as aiApi from '@/api/endpoints/ai'
import * as examsApi from '@/api/endpoints/exams'
import type { AiStatus, RemarksSheet } from '@/api/types'
import { ClassTeacherRemarksCard } from './ClassTeacherRemarksCard'

vi.mock('@/api/endpoints/ai', () => ({ fetchAiStatus: vi.fn(), suggestRemark: vi.fn() }))
vi.mock('@/api/endpoints/exams', () => ({ fetchRemarks: vi.fn(), saveRemark: vi.fn() }))

const ai = vi.mocked(aiApi)
const exams = vi.mocked(examsApi)

const ON: AiStatus = { enabled: true, inPlan: true, usedThisMonth: 0, monthlyLimit: 300, provider: 'simulated', providerLabel: 'Simulated', external: false }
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
  ai.fetchAiStatus.mockResolvedValue(ON)
  exams.fetchRemarks.mockResolvedValue(SHEET)
})

describe("Class teacher's remarks", () => {
  it('the AI suggestion only fills the box; Save stores it', async () => {
    const user = userEvent.setup()
    ai.suggestRemark.mockResolvedValue({ remark: 'Ananya does well in Mathematics.' })
    exams.saveRemark.mockResolvedValue({ ...SHEET.rows[0]!, remark: 'Ananya does well in Mathematics!', writtenBy: 'Kavitha Rao' })
    renderCard()

    expect(await screen.findByText(/1 of 2 written/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'AI suggest for Ananya Sharma' }))
    const box = screen.getByLabelText(/Ananya Sharma/)
    await waitFor(() => expect(box).toHaveValue('Ananya does well in Mathematics.'))
    expect(ai.suggestRemark).toHaveBeenCalledWith('e1', 's1')
    expect(exams.saveRemark).not.toHaveBeenCalled()

    await user.type(box, '{backspace}!')
    await user.click(screen.getByRole('button', { name: 'Save remark for Ananya Sharma' }))
    await waitFor(() => expect(exams.saveRemark).toHaveBeenCalledWith('e1', 's1', 'Ananya does well in Mathematics!'))
  })

  it('without the AI on, there is no AI button', async () => {
    ai.fetchAiStatus.mockResolvedValue({ ...ON, enabled: false })
    renderCard()
    expect(await screen.findByLabelText(/Ravi Kumar/)).toHaveValue('Works hard.')
    expect(screen.queryByRole('button', { name: /AI suggest/ })).not.toBeInTheDocument()
  })

  it('someone who cannot write them reads the remarks', async () => {
    exams.fetchRemarks.mockResolvedValue({ ...SHEET, canEdit: false })
    renderCard()
    expect(await screen.findByText('Works hard.')).toBeInTheDocument()
    expect(screen.getByText(/written by Kavitha Rao/)).toBeInTheDocument()
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument()
  })
})
