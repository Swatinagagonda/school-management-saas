import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useEffect } from 'react'
import { MemoryRouter, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as academics from '@/api/endpoints/academics'
import * as exams from '@/api/endpoints/exams'
import { forgetExamChoices, readExamChoice } from '@/lib/examChoice'
import { MarksEntryPage } from './MarksEntryPage'

// Who is signed in: by default someone who may do everything and is not on the staff list.
const who = vi.hoisted(() => ({ staffMember: false, permissions: null as string[] | null }))
vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({
    user: { id: 'u1', staffMember: who.staffMember },
    can: (p: string) => (who.permissions ? who.permissions.includes(p) : true),
  }),
}))
vi.mock('@/api/endpoints/academics', () => ({ fetchSections: vi.fn() }))
vi.mock('@/api/endpoints/exams', () => ({
  fetchExams: vi.fn(), fetchExamSchedules: vi.fn(), fetchMarksSheet: vi.fn(), saveMarks: vi.fn(), fetchMyPapers: vi.fn(),
}))

const exam = (id: string, name: string, published = false) => ({ id, name, published }) as never
const paper = (id: string, subjectName: string, classId = 'c5', className = 'Grade 5') =>
  ({ id, classId, className, subjectId: id, subjectName, maxMarks: '100' }) as never
const student = (n: number) => ({ studentId: `s${n}`, studentName: `Student ${n}`, rollNumber: String(n), admissionNumber: `A${n}`,
  marksObtained: null, absent: false, remarks: null, passed: null })

function sheetFor(subjectName: string, entered: number) {
  return {
    scheduleId: 'x', examName: 'Half Yearly', className: 'Grade 5', sectionName: 'A', subjectName, maxMarks: '100',
    passingMarks: '33', editable: true, lockedReason: null,
    students: Array.from({ length: 4 }, (_, i) => ({ ...student(i + 1), marksObtained: i < entered ? '50' : null })),
  } as never
}

let where = ''
function Where() {
  const { search } = useLocation()
  useEffect(() => {
    where = search
  }, [search])
  return null
}
function renderAt(search = '') {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter initialEntries={[`/exams/marks${search}`]}>
        <MarksEntryPage />
        <Where />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
  who.staffMember = false
  who.permissions = null
  forgetExamChoices()
  vi.mocked(exams.fetchExams).mockResolvedValue([exam('x1', 'Half Yearly'), exam('x0', 'Unit Test 1', true)])
  vi.mocked(exams.fetchExamSchedules).mockResolvedValue([paper('en', 'English'), paper('hi', 'Hindi'), paper('g6', 'Maths', 'c6', 'Grade 6')])
  // Grade 5 has one section, Grade 6 two.
  vi.mocked(academics.fetchSections).mockResolvedValue([
    { id: 'a5', displayName: 'Grade 5 - A', classId: 'c5' }, { id: 'a6', displayName: 'Grade 6 - A', classId: 'c6' },
    { id: 'b6', displayName: 'Grade 6 - B', classId: 'c6' },
  ] as never)
  vi.mocked(exams.fetchMarksSheet).mockImplementation(async (scheduleId) => sheetFor(scheduleId === 'hi' ? 'Hindi' : 'English', 1))
  vi.mocked(exams.saveMarks).mockResolvedValue({ passed: 2, failed: 0, absent: 0, highest: '50', average: '50' } as never)
})

