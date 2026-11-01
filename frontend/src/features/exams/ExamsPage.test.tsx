import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as academics from '@/api/endpoints/academics'
import * as exams from '@/api/endpoints/exams'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { ExamsPage } from './ExamsPage'

vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => ({ can: () => true }) }))
vi.mock('@/api/endpoints/academics', () => ({ fetchClasses: vi.fn(), fetchSubjects: vi.fn(), fetchCurriculum: vi.fn() }))
vi.mock('@/api/endpoints/examPrints', () => ({ fetchExamPrintSettings: vi.fn().mockResolvedValue({}), updateExamPrintSettings: vi.fn() }))
vi.mock('@/api/endpoints/exams', () => ({
  addExamSchedule: vi.fn(), createExam: vi.fn(), deleteExam: vi.fn(), deleteExamSchedule: vi.fn(),
  fetchExamSchedules: vi.fn(), fetchExams: vi.fn(), publishExam: vi.fn(),
}))

async function openForm() {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter>
        <ToastProvider>
          <ConfirmProvider>
            <ExamsPage />
          </ConfirmProvider>
        </ToastProvider>
      </MemoryRouter>
    </QueryClientProvider>,
  )
  await userEvent.click((await screen.findAllByRole('button', { name: /New exam/ }))[0]!)
}

/** A date box takes a typed value as one change. */
const setDate = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } })

beforeEach(() => {
  vi.clearAllMocks()
  vi.mocked(exams.fetchExams).mockResolvedValue([])
  vi.mocked(exams.createExam).mockResolvedValue({} as never)
  vi.mocked(academics.fetchClasses).mockResolvedValue([{ id: 'c5', name: 'Grade 5' }, { id: 'c6', name: 'Grade 6' }] as never)
  vi.mocked(academics.fetchSubjects).mockResolvedValue([
    { id: 'en', name: 'English' }, { id: 'hi', name: 'Hindi' }, { id: 'ma', name: 'Mathematics' }, { id: 'sa', name: 'Sanskrit' },
  ] as never)
  // Grade 5 studies English, Hindi and Mathematics (not Sanskrit).
  vi.mocked(academics.fetchCurriculum).mockResolvedValue([
    { subjectId: 'en', subjectName: 'English' }, { subjectId: 'hi', subjectName: 'Hindi' }, { subjectId: 'ma', subjectName: 'Mathematics' },
  ] as never)
})

const EXAM = { id: 'x1', name: 'Half Yearly', examType: 'MIDTERM', weightage: '1', startDate: '2026-12-07', endDate: '2026-12-14',
  status: 'SCHEDULED', published: false, publishedAt: null, paperCount: 1, marksEntered: 0, marksExpected: 0 }
const paper = (subjectId: string, subjectName: string) => ({ id: `p-${subjectId}`, classId: 'c5', className: 'Grade 5', subjectId,
  subjectName, subjectCode: subjectId, examDate: '2026-12-07', startTime: null, endTime: null, maxMarks: '100', passingMarks: '40',
  room: null, marksEntered: 0 })

function renderPage() {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter><ToastProvider><ConfirmProvider><ExamsPage /></ConfirmProvider></ToastProvider></MemoryRouter>
    </QueryClientProvider>,
  )
}

/** Opens Half Yearly's papers and chooses Grade 5. Mathematics already has a paper. */
async function openPapers() {
  vi.mocked(exams.fetchExams).mockResolvedValue([EXAM] as never)
  vi.mocked(exams.fetchExamSchedules).mockResolvedValue([paper('ma', 'Mathematics')] as never)
  renderPage()
  await userEvent.click(await screen.findByRole('button', { name: 'Papers' }))
  await screen.findAllByRole('option', { name: 'Grade 5' })
  await userEvent.selectOptions(screen.getByLabelText('Class', { exact: true }), 'c5')
}
const subjectChoices = () =>
  Array.from((screen.getByLabelText('Subject', { exact: true }) as HTMLSelectElement).options).map((o) => o.textContent)

