import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ReactNode } from 'react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/examPrints'
import type { Letterhead, MarksheetsPrint, StudentResultResponse, TabulationPrint } from '@/api/types'
import { MarksheetSettingsCard } from '../MarksheetSettingsCard'
import { attendanceLine } from './attendanceLine'
import { AdmitCardsPrintPage, ExamTimetablePrintPage, MarksheetsPrintPage, TabulationPrintPage } from './ExamPrintPages'

vi.mock('@/api/endpoints/examPrints', () => ({
  fetchExamTimetable: vi.fn(),
  fetchAdmitCards: vi.fn(),
  fetchMarksheets: vi.fn(),
  fetchTabulation: vi.fn(),
  fetchExamPrintSettings: vi.fn(),
  updateExamPrintSettings: vi.fn(),
}))
vi.mock('@/api/client', async (original) => ({
  ...(await original<typeof import('@/api/client')>()),
  fetchImageDataUrl: vi.fn(),
}))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => ({ success: vi.fn(), error: vi.fn() }) }))

const SCHOOL: Letterhead = { name: 'Green Valley School', address: '12 MG Road', city: 'Mysuru', hasLogo: false, currency: 'INR' }

const MATHS = 'sub-maths'
const SCIENCE = 'sub-sci'

function result(id: string, name: string, over: Partial<StudentResultResponse> = {}): StudentResultResponse {
  return {
    studentId: id, studentName: name, admissionNumber: `ADM-${id}`, className: 'Grade 5', sectionName: 'A',
    examName: 'Half-Yearly',
    subjects: [
      { subjectId: MATHS, subjectName: 'Mathematics', subjectCode: 'MATH', maxMarks: '100.00', passingMarks: '40.00',
        marksObtained: '90.00', absent: false, passed: true, percentage: '90.00', grade: 'A', remarks: null },
      { subjectId: SCIENCE, subjectName: 'Science', subjectCode: 'SCI', maxMarks: '100.00', passingMarks: '40.00',
        marksObtained: '80.00', absent: false, passed: true, percentage: '80.00', grade: 'A', remarks: 'Keeps a neat notebook' },
    ],
    totalMarks: '170.00', totalMaxMarks: '200.00', percentage: '85.00', grade: 'A', passed: true, outcome: 'PASS',
    subjectsPassed: 2, subjectsFailed: 0, subjectsAbsent: 0, sectionRank: null, classRank: null, sectionSize: 3,
    published: true,
    ...over,
  }
}

const KIRAN = result('k', 'Kiran Rao', {
  subjects: [
    { subjectId: MATHS, subjectName: 'Mathematics', subjectCode: 'MATH', maxMarks: '100.00', passingMarks: '40.00',
      marksObtained: null, absent: true, passed: null, percentage: null, grade: null, remarks: null },
    { subjectId: SCIENCE, subjectName: 'Science', subjectCode: 'SCI', maxMarks: '100.00', passingMarks: '40.00',
      marksObtained: '50.00', absent: false, passed: true, percentage: '50.00', grade: 'C', remarks: null },
  ],
  totalMarks: '50.00', totalMaxMarks: '100.00', percentage: '50.00', grade: 'C', subjectsPassed: 1, subjectsAbsent: 1,
  passed: false, outcome: 'INCOMPLETE',
})

const MARKSHEETS: MarksheetsPrint = {
  school: SCHOOL, examName: 'Half-Yearly', sessionName: '2026-2027', className: 'Grade 5', sectionName: 'A',
  showPosition: false, attendanceFrom: '2026-04-01', attendanceTo: '2026-09-10',
  highest: { [MATHS]: '90.00', [SCIENCE]: '80.00' },
  sheets: [
    { result: result('r', 'Ravi Rao'), rollNumber: '1', attended: '112.5', workingDays: 140, recordedDays: 140, countedFrom: '2026-04-01' },
    { result: KIRAN, rollNumber: '3', attended: '2', workingDays: 8, recordedDays: 2, countedFrom: '2026-09-01' },
  ],
}

function renderAt(path: string, route: string, element: ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path={route} element={element} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => vi.resetAllMocks())