describe('Entering marks with the fewest clicks', () => {
  it('the only exam still open is filled in for you, and says so', async () => {
    renderAt()
    await vi.waitFor(() => expect(screen.getByLabelText('Exam')).toHaveValue('x1'))
    expect(screen.getByTestId('chosen-for-you')).toHaveTextContent('Filled in for you: Half Yearly, the only exam still open. Change it above.')
  })

  it("only the paper's class's sections are offered, and a class with one has it chosen, said so", async () => {
    const user = userEvent.setup()
    renderAt('?examId=x1')
    await screen.findByRole('option', { name: /Grade 6 — Maths/ })
    await user.selectOptions(screen.getByLabelText('Paper'), 'g6')
    await vi.waitFor(() =>
      expect(within(screen.getByLabelText('Section')).getAllByRole('option').map((o) => o.textContent)).toEqual([
        'Choose a section', 'Grade 6 - A', 'Grade 6 - B',
      ]))
    expect(screen.getByLabelText('Section')).toHaveValue('')
    await user.selectOptions(screen.getByLabelText('Paper'), 'en')
    await vi.waitFor(() => expect(screen.getByLabelText('Section')).toHaveValue('a5'))
    expect(screen.getByTestId('chosen-for-you')).toHaveTextContent('Grade 5 - A is the only section of Grade 5.')
  })

  it('shows "1 of 4 students entered" at the top, and it counts as you type', async () => {
    const user = userEvent.setup()
    renderAt('?examId=x1&scheduleId=en&sectionId=a5')
    const count = await screen.findByTestId('entered-count')
    expect(count).toHaveTextContent('1 of 4 students entered')
    await user.type(screen.getByLabelText('Marks for Student 2'), '61')
    expect(count).toHaveTextContent('2 of 4 students entered')
  })

  it('Enter moves to the next student', async () => {
    const user = userEvent.setup()
    renderAt('?examId=x1&scheduleId=en&sectionId=a5')
    await screen.findByTestId('entered-count')
    await user.click(screen.getByLabelText('Marks for Student 2'))
    await user.keyboard('70{Enter}')
    expect(screen.getByLabelText('Marks for Student 3')).toHaveFocus()
  })

  it('"Save and next paper" saves, then opens the class\'s next paper for the same section', async () => {
    const user = userEvent.setup()
    renderAt('?examId=x1&scheduleId=en&sectionId=a5')
    await screen.findByTestId('entered-count')
    await user.click(screen.getByRole('button', { name: 'Save and next paper (Hindi)' }))
    expect(exams.saveMarks).toHaveBeenCalledWith('a5', expect.objectContaining({ scheduleId: 'en' }))
    await vi.waitFor(() => expect(screen.getByLabelText('Paper')).toHaveValue('hi'))
    expect(screen.getByLabelText('Section')).toHaveValue('a5')
    // The address is read by a helper after the screen updates: waited for, as the box is.
    await vi.waitFor(() => expect(where).toContain('scheduleId=hi'))
    // Hindi is the class's last paper: just "Save marks".
    await screen.findByText(/Hindi — Grade 5 A/)
    expect(screen.queryByRole('button', { name: /Save and next paper/ })).not.toBeInTheDocument()
  })

  it('remembers the last exam and section while signed in, and forgets them on sign-out', async () => {
    renderAt('?examId=x1&scheduleId=en&sectionId=a5')
    await screen.findByTestId('entered-count')
    expect(readExamChoice('u1')).toEqual({ examId: 'x1', sectionId: 'a5' })
    forgetExamChoices()
    expect(readExamChoice('u1')).toEqual({})
  })

  it('coming back: the last choice is filled in, and says so', async () => {
    sessionStorage.setItem('exam-choice:u1', JSON.stringify({ examId: 'x0', sectionId: 'a5' }))
    renderAt()
    await vi.waitFor(() => expect(screen.getByLabelText('Exam')).toHaveValue('x0'))
    expect(where).toContain('sectionId=a5')
    expect(screen.getByTestId('chosen-for-you')).toHaveTextContent('Your last choice: Unit Test 1')
  })

  it('"Next step: Release results" opens Results with the exam and section already chosen', async () => {
    renderAt('?examId=x1&scheduleId=en&sectionId=a5')
    await screen.findByTestId('entered-count')
    expect(screen.getByRole('link', { name: /Next step: Release results/ })).toHaveAttribute('href', '/exams/results?examId=x1&sectionId=a5')
  })
})

/** "My papers" belong to someone who enters marks (2026-11-18): the principal reading results is never asked. */
describe('My papers on the marks page', () => {
  it('a teacher who enters marks gets their own papers', async () => {
    who.staffMember = true
    who.permissions = ['marks:enter', 'result:read']
    vi.mocked(exams.fetchMyPapers).mockResolvedValue([])
    renderAt()
    await vi.waitFor(() => expect(exams.fetchMyPapers).toHaveBeenCalled())
  })

  it('a principal on the staff list who does not enter marks is not asked for them', async () => {
    who.staffMember = true
    who.permissions = ['result:read', 'exam:read']
    renderAt()
    await screen.findByLabelText('Exam')
    expect(exams.fetchMyPapers).not.toHaveBeenCalled()
  })
})