describe('New exam', () => {
  it('hints at a name: "e.g. Unit Test 1, Half Yearly"', async () => {
    await openForm()
    expect(screen.getByLabelText('Name', { exact: true })).toHaveAttribute('placeholder', 'e.g. Unit Test 1, Half Yearly')
  })

  it('the end date follows the start date, and says so', async () => {
    await openForm()
    expect(screen.getByText('Follows the start date until you change it.')).toBeInTheDocument()
    setDate('Starts', '2026-12-07')
    expect(screen.getByLabelText('Ends')).toHaveValue('2026-12-07')
    setDate('Starts', '2026-12-09')
    expect(screen.getByLabelText('Ends')).toHaveValue('2026-12-09')
  })

  it('once changed, the end date stays put; it is never left before the start', async () => {
    await openForm()
    setDate('Starts', '2026-12-07')
    setDate('Ends', '2026-12-14')
    expect(screen.queryByText('Follows the start date until you change it.')).not.toBeInTheDocument()
    setDate('Starts', '2026-12-08')
    expect(screen.getByLabelText('Ends')).toHaveValue('2026-12-14')
    // A start after the chosen end takes the end with it.
    setDate('Starts', '2026-12-20')
    expect(screen.getByLabelText('Ends')).toHaveValue('2026-12-20')
  })

  it('creates the exam with the dates shown', async () => {
    await openForm()
    await userEvent.type(screen.getByLabelText('Name', { exact: true }), 'Half Yearly')
    setDate('Starts', '2026-12-07')
    await userEvent.click(screen.getByRole('button', { name: 'Create exam' }))
    expect(exams.createExam).toHaveBeenCalledWith({ name: 'Half Yearly', examType: 'MIDTERM', startDate: '2026-12-07', endDate: '2026-12-07' })
  })
})

describe('Adding papers to an exam', () => {
  it('a new paper date starts at the first day of the exam', async () => {
    await openPapers()
    expect(screen.getByLabelText('Exam date')).toHaveValue('2026-12-07')
  })

  it('offers only the subjects of the class that have no paper yet in this exam', async () => {
    await openPapers()
    // Not Sanskrit (Grade 5 does not study it), not Mathematics (already has a paper).
    await vi.waitFor(() => expect(subjectChoices()).toEqual(['Subject', 'English', 'Hindi']))
  })

  it('after adding, the class, date and marks stay and the next subject is filled in, said so', async () => {
    vi.mocked(exams.addExamSchedule).mockResolvedValue({} as never)
    await openPapers()
    await vi.waitFor(() => expect(subjectChoices()).toContain('English'))
    await userEvent.selectOptions(screen.getByLabelText('Subject', { exact: true }), 'en')
    await userEvent.clear(screen.getByLabelText('Maximum marks'))
    await userEvent.type(screen.getByLabelText('Maximum marks'), '80')
    await userEvent.click(screen.getByRole('button', { name: 'Add' }))
    expect(exams.addExamSchedule).toHaveBeenCalledWith('x1', expect.objectContaining({ classId: 'c5', subjectId: 'en', examDate: '2026-12-07', maxMarks: '80' }))

    await vi.waitFor(() => expect(screen.getByLabelText('Subject', { exact: true })).toHaveValue('hi'))
    expect(screen.getByLabelText('Class', { exact: true })).toHaveValue('c5')
    expect(screen.getByLabelText('Exam date')).toHaveValue('2026-12-07')
    expect(screen.getByLabelText('Maximum marks')).toHaveValue('80')
    expect(screen.getByTestId('paper-note')).toHaveTextContent('Next subject filled in: Hindi')
    // Changing the subject is one choice away, and the note goes.
    await userEvent.selectOptions(screen.getByLabelText('Subject', { exact: true }), '')
    expect(screen.queryByTestId('paper-note')).not.toBeInTheDocument()
  })

  it('says so when every subject of the class has a paper', async () => {
    vi.mocked(exams.fetchExams).mockResolvedValue([EXAM] as never)
    vi.mocked(exams.fetchExamSchedules).mockResolvedValue([paper('ma', 'Mathematics'), paper('en', 'English'), paper('hi', 'Hindi')] as never)
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Papers' }))
    await screen.findAllByRole('option', { name: 'Grade 5' })
    await userEvent.selectOptions(screen.getByLabelText('Class', { exact: true }), 'c5')
    expect(await screen.findByTestId('paper-note')).toHaveTextContent('Every subject of Grade 5 has a paper in this exam.')
    expect(subjectChoices()).toEqual(['Subject'])
  })

  it('if the subjects of the class cannot be read, every subject is offered as before, less those with a paper', async () => {
    vi.mocked(academics.fetchCurriculum).mockRejectedValue(new Error('offline'))
    await openPapers()
    await vi.waitFor(() => expect(subjectChoices()).toEqual(['Subject', 'English', 'Hindi', 'Sanskrit']))
  })
})

