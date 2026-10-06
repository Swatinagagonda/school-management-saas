import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as academicsApi from '@/api/endpoints/academics'
import * as examsApi from '@/api/endpoints/exams'
import type { ClassResultResponse, ExamResponse, StudentResultResponse } from '@/api/types'
import { ResultsPage } from './ResultsPage'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ can: (p: string) => auth.permissions.includes(p) }),
}))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => ({ success: vi.fn(), error: vi.fn() }) }))
vi.mock('@/api/endpoints/academics', () => ({ fetchSections: vi.fn() }))
vi.mock('@/api/endpoints/exams', () => ({
  fetchExams: vi.fn(),
  fetchClassResults: vi.fn(),
  fetchCorrections: vi.fn(),
  fetchExamSchedules: vi.fn(),
  correctMark: vi.fn(),
}))

function row(id: string, name: string, over: Partial<StudentResultResponse> = {}): StudentResultResponse {
  return {
    studentId: id, studentName: name, admissionNumber: `ADM-${id}`, className: 'Grade 5', sectionName: 'A',
    examName: 'Half-Yearly',
    subjects: [
      { subjectId: 'maths', subjectName: 'Mathematics', subjectCode: 'MATH', maxMarks: '100.00', passingMarks: '40.00',
        marksObtained: '90.00', absent: false, passed: true, percentage: '90.00', grade: 'A', remarks: null },
    ],
    totalMarks: '90.00', totalMaxMarks: '100.00', percentage: '90.00', grade: 'A', passed: true, outcome: 'PASS',
    subjectsPassed: 1, subjectsFailed: 0, subjectsAbsent: 0, sectionRank: 1, classRank: 1, sectionSize: 2, published: true,
    ...over,
  }
}

const KIRAN = row('k', 'Kiran Rao', {
  subjects: [{ subjectId: 'maths', subjectName: 'Mathematics', subjectCode: 'MATH', maxMarks: '100.00', passingMarks: '40.00',
    marksObtained: null, absent: true, passed: null, percentage: null, grade: null, remarks: null }],
  totalMarks: '0.00', totalMaxMarks: '0.00', percentage: '0.00', grade: null, passed: false, outcome: 'INCOMPLETE',
  subjectsPassed: 0, subjectsAbsent: 1, sectionRank: null, classRank: null,
})

const RESULTS: ClassResultResponse = {
  examId: 'e1', examName: 'Half-Yearly', className: 'Grade 5', sectionName: 'A', published: true,
  studentCount: 2, passedCount: 1, classAverage: '90.00', highestPercentage: '90.00',
  results: [row('r', 'Ravi Rao'), KIRAN],
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/exams/results?examId=e1&sectionId=s1']}>
        <ResultsPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

const desktopRow = async (name: string) =>
  (await screen.findAllByRole('row')).find((r) => r.textContent?.includes(name))!

beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(examsApi.fetchExams).mockResolvedValue([])
  vi.mocked(academicsApi.fetchSections).mockResolvedValue([])
  vi.mocked(examsApi.fetchClassResults).mockResolvedValue(RESULTS)
  vi.mocked(examsApi.fetchCorrections).mockResolvedValue([])
  vi.mocked(examsApi.fetchExamSchedules).mockResolvedValue([
    { id: 'paper-maths', classId: 'c5', className: 'Grade 5', subjectId: 'maths', subjectName: 'Mathematics',
      subjectCode: 'MATH', examDate: '2026-09-01', startTime: null, endTime: null, maxMarks: '100.00',
      passingMarks: '40.00', room: null, marksEntered: 2 },
  ])
})