describe('exam printouts', () => {
  it('prints the date sheet class by class, with day, time and room', async () => {
    vi.mocked(api.fetchExamTimetable).mockResolvedValue({
      school: SCHOOL, examName: 'Half-Yearly', sessionName: '2026-2027',
      classes: [{ className: 'Grade 5', papers: [
        { date: '2026-09-01', day: 'Tuesday', startTime: null, endTime: null, subjectName: 'Science', room: null, maxMarks: '100.00' },
        { date: '2026-09-03', day: 'Thursday', startTime: '09:30:00', endTime: '12:30:00', subjectName: 'Mathematics', room: 'Hall A', maxMarks: '100.00' },
      ] }],
    })
    renderAt('/print/exam-timetable/e1?classId=c5', '/print/exam-timetable/:examId', <ExamTimetablePrintPage />)

    const grade5 = await screen.findByRole('region', { name: 'Grade 5' })
    const maths = within(grade5).getByRole('row', { name: /Mathematics/ })
    expect(maths).toHaveTextContent('03/09/2026')
    expect(maths).toHaveTextContent('Thursday')
    expect(maths).toHaveTextContent('09:30–12:30')
    expect(maths).toHaveTextContent('Hall A')
    expect(api.fetchExamTimetable).toHaveBeenCalledWith('e1', 'c5')
  })

  it('prints admit cards two to a sheet, each with the papers and signature lines', async () => {
    vi.mocked(api.fetchAdmitCards).mockResolvedValue({
      school: SCHOOL, examName: 'Half-Yearly', sessionName: '2026-2027', className: 'Grade 5',
      papers: [{ date: '2026-09-01', day: 'Tuesday', subjectName: 'Science', maxMarks: '100.00' }],
      cards: ['Ravi', 'Asha', 'Kiran'].map((n, i) => ({
        studentId: n, name: `${n} Rao`, admissionNumber: `ADM-${i}`, rollNumber: String(i + 1), className: 'Grade 5', sectionName: 'A',
      })),
    })
    renderAt('/print/admit-cards/e1?sectionId=s1', '/print/admit-cards/:examId', <AdmitCardsPrintPage />)

    const kiran = await screen.findByRole('region', { name: 'Admit card for Kiran Rao' })
    expect(within(kiran).getByText('3')).toBeInTheDocument()
    expect(within(kiran).getByText('Science')).toBeInTheDocument()
    expect(within(kiran).getByText('Principal')).toBeInTheDocument()
    expect(screen.getAllByRole('region', { name: /^Admit card for/ })).toHaveLength(3)
    expect(api.fetchAdmitCards).toHaveBeenCalledWith('e1', { classId: undefined, sectionId: 's1' })
  })

  it('prints a marksheet with Absent on a missed paper, the highest marks, attendance, and no position', async () => {
    vi.mocked(api.fetchMarksheets).mockResolvedValue(MARKSHEETS)
    renderAt('/print/marksheets/e1?sectionId=s1', '/print/marksheets/:examId', <MarksheetsPrintPage />)

    const kiran = await screen.findByRole('region', { name: 'Marksheet for Kiran Rao' })
    const maths = within(kiran).getByRole('row', { name: /Mathematics/ })
    expect(within(maths).getAllByText('Absent')).toHaveLength(2)
    expect(maths).toHaveTextContent('90.00')
    expect(within(kiran).getByText('2 present of 2 recorded days')).toBeInTheDocument()
    expect(within(kiran).queryByText(/of 8/)).not.toBeInTheDocument()
    // A missed paper: Incomplete, never Pass or Fail.
    const overall = within(kiran).getByText('Result', { selector: 'dt' }).nextElementSibling
    expect(overall).toHaveTextContent('Incomplete')
    expect(within(kiran).getByText('Attendance 01/09/2026 to 10/09/2026')).toBeInTheDocument()
    expect(within(kiran).getByText(/left out of the total/)).toBeInTheDocument()
    expect(within(kiran).queryByText('Position in section')).not.toBeInTheDocument()

    const ravi = screen.getByRole('region', { name: 'Marksheet for Ravi Rao' })
    expect(within(ravi).getByText('112.5 present of 140 days')).toBeInTheDocument()
    expect(within(ravi).getByText(/Keeps a neat notebook/)).toBeInTheDocument()
  })

  it('says attendance was not recorded rather than 0 of N, and counts a partial register against recorded days', () => {
    const base = MARKSHEETS.sheets[0]!
    expect(attendanceLine({ ...base, attended: '0', recordedDays: 0, workingDays: 140 })).toBe('Attendance not recorded')
    expect(attendanceLine({ ...base, attended: '9.5', recordedDays: 12, workingDays: 140 })).toBe('9.5 present of 12 recorded days')
    expect(attendanceLine({ ...base, attended: '130', recordedDays: 140, workingDays: 140 })).toBe('130 present of 140 days')
  })

  it('prints the position on a marksheet when the school chooses to', async () => {
    vi.mocked(api.fetchMarksheets).mockResolvedValue({
      ...MARKSHEETS,
      showPosition: true,
      sheets: [{ ...MARKSHEETS.sheets[0]!, result: { ...MARKSHEETS.sheets[0]!.result, sectionRank: 1 } }],
    })
    renderAt('/print/marksheets/e1?sectionId=s1&studentId=r', '/print/marksheets/:examId', <MarksheetsPrintPage />)

    expect(await screen.findByText('1 of 3')).toBeInTheDocument()
    expect(api.fetchMarksheets).toHaveBeenCalledWith('e1', 's1', 'r')
  })

  it('prints the tabulation sheet in roll order with AB for absent and the position holders, ties shared', async () => {
    const tab: TabulationPrint = {
      school: SCHOOL, examName: 'Unit Test', sessionName: '2026-2027', className: 'Grade 5', sectionName: 'A',
      subjects: [{ subjectId: MATHS, name: 'Mathematics', maxMarks: '100.00' }, { subjectId: SCIENCE, name: 'Science', maxMarks: '100.00' }],
      rows: [KIRAN, result('a', 'Asha Rao', { sectionRank: 1 }), result('r', 'Ravi Rao', { sectionRank: 1 })],
      // Kiran is Incomplete, so has no position and is not a holder.
      rollNumbers: { r: '1', a: '2', k: '3' },
      passed: 3, classAverage: '73.33',
      positionHolders: [
        { position: 1, name: 'Asha Rao', admissionNumber: 'ADM-a', percentage: '85.00' },
        { position: 1, name: 'Ravi Rao', admissionNumber: 'ADM-r', percentage: '85.00' },
      ],
    }
    vi.mocked(api.fetchTabulation).mockResolvedValue(tab)
    renderAt('/print/tabulation/e1?sectionId=s1', '/print/tabulation/:examId', <TabulationPrintPage />)

    const rows = await screen.findAllByRole('row')
    const body = rows.filter((r) => /Rao/.test(r.textContent ?? ''))
    expect(body.map((r) => within(r).getAllByRole('cell')[1]!.textContent?.split(' ')[0])).toEqual(['Ravi', 'Asha', 'Kiran'])
    expect(within(body[2]!).getByText('AB')).toBeInTheDocument()
    expect(within(body[2]!).getByText('Incomplete')).toBeInTheDocument()
    const holders = screen.getAllByRole('listitem').map((li) => li.textContent)
    expect(holders).toEqual([
      '1st Asha Rao (ADM-a) · 85.00%',
      '1st Ravi Rao (ADM-r) · 85.00%',
    ])
    expect(within(body[2]!).getAllByRole('cell').at(-1)).toHaveTextContent('—')
  })

  it('lets the school switch positions on marksheets on', async () => {
    vi.mocked(api.fetchExamPrintSettings).mockResolvedValue({ showPositionOnMarksheet: false })
    vi.mocked(api.updateExamPrintSettings).mockResolvedValue({ showPositionOnMarksheet: true })
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    const user = userEvent.setup()
    render(
      <QueryClientProvider client={client}>
        <MarksheetSettingsCard />
      </QueryClientProvider>,
    )

    const box = await screen.findByRole('checkbox', { name: /Show each student's position on marksheets/ })
    expect(box).not.toBeChecked()
    await user.click(box)
    expect(api.updateExamPrintSettings).toHaveBeenCalledWith({ showPositionOnMarksheet: true }, expect.anything())
    expect(await screen.findByRole('checkbox', { checked: true })).toBeInTheDocument()
  })
})