describe("Adding papers: the subject's stored marks", () => {
  beforeEach(() => {
    // Grade 5's settings: English out of 80, pass at 28; Hindi out of 100, pass at 33; Mathematics has none.
    vi.mocked(academics.fetchCurriculum).mockResolvedValue([
      { subjectId: 'en', subjectName: 'English', maxMarks: 80, passingMarks: 28 },
      { subjectId: 'hi', subjectName: 'Hindi', maxMarks: 100, passingMarks: 33 },
      { subjectId: 'ma', subjectName: 'Mathematics', maxMarks: 0, passingMarks: 0 },
    ] as never)
  })

  it('choosing a subject fills in its maximum and passing marks, says so, and they stay editable', async () => {
    await openPapers()
    await vi.waitFor(() => expect(subjectChoices()).toContain('English'))
    await userEvent.selectOptions(screen.getByLabelText('Subject', { exact: true }), 'en')
    expect(screen.getByLabelText('Maximum marks')).toHaveValue('80')
    expect(screen.getByLabelText('Passing marks')).toHaveValue('28')
    expect(screen.getByTestId('paper-note')).toHaveTextContent("Marks filled in from English's settings: 80, pass at 28.")
    // Editable: typing over them is kept, and the note goes.
    await userEvent.clear(screen.getByLabelText('Maximum marks'))
    await userEvent.type(screen.getByLabelText('Maximum marks'), '50')
    expect(screen.getByLabelText('Maximum marks')).toHaveValue('50')
    expect(screen.queryByTestId('paper-note')).not.toBeInTheDocument()
  })

  it('after adding, the next subject comes with its own marks', async () => {
    vi.mocked(exams.addExamSchedule).mockResolvedValue({} as never)
    await openPapers()
    await vi.waitFor(() => expect(subjectChoices()).toContain('English'))
    await userEvent.selectOptions(screen.getByLabelText('Subject', { exact: true }), 'en')
    await userEvent.click(screen.getByRole('button', { name: 'Add' }))
    expect(exams.addExamSchedule).toHaveBeenCalledWith('x1', expect.objectContaining({ subjectId: 'en', maxMarks: '80', passingMarks: '28' }))
    await vi.waitFor(() => expect(screen.getByLabelText('Subject', { exact: true })).toHaveValue('hi'))
    expect(screen.getByLabelText('Maximum marks')).toHaveValue('100')
    expect(screen.getByLabelText('Passing marks')).toHaveValue('33')
    expect(screen.getByTestId('paper-note')).toHaveTextContent('Next subject filled in: Hindi, with its marks (100, pass at 33).')
  })

  it('a subject with no stored marks leaves the boxes as they were', async () => {
    vi.mocked(exams.fetchExamSchedules).mockResolvedValue([] as never)
    vi.mocked(exams.fetchExams).mockResolvedValue([EXAM] as never)
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Papers' }))
    await screen.findAllByRole('option', { name: 'Grade 5' })
    await userEvent.selectOptions(screen.getByLabelText('Class', { exact: true }), 'c5')
    await vi.waitFor(() => expect(subjectChoices()).toContain('Mathematics'))
    await userEvent.selectOptions(screen.getByLabelText('Subject', { exact: true }), 'ma')
    expect(screen.getByLabelText('Maximum marks')).toHaveValue('100')
    expect(screen.getByLabelText('Passing marks')).toHaveValue('40')
    expect(screen.queryByTestId('paper-note')).not.toBeInTheDocument()
  })
})

describe('After creating an exam', () => {
  it('the new exam opens straight on its Add paper form, ready for the class', async () => {
    vi.mocked(exams.createExam).mockResolvedValue(EXAM as never)
    vi.mocked(exams.fetchExamSchedules).mockResolvedValue([] as never)
    await openForm()
    vi.mocked(exams.fetchExams).mockResolvedValue([EXAM] as never)
    await userEvent.type(screen.getByLabelText('Name', { exact: true }), 'Half Yearly')
    await userEvent.click(screen.getByRole('button', { name: 'Create exam' }))
    expect(await screen.findByRole('button', { name: 'Hide papers' })).toBeInTheDocument()
    const classBox = await screen.findByLabelText('Class', { exact: true })
    await vi.waitFor(() => expect(classBox).toHaveFocus())
    expect(screen.getByLabelText('Exam date')).toHaveValue('2026-12-07')
  })

  it('shows the four steps; "Next step: Enter marks" once an exam has papers', async () => {
    await openPapers()
    const steps = within(screen.getByRole('navigation', { name: 'Exam steps' }))
    expect(steps.getByText('Schedule papers').closest('[aria-current="step"]')).not.toBeNull()
    expect(screen.getByRole('link', { name: /Next step: Enter marks/ })).toHaveAttribute('href', '/exams/marks?examId=x1')
  })
})