describe('ResultsPage', () => {
  it('shows Incomplete, with no position, for a student who missed a paper', async () => {
    auth.permissions = ['result:read']
    renderPage()

    const kiran = await desktopRow('Kiran Rao')
    expect(within(kiran).getByText('Incomplete')).toBeInTheDocument()
    expect(within(kiran).getAllByRole('cell')[0]).toHaveTextContent('—')
  })

  it('offers Correct only to someone who may correct marks', async () => {
    auth.permissions = ['result:read']
    renderPage()
    await desktopRow('Kiran Rao')
    expect(screen.queryByRole('button', { name: /Correct a mark for/ })).not.toBeInTheDocument()
  })

  it('completes an Absent paper with a new mark and a reason', async () => {
    auth.permissions = ['result:read', 'marks:correct']
    vi.mocked(examsApi.correctMark).mockResolvedValue({} as never)
    const user = userEvent.setup()
    renderPage()

    const kiran = await desktopRow('Kiran Rao')
    await user.click(within(kiran).getByRole('button', { name: 'Correct a mark for Kiran Rao' }))
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByRole('combobox', { name: 'Paper' })).toHaveTextContent('Mathematics — now Absent')
    expect(within(dialog).getByText(/the family is told/)).toBeInTheDocument()

    await user.type(within(dialog).getByLabelText(/New mark/), '95')
    await user.type(within(dialog).getByLabelText('Reason'), 'too short')
    expect(within(dialog).getByRole('button', { name: 'Save correction' })).toBeDisabled()
    await user.type(within(dialog).getByLabelText('Reason'), ' of a reason')
    await user.click(within(dialog).getByRole('button', { name: 'Save correction' }))

    expect(examsApi.correctMark).toHaveBeenCalledWith({
      scheduleId: 'paper-maths', studentId: 'k', marks: '95', reason: 'too short of a reason',
    })
  })

  it('tags a corrected result and opens its history', async () => {
    auth.permissions = ['result:read']
    vi.mocked(examsApi.fetchCorrections).mockResolvedValue([
      { id: 'c1', studentId: 'k', studentName: 'Kiran Rao', subjectId: 'maths', subjectName: 'Mathematics',
        oldValue: 'Absent', newMarks: '95.00', reason: 'Answer script found after re-check',
        correctedBy: 'Meena Rao', correctedAt: '2026-10-06T05:30:00Z' },
    ])
    const user = userEvent.setup()
    renderPage()

    const kiran = await desktopRow('Kiran Rao')
    await user.click(await within(kiran).findByRole('button', { name: 'Corrections for Kiran Rao' }))
    const dialog = await screen.findByRole('dialog', { name: 'Corrections · Kiran Rao' })
    expect(dialog).toHaveTextContent('Mathematics: Absent → 95.00')
    expect(dialog).toHaveTextContent('Answer script found after re-check')
    expect(dialog).toHaveTextContent('Meena Rao')
  })

  it('offers a combined result of the published exams that count, ticked, and prints it for the section or one student', async () => {
    auth.permissions = ['result:read']
    const exam = (id: string, name: string, weightage: string, published: boolean): ExamResponse => ({
      id, name, examType: 'MIDTERM', weightage, startDate: '2026-09-01', endDate: '2026-09-10',
      status: published ? 'PUBLISHED' : 'DRAFT', published, publishedAt: null, paperCount: 2, marksEntered: 4, marksExpected: 4,
    })
    vi.mocked(examsApi.fetchExams).mockResolvedValue([
      exam('e1', 'Half-Yearly', '40.00', true),
      exam('e2', 'Final', '60.00', true),
      exam('e3', 'Unit Test 3', '20.00', false),
      exam('e4', 'Practice', '0.00', true),
    ])
    const user = userEvent.setup()
    renderPage()

    await desktopRow('Kiran Rao')
    await user.click(screen.getByRole('button', { name: 'Combined result' }))
    const dialog = await screen.findByRole('dialog', { name: 'Combined result · Grade 5 A' })

    // Published with a weightage above 0, every one ticked; the draft and the 0 are not offered.
    expect(within(dialog).getByRole('checkbox', { name: /Half-Yearly/ })).toBeChecked()
    expect(within(dialog).getByRole('checkbox', { name: /Final/ })).toBeChecked()
    expect(within(dialog).queryByRole('checkbox', { name: /Unit Test 3/ })).not.toBeInTheDocument()
    expect(within(dialog).queryByRole('checkbox', { name: /Practice/ })).not.toBeInTheDocument()
    expect(within(dialog).getByRole('status')).toHaveTextContent('The weightages add up to 100.')
    expect(within(dialog).getByRole('link', { name: 'Print result cards' }))
      .toHaveAttribute('href', '/print/combined-result?sectionId=s1&examIds=e1%2Ce2')

    // Leaving one out: a weighted average, and the card will say so.
    await user.click(within(dialog).getByRole('checkbox', { name: /Final/ }))
    expect(within(dialog).getByRole('status')).toHaveTextContent('add up to 40, not 100, so each subject will be a weighted average')
    expect(within(dialog).getByRole('link', { name: 'Print result cards' }))
      .toHaveAttribute('href', '/print/combined-result?sectionId=s1&examIds=e1')

    // One student.
    await user.selectOptions(within(dialog).getByLabelText('For'), 'Kiran Rao')
    expect(within(dialog).getByRole('link', { name: 'Print result card' }))
      .toHaveAttribute('href', '/print/combined-result?sectionId=s1&examIds=e1&studentId=k')

    // None chosen: nothing to print.
    await user.click(within(dialog).getByRole('checkbox', { name: /Half-Yearly/ }))
    expect(within(dialog).queryByRole('link', { name: /Print result/ })).not.toBeInTheDocument()
    expect(within(dialog).getByRole('button', { name: 'Print result cards' })).toBeDisabled()
  })

  it('lists results by position: ties together, students without a position last', async () => {
    auth.permissions = ['result:read']
    vi.mocked(examsApi.fetchClassResults).mockResolvedValue({
      ...RESULTS,
      results: [
        KIRAN,
        row('z', 'Zara Ali', { sectionRank: 3 }),
        row('m', 'Meera Das', { sectionRank: 1 }),
        row('n', 'No Marks', { outcome: 'NO_MARKS', sectionRank: null, passed: false }),
        row('a', 'Arun Bose', { sectionRank: 1 }),
      ],
    })
    renderPage()

    await desktopRow('Zara Ali')
    // The table's rows, top to bottom, by the student named in each.
    const names = (await screen.findAllByRole('row'))
      .map((r) => (r.textContent ?? '').match(/Arun Bose|Meera Das|Zara Ali|Kiran Rao|No Marks/)?.[0])
      .filter(Boolean)
    expect(names).toEqual(['Arun Bose', 'Meera Das', 'Zara Ali', 'Kiran Rao', 'No Marks'])
  })
})
